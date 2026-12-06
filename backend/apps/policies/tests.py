from django.contrib.auth import get_user_model
from rest_framework.test import APIClient
from rest_framework.test import APITestCase

from apps.devices.models import Device


class UnlockRequestTokenIdTests(APITestCase):
    """The device needs the token id from the unlock request response to redeem it."""

    def setUp(self):
        User = get_user_model()
        self.user = User.objects.create_user(
            email="u@example.com", username="u", password="correct-horse-battery-1"
        )
        self.device = Device.objects.create(
            user=self.user, platform="ANDROID", name="Phone", model_name="Pixel",
            os_version="15", app_version="1.0.0", public_key="AAAA",
        )
        self.client = APIClient()
        self.client.force_authenticate(self.user)

    def _request_unlock(self, reason_type):
        return self.client.post(
            "/api/policies/unlock/request/",
            {
                "device": str(self.device.id),
                "package_name": "com.example.app",
                "requested_minutes": 15,
                "reason_type": reason_type,
            },
            format="json",
        )

    def test_auto_approved_request_returns_token_id_that_can_be_redeemed(self):
        response = self._request_unlock("STANDARD")
        self.assertEqual(response.status_code, 201, response.content)
        self.assertEqual(response.data["status"], "AUTO_APPROVED")
        token_id = response.data["token_id"]
        self.assertIsNotNone(token_id)

        redeem = self.client.post(
            f"/api/policies/unlock/token/{token_id}/redeem/",
            {"device": str(self.device.id)},
            format="json",
        )
        self.assertEqual(redeem.status_code, 200, redeem.content)
        self.assertEqual(redeem.data["granted_minutes"], 15)

    def test_pending_accountability_request_has_no_token_id(self):
        response = self._request_unlock("ACCOUNTABILITY")
        self.assertEqual(response.status_code, 201, response.content)
        self.assertEqual(response.data["status"], "PENDING")
        self.assertIsNone(response.data["token_id"])


class FocusSessionCurrentTests(APITestCase):
    """GET /api/policies/focus/current/ is what the Today screen reads."""

    def setUp(self):
        User = get_user_model()
        self.user = User.objects.create_user(
            email="focus@example.com", username="focus", password="correct-horse-battery-1"
        )
        self.device = Device.objects.create(
            user=self.user, platform="ANDROID", name="Phone", model_name="Pixel",
            os_version="15", app_version="1.0.0", public_key="AAAA",
        )
        self.client = APIClient()
        self.client.force_authenticate(self.user)

    def _session(self, user=None, status=None):
        from apps.policies.models import FocusSession
        return FocusSession.objects.create(
            user=user or self.user,
            device=self.device,
            session_type=FocusSession.SessionType.FOCUS,
            planned_minutes=25,
            allowed_packages=["com.example.essential"],
            blocked_packages=[],
            status=status or FocusSession.Status.ACTIVE,
        )

    def test_no_session_reports_inactive(self):
        response = self.client.get("/api/policies/focus/current/")
        self.assertEqual(response.status_code, 200, response.content)
        self.assertEqual(response.data["active"], False)
        self.assertIsNone(response.data["session"])

    def test_active_session_is_returned_with_remaining_minutes(self):
        session = self._session()
        response = self.client.get("/api/policies/focus/current/")
        self.assertEqual(response.status_code, 200, response.content)
        self.assertTrue(response.data["active"])
        self.assertEqual(response.data["session"]["id"], str(session.id))
        self.assertEqual(response.data["session"]["planned_minutes"], 25)
        self.assertEqual(response.data["session"]["remaining_minutes"], 25)
        self.assertEqual(response.data["session"]["allowed_packages"], ["com.example.essential"])

    def test_another_users_session_is_never_returned(self):
        User = get_user_model()
        other = User.objects.create_user(
            email="other@example.com", username="other", password="correct-horse-battery-1"
        )
        other_device = Device.objects.create(
            user=other, platform="ANDROID", name="Phone", model_name="Pixel",
            os_version="15", app_version="1.0.0", public_key="BBBB",
        )
        from apps.policies.models import FocusSession
        FocusSession.objects.create(
            user=other, device=other_device, session_type=FocusSession.SessionType.FOCUS,
            planned_minutes=60, allowed_packages=[], blocked_packages=[],
        )
        response = self.client.get("/api/policies/focus/current/")
        self.assertEqual(response.status_code, 200, response.content)
        self.assertEqual(response.data["active"], False)

    def test_ending_a_session_makes_current_report_inactive(self):
        session = self._session()
        ended = self.client.post(
            f"/api/policies/focus/{session.id}/end/", {"completed_naturally": True}, format="json"
        )
        self.assertEqual(ended.status_code, 200, ended.content)
        response = self.client.get("/api/policies/focus/current/")
        self.assertEqual(response.data["active"], False)

    def test_completed_sessions_are_not_reported_as_active(self):
        from apps.policies.models import FocusSession
        self._session(status=FocusSession.Status.COMPLETED)
        response = self.client.get("/api/policies/focus/current/")
        self.assertEqual(response.data["active"], False)
