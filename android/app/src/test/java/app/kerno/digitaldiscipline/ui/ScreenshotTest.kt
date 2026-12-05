package app.kerno.digitaldiscipline.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.kerno.digitaldiscipline.data.remote.DashboardApp
import app.kerno.digitaldiscipline.data.remote.DashboardResponse
import app.kerno.digitaldiscipline.data.remote.model.PolicyPayload
import app.kerno.digitaldiscipline.data.remote.model.RemoteAppLimit
import app.kerno.digitaldiscipline.data.remote.model.RemoteFocusSession
import app.kerno.digitaldiscipline.data.remote.model.RemoteSchedule
import app.kerno.digitaldiscipline.data.remote.model.SignedPolicyBlob
import app.kerno.digitaldiscipline.ui.screens.HomeContent
import app.kerno.digitaldiscipline.ui.screens.LimitsContent
import app.kerno.digitaldiscipline.ui.screens.LoginContent
import app.kerno.digitaldiscipline.data.remote.AppLimitDto
import app.kerno.digitaldiscipline.ui.screens.PermissionsScreen
import app.kerno.digitaldiscipline.ui.screens.UnlockForm
import app.kerno.digitaldiscipline.ui.theme.KernoTheme
import app.kerno.digitaldiscipline.ui.viewmodel.HomeData
import app.kerno.digitaldiscipline.ui.viewmodel.LimitsUiState
import app.kerno.digitaldiscipline.ui.viewmodel.Loadable
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the real screen composables to PNG with seeded data, so the UI can be
 * looked at without a device. The numbers here are sample values for the
 * screenshot only; they are not fetched from the backend.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class ScreenshotTest {

    @get:Rule
    val compose = createComposeRule()

    private fun sampleDashboard() = DashboardResponse(
        focus_score = 78,
        screen_time_minutes = 214,
        social_media_minutes = 96,
        time_saved_minutes = 141,
        apps = listOf(
            DashboardApp("com.instagram.android", "Instagram", 62, 45, "LOCKED"),
            DashboardApp("com.zhiliaoapp.musically", "TikTok", 40, 45, "WARNING"),
            DashboardApp("com.google.android.youtube", "YouTube", 18, 60, "OK"),
            DashboardApp("com.whatsapp", "WhatsApp", 41, 0, "OK")
        )
    )

    private fun samplePolicy() = SignedPolicyBlob(
        payload = PolicyPayload(
            userId = "3f4c1d20-1f0a-4c6e-9a1c-0f2b7f9d1a55",
            deviceId = "9a7b6c50-2b3d-4e8f-8c1a-7d6e5f4a3b21",
            issuedAt = "2026-12-06T09:15:00Z",
            validUntil = "2026-12-07T09:15:00Z",
            appLimits = listOf(
                RemoteAppLimit("com.instagram.android", "Instagram", 45),
                RemoteAppLimit("com.zhiliaoapp.musically", "TikTok", 45),
                RemoteAppLimit("com.google.android.youtube", "YouTube", 60)
            ),
            websiteLimits = emptyList(),
            schedules = listOf(
                RemoteSchedule(
                    mode = "BLOCK",
                    startTime = "09:00:00",
                    endTime = "12:00:00",
                    daysOfWeek = listOf(0, 1, 2, 3, 4),
                    blockedPackages = listOf("com.instagram.android", "com.zhiliaoapp.musically"),
                    allowedPackages = emptyList()
                )
            ),
            activeFocusSession = RemoteFocusSession(
                id = "f0c9e2a1-5b44-4c1d-9f3e-2a1b0c9d8e77",
                plannedMinutes = 50,
                allowedPackages = listOf("com.whatsapp"),
                blockedPackages = listOf("com.instagram.android", "com.zhiliaoapp.musically"),
                startedAt = "2026-12-06T09:20:00Z"
            )
        ),
        signature = "c2lnbmF0dXJl"
    )

    private fun sampleHome() = HomeData(
        dashboard = sampleDashboard(),
        policy = samplePolicy(),
        policyError = null
    )

    @Test
    fun home_light() {
        compose.setContent {
            KernoTheme(darkTheme = false) {
                HomeContent(
                    data = sampleHome(),
                    onLimits = {}, onUnlock = {}, onPermissions = {}, onRefresh = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/home-light.png")
    }

    @Test
    fun home_dark() {
        compose.setContent {
            KernoTheme(darkTheme = true) {
                HomeContent(
                    data = sampleHome(),
                    onLimits = {}, onUnlock = {}, onPermissions = {}, onRefresh = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/home-dark.png")
    }

    @Test
    fun unlock_light() {
        compose.setContent {
            KernoTheme(darkTheme = false) {
                UnlockForm(
                    limits = listOf(
                        AppLimitDto("6b1f0a92-1c3d-4e5f-8a7b-0c9d8e7f6a51", "com.instagram.android", "Instagram", 45, true),
                        AppLimitDto("7c2a1b03-2d4e-4f60-9b8c-1d0e9f8a7b62", "com.zhiliaoapp.musically", "TikTok", 45, true),
                        AppLimitDto("8d3b2c14-3e5f-4a71-8c9d-2e1f0a9b8c73", "com.google.android.youtube", "YouTube", 60, true)
                    ),
                    busy = false,
                    error = null,
                    outcome = null,
                    onSubmit = { _, _, _ -> },
                    onDone = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/unlock-light.png")
    }

    private fun sampleLimits() = LimitsUiState(
        limits = Loadable.Ready(
            listOf(
                AppLimitDto("6b1f0a92-1c3d-4e5f-8a7b-0c9d8e7f6a51", "com.instagram.android", "Instagram", 45, true),
                AppLimitDto("7c2a1b03-2d4e-4f60-9b8c-1d0e9f8a7b62", "com.zhiliaoapp.musically", "TikTok", 45, true),
                AppLimitDto("8d3b2c14-3e5f-4a71-8c9d-2e1f0a9b8c73", "com.google.android.youtube", "YouTube", 60, true),
                AppLimitDto("9e4c3d25-4f60-4a82-9d0e-3f2a1b0c9d84", "com.facebook.katana", "Facebook", 30, false)
            )
        )
    )

    @Test
    fun login_light() {
        compose.setContent {
            KernoTheme(darkTheme = false) {
                LoginContent(busy = false, error = null, onSignIn = { _, _ -> }, onCreateAccount = { _, _, _, _, _ -> })
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/login-light.png")
    }

    @Test
    fun register_light() {
        compose.setContent {
            KernoTheme(darkTheme = false) {
                LoginContent(
                    busy = false, error = null, initialCreating = true,
                    onSignIn = { _, _ -> }, onCreateAccount = { _, _, _, _, _ -> }
                )
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/register-light.png")
    }

    @Test
    fun limits_light() {
        compose.setContent {
            KernoTheme(darkTheme = false) {
                LimitsContent(
                    state = sampleLimits(),
                    snackbar = SnackbarHostState(),
                    onBack = {}, onRetry = {}, onAddApp = {}, onEdit = {}, onToggle = { _, _ -> }
                )
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/limits-light.png")
    }

    @Test
    fun permissions_light() {
        compose.setContent {
            KernoTheme(darkTheme = false) {
                PermissionsScreen(
                    onRequestUsageAccess = {}, onRequestAccessibility = {}, onRequestVpn = {},
                    onContinue = {}, onBack = null
                )
            }
        }
        compose.onRoot().captureRoboImage("build/screenshots/permissions-light.png")
    }
}
