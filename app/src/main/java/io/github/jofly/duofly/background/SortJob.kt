package io.github.jofly.duofly.background

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.getSystemService
import io.github.jofly.duofly.container
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Sortiert neue Screenshots ein, ohne dass die App offen ist. Android weckt den Auftrag, wenn irgendwo
 * ein neues Bild auftaucht; dazwischen läuft nichts und es kostet keinen Strom.
 *
 * Bewusst ohne WorkManager: Muss Android die App erst starten, plant der alle Aufträge neu und vergisst
 * dabei, dass es ein neues Bild gab.
 */
class SortJob : JobService() {
    private var work: Job? = null

    override fun onStartJob(parameters: JobParameters): Boolean {
        work = container.scope.launch {
            try {
                container.sortIfChanged()
            } finally {
                // Ein Auftrag gilt nur für ein Mal. Erst neu anmelden, dann fertig melden: So geht kein
                // Bild verloren, das inzwischen dazugekommen ist.
                if (isActive) {
                    watch(this@SortJob)
                    jobFinished(parameters, false)
                }
            }
        }
        return true
    }

    /** Android braucht die Zeit gerade selbst; „true“ heißt: später mit demselben Anlass noch einmal. */
    override fun onStopJob(parameters: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    companion object {
        private const val ID = 1
        private const val MINUTE = 60_000L

        fun schedule(context: Context, isWanted: Boolean) {
            val jobs = context.getSystemService<JobScheduler>() ?: return
            if (!isWanted) jobs.cancel(ID) else if (jobs.getPendingJob(ID) == null) watch(context)
        }

        private fun watch(context: Context) {
            val images = JobInfo.TriggerContentUri(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS,
            )
            val job = JobInfo.Builder(ID, ComponentName(context, SortJob::class.java))
                .addTriggerContentUri(images)
                .setTriggerContentUpdateDelay(MINUTE)
                .setTriggerContentMaxDelay(5 * MINUTE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) job.setRequiresBatteryNotLow(true)
            context.getSystemService<JobScheduler>()?.schedule(job.build())
        }
    }
}