package kz.aiu.dariq.sync

import android.content.Context
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kz.aiu.dariq.data.DariqDatabase
import kz.aiu.dariq.data.LocalStore
import kz.aiu.dariq.data.SyncConflict
import kz.aiu.dariq.data.SyncMeta
import kz.aiu.dariq.profile.SecureSession
import kz.aiu.dariq.reminders.Reminders

/** What the UI shows about cloud sync for the signed-in account. */
data class SyncUiState(
    val consent: Boolean = false,
    val pending: Int = 0,
    val conflicts: List<SyncConflict> = emptyList(),
    val rejected: Int = 0,
    val status: String? = null,
    val lastSyncAt: Long? = null,
) {
    val phase: SyncPhase get() = when {
        !consent -> SyncPhase.LOCAL_ONLY
        conflicts.isNotEmpty() -> SyncPhase.CONFLICT
        status == SyncStatus.SESSION_EXPIRED -> SyncPhase.SESSION_EXPIRED
        status == SyncStatus.ERROR || status == SyncStatus.CONSENT_REQUIRED || rejected > 0 -> SyncPhase.ERROR
        pending > 0 && status == SyncStatus.OFFLINE -> SyncPhase.OFFLINE
        pending > 0 -> SyncPhase.PENDING
        else -> SyncPhase.SYNCED
    }
}

enum class SyncPhase { LOCAL_ONLY, PENDING, OFFLINE, SYNCED, CONFLICT, SESSION_EXPIRED, ERROR }

/** UI-facing operations on one account's sync state. Medical data leaves the phone only after consent. */
class SyncRepository(private val context: Context, private val owner: String) {
    private val db = DariqDatabase.forOwner(context, owner)
    private val api by lazy { SyncApi.create { SecureSession(context).read() } }

    fun state(): Flow<SyncUiState> {
        val sync = db.sync()
        val meta = combine(sync.observeMeta(SyncKeys.CONSENT), sync.observeMeta(SyncKeys.STATUS),
            sync.observeMeta(SyncKeys.LAST_SYNC)) { consent, status, last -> Triple(consent, status, last) }
        return combine(meta, sync.pendingCount(), sync.conflicts(), sync.rejected()) { (consent, status, last), pending, conflicts, rejected ->
            SyncUiState(consent == SyncWorker.CONSENT_ON, pending, conflicts, rejected.size, status, last?.toLongOrNull())
        }
    }

    /**
     * Turns cloud sync on or off on the server first, then locally. Withdrawal stops the queue at once;
     * with [deleteCloudData] the server copy is erased and local records forget their server versions.
     */
    suspend fun setConsent(enabled: Boolean, deleteCloudData: Boolean = false) {
        val confirmed = api.setConsent(enabled, deleteCloudData)
        val sync = db.sync()
        sync.putMeta(SyncMeta(SyncKeys.CONSENT, if (confirmed.enabled) SyncWorker.CONSENT_ON else "off"))
        if (confirmed.enabled) {
            LocalStore(db).enqueueUnsynced()
            SyncScheduler.installPeriodic(context, owner)
            SyncScheduler.requestSync(context, owner)
        } else {
            SyncScheduler.stop(context, owner)
            if (deleteCloudData) forgetServerState()
        }
    }

    /** Reads the server's consent, e.g. after signing in on a new phone. */
    suspend fun refreshConsent(): Boolean {
        val enabled = api.consent().enabled
        db.sync().putMeta(SyncMeta(SyncKeys.CONSENT, if (enabled) SyncWorker.CONSENT_ON else "off"))
        if (enabled) { LocalStore(db).enqueueUnsynced(); SyncScheduler.installPeriodic(context, owner) }
        return enabled
    }

    suspend fun resolve(entityId: String, resolution: Resolution) {
        val touched = HashSet<String>()
        SyncEngine(db, api).resolve(entityId, resolution, touched)
        touched.forEach { id -> db.schedules().schedule(id)?.let { Reminders.refresh(context, owner, it) } }
        SyncScheduler.requestSync(context, owner)
    }

    private suspend fun forgetServerState() = db.withTransaction {
        db.sync().forgetServerState()
        db.sync().putMeta(SyncMeta(SyncKeys.CURSOR, null))
        db.sync().putMeta(SyncMeta(SyncKeys.STATUS, null))
    }
}
