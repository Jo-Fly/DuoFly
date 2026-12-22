package io.github.jofly.duofly.background

import android.app.job.JobScheduler
import android.content.Context
import android.provider.MediaStore
import androidx.core.content.getSystemService
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [36])
class SortJobTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val jobs = context.getSystemService<JobScheduler>()!!

    @Test
    fun `wartet auf neue Bilder, aber nur einmal und nur wenn gewünscht`() {
        SortJob.schedule(context, isWanted = true)
        SortJob.schedule(context, isWanted = true)
        val trigger = jobs.allPendingJobs.single().triggerContentUris!!.single()
        assertEquals(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, trigger.uri)
        SortJob.schedule(context, isWanted = false)
        assertTrue(jobs.allPendingJobs.isEmpty())
    }
}