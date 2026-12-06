"""
Root URL configuration. See docs/01-REQUIREMENTS-AND-ARCHITECTURE.md §12 for the
full endpoint list this maps against.
"""
from django.contrib import admin
from django.http import HttpResponse, JsonResponse
from django.urls import path, include
from rest_framework_simplejwt.views import TokenObtainPairView, TokenRefreshView, TokenBlacklistView
from drf_spectacular.views import SpectacularAPIView, SpectacularSwaggerView

from config.dashboard_view import DashboardView


STATUS_HTML = """<!doctype html>
<html lang="en">
<head><meta charset="utf-8"><title>Kerno API</title>
<style>body{font-family:system-ui,sans-serif;margin:3rem auto;max-width:34rem;line-height:1.5;color:#111}
code{background:#f2f2f2;padding:.1rem .3rem;border-radius:4px}</style></head>
<body>
<h1>Kerno API is running</h1>
<p>This host serves the Digital Discipline backend over HTTPS.</p>
<ul>
<li>Health check: <a href="/health/"><code>/health/</code></a></li>
<li>Dashboard: <a href="/api/dashboard/"><code>/api/dashboard/</code></a></li>
<li>API schema: <a href="/api/schema/"><code>/api/schema/</code></a></li>
<li>API docs: <a href="/api/schema/docs/"><code>/api/schema/docs/</code></a></li>
</ul>
<p>Sign in with <code>POST /api/auth/login/</code> to get a JWT.</p>
</body>
</html>
"""


def status_page(request):
    return HttpResponse(STATUS_HTML, content_type="text/html; charset=utf-8")


def health_check(request):
    return JsonResponse({"status": "ok"})

urlpatterns = [
    path("", status_page, name="status"),
    path("health/", health_check, name="health"),
    path("admin/", admin.site.urls),

    # §48 Security: JWT auth. Login = obtain pair, /auth/refresh/ rotates (see
    # SIMPLE_JWT ROTATE_REFRESH_TOKENS=True), /auth/logout/ blacklists.
    path("api/auth/login/", TokenObtainPairView.as_view(), name="token-obtain-pair"),
    path("api/auth/refresh/", TokenRefreshView.as_view(), name="token-refresh"),
    path("api/auth/logout/", TokenBlacklistView.as_view(), name="token-blacklist"),

    path("api/accounts/", include("apps.accounts.urls")),
    path("api/devices/", include("apps.devices.urls")),
    path("api/policies/", include("apps.policies.urls")),
    path("api/gamification/", include("apps.gamification.urls")),
    path("api/social/", include("apps.social.urls")),
    path("api/monetization/", include("apps.monetization.urls")),
    path("api/ai-coach/", include("apps.ai_coach.urls")),
    path("api/notifications/", include("apps.notifications.urls")),

    # §12/§15 Main Dashboard — cross-app aggregation, see config/dashboard_view.py
    path("api/dashboard/", DashboardView.as_view(), name="dashboard"),

    # API schema/docs (drf-spectacular) — useful for the eventual web/iOS clients
    # to consume this API without hand-written docs drifting from reality.
    path("api/schema/", SpectacularAPIView.as_view(), name="schema"),
    path("api/schema/docs/", SpectacularSwaggerView.as_view(url_name="schema"), name="schema-docs"),
]
