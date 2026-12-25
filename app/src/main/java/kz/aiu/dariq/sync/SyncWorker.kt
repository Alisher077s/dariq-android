package kz.aiu.dariq.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kz.aiu.dariq.data.DariqDatabase
import kz.aiu.dariq.data.SyncMeta
import kz.aiu.dariq.profile.SecureSession
import kz.aiu.dariq.reminders.Reminders
import java.util.concurrent.TimeUnit

/**
 * Background exchange for one account. WorkManager waits for a network, retries with exponential
 * backoff, survives process death and reboots, and may run later than requested on a busy device.
 */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val owner = inputData.getString(KEY_OWNER) ?: return Result.success()
        // Only the signed-in account may send its queue with its own session token.
        if (!DariqDatabase.isValidOwner(owner) || DariqDatabase.activeOwner(applicationContext) != owner) return Result.success()
        val db = DariqDatabase.forOwner(applicationContext, owner)
        if (db.sync().meta(SyncKeys.CONSENT) != CONSENT_ON) return Result.success()
        val api = SyncApi.create { SecureSession(applicationContext).read() }
        return try {
            val report = SyncEngine(db, api).run()
            if (DariqDatabase.activeOwner(applicationContext) == owner) {
                report.touchedSchedules.forEach { id ->
                    db.schedules().schedule(id)?.let { Reminders.refresh(applicationContext, owner, it) }
                }
            }
            Result.success()
        } catch (failure: SyncFailure) {
            val status = when (failure) {
                SyncFailure.SessionExpired -> SyncStatus.SESSION_EXPIRED
                SyncFailure.ConsentRequired -> SyncStatus.CONSENT_REQUIRED
                is SyncFailure.Transient -> SyncStatus.OFFLINE
                else -> SyncStatus.ERROR
            }
            db.sync().putMeta(SyncMeta(SyncKeys.STATUS, status))
            if (failure is SyncFailure.Transient && runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.success()
        }
    }

    companion object {
        const val KEY_OWNER = "owner"
        const val CONSENT_ON = "on"
        private const val MAX_ATTEMPTS = 8
    }
}

object SyncScheduler {
    private fun constraints() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
    private fun oneTime(owner: String) = "sync-$owner"
    private fun periodic(owner: String) = "sync-periodic-$owner"

    /** Requests a sync soon. Requests during a running sync are appended, never lost or duplicated. */
    fun requestSync(context: Context, owner: String?) {
        if (owner == null || DariqDatabase.activeOwner(context) != owner) return
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .setInputData(workDataOf(SyncWorker.KEY_OWNER to owner))
            .addTag("dariq-sync").addTag("owner-$owner").build()
        WorkManager.getInstance(context).enqueueUniqueWork(oneTime(owner), ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** Pulls changes from other devices every few hours while consent is on. */
    fun installPeriodic(context: Context, owner: String) {
        val request = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
            .setConstraints(constraints())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .setInputData(workDataOf(SyncWorker.KEY_OWNER to owner))
            .addTag("dariq-sync").addTag("owner-$owner").build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(periodic(owner), ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /** Stops all exchange of an account: on sign-out, consent withdrawal or account switch. */
    fun stop(context: Context, owner: String) {
        val work = WorkManager.getInstance(context)
        work.cancelUniqueWork(oneTime(owner))
        work.cancelUniqueWork(periodic(owner))
    }
}
