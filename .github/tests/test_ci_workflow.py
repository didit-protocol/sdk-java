import shlex
import unittest
from pathlib import Path

import yaml

WORKFLOWS = Path(__file__).resolve().parents[2] / ".github/workflows"
BUILD_GRADLE = Path(__file__).resolve().parents[2] / "build.gradle.kts"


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


class CiTaskSelectionTest(unittest.TestCase):
    def setUp(self):
        self.jobs = workflow("ci.yml")["jobs"]

    def test_only_ubuntu_21_runs_coverage_and_other_legs_disable_jacoco(self):
        test_job = self.jobs["test"]
        matrix = test_job["strategy"]["matrix"]
        self.assertEqual(matrix["os"], ["ubuntu-latest"])
        self.assertEqual(matrix["java"], ["11", "17", "21", "25"])
        self.assertEqual(
            matrix["include"],
            [
                {"os": "macos-latest", "java": "21"},
                {"os": "windows-latest", "java": "21"},
            ],
        )

        coverage_steps = [
            step
            for step in test_job["steps"]
            if step.get("if") == "matrix.os == 'ubuntu-latest' && matrix.java == 21"
        ]
        non_coverage_steps = [
            step
            for step in test_job["steps"]
            if step.get("if") == "!(matrix.os == 'ubuntu-latest' && matrix.java == 21)"
        ]
        self.assertEqual(len(coverage_steps), 1)
        self.assertEqual(len(non_coverage_steps), 1)

        coverage_args = shlex.split(coverage_steps[0]["run"])
        self.assertEqual(
            coverage_args[:3], ["./gradlew", ":test", ":jacocoTestCoverageVerification"]
        )
        self.assertFalse(any("disableCoverage" in arg for arg in coverage_args))

        non_coverage_args = shlex.split(non_coverage_steps[0]["run"])
        self.assertEqual(non_coverage_args[:3], ["./gradlew", ":test", "-PdisableCoverage=true"])
        self.assertNotIn(":jacocoTestCoverageVerification", non_coverage_args)

        gradle_script = BUILD_GRADLE.read_text(encoding="utf-8")
        self.assertIn('gradleProperty("disableCoverage")', gradle_script)
        self.assertIn(
            "extensions.configure<JacocoTaskExtension> { isEnabled = !disableCoverage }",
            gradle_script,
        )
        self.assertIn("if (!disableCoverage) {\n    finalizedBy(tasks.jacocoTestReport)\n  }", gradle_script)
        self.assertIn('minimum = "0.90".toBigDecimal()', gradle_script)

    def test_checks_job_qualifies_root_compile_tasks_and_preserves_examples_job(self):
        checks_steps = self.jobs["checks"]["steps"]
        gradle_steps = [
            step for step in checks_steps if step.get("run", "").startswith("./gradlew ")
        ]
        self.assertEqual(len(gradle_steps), 1)
        self.assertEqual(
            shlex.split(gradle_steps[0]["run"]),
            [
                "./gradlew",
                "spotlessCheck",
                ":compileJava",
                ":compileTestJava",
                "fullJavadoc",
                "publishToMavenLocal",
            ],
        )
        self.assertTrue(
            any(
                step.get("run", "").strip() == "bash .github/scripts/release-size.sh"
                for step in checks_steps
            )
        )

        examples_steps = [
            step
            for step in self.jobs["examples"]["steps"]
            if step.get("run", "").startswith("./gradlew ")
        ]
        self.assertEqual(len(examples_steps), 1)
        examples_args = shlex.split(examples_steps[0]["run"])
        self.assertEqual(
            examples_args[:3], ["./gradlew", ":examples:build", ":examples:quickstartDemo"]
        )


if __name__ == "__main__":
    unittest.main()
