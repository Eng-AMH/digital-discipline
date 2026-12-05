package app.kerno.digitaldiscipline.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.kerno.digitaldiscipline.data.ApiResult
import app.kerno.digitaldiscipline.data.KernoRepository
import app.kerno.digitaldiscipline.data.local.UnlockGrants
import app.kerno.digitaldiscipline.data.remote.AppLimitDto
import app.kerno.digitaldiscipline.data.remote.DashboardResponse
import app.kerno.digitaldiscipline.data.remote.model.SignedPolicyBlob
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface Loadable<out T> {
    data object Loading : Loadable<Nothing>
    data class Failed(val message: String) : Loadable<Nothing>
    data class Ready<T>(val value: T) : Loadable<T>
}

private fun <T> ApiResult<T>.toLoadable(): Loadable<T> = when (this) {
    is ApiResult.Ok -> Loadable.Ready(value)
    is ApiResult.Err -> Loadable.Failed(message)
}

/** Decides where the app starts: sign-in, or straight to home once signed in with a device identity. */
@HiltViewModel
class SessionViewModel @Inject constructor(private val repo: KernoRepository) : ViewModel() {
    private val _startRoute = MutableStateFlow<String?>(null)
    val startRoute: StateFlow<String?> = _startRoute.asStateFlow()

    init {
        viewModelScope.launch {
            _startRoute.value = if (repo.isSignedIn() && repo.hasDevice()) Routes.HOME else Routes.LOGIN
        }
    }

    fun signOut(done: () -> Unit) {
        viewModelScope.launch {
            repo.signOut()
            done()
        }
    }
}

object Routes {
    const val LOGIN = "login"
    const val PERMISSIONS = "permissions"
    const val HOME = "home"
    const val LIMITS = "limits"
    const val UNLOCK = "unlock"
}

data class AuthUiState(
    val busy: Boolean = false,
    val error: String? = null,
    val signedIn: Boolean = false
)

@HiltViewModel
class AuthViewModel @Inject constructor(private val repo: KernoRepository) : ViewModel() {
    private val _state = MutableStateFlow(AuthUiState())
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    fun signIn(email: String, password: String) {
        if (email.isBlank() || password.isEmpty()) {
            _state.value = AuthUiState(error = "Enter your email and password.")
            return
        }
        launchFlow { loginThenRegisterDevice(email, password) }
    }

    fun createAccount(email: String, username: String, name: String, password: String, confirm: String) {
        if (email.isBlank() || username.isBlank() || password.isEmpty()) {
            _state.value = AuthUiState(error = "Fill in email, username and password.")
            return
        }
        launchFlow {
            when (val created = repo.createAccount(email, username, name.ifBlank { username }, password, confirm)) {
                is ApiResult.Err -> created
                is ApiResult.Ok -> loginThenRegisterDevice(email, password)
            }
        }
    }

    private suspend fun loginThenRegisterDevice(email: String, password: String): ApiResult<Unit> {
        val login = repo.login(email, password)
        if (login is ApiResult.Err) return login
        return repo.ensureDeviceRegistered()
    }

    private fun launchFlow(block: suspend () -> ApiResult<Unit>) {
        _state.value = AuthUiState(busy = true)
        viewModelScope.launch {
            _state.value = when (val r = block()) {
                is ApiResult.Ok -> AuthUiState(signedIn = true)
                is ApiResult.Err -> AuthUiState(error = r.message)
            }
        }
    }
}

data class HomeData(val dashboard: DashboardResponse, val policy: SignedPolicyBlob?, val policyError: String?)

@HiltViewModel
class HomeViewModel @Inject constructor(private val repo: KernoRepository) : ViewModel() {
    private val _state = MutableStateFlow<Loadable<HomeData>>(Loadable.Loading)
    val state: StateFlow<Loadable<HomeData>> = _state.asStateFlow()

    init { refresh() }

    fun refresh() {
        _state.value = Loadable.Loading
        viewModelScope.launch {
            when (val dash = repo.dashboard()) {
                is ApiResult.Err -> _state.value = Loadable.Failed(dash.message)
                is ApiResult.Ok -> {
                    val policy = repo.policyBlob()
                    _state.value = Loadable.Ready(
                        HomeData(
                            dashboard = dash.value,
                            policy = (policy as? ApiResult.Ok)?.value,
                            policyError = (policy as? ApiResult.Err)?.message
                        )
                    )
                }
            }
        }
    }
}

