package io.github.jofly.duofly.background

import android.content.Context
import android.provider.MediaStore
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.jofly.duofly.container
import java.util.concurrent.TimeUnit

/**
 * Sortiert neue Screenshots ein, ohne dass die App offen ist. Android weckt den Auftrag, wenn irgendwo
 * ein neues Bild auftaucht; dazwischen läuft nichts und es kostet keinen Strom.
 */
class SortWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {

    override suspend fun doWork(): Result {
        applicationContext.container.sortIfChanged()
        // So ein Auftrag gilt nur für ein Mal, also gleich den nächsten anhängen.
        enqueue(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        return Result.success()
    }

    companion object {
        private const val NAME = "neue-screenshots"

        fun schedule(context: Context, isWanted: Boolean) {
            if (isWanted) {
                enqueue(context, ExistingWorkPolicy.KEEP)
            } else {
                WorkManager.getInstance(context).cancelUniqueWork(NAME)
            }
        }

        private fun enqueue(context: Context, policy: ExistingWorkPolicy) {
            val constraints = Constraints.Builder()
                .addContentUriTrigger(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, true)
                .setTriggerContentUpdateDelay(1, TimeUnit.MINUTES)
                .setTriggerContentMaxDelay(5, TimeUnit.MINUTES)
                .setRequiresBatteryNotLow(true)
                .build()
            val request = OneTimeWorkRequestBuilder<SortWorker>().setConstraints(constraints).build()
            WorkManager.getInstance(context).enqueueUniqueWork(NAME, policy, request)
        }
    }
}
