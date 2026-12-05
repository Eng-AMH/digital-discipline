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