data class InstalledApp(val packageName: String, val label: String)

data class LimitsUiState(
    val limits: Loadable<List<AppLimitDto>> = Loadable.Loading,
    val saving: Boolean = false,
    val message: String? = null
)

@HiltViewModel
class LimitsViewModel @Inject constructor(
    private val repo: KernoRepository,
    @ApplicationContext private val context: Context
) : ViewModel() {
    private val _state = MutableStateFlow(LimitsUiState())
    val state: StateFlow<LimitsUiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.update { it.copy(limits = Loadable.Loading) }
        viewModelScope.launch { _state.update { s -> s.copy(limits = repo.appLimits().toLoadable()) } }
    }

    fun installedApps(): List<InstalledApp> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(intent, 0)
            .map { InstalledApp(it.activityInfo.packageName, it.loadLabel(pm).toString()) }
            .filter { !it.packageName.startsWith(context.packageName.substringBefore(".debug")) }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun add(app: InstalledApp, minutes: Int) = mutate { repo.createAppLimit(app.packageName, app.label, minutes) }

    fun update(limit: AppLimitDto, minutes: Int, enabled: Boolean) =
        mutate { repo.updateAppLimit(limit, minutes, enabled) }

    fun delete(limit: AppLimitDto) = mutate { repo.deleteAppLimit(limit.id) }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    private fun mutate(block: suspend () -> ApiResult<*>) {
        _state.update { it.copy(saving = true, message = null) }
        viewModelScope.launch {
            val result = block()
            val refreshed = repo.appLimits()
            _state.update { s ->
                s.copy(
                    saving = false,
                    message = (result as? ApiResult.Err)?.message,
                    limits = if (refreshed is ApiResult.Ok) Loadable.Ready(refreshed.value) else s.limits
                )
            }
        }
    }
}

sealed interface UnlockOutcome {
    data class Granted(val minutes: Int, val appLabel: String) : UnlockOutcome
    data class Pending(val appLabel: String) : UnlockOutcome
}

data class UnlockUiState(
    val limits: Loadable<List<AppLimitDto>> = Loadable.Loading,
    val busy: Boolean = false,
    val error: String? = null,
    val outcome: UnlockOutcome? = null
)

@HiltViewModel
class UnlockViewModel @Inject constructor(
    private val repo: KernoRepository,
    private val grants: UnlockGrants
) : ViewModel() {
    private val _state = MutableStateFlow(UnlockUiState())
    val state: StateFlow<UnlockUiState> = _state.asStateFlow()

    init { load() }

    fun load() {
        _state.update { it.copy(limits = Loadable.Loading) }
        viewModelScope.launch { _state.update { s -> s.copy(limits = repo.appLimits().toLoadable()) } }
    }

    fun submit(limit: AppLimitDto, minutes: Int, note: String) {
        _state.update { it.copy(busy = true, error = null, outcome = null) }
        viewModelScope.launch {
            when (val req = repo.requestUnlock(limit.package_name, minutes, note.trim())) {
                is ApiResult.Err -> fail(req.message)
                is ApiResult.Ok -> {
                    val tokenId = req.value.token_id
                    if (tokenId == null) {
                        _state.update { it.copy(busy = false, outcome = UnlockOutcome.Pending(limit.display_name)) }
                    } else {
                        when (val redeemed = repo.redeemUnlockToken(tokenId)) {
                            is ApiResult.Err -> fail(redeemed.message)
                            is ApiResult.Ok -> {
                                val token = redeemed.value
                                val until = minOf(
                                    Instant.now().toEpochMilli() + token.grantedMinutes * 60_000L,
                                    runCatching { Instant.parse(token.expiresAt).toEpochMilli() }.getOrDefault(Long.MAX_VALUE)
                                )
                                grants.grant(token.packageName, until)
                                _state.update {
                                    it.copy(busy = false, outcome = UnlockOutcome.Granted(token.grantedMinutes, limit.display_name))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun fail(message: String) = _state.update { it.copy(busy = false, error = message) }
}
