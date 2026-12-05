package app.kerno.digitaldiscipline.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.kerno.digitaldiscipline.ui.screens.HomeScreen
import app.kerno.digitaldiscipline.ui.screens.LimitsScreen
import app.kerno.digitaldiscipline.ui.screens.LoadingBox
import app.kerno.digitaldiscipline.ui.screens.LoginScreen
import app.kerno.digitaldiscipline.ui.screens.PermissionsScreen
import app.kerno.digitaldiscipline.ui.screens.UnlockScreen
import app.kerno.digitaldiscipline.ui.viewmodel.Routes
import app.kerno.digitaldiscipline.ui.viewmodel.SessionViewModel

@Composable
fun KernoApp(
    onRequestUsageAccess: () -> Unit,
    onRequestAccessibility: () -> Unit,
    onRequestVpn: () -> Unit,
    session: SessionViewModel = hiltViewModel()
) {
    val start by session.startRoute.collectAsStateWithLifecycle()
    val startRoute = start ?: run { LoadingBox(); return }
    val nav = rememberNavController()

    NavHost(navController = nav, startDestination = startRoute) {
        composable(Routes.LOGIN) {
            LoginScreen(onSignedIn = {
                nav.navigate(Routes.PERMISSIONS) { popUpTo(Routes.LOGIN) { inclusive = true } }
            })
        }
        composable(Routes.PERMISSIONS) {
            val canGoBack = nav.previousBackStackEntry != null
            PermissionsScreen(
                onRequestUsageAccess = onRequestUsageAccess,
                onRequestAccessibility = onRequestAccessibility,
                onRequestVpn = onRequestVpn,
                onContinue = {
                    if (canGoBack) nav.popBackStack()
                    else nav.navigate(Routes.HOME) { popUpTo(Routes.PERMISSIONS) { inclusive = true } }
                },
                onBack = if (canGoBack) ({ nav.popBackStack() }) else null
            )
        }
        composable(Routes.HOME) {
            HomeScreen(
                onLimits = { nav.navigate(Routes.LIMITS) },
                onUnlock = { nav.navigate(Routes.UNLOCK) },
                onPermissions = { nav.navigate(Routes.PERMISSIONS) },
                onSignOut = {
                    session.signOut {
                        nav.navigate(Routes.LOGIN) { popUpTo(0) { inclusive = true } }
                    }
                }
            )
        }
        composable(Routes.LIMITS) { LimitsScreen(onBack = { nav.popBackStack() }) }
        composable(Routes.UNLOCK) { UnlockScreen(onBack = { nav.popBackStack() }) }
    }
}
