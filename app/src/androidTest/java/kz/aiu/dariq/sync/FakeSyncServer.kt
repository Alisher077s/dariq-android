package kz.aiu.dariq.sync

import com.google.gson.JsonElement
import com.google.gson.JsonParser
import okhttp3.ResponseBody.Companion.toResponseBody
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

/**
 * In-memory stand-in for backend/internal/sync/postgres.go with the rules the client depends on:
 * owner from the token, operationId replay, baseVersion checks, tombstones, duplicate dose and
 * favourite answers with the existing id, DUPLICATE_SOURCE, PARENT_NOT_FOUND and seq-ordered changes.
 * It is not the real server; the end-to-end check against Go and PostgreSQL is documented separately.
 */
class FakeSyncServer {
    private data class Record(val version: Long, val deleted: Boolean, val payload: JsonElement?)
    private data class Change(val seq: Long, val type: String, val id: String, val version: Long, val deleted: Boolean, val payload: JsonElement?)
    private class Account {
        val records = mutableMapOf<Pair<String, String>, Record>()
        val operations = mutableMapOf<String, Pair<String, OperationResultDto>>()
        val changes = mutableListOf<Change>()
        var consent = true
        var minSeq = 0L
    }

    private val accounts = mutableMapOf<String, Account>()
    var offline = false
    /** Apply the next push, then fail as if the response was lost. */
    var loseNextResponse = false
    var pushCalls = 0

    private fun account(token: String) = accounts.getOrPut(token) { Account() }

    fun record(token: String, type: String, id: String): Pair<Long, Boolean>? =
        account(token).records[type to id]?.let { it.version to it.deleted }

    fun count(token: String, type: String) = account(token).records.count { it.key.first == type && !it.value.deleted }

    fun expireCursors(token: String) { account(token).minSeq = account(token).changes.lastOrNull()?.seq ?: 0 }

    /** Simulates an edit made by another device of the same account. */
    fun editFromOtherDevice(token: String, type: String, id: String, payload: JsonElement?, deleted: Boolean = false) {
        val a = account(token)
        val current = a.records[type to id]
        val version = (current?.version ?: 0) + 1
        a.records[type to id] = Record(version, deleted, if (deleted) null else payload)
        a.changes += Change((a.changes.lastOrNull()?.seq ?: 0) + 1, type, id, version, deleted, if (deleted) null else payload)
    }

    fun service(token: String): SyncService = object : SyncService {
        override suspend fun push(auth: String, body: SyncRequestDto): SyncResponseDto {
            check(auth == "Bearer $token")
            if (offline) throw IOException("offline")
            pushCalls++
            val a = account(token)
            if (!a.consent) throw http(403, """{"code":"CONSENT_REQUIRED"}""")
            val results = body.operations.map { apply(a, it) }
            if (loseNextResponse) { loseNextResponse = false; throw IOException("response lost") }
            return SyncResponseDto(results)
        }

        override suspend fun changes(auth: String, cursor: String?, limit: Int): ChangesResponseDto {
            check(auth == "Bearer $token")
            if (offline) throw IOException("offline")
            val a = account(token)
            val after = cursor?.removePrefix("c$token:")?.toLong() ?: 0
            if (cursor != null && after < a.minSeq) throw http(410, """{"code":"CURSOR_EXPIRED","resetRequired":true}""")
            val page = a.changes.filter { it.seq > after }.take(limit)
            val last = page.lastOrNull()?.seq ?: after
            return ChangesResponseDto(page.map { ChangeDto(it.seq, it.type, it.id, it.version, it.deleted, it.payload) },
                "c$token:$last", a.changes.any { it.seq > last })
        }

        override suspend fun consent(auth: String) = ConsentDto(account(token).consent)
        override suspend fun setConsent(auth: String, body: ConsentUpdateDto): ConsentDto {
            account(token).consent = body.enabled
            if (body.deleteCloudData == true) accounts[token] = Account().also { it.consent = body.enabled }
            return ConsentDto(body.enabled)
        }
    }

