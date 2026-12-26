import json
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


class ReadmeVersionTest(unittest.TestCase):
    """The README names a version Maven Central serves, so a release must not change it: the
    release pull request is merged before the upload, and the upload can fail."""

    def test_release_please_leaves_the_readme_alone(self):
        config = json.loads((ROOT / "release-please-config.json").read_text(encoding="utf-8"))
        files = [
            entry["path"] if isinstance(entry, dict) else entry
            for package in config["packages"].values()
            for entry in package.get("extra-files", [])
        ]
        self.assertNotIn("README.md", files)
        self.assertNotIn("x-release-please", (ROOT / "README.md").read_text(encoding="utf-8"))


if __name__ == "__main__":
    unittest.main()
