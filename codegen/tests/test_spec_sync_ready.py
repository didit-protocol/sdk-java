"""Tests of .github/scripts/spec-sync-ready.sh, which the spec sync runs after a sync whose checks
pass. A sync that failed a check opens a draft, later runs only edit it, and bot-pull-request.sh
holds every draft sync, so #144 (23 to 24 Nov 2026) waited for a person until one marked it ready.

The real script runs under bash with a stand-in `gh` that replays spec_sync_ready_gh.json: the
responses GitHub gave to the script's own commands, plus synthetic cases built from those
(see the file's _comment). The stand-in only logs `gh pr ready`. Nothing touches the network.
"""

from __future__ import annotations

import os
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

REPO = Path(__file__).resolve().parents[2]
SCRIPT = REPO / ".github" / "scripts" / "spec-sync-ready.sh"
WORKFLOW = REPO / ".github" / "workflows" / "spec-sync.yml"
FIXTURE = Path(__file__).resolve().parent / "spec_sync_ready_gh.json"
JAVA = "didit-protocol/sdk-java"

GH_STUB = """
import json, os, sys
args = sys.argv[1:]
if args[:2] == ["pr", "ready"]:
    with open(os.environ["GH_READY_LOG"], "a") as log:
        log.write(" ".join(args) + "\\n")
for call in json.load(open(os.environ["GH_FIXTURE"]))["calls"]:
    if call["args"] == args:
        sys.stdout.write(call["stdout"])
        sys.stderr.write(call["stderr"])
        sys.exit(call["exit"])
if args[:2] == ["pr", "ready"]:
    sys.exit(0)
sys.stderr.write("no recorded response for: gh " + " ".join(args) + "\\n")
sys.exit(99)
"""


@unittest.skipIf(shutil.which("bash") is None or shutil.which("jq") is None, "needs bash and jq")
class SpecSyncReadyTest(unittest.TestCase):
    def run_script(self, repository: str, number: str) -> tuple[int, str, list[str]]:
        with tempfile.TemporaryDirectory() as tmp:
            bin_dir = Path(tmp)
            (bin_dir / "gh.py").write_text(GH_STUB, "utf-8")
            gh = bin_dir / "gh"
            gh.write_text(f'#!/bin/sh\nexec "{sys.executable}" "{bin_dir / "gh.py"}" "$@"\n', "utf-8")
            gh.chmod(0o755)
            log = bin_dir / "ready.log"
            env = {
                **os.environ,
                "PATH": f"{bin_dir}{os.pathsep}{os.environ['PATH']}",
                "GITHUB_REPOSITORY": repository,
                "GH_FIXTURE": str(FIXTURE),
                "GH_READY_LOG": str(log),
            }
            result = subprocess.run(
                ["bash", str(SCRIPT), number],
                env=env,
                capture_output=True,
                text=True,
                timeout=60,
                check=False,
            )
            output = result.stdout + result.stderr
            self.assertNotIn("no recorded response", output)
            calls = log.read_text("utf-8").splitlines() if log.exists() else []
            return result.returncode, output, calls

    def assert_ready(self, repository: str, number: str) -> None:
        code, output, calls = self.run_script(repository, number)
        self.assertEqual(code, 0, output)
        self.assertEqual(calls, [f"pr ready {number} --repo {repository}"], output)

    def assert_left_alone(self, repository: str, number: str, fails: bool = False) -> None:
        code, output, calls = self.run_script(repository, number)
        if fails:
            self.assertNotEqual(code, 0, output)
        else:
            self.assertEqual(code, 0, output)
        self.assertEqual(calls, [], output)

    # Recorded on GitHub.
    def test_a_draft_the_automation_opened_is_marked_ready(self) -> None:
        self.assert_ready(JAVA, "7")  # opened as a draft by a failed sync, never converted

    def test_a_pull_request_that_is_not_a_draft_is_left_alone(self) -> None:
        self.assert_left_alone(JAVA, "144")

    def test_a_draft_a_maintainer_opened_is_kept(self) -> None:
        self.assert_left_alone("didit-protocol/didit-demo-center", "49")

    def test_a_draft_a_maintainer_converted_is_kept(self) -> None:
        self.assert_left_alone("didit-protocol/sdk-web", "49")

    def test_a_failed_draft_lookup_fails_the_step(self) -> None:
        self.assert_left_alone(JAVA, "99999", fails=True)

    # Synthetic, from the recorded events and errors.
    def test_a_maintainer_conversion_after_the_automation_one_keeps_the_draft(self) -> None:
        self.assert_left_alone(JAVA, "90001")

    def test_an_automation_conversion_after_a_maintainer_one_is_marked_ready(self) -> None:
        self.assert_ready(JAVA, "90002")

    def test_a_conversion_on_the_second_page_of_the_timeline_counts(self) -> None:
        self.assert_left_alone(JAVA, "90003")

    def test_an_empty_timeline_leaves_the_author_to_decide(self) -> None:
        self.assert_ready(JAVA, "90004")

    def test_a_failed_timeline_lookup_fails_the_step(self) -> None:
        self.assert_left_alone(JAVA, "90005", fails=True)

    def test_an_unexpected_draft_state_fails_the_step(self) -> None:
        self.assert_left_alone(JAVA, "90006", fails=True)

    def test_a_timeline_that_is_not_json_fails_the_step(self) -> None:
        self.assert_left_alone(JAVA, "90007", fails=True)

    def test_a_failed_ready_call_fails_the_step(self) -> None:
        code, output, calls = self.run_script(JAVA, "90008")
        self.assertNotEqual(code, 0, output)
        self.assertEqual(calls, [f"pr ready 90008 --repo {JAVA}"])


class SpecSyncWorkflowTest(unittest.TestCase):
    def test_the_sync_clears_the_draft_only_after_passing_checks_and_fails_on_a_failed_one(
        self,
    ) -> None:
        workflow = WORKFLOW.read_text("utf-8")
        steps = {c.split("\n", 1)[0]: c for c in workflow.split("\n      - name: ")[1:]}
        push = steps["Push the branch and open or update the pull request"]
        self.assertIn(
            '            gh pr edit "$pr" --title "$title" --body-file "$body"\n'
            "            # Editing never clears the draft a failed sync opened; a sync whose checks pass does,\n"
            "            # unless a person made it a draft (.github/scripts/spec-sync-ready.sh).\n"
            '            if [ "$CHECKS" = "success" ]; then\n'
            '              bash .github/scripts/spec-sync-ready.sh "$pr"\n'
            "            fi\n",
            push,
        )
        self.assertIn("set -euo pipefail", push)
        names = list(steps)
        self.assertEqual(names[-1], "Fail the run when a check failed")
        self.assertIn(
            "if: steps.sync.outputs.changed == 'true' && steps.checks.outcome != 'success'\n",
            steps[names[-1]],
        )
        self.assertIn("exit 1", steps[names[-1]])


if __name__ == "__main__":
    unittest.main()
