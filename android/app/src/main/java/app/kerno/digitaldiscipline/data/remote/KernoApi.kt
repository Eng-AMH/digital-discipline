package app.kerno.digitaldiscipline.data.remote

import app.kerno.digitaldiscipline.data.remote.model.SignedPolicyBlob
import app.kerno.digitaldiscipline.data.remote.model.UnlockTokenResponse
import com.squareup.moshi.JsonClass
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

/**
 * Covers the subset of docs/01-REQUIREMENTS-AND-ARCHITECTURE.md §12 Core API
 * that the Android AGENT itself needs — device lifecycle, offline policy sync,
 * unlock redemption, activity batch upload. Account-management, social,
 * gamification-browsing, and monetization-browsing endpoints are consumed by
 * the future web client and are NOT duplicated here; this interface is scoped
 * to what the on-device enforcement agent actually calls, matching this
 * build's Android-focused scope for this phase.
 */
interface KernoApi {

    @POST("api/devices/register/")
    suspend fun registerDevice(@Body request: DeviceRegisterRequest): Response<DeviceResponse>

    @POST("api/devices/{deviceId}/heartbeat/")
    suspend fun sendHeartbeat(
        @Path("deviceId") deviceId: String,
        @Body request: HeartbeatRequest
    ): Response<DeviceResponse>

    @GET("api/policies/offline-blob/{deviceId}/")
    suspend fun getOfflinePolicyBlob(@Path("deviceId") deviceId: String): Response<SignedPolicyBlob>

    @POST("api/devices/{deviceId}/activity-sync/")
    suspend fun syncActivityBatch(
        @Path("deviceId") deviceId: String,
        @Body request: ActivityLogBatchRequest
    ): Response<ActivitySyncResponse>

    @POST("api/policies/unlock/request/")
    suspend fun requestUnlock(@Body request: UnlockRequestBody): Response<UnlockRequestResponse>

    @POST("api/policies/unlock/token/{tokenId}/redeem/")
    suspend fun redeemUnlockToken(
        @Path("tokenId") tokenId: String,
        @Body request: RedeemTokenRequest
    ): Response<UnlockTokenResponse>

    @POST("api/auth/login/")
    suspend fun login(@Body request: LoginRequest): Response<TokenResponse>

    @POST("api/auth/refresh/")
    suspend fun refreshToken(@Body request: RefreshRequest): Response<RefreshResponse>

    @POST("api/accounts/register/")
    suspend fun registerAccount(@Body request: AccountRegisterRequest): Response<Unit>

    @GET("api/dashboard/")
    suspend fun getDashboard(): Response<DashboardResponse>

    @GET("api/policies/app-limits/")
    suspend fun getAppLimits(): Response<List<AppLimitDto>>

    @POST("api/policies/app-limits/")
    suspend fun createAppLimit(@Body request: AppLimitWrite): Response<AppLimitDto>

    @PATCH("api/policies/app-limits/{id}/")
    suspend fun updateAppLimit(@Path("id") id: String, @Body request: AppLimitWrite): Response<AppLimitDto>

    @DELETE("api/policies/app-limits/{id}/")
    suspend fun deleteAppLimit(@Path("id") id: String): Response<Unit>

    @GET("api/devices/server-public-key/")
    suspend fun getServerPublicKey(): Response<ServerPublicKeyResponse>
}

@JsonClass(generateAdapter = true)
data class DeviceRegisterRequest(
    val platform: String = "ANDROID",
    val name: String,
    val model_name: String,
    val os_version: String,
    val app_version: String,
    val public_key: String
)

@JsonClass(generateAdapter = true)
data class DeviceResponse(
    val id: String,
    val platform: String,
    val name: String,
    val is_active: Boolean,
    val is_healthy: Boolean
)

@JsonClass(generateAdapter = true)
data class HeartbeatRequest(
    val accessibility_service_active: Boolean,
    val vpn_service_active: Boolean,
    val usage_access_granted: Boolean,
    // Populated by DeviceSigningInterceptor, not set at call site — see that
    // class's doc comment for why the interceptor, not this call site, owns
    // computing this field. Left as an empty default here purely so callers
    // can construct this data class without needing to know about signing.
    val signature: String = ""
)

@JsonClass(generateAdapter = true)
data class ActivityLogEntry(
    val target_type: String,
    val target_identifier: String,
    val occurred_date: String,
    val minutes_used: Int,
    val session_started_at: String,
    val session_ended_at: String
)

@JsonClass(generateAdapter = true)
data class ActivityLogBatchRequest(val entries: List<ActivityLogEntry>)
@JsonClass(generateAdapter = true)
data class ActivitySyncResponse(val synced_count: Int)

@JsonClass(generateAdapter = true)
data class UnlockRequestBody(
    val device: String,
    val package_name: String,
    val requested_minutes: Int,
    val reason_type: String,
    val reason_note: String = ""
)

@JsonClass(generateAdapter = true)
data class UnlockRequestResponse(
    val id: String,
    val status: String,
    // Set by the backend once a token has been minted (auto-approved or approved).
    val token_id: String? = null
)

@JsonClass(generateAdapter = true)
data class RedeemTokenRequest(val device: String)

@JsonClass(generateAdapter = true)
data class ServerPublicKeyResponse(val server_public_key: String)

@JsonClass(generateAdapter = true)
data class LoginRequest(val email: String, val password: String)

@JsonClass(generateAdapter = true)
data class TokenResponse(val access: String, val refresh: String)

@JsonClass(generateAdapter = true)
data class RefreshRequest(val refresh: String)

// The backend rotates refresh tokens, so a refresh response carries a new one.
@JsonClass(generateAdapter = true)
data class RefreshResponse(val access: String, val refresh: String? = null)

@JsonClass(generateAdapter = true)
data class AccountRegisterRequest(
    val email: String,
    val username: String,
    val display_name: String,
    val password: String,
    val password_confirm: String
)

@JsonClass(generateAdapter = true)
data class AppLimitDto(
    val id: String,
    val package_name: String,
    val display_name: String,
    val daily_minutes: Int,
    val is_enabled: Boolean
)

@JsonClass(generateAdapter = true)
data class AppLimitWrite(
    val package_name: String,
    val display_name: String,
    val daily_minutes: Int,
    val is_enabled: Boolean = true
)

@JsonClass(generateAdapter = true)
data class DashboardApp(
    val package_name: String,
    val display_name: String,
    val used_minutes: Int,
    val limit_minutes: Int,
    val status: String
)

@JsonClass(generateAdapter = true)
data class DashboardResponse(
    val focus_score: Int?,
    val screen_time_minutes: Int,
    val social_media_minutes: Int,
    val time_saved_minutes: Int,
    val apps: List<DashboardApp>
)
