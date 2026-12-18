import json
from pathlib import Path
import sys
import unittest
from unittest.mock import Mock, patch

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from deployment_runtime import DeploymentError, DockerRuntime


class DockerRuntimeInspectTests(unittest.TestCase):
    def setUp(self):
        self.runtime = DockerRuntime.__new__(DockerRuntime)
        self.runtime.run = Mock()

    def test_disappearing_named_container_returns_none(self):
        identifier = "test-front"
        self.runtime.run.side_effect = ["", "a" * 64,
                                        DeploymentError(f"Command docker inspect failed (1): error: no such object: {identifier}")]

        self.assertIsNone(self.runtime.inspect(identifier))
        self.assertEqual(self.runtime.run.call_count, 3)

    def test_disappearing_container_id_returns_none(self):
        identifier = "a" * 64
        self.runtime.run.side_effect = [identifier,
                                        DeploymentError(f"Command docker inspect failed (1): Error: No such object: {identifier}")]

        self.assertIsNone(self.runtime.inspect(identifier))
        self.assertEqual(self.runtime.run.call_count, 2)

    def test_other_inspect_failure_is_not_hidden(self):
        identifier = "test-api"
        self.runtime.run.side_effect = ["", "b" * 64,
                                        DeploymentError("Command docker inspect failed (1): Cannot connect to the Docker daemon")]

        with self.assertRaisesRegex(DeploymentError, "Cannot connect"):
            self.runtime.inspect(identifier)

    def test_existing_container_is_returned(self):
        identifier = "test-api"
        container = {"Id": "b" * 64, "Name": "/test-api"}
        self.runtime.run.side_effect = ["", "b" * 64, json.dumps([container])]

        self.assertEqual(self.runtime.inspect(identifier), container)


class DockerRuntimeWaitHealthyTests(unittest.TestCase):
    def setUp(self):
        self.runtime = DockerRuntime.__new__(DockerRuntime)
        self.runtime.health_timeout = 180
        self.runtime.run = Mock(return_value="Private pack maintenance is unavailable.")
        self.reference = {"id": "c" * 64, "name": "test-api-candidate"}

    def test_exited_candidate_reports_logs_and_exit_code(self):
        self.runtime.inspect = Mock(return_value={
            "Name": "/test-api-candidate",
            "State": {"Status": "exited", "ExitCode": 139, "OOMKilled": False,
                      "Health": {"Status": "unhealthy", "Log": [{"Output": "connection refused"}]}}})
        with self.assertRaises(DeploymentError) as raised:
            self.runtime.wait_healthy(self.reference)
        message = str(raised.exception)
        self.assertIn("exited before becoming healthy", message)
        self.assertIn("exit_code=139", message)
        self.assertIn("oom_killed=False", message)
        self.assertIn("Private pack maintenance is unavailable.", message)
        self.runtime.run.assert_called_once_with(
            "docker", "logs", "--tail", "100", "c" * 64, timeout=30, merge_stderr=True)

    def test_health_timeout_is_distinguished_from_exit(self):
        self.runtime.health_timeout = 0
        self.runtime.inspect = Mock(return_value={
            "Name": "/test-api-candidate",
            "State": {"Status": "running", "ExitCode": 0, "OOMKilled": False,
                      "Health": {"Status": "starting", "Log": []}}})
        with self.assertRaises(DeploymentError) as raised:
            self.runtime.wait_healthy(self.reference)
        self.assertIn("did not become healthy before the health timeout", str(raised.exception))


class DockerRuntimeRunTests(unittest.TestCase):
    def test_merge_stderr_captures_stderr_only_diagnostics(self):
        runtime = DockerRuntime.__new__(DockerRuntime)
        runtime.directory = Path(".")
        runtime.environment = {}
        runtime.command_timeout = 30
        completed = Mock(returncode=0, stdout="", stderr="startup exception on stderr")
        with patch("deployment_runtime.subprocess.run", return_value=completed):
            self.assertEqual(
                runtime.run("docker", "logs", "--tail", "100", "c" * 64, merge_stderr=True),
                "startup exception on stderr")
            self.assertEqual(runtime.run("docker", "logs", "--tail", "100", "c" * 64), "")
