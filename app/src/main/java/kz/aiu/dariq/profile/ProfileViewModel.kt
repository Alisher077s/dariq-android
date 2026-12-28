package kz.aiu.dariq.profile

import android.app.Application
import android.util.Log
import kz.aiu.dariq.BuildConfig
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

data class ProfileState(
    val user: ProfileUser? = null, val restoring: Boolean = true, val restoreDeferred: Boolean = false, val busy: Boolean = false, val error: String? = null,
    val admins: List<AdminSummary> = emptyList(), val nextOffset: Int = 0, val hasMore: Boolean = false,
    val selected: ProfileUser? = null,
    val audit: List<AuditRecord> = emptyList(), val auditOffset: Int = 0, val auditMore: Boolean = false
)

class ProfileViewModel(app: Application) : AndroidViewModel(app) {
    private val api = ProfileApi()
    private val session = SecureSession(app)
    private var token: String? = null
    private val mutable = MutableStateFlow(ProfileState())
    val state = mutable.asStateFlow()

    init {
        viewModelScope.launch {
            try {
                token = withContext(Dispatchers.IO) { session.read() }
                if (token != null) {
                    val user = ProfileUser.from(call("GET", "users/me"))
                    mutable.value = mutable.value.copy(user = user)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (e is ApiFailure && e.status == 401) {
                    token = null
                    session.clear()
                } else {
                    mutable.value = mutable.value.copy(restoreDeferred = true, error = "Не удалось связаться с сервером.")
                }
            } finally {
                mutable.value = mutable.value.copy(restoring = false)
            }
        }
    }
    private suspend fun call(method: String, path: String, body: JSONObject? = null, authenticated: Boolean = true): JSONObject =
        withContext(Dispatchers.IO) { api.request(method, path, body, if (authenticated) token else null) }

    private fun perform(block: suspend () -> Unit) {
        if (mutable.value.busy) return
        mutable.value = mutable.value.copy(busy = true, error = null)
        viewModelScope.launch {
            try { block() }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) {
                if (BuildConfig.DEBUG) Log.w("DariQProfile", e.javaClass.name + " " + e.stackTrace.take(5).joinToString())
                val message = if ((e as? ApiFailure)?.blocked == true) BLOCKED_MESSAGE else when ((e as? ApiFailure)?.status) {
                    400 -> "Проверьте введённые данные."
                    401 -> "Проверьте email и пароль или войдите снова."
                    403 -> "Недостаточно прав для этого действия."
                    409 -> "Данные изменились. Обновите профиль и повторите."
                    429, 503 -> "Сервис временно недоступен. Повторите позже."
                    else -> "Не удалось связаться с сервером."
                }
                mutable.value = mutable.value.copy(error = message)
            } finally { mutable.value = mutable.value.copy(busy = false) }
        }
    }
    fun authenticate(email: String, password: String, register: Boolean, first: String, last: String) = perform {
        val body = JSONObject().put("email", email.trim()).put("password", password)
        if (register) body.put("profile", PersonalProfile(first.trim(), last.trim()).json())
        val result = call("POST", if (register) "auth/register" else "auth/login", body, false)
        val newToken = result.getString("token")
        val user = ProfileUser.from(result.getJSONObject("user"))
        token = newToken
        // A failed Keystore operation leaves this session in memory only.
        withContext(Dispatchers.IO) { runCatching { session.save(newToken) } }
        mutable.value = mutable.value.copy(user = user, restoreDeferred = false)
    }
    fun save(profile: PersonalProfile, admin: Boolean) = perform {
        val subject = if (admin) mutable.value.selected else mutable.value.user
        if (subject == null) return@perform
        val body = JSONObject().put("profile", profile.json()).put("version", subject.version)
        val path = if (admin) "admin/users/${subject.id}" else "users/me"
        val updated = ProfileUser.from(call("PUT", path, body))
        mutable.value = if (admin) mutable.value.copy(selected = updated)
            else mutable.value.copy(user = updated)
    }
    fun listUsers(reset: Boolean = true) = perform {
        val offset = if (reset) 0 else mutable.value.nextOffset
        val result = call("GET", "admin/users?offset=$offset")
        val array = result.getJSONArray("users")
        val users = (0 until array.length()).map { i ->
            val u = array.getJSONObject(i)
            AdminSummary(u.getString("id"),u.getString("email"),u.getString("firstName"),u.getString("lastName"),
                u.optString("role", "user"), u.optBoolean("blocked"))
        }
        mutable.value = mutable.value.copy(admins = if (reset) users else mutable.value.admins + users,
            nextOffset = result.getInt("nextOffset"), hasMore = result.getBoolean("hasMore"))
    }
    fun selectUser(id: String) = perform {
        val selected = ProfileUser.from(call("GET", "admin/users/$id"))
        mutable.value = mutable.value.copy(selected = selected)
    }
    /** The server decides who may do this; the list only reflects what it confirmed. */
    fun setBlocked(id: String, blocked: Boolean) = perform {
        val result = call("POST", "admin/users/$id/${if (blocked) "block" else "unblock"}")
        val now = result.getBoolean("blocked")
        mutable.value = mutable.value.copy(admins = mutable.value.admins.map { if (it.id == id) it.copy(blocked = now) else it })
    }
    fun loadAudit(reset: Boolean = true) = perform {
        val offset = if (reset) 0 else mutable.value.auditOffset
        val result = call("GET", "admin/audit?offset=$offset")
        val array = result.getJSONArray("entries")
        val entries = (0 until array.length()).map { i ->
            val e = array.getJSONObject(i)
            AuditRecord(e.getLong("id"), e.getString("action"), e.optString("actorEmail"), e.optString("subjectEmail"), e.optString("createdAt"))
        }
        mutable.value = mutable.value.copy(audit = if (reset) entries else mutable.value.audit + entries,
            auditOffset = result.getInt("nextOffset"), auditMore = result.getBoolean("hasMore"))
    }
    fun clearSelected() { mutable.value = mutable.value.copy(selected = null, error = null) }
    fun clearError() { mutable.value = mutable.value.copy(error = null) }
    fun logout() {
        val old = token
        token = null
        session.clear()
        mutable.value = ProfileState(restoring = false)
        if (old != null) viewModelScope.launch(Dispatchers.IO) {
            runCatching { api.request("POST", "auth/logout", token = old) }
        }
    }

    companion object { const val BLOCKED_MESSAGE = "blocked-account" }
}
