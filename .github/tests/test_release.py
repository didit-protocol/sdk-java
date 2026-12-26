from pathlib import Path
import subprocess
import tempfile
import unittest

from test_ci_workflow import workflow, WORKFLOWS


class ReleaseTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.root = Path(directory.name)
        self.jobs = workflow("release-please.yml")["jobs"]

    def shell(self, script, **env):
        return subprocess.run(
            ["bash", "-eo", "pipefail", "-c", script],
            cwd=self.root, capture_output=True, text=True, timeout=10,
            env={"PATH": str(self.root) + ":/usr/bin:/bin", "GITHUB_REPOSITORY": "test/sdk",
                 "GITHUB_OUTPUT": "output", **env},
        )

    def stub(self, name, code):
        path = self.root / name
        path.write_text("#!/bin/bash\n" + code)
        path.chmod(0o755)

    def test_window(self):
        self.stub("gh", 'echo "$LAST"')
        self.stub("date", 'if [[ $2 == +%s ]]; then /bin/date -ud "$NOW" +%s; else /bin/date "$@"; fi')
        script = (WORKFLOWS.parent / "scripts/release-window.sh").read_text()
        for now, last, expected in [
            ("2027-01-01T23:59:59Z", "2026-12-26T00:30:23Z", "false"),
            ("2027-01-02T00:00:00Z", "2026-12-26T00:30:23Z", "true"),
            ("2027-01-09T00:00:00Z", "2027-01-02T00:00:01Z", "false"),
            ("2027-01-09T00:00:01Z", "2027-01-02T00:00:01Z", "true"),
        ]:
            result = self.shell(script, NOW=now, LAST=last)
            self.assertEqual(result.returncode, 0, result.stderr)
            self.assertEqual((self.root / "output").read_text().splitlines()[-1], "allowed=" + expected)
        for last in ["", "null", "2027-02-31T00:00:00Z"]:
            self.assertNotEqual(self.shell(script, NOW=now, LAST=last).returncode, 0)

    def test_catch_up_and_push_share_the_gate(self):
        bot = workflow("bot-pull-requests.yml")["jobs"]["bot-pull-requests"]["steps"]
        runs = {step["run"]: step for step in bot if "run" in step}
        self.assertNotIn("if", runs["bash .github/scripts/bot-pull-request.sh spec-sync chore/spec-sync"])
        self.assertEqual(runs["bash .github/scripts/bot-pull-request.sh release"]["if"],
                         "steps.window.outputs.allowed == 'true'")
        release = self.jobs["release-please"]["steps"]
        for steps in (bot, release):
            self.assertEqual(next(s for s in steps if s.get("id") == "window")["run"],
                             "bash .github/scripts/release-window.sh")
        self.assertIn("steps.window.outputs.allowed != 'true'", release[-1]["with"]["skip-github-release"])
        self.assertIn("outputs.allowed == 'true'", self.jobs["publish"]["if"])

    def test_size_requires_all_three_jars(self):
        script = (WORKFLOWS.parent / "scripts/release-size.sh").read_text()
        (self.root / "gradle.properties").write_text("version=1.2.3\n")
        libs = self.root / "build/libs"
        libs.mkdir(parents=True)
        for suffix in ("", "-javadoc"):
            (libs / f"didit-java-1.2.3{suffix}.jar").write_bytes(b"x")
        self.assertNotEqual(self.shell(script).returncode, 0)
        with (libs / "didit-java-1.2.3-sources.jar").open("wb") as jar:
            for total, warning, code in [
                (12_999_999, False, 0),
                (13_000_000, True, 0),
                (14_999_999, True, 0),
                (15_000_000, False, 1),
            ]:
                with self.subTest(total=total):
                    jar.truncate(total - 2)  # The other two jars contain one byte each.
                    result = self.shell(script)
                    self.assertEqual(result.returncode, code, result.stderr)
                    self.assertEqual("::warning::" in result.stdout, warning)

    def test_registry_wait_covers_a_slow_release(self):
        job = self.jobs["registry"]
        script = job["steps"][-1]["run"]
        self.assertRegex(script, r'wait-for-registry\.sh maven me\.didit:didit-java "\$TAG" \d+\n')
        wait = int(script.split('"$TAG" ', 1)[1].split("\n", 1)[0])
        self.assertGreaterEqual(wait, 90)  # One real release needed 82 minutes.
        self.assertGreaterEqual(int(job["timeout-minutes"]), wait + 10)

    def test_jar_retries_after_registry_wait(self):
        script = self.jobs["registry"]["steps"][-1]["run"]
        download = script.split("wait-for-registry.sh", 1)[1].split("unzip", 1)[0]
        self.assertRegex(download, r"curl .*--retry [1-9]")
        self.assertIn("--retry-all-errors", download)  # Includes a lagging jar returning 404.

    def test_only_upload_missing_latest_version(self):
        steps = self.jobs["publish"]["steps"]
        script = next(s for s in steps if s.get("id") == "central")["run"]
        upload = next(s for s in steps if "publishAndReleaseToMavenCentral" in s.get("run", ""))
        self.assertEqual(upload["if"], "steps.central.outputs.upload == 'true'")
        self.assertEqual(upload["id"], "upload")
        self.assertIn("steps.upload.outcome", self.jobs["publish"]["outputs"]["uploaded"])
        self.assertIn("needs.publish.outputs.uploaded == 'success'", self.jobs["registry"]["if"])
        self.stub("gh", 'echo v1.2.3')
        self.stub("curl", 'echo "$STATUS"')
        for tag, status, code in [("v1.2.2", "404", 1), ("v1.2.3", "503", 1), ("v1.2.3", "200", 0)]:
            self.assertEqual(self.shell(script, TAG=tag, STATUS=status).returncode, code)
            self.assertFalse((self.root / "output").exists())
        self.assertEqual(self.shell(script, TAG="v1.2.3", STATUS="404").returncode, 0)
        self.assertEqual((self.root / "output").read_text().strip(), "upload=true")

    def test_failure_delivery_is_private(self):
        job = self.jobs["notify"]
        self.assertTrue({"publish", "registry"} <= set(job["needs"]))
        self.assertIn("always()", job["if"])
        for name in ("publish", "registry"):
            self.assertIn(f"needs.{name}.result == 'cancelled'", job["if"])
        self.stub("gh", 'echo "$@" > issue')
        self.stub("curl", 'echo "$@" > payload; echo "$STATUS"')
        script = job["steps"][0]["run"]
        env = dict(TAG="v1.2.3", RUN_URL="run/42", RELEASER_WEBHOOK_URL="https://example.invalid")
        result = self.shell(script, **env, STATUS="204", PUBLISH="failure", REGISTRY="skipped")
        self.assertEqual(result.returncode, 0, result.stderr)
        self.assertIn("run/42", (self.root / "payload").read_text())
        self.assertFalse((self.root / "issue").exists())
        for status in ("", "302", "500"):
            env["RELEASER_WEBHOOK_URL"] = "https://example.invalid" if status else ""
            result = self.shell(script, **env, STATUS=status, PUBLISH="success", REGISTRY="failure")
            self.assertNotEqual(result.returncode, 0)
            self.assertFalse((self.root / "issue").exists())
        self.assertNotIn("GH_TOKEN", job["env"])
        self.assertNotIn("issues", job["permissions"])

    def test_failure_before_tag(self):
        job = self.jobs["notify"]
        self.stub("curl", 'echo "$@" > payload; echo 204')
        result = self.shell(job["steps"][0]["run"], TAG="", RELEASE_PLEASE="failure",
                            PUBLISH="skipped", REGISTRY="skipped", RUN_URL="run/42",
                            RELEASER_WEBHOOK_URL="https://example.invalid")
        self.assertEqual(result.returncode, 0, result.stderr)
        message = (self.root / "payload").read_text()
        self.assertIn("Java release unknown", message)
        self.assertIn("release-please failure", message)
        self.assertEqual(job["env"]["RELEASE_PLEASE"], "${{ needs.release-please.result }}")
