package com.nuvio.app.features.downloads

import android.app.Application
import android.content.Context
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.nuvio.app.features.torrentsearch.TorboxReadyWorker
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** What is asked of Android for the work done while the app is closed. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class BackgroundScheduleTest {
    private val context: Context = RuntimeEnvironment.getApplication()

    @BeforeTest
    fun prepare() = WorkManagerTestInitHelper.initializeTestWorkManager(context)

    private fun waiting(name: String): List<WorkInfo> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(name).get().filterNot { it.state.isFinished }

    @Test
    fun smartDownloadsUseMobileDataOnlyWhenAllowed() {
        SmartDownloadWorker.schedule(context, on = true, mobileData = false)
        assertEquals(NetworkType.UNMETERED, waiting("smart_downloads").single().constraints.requiredNetworkType)
        SmartDownloadWorker.schedule(context, on = true, mobileData = true)
        assertEquals(NetworkType.CONNECTED, waiting("smart_downloads").single().constraints.requiredNetworkType)
        SmartDownloadWorker.schedule(context, on = false, mobileData = true)
        assertEquals(emptyList(), waiting("smart_downloads"))
    }

    @Test
    fun torboxIsOnlyAskedWhileSomethingIsExpected() {
        TorboxReadyWorker.schedule(context, on = true)
        TorboxReadyWorker.schedule(context, on = true)
        assertEquals(1, waiting("torbox_ready").size)
        TorboxReadyWorker.schedule(context, on = false)
        assertEquals(emptyList(), waiting("torbox_ready"))
    }

    @Test
    fun aSagaQuestionIsAskedOfAndroidOnceAndCanStart() {
        com.nuvio.app.features.home.SagaAskingWorker.schedule(context)
        com.nuvio.app.features.home.SagaAskingWorker.schedule(context)
        val work = WorkManager.getInstance(context).getWorkInfosForUniqueWork(com.nuvio.app.features.home.SagaAskingWorker.WORK).get()
        assertEquals(1, work.count { it.state != WorkInfo.State.CANCELLED })
    }
}
