import shlex
import unittest
from pathlib import Path

import yaml

WORKFLOWS = Path(__file__).resolve().parents[2] / ".github/workflows"


def workflow(name):
    # BaseLoader preserves Actions keys such as "on" and scalar inputs as strings.
    return yaml.load((WORKFLOWS / name).read_text(encoding="utf-8"), Loader=yaml.BaseLoader)


class SecretScanScopeTest(unittest.TestCase):
    def setUp(self):
        self.workflow = workflow("secret-scan.yml")
        self.job = self.workflow["jobs"]["secret-scan"]

    def assert_scan(self, condition, history):
        steps = [step for step in self.job["steps"] if step.get("if") == condition]
        self.assertEqual(len(steps), 1)
        args = shlex.split(steps[0]["run"], comments=True)
        self.assertEqual(args[:2], ["./gitleaks", "git"])
        self.assertEqual(
            [arg for arg in args if arg.startswith("--log-opts")], ["--log-opts=" + history]
        )
        self.assertEqual(args[args.index("--config") + 1], ".gitleaks.toml")
        self.assertIn("--redact", args)

    def test_scans_history_of_head_only(self):
        jobs = workflow("ci.yml")["jobs"]
        self.assertIn("secret-scan", jobs["ci-passed"]["needs"])
        self.assertEqual(jobs["secret-scan"]["uses"], "./.github/workflows/secret-scan.yml")
        self.assertIn("workflow_call", self.workflow["on"])
        self.assert_scan("github.event_name != 'schedule'", "--full-history HEAD")

    def test_scheduled_scan_covers_all_refs(self):
        self.assertEqual(self.workflow["on"]["schedule"], [{"cron": "17 3 * * *"}])
        self.assert_scan("github.event_name == 'schedule'", "--full-history --all")

    def test_history_depth_and_rules_unchanged(self):
        checkouts = [
            step for step in self.job["steps"] if step.get("uses", "").startswith("actions/checkout@")
        ]
        self.assertEqual(len(checkouts), 1)
        self.assertEqual(checkouts[0]["with"]["fetch-depth"], "0")
        self.assertRegex(self.job["env"]["GITLEAKS_SHA256"], r"^[0-9a-f]{64}$")


if __name__ == "__main__":
    unittest.main()
