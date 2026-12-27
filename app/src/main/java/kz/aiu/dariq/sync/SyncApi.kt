package kz.aiu.dariq.sync

import com.google.gson.JsonElement
import kz.aiu.dariq.BuildConfig
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Query
import java.net.Proxy
import java.util.concurrent.TimeUnit

// DTOs mirror backend/internal/sync/model.go on feature/sayan-backend-sync. Gson omits null fields,
// which the server's strict decoder requires for optional properties.

data class OperationDto(
    val operationId: String,
    val entityType: String,
    val entityId: String,
    val baseVersion: Long,
    val deleted: Boolean,
    val payload: JsonElement? = null,
)

data class SyncRequestDto(val operations: List<OperationDto>)

data class OperationResultDto(
    val operationId: String,
    val entityType: String,
    val entityId: String,
    val status: String,
    val version: Long? = null,
    val deleted: Boolean? = null,
    val seq: Long? = null,
    val code: String? = null,
    val error: String? = null,
    val serverVersion: Long? = null,
    val serverDeleted: Boolean? = null,
    val serverPayload: JsonElement? = null,
    val replayed: Boolean? = null,
)

// Gson bypasses Kotlin defaults, so absent arrays arrive as null.
data class SyncResponseDto(val results: List<OperationResultDto>? = null)

data class ChangeDto(
    val seq: Long,
    val entityType: String,
    val entityId: String,
    val version: Long,
    val deleted: Boolean = false,
    val payload: JsonElement? = null,
    val changedAt: String? = null,
)

data class ChangesResponseDto(val changes: List<ChangeDto>? = null, val nextCursor: String? = null, val hasMore: Boolean = false)

data class ConsentDto(val enabled: Boolean, val version: Long? = null, val updatedAt: String? = null)

data class ConsentUpdateDto(val enabled: Boolean, val deleteCloudData: Boolean? = null)

object OperationStatus {
    const val APPLIED = "applied"
    const val CONFLICT = "conflict"
    const val REJECTED = "rejected"
}

interface SyncService {
    @POST("api/v1/sync")
    suspend fun push(@Header("Authorization") auth: String, @Body body: SyncRequestDto): SyncResponseDto

    @GET("api/v1/sync/changes")
    suspend fun changes(@Header("Authorization") auth: String, @Query("cursor") cursor: String?, @Query("limit") limit: Int): ChangesResponseDto

    @GET("api/v1/sync/consent")
    suspend fun consent(@Header("Authorization") auth: String): ConsentDto

    @PUT("api/v1/sync/consent")
    suspend fun setConsent(@Header("Authorization") auth: String, @Body body: ConsentUpdateDto): ConsentDto
}

/** Failure classes the worker and UI react to differently. */
sealed class SyncFailure(message: String) : Exception(message) {
    /** 401: keep the queue, ask the user to sign in again. */
    data object SessionExpired : SyncFailure("session expired")
    /** 403 CONSENT_REQUIRED: the server has sync turned off for this account. */
    data object ConsentRequired : SyncFailure("consent required")
    /** 410 CURSOR_EXPIRED: start a full download. */
    data object CursorExpired : SyncFailure("cursor expired")
    /** Network, timeout, 429 or 5xx: retry later with backoff. */
    class Transient(cause: Throwable?) : SyncFailure("transient") { init { cause?.let { initCause(it) } } }
    /** Any other 4xx: a client bug, do not hammer the server. */
    class Fatal(val status: Int) : SyncFailure("http $status")
    /** No API URL configured in this build. */
    data object NotConfigured : SyncFailure("api not configured")
}

/** Thin wrapper that turns transport errors into [SyncFailure]. Never logs payloads or tokens. */
class SyncApi(private val service: SyncService?, private val token: () -> String?) {
    private fun auth(): String = "Bearer " + (token() ?: throw SyncFailure.SessionExpired)
    private fun service() = service ?: throw SyncFailure.NotConfigured

    suspend fun push(operations: List<OperationDto>) = call { service().push(auth(), SyncRequestDto(operations)) }
    suspend fun changes(cursor: String?, limit: Int) = call { service().changes(auth(), cursor?.takeIf { it.isNotEmpty() }, limit) }
    suspend fun consent() = call { service().consent(auth()) }
    suspend fun setConsent(enabled: Boolean, deleteCloudData: Boolean) =
        call { service().setConsent(auth(), ConsentUpdateDto(enabled, deleteCloudData.takeIf { it })) }

    private suspend fun <T> call(block: suspend () -> T): T = try { block() }
    catch (e: SyncFailure) { throw e }
    catch (e: HttpException) {
        val body = runCatching { e.response()?.errorBody()?.string() }.getOrNull().orEmpty()
        throw when {
            e.code() == 401 -> SyncFailure.SessionExpired
            e.code() == 403 && body.contains("CONSENT_REQUIRED") -> SyncFailure.ConsentRequired
            e.code() == 410 -> SyncFailure.CursorExpired
            e.code() == 429 || e.code() >= 500 -> SyncFailure.Transient(e)
            else -> SyncFailure.Fatal(e.code())
        }
    }
    catch (e: java.io.IOException) { throw SyncFailure.Transient(e) }

    companion object {
        fun create(token: () -> String?): SyncApi {
            val base = BuildConfig.API_BASE_URL.trim()
            if (base.isEmpty()) return SyncApi(null, token)
            val client = OkHttpClient.Builder().callTimeout(30, TimeUnit.SECONDS).followRedirects(false)
                .apply { if (BuildConfig.DEBUG) proxy(Proxy.NO_PROXY) }.build()
            val service = Retrofit.Builder().baseUrl(if (base.endsWith("/")) base else "$base/").client(client)
                .addConverterFactory(GsonConverterFactory.create()).build().create(SyncService::class.java)
            return SyncApi(service, token)
        }
    }
}
