package app.kerno.digitaldiscipline.data

import android.os.Build
import app.kerno.digitaldiscipline.BuildConfig
import app.kerno.digitaldiscipline.data.crypto.DeviceKeyManager
import app.kerno.digitaldiscipline.data.local.AuthTokenStore
import app.kerno.digitaldiscipline.data.remote.AccountRegisterRequest
import app.kerno.digitaldiscipline.data.remote.AppLimitDto
import app.kerno.digitaldiscipline.data.remote.AppLimitWrite
import app.kerno.digitaldiscipline.data.remote.DashboardResponse
import app.kerno.digitaldiscipline.data.remote.DeviceRegisterRequest
import app.kerno.digitaldiscipline.data.remote.KernoApi
import app.kerno.digitaldiscipline.data.remote.LoginRequest
import app.kerno.digitaldiscipline.data.remote.RedeemTokenRequest
import app.kerno.digitaldiscipline.data.remote.RefreshRequest
import app.kerno.digitaldiscipline.data.remote.UnlockRequestBody
import app.kerno.digitaldiscipline.data.remote.UnlockRequestResponse
import app.kerno.digitaldiscipline.data.remote.model.UnlockTokenResponse
import app.kerno.digitaldiscipline.data.remote.model.SignedPolicyBlob
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import org.json.JSONObject
import retrofit2.Response

sealed interface ApiResult<out T> {
    data class Ok<T>(val value: T) : ApiResult<T>
    data class Err(val message: String) : ApiResult<Nothing>
}

/**
 * The one place the UI talks to the backend through. Every method maps 1:1 to
 * an existing endpoint in KernoApi; there is no local stand-in data. A 401 is
 * retried once after refreshing the access token.
 */
@Singleton
class KernoRepository @Inject constructor(
    private val api: KernoApi,
    private val tokens: AuthTokenStore,
    private val keys: DeviceKeyManager
) {

    suspend fun isSignedIn(): Boolean = tokens.getAccessToken() != null

    suspend fun hasDevice(): Boolean = tokens.getDeviceId() != null

    suspend fun deviceId(): String? = tokens.getDeviceId()

    suspend fun signOut() = tokens.clear()

    suspend fun login(email: String, password: String): ApiResult<Unit> =
        when (val r = call { api.login(LoginRequest(email.trim(), password)) }) {
            is ApiResult.Ok -> {
                tokens.saveTokens(r.value.access, r.value.refresh)
                ApiResult.Ok(Unit)
            }
            is ApiResult.Err -> r
        }

    suspend fun createAccount(
        email: String,
        username: String,
        displayName: String,
        password: String,
        confirm: String
    ): ApiResult<Unit> = call {
        api.registerAccount(AccountRegisterRequest(email.trim(), username.trim(), displayName.trim(), password, confirm))
    }

    /** Gives this install an identity on the backend (idempotent: skipped once an id is stored). */
    suspend fun ensureDeviceRegistered(): ApiResult<Unit> {
        if (tokens.getDeviceId() != null) return ApiResult.Ok(Unit)
        val request = DeviceRegisterRequest(
            name = Build.MODEL ?: "Android device",
            model_name = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            os_version = Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT.toString(),
            app_version = BuildConfig.VERSION_NAME,
            public_key = keys.getPublicKeyBase64()
        )
        return when (val r = call { api.registerDevice(request) }) {
            is ApiResult.Ok -> {
                tokens.saveDeviceId(r.value.id)
                ApiResult.Ok(Unit)
            }
            is ApiResult.Err -> r
        }
    }

    suspend fun dashboard(): ApiResult<DashboardResponse> = call { api.getDashboard() }

    suspend fun policyBlob(): ApiResult<SignedPolicyBlob> {
        val id = tokens.getDeviceId() ?: return ApiResult.Err("This device is not registered yet.")
        return call { api.getOfflinePolicyBlob(id) }
    }

    suspend fun appLimits(): ApiResult<List<AppLimitDto>> = call { api.getAppLimits() }

    suspend fun createAppLimit(packageName: String, displayName: String, minutes: Int): ApiResult<AppLimitDto> =
        call { api.createAppLimit(AppLimitWrite(packageName, displayName, minutes)) }

    suspend fun updateAppLimit(limit: AppLimitDto, minutes: Int, enabled: Boolean): ApiResult<AppLimitDto> =
        call {
            api.updateAppLimit(limit.id, AppLimitWrite(limit.package_name, limit.display_name, minutes, enabled))
        }

    suspend fun deleteAppLimit(id: String): ApiResult<Unit> = call { api.deleteAppLimit(id) }

    suspend fun requestUnlock(
        packageName: String,
        minutes: Int,
        note: String
    ): ApiResult<UnlockRequestResponse> {
        val id = tokens.getDeviceId() ?: return ApiResult.Err("This device is not registered yet.")
        return call {
            api.requestUnlock(UnlockRequestBody(id, packageName, minutes, "STANDARD", note))
        }
    }

    suspend fun redeemUnlockToken(tokenId: String): ApiResult<UnlockTokenResponse> {
        val id = tokens.getDeviceId() ?: return ApiResult.Err("This device is not registered yet.")
        return call { api.redeemUnlockToken(tokenId, RedeemTokenRequest(id)) }
    }

    private suspend fun <T> call(block: suspend () -> Response<T>): ApiResult<T> {
        var response = try {
            block()
        } catch (e: IOException) {
            return ApiResult.Err(NETWORK_ERROR)
        }
        if (response.code() == 401 && refreshAccessToken()) {
            response = try {
                block()
            } catch (e: IOException) {
                return ApiResult.Err(NETWORK_ERROR)
            }
        }
        if (response.isSuccessful) {
            val body = response.body()
            @Suppress("UNCHECKED_CAST")
            return when {
                body != null -> ApiResult.Ok(body)
                response.code() == 204 -> ApiResult.Ok(Unit as T)
                else -> ApiResult.Err("The server sent an empty response.")
            }
        }
        return ApiResult.Err(errorMessage(response))
    }

    private suspend fun refreshAccessToken(): Boolean {
        val refresh = tokens.getRefreshToken() ?: return false
        val response = try {
            api.refreshToken(RefreshRequest(refresh))
        } catch (e: IOException) {
            return false
        }
        val body = response.body()
        if (!response.isSuccessful || body == null) return false
        tokens.saveTokens(body.access, body.refresh ?: refresh)
        return true
    }

    private fun errorMessage(response: Response<*>): String {
        val raw = try {
            response.errorBody()?.string().orEmpty()
        } catch (e: IOException) {
            ""
        }
        try {
            val json = JSONObject(raw)
            if (json.has("detail")) return json.get("detail").toString()
            val key = json.keys().asSequence().firstOrNull()
            if (key != null) {
                val value = json.get(key)
                val text = if (value is org.json.JSONArray && value.length() > 0) value.get(0).toString() else value.toString()
                return if (key == "non_field_errors") text else "${key.replace('_', ' ')}: $text"
            }
        } catch (_: Exception) {
            // Not JSON; fall through to the generic message.
        }
        return when (response.code()) {
            401 -> "Please sign in again."
            403 -> "You do not have access to that."
            429 -> "Too many requests. Try again in a while."
            in 500..599 -> "The server had a problem. Try again shortly."
            else -> "Something went wrong (${response.code()})."
        }
    }

    private companion object {
        const val NETWORK_ERROR = "Can't reach the server. Check your connection and try again."
    }
}
