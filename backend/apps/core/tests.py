import os
import subprocess
import sys
from io import StringIO
from pathlib import Path

from django.core.management import call_command
from django.test import SimpleTestCase, TestCase

BACKEND_DIR = Path(__file__).resolve().parents[2]


def _load_settings(**env):
    """Import config.settings in a clean subprocess with the given environment."""
    clean = {k: v for k, v in os.environ.items() if not k.startswith(("DJANGO_", "UNLOCK_"))}
    clean.update(env)
    return subprocess.run(
        [sys.executable, "-c", "import config.settings"],
        cwd=BACKEND_DIR,
        env=clean,
        capture_output=True,
        text=True,
    )


class SettingsFailClosedTests(SimpleTestCase):
    def test_debug_off_without_secret_key_refuses_to_start(self):
        result = _load_settings(DJANGO_DEBUG="false", DJANGO_SECRET_KEY="")
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("DJANGO_SECRET_KEY", result.stderr)

    def test_debug_off_without_signing_key_refuses_to_start(self):
        result = _load_settings(DJANGO_DEBUG="false", DJANGO_SECRET_KEY="x" * 50)
        self.assertNotEqual(result.returncode, 0)
        self.assertIn("UNLOCK_TOKEN_SIGNING_KEY_B64", result.stderr)

    def test_debug_off_with_both_keys_starts(self):
        result = _load_settings(
            DJANGO_DEBUG="false",
            DJANGO_SECRET_KEY="x" * 50,
            UNLOCK_TOKEN_SIGNING_KEY_B64="4NHXV3yEbBWTQrVLQq4b0X6bfR33nmcJ9Xz9vQ0ZbUE=",
        )
        self.assertEqual(result.returncode, 0, result.stderr)

    def test_debug_on_allows_dev_fallbacks(self):
        result = _load_settings(DJANGO_DEBUG="true")
        self.assertEqual(result.returncode, 0, result.stderr)


class ScheduledTasksTests(TestCase):
    def test_run_scheduled_tasks_completes_on_empty_database(self):
        out = StringIO()
        call_command("run_scheduled_tasks", stdout=out)
        text = out.getvalue()
        self.assertIn("Scheduled tasks completed.", text)
        for label in ("daily focus scores", "expired subscriptions", "stale device heartbeats"):
            self.assertIn(label, text)