    /** Replays of stored conflicts answer like records written before server migration 006. */
    var conflictSnapshotsLost = false

    private fun apply(a: Account, op: OperationDto): OperationResultDto {
        val hash = listOf(op.entityType, op.entityId, op.baseVersion, op.deleted, op.payload?.toString()).toString()
        a.operations[op.operationId]?.let { (storedHash, result) ->
            if (storedHash == hash && conflictSnapshotsLost && result.status == OperationStatus.CONFLICT)
                return result(op, OperationStatus.REJECTED, code = "REPLAY_PAYLOAD_UNAVAILABLE").copy(replayed = true)
            return if (storedHash == hash) result.copy(replayed = true)
            else result(op, OperationStatus.REJECTED, code = "OPERATION_MISMATCH")
        }
        val result = decide(a, op)
        a.operations[op.operationId] = hash to result
        return result
    }

    private fun decide(a: Account, op: OperationDto): OperationResultDto {
        val key = op.entityType to op.entityId
        val current = a.records[key]
        fun conflict() = result(op, OperationStatus.CONFLICT, code = "VERSION_CONFLICT").copy(
            serverVersion = current?.version ?: 0, serverDeleted = current?.deleted ?: false,
            serverPayload = current?.takeIf { !it.deleted }?.payload)
        if (op.deleted && op.baseVersion == 0L) return result(op, OperationStatus.REJECTED, code = "INVALID_DELETE")
        if (op.baseVersion == 0L && current != null) return conflict()
        if (op.baseVersion > 0 && (current == null || current.version != op.baseVersion)) return conflict()
        if (!op.deleted) {
            val payload = op.payload!!.asJsonObject
            val parent = when (op.entityType) {
                "favorite", "schedule" -> "medicine" to payload["medicineId"].asString
                "doseLog" -> "schedule" to payload["scheduleId"].asString
                else -> null
            }
            if (parent != null && a.records[parent]?.deleted != false) return result(op, OperationStatus.REJECTED, code = "PARENT_NOT_FOUND")
            if (op.baseVersion == 0L) {
                when (op.entityType) {
                    "medicine" -> if (a.records.any { (k, r) -> k.first == "medicine" && !r.deleted &&
                            r.payload?.asJsonObject?.get("sourceMedicineId")?.asString == payload["sourceMedicineId"].asString })
                        return result(op, OperationStatus.REJECTED, code = "DUPLICATE_SOURCE")
                    "doseLog", "favorite" -> {
                        val field = if (op.entityType == "doseLog") listOf("scheduleId", "scheduledAt") else listOf("medicineId")
                        a.records.entries.firstOrNull { (k, r) -> k.first == op.entityType && !r.deleted &&
                            field.all { f -> r.payload?.asJsonObject?.get(f)?.asString == payload[f].asString } }?.let { (k, r) ->
                            return result(op.copy(entityId = k.second), OperationStatus.APPLIED).copy(version = r.version)
                        }
                    }
                }
            }
        }
        val version = (current?.version ?: 0) + 1
        a.records[key] = Record(version, op.deleted, if (op.deleted) null else op.payload)
        val seq = (a.changes.lastOrNull()?.seq ?: 0) + 1
        a.changes += Change(seq, op.entityType, op.entityId, version, op.deleted, if (op.deleted) null else op.payload)
        return result(op, OperationStatus.APPLIED).copy(version = version, seq = seq, deleted = op.deleted.takeIf { it })
    }

    private fun result(op: OperationDto, status: String, code: String? = null) =
        OperationResultDto(op.operationId, op.entityType, op.entityId, status, code = code)

    private fun http(code: Int, body: String) = HttpException(Response.error<Any>(code, body.toResponseBody()))

    companion object {
        fun json(text: String): JsonElement = JsonParser.parseString(text)
    }
}
