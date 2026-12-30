package com.mohgwatch.phone.data.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Checks a few times a day whether an export or a reminder is due; a failed export is simply still due next time. */
class DataBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        tick(applicationContext, System.currentTimeMillis())
        return Result.success()
    }

    companion object {
        suspend fun tick(context: Context, nowMillis: Long) {
            DataBackupStore.ensureBaseline(context, nowMillis)
            if (DataBackupPolicy.exportDue(DataBackupStore.read(context), nowMillis)) DataBackup.run(context, nowMillis)
            val state = DataBackupStore.read(context)
            if (DataBackupPolicy.reminderDue(state, nowMillis)) {
                DataBackupReminder.show(context, state)
                DataBackupStore.recordReminder(context, nowMillis)
            }
        }

        fun schedule(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("MohgWatchDataBackup", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DataBackupWorker>(6, TimeUnit.HOURS).build())
        }
    }
}
