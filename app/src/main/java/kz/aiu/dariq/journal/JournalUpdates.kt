package kz.aiu.dariq.journal

import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit

class JournalRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (JournalRepository(applicationContext).refresh().updated) Result.success() else Result.retry()
}

object JournalUpdates {
    fun install(context: Context) {
        val request = PeriodicWorkRequestBuilder<JournalRefreshWorker>(6, TimeUnit.HOURS)
            .setInitialDelay(6, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES).build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("journal-refresh",
            ExistingPeriodicWorkPolicy.KEEP, request)
    }
}
