package kz.aiu.dariq.profile

import kz.aiu.dariq.BuildConfig
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.net.Proxy

data class PersonalProfile(
    val firstName: String = "", val lastName: String = "", val iin: String = "",
    val medicines: List<String> = emptyList(), val conditions: List<String> = emptyList(),
    val shareHealth: Boolean = false
) {
    fun json() = JSONObject().put("firstName", firstName).put("lastName", lastName)
        .put("iin", iin).put("medicines", JSONArray(medicines)).put("conditions", JSONArray(conditions))
        .put("shareHealth", shareHealth)
    companion object {
        fun from(o: JSONObject): PersonalProfile {
            fun strings(key: String): List<String> {
                val a = o.optJSONArray(key) ?: return emptyList()
                return (0 until a.length()).map { a.getString(it) }
            }
            return PersonalProfile(o.optString("firstName"), o.optString("lastName"), o.optString("iin"),
                strings("medicines"), strings("conditions"), o.optBoolean("shareHealth"))
        }
    }
}

data class ProfileUser(val id: String, val email: String, val role: String,
    val profile: PersonalProfile, val version: Long) {
    companion object {
        fun from(o: JSONObject) = ProfileUser(o.getString("id"), o.getString("email"), o.getString("role"),
            PersonalProfile.from(o.getJSONObject("profile")), o.getLong("version"))
    }
}
data class AdminSummary(val id: String, val email: String, val firstName: String, val lastName: String,
    val role: String = "user", val blocked: Boolean = false)

/** One administrative action: who, what, on whom and when. It never carries profile values. */
data class AuditRecord(val id: Long, val action: String, val actorEmail: String, val subjectEmail: String, val createdAt: String)

class ApiFailure(val status: Int, val blocked: Boolean = false) : Exception("API request failed")

class ProfileApi {
    private val client = OkHttpClient.Builder()
        .callTimeout(15, TimeUnit.SECONDS).followRedirects(false)
        .apply { if (BuildConfig.DEBUG) proxy(Proxy.NO_PROXY) }
        .build()
    fun request(method: String, path: String, body: JSONObject? = null, token: String? = null): JSONObject {
        val base = BuildConfig.API_BASE_URL.trimEnd('/')
        if (base.isEmpty()) throw ApiFailure(503)
        val request = Request.Builder().url("$base/api/v1/$path")
        if (token != null) request.header("Authorization", "Bearer $token")
        val payload = (body ?: JSONObject()).toString().toRequestBody("application/json".toMediaType())
        request.method(method, if (method == "GET") null else payload)
        client.newCall(request.build()).execute().use { response ->
            if (!response.isSuccessful) throw ApiFailure(response.code,
                response.code == 403 && response.body?.string().orEmpty().contains("account blocked"))
            return JSONObject(response.body?.string() ?: "{}")
        }
    }
}
