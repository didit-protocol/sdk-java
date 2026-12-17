"""Tests of .github/scripts/spec-sync-ready.sh and how spec-sync.yml runs it.

A sync that failed a check opens a draft, later runs only edit it, and bot-pull-request.sh holds
every draft sync, so #144 (23 to 24 Nov 2026) waited for a person until one marked it ready.

The real script runs under bash with a stand-in `gh` that replays
fixtures/spec_sync_ready_gh.json (synthetic responses shaped like GitHub's) and only logs
`gh pr ready`. Nothing touches the network.
"""

import json
import os
import shutil
import subprocess
import sys
import tempfile
import unittest
from pathlib import Path

import yaml

ROOT = Path(__file__).resolve().parents[2]
SCRIPT = ROOT / ".github/scripts/spec-sync-ready.sh"
WORKFLOW = ROOT / ".github/workflows/spec-sync.yml"
FIXTURE = Path(__file__).resolve().parent / "fixtures/spec_sync_ready_gh.json"

# Answers only the exact commands the script runs; anything else exits 99.
GH_STUB = r"""
import json, os, sys
fixture = json.load(open(os.environ["GH_FIXTURE"]))
repo = fixture["repository"]
args = sys.argv[1:]

def reply(response):
    sys.stdout.write(response.get("stdout", ""))
    sys.stderr.write(response.get("stderr", ""))
    sys.exit(response.get("exit", 0))

for number, case in fixture["pull_requests"].items():
    if args == ["pr", "view", number, "--repo", repo, "--json", "isDraft,author",
                "--jq", '"\\(.isDraft) \\(.author.login)"']:
        reply(case["view"])
    if args == ["api", "--paginate", f"repos/{repo}/issues/{number}/timeline?per_page=100"]:
        timeline = case["timeline"]
        if "pages" in timeline:
            sys.stdout.write("".join(json.dumps(page) + "\n" for page in timeline["pages"]))
            sys.exit(0)
        reply(timeline)
    if args == ["pr", "ready", number, "--repo", repo]:
        with open(os.environ["GH_READY_LOG"], "a") as log:
            log.write(" ".join(args) + "\n")
        reply(case.get("ready", {}))
sys.stderr.write("no recorded response for: gh " + " ".join(args) + "\n")
sys.exit(99)
"""


@unittest.skipIf(shutil.which("bash") is None or shutil.which("jq") is None, "needs bash and jq")
class SpecSyncReadyTest(unittest.TestCase):
    fixture = json.loads(FIXTURE.read_text(encoding="utf-8"))

    def run_script(self, number):
        repo = self.fixture["repository"]
        with tempfile.TemporaryDirectory() as tmp:
            bin_dir = Path(tmp)
            (bin_dir / "gh.py").write_text(GH_STUB, encoding="utf-8")
            gh = bin_dir / "gh"
            gh.write_text(f'#!/bin/sh\nexec "{sys.executable}" "{bin_dir / "gh.py"}" "$@"\n')
            gh.chmod(0o755)
            log = bin_dir / "ready.log"
            env = {
                **os.environ,
                "PATH": f"{bin_dir}{os.pathsep}{os.environ['PATH']}",
                "GITHUB_REPOSITORY": repo,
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
            calls = log.read_text(encoding="utf-8").splitlines() if log.exists() else []
            return result.returncode, output, calls

    def test_every_case(self):
        repo = self.fixture["repository"]
        expectations = {"ready", "left", "fail", "fail-after-ready"}
        for number, case in self.fixture["pull_requests"].items():
            with self.subTest(number=number, case=case["case"]):
                self.assertIn(case["expect"], expectations)
                code, output, calls = self.run_script(number)
                ready_call = [f"pr ready {number} --repo {repo}"]
                if case["expect"] == "ready":
                    self.assertEqual(code, 0, output)
                    self.assertEqual(calls, ready_call, output)
                elif case["expect"] == "left":
                    self.assertEqual(code, 0, output)
                    self.assertEqual(calls, [], output)
                elif case["expect"] == "fail":
                    self.assertNotEqual(code, 0, output)
                    self.assertEqual(calls, [], output)
                else:
                    self.assertNotEqual(code, 0, output)
                    self.assertEqual(calls, ready_call, output)

    def test_the_fixture_covers_each_decision(self):
        cases = {case["case"]: case["expect"] for case in self.fixture["pull_requests"].values()}
        for name, expect in {
            "draft the workflow token opened, labelled by the workflow": "ready",
            "draft SPEC_SYNC_TOKEN opened, labelled by the workflow token": "ready",
            "draft SPEC_SYNC_TOKEN opened, no workflow label": "left",
            "draft a maintainer opened and labelled spec-sync-created-draft": "left",
            "automation draft made ready, then converted by a maintainer": "left",
            "labelled automation draft, a maintainer's conversion on the second page": "left",
            "timeline lookup fails on a known draft": "fail",
            "timeline lookup returns an error object": "fail",
            "timeline lookup returns an empty object": "fail",
        }.items():
            self.assertEqual(cases.get(name), expect, name)


class SpecSyncWorkflowTest(unittest.TestCase):
    def setUp(self):
        # BaseLoader keeps Actions keys such as "on" and every scalar as a string.
        loaded = yaml.load(WORKFLOW.read_text(encoding="utf-8"), Loader=yaml.BaseLoader)
        self.steps = loaded["jobs"]["sync"]["steps"]
        self.push = next(
            s
            for s in self.steps
            if s.get("name") == "Push the branch and open or update the pull request"
        )

    def test_a_passing_sync_runs_the_script_on_the_existing_pull_request(self):
        run = self.push["run"]
        self.assertIn("set -euo pipefail", run)
        edit = run.index('gh pr edit "$pr" --title "$title" --body-file "$body"')
        ready = run.index(
            'if [ "$CHECKS" = "success" ]; then\n'
            '    bash .github/scripts/spec-sync-ready.sh "$pr"\n'
            "  fi\n"
        )
        self.assertLess(edit, ready)
        self.assertLess(ready, run.index('elif [ "$CHECKS" = "success" ]; then'))
        self.assertEqual(self.push["env"]["CHECKS"], "${{ steps.checks.outcome }}")

    def test_a_draft_the_sync_opens_is_labelled_with_the_workflow_token(self):
        run = self.push["run"]
        self.assertEqual(self.push["env"]["ACTIONS_TOKEN"], "${{ github.token }}")
        draft = run.index("--draft)")
        label = run.index(
            'GH_TOKEN="$ACTIONS_TOKEN" gh pr edit "${url##*/}" --repo "$GITHUB_REPOSITORY" \\\n'
            "    --add-label spec-sync-created-draft"
        )
        self.assertLess(draft, label)
        self.assertIn('GH_TOKEN="$ACTIONS_TOKEN" gh label create spec-sync-created-draft', run)

    def test_the_run_fails_last_when_a_check_failed(self):
        last = self.steps[-1]
        self.assertEqual(last["name"], "Fail the run when a check failed")
        self.assertEqual(
            last["if"], "steps.sync.outputs.changed == 'true' && steps.checks.outcome != 'success'"
        )
        self.assertIn("exit 1", last["run"])
        checks = next(s for s in self.steps if s.get("id") == "checks")
        self.assertEqual(checks["continue-on-error"], "true")


if __name__ == "__main__":
    unittest.main()
