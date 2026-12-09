import re
import unittest
from pathlib import Path

CI = Path(__file__).resolve().parents[2] / ".github/workflows/ci.yml"


def secret_scan_job():
    text = CI.read_text(encoding="utf-8")
    match = re.search(r"^  secret-scan:\n(.*?)(?=^  \S)", text, re.S | re.M)
    assert match, "ci.yml has no secret-scan job"
    return match.group(1)


class SecretScanScopeTest(unittest.TestCase):
    """The scan covers the tested commit's whole history and nothing on other branches."""

    def scan_command(self):
        commands = re.findall(r"run: (\./gitleaks git .*)", secret_scan_job())
        self.assertEqual(len(commands), 1, commands)
        return commands[0]

    def test_scans_history_of_head_only(self):
        command = self.scan_command()
        log_opts = re.search(r'--log-opts="([^"]*)"', command)
        self.assertIsNotNone(log_opts, "without --log-opts gitleaks scans every branch")
        args = log_opts.group(1).split()
        self.assertIn("HEAD", args)
        self.assertIn("--full-history", args)
        for widening in ("--all", "--branches", "--remotes", "--glob"):
            self.assertFalse(any(a.startswith(widening) for a in args), args)

    def test_history_depth_and_rules_unchanged(self):
        job = secret_scan_job()
        self.assertRegex(job, r"fetch-depth: 0\b")
        self.assertIn("--config .gitleaks.toml", self.scan_command())
        self.assertRegex(job, r"GITLEAKS_SHA256: [0-9a-f]{64}")


if __name__ == "__main__":
    unittest.main()
