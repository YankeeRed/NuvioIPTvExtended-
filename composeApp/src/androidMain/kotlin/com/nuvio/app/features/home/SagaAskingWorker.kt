package com.nuvio.app.features.home

import android.content.Context
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.nuvio.app.features.home.sagas.SagaAsking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Does nothing itself: while it runs, Android lets the app go on, and use the network, behind other apps. */
class SagaAskingWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        withTimeoutOrNull(LONGEST_MS) { SagaAsking.question.first { it?.running != true } }
        return Result.success()
    }

    companion object {
        internal const val WORK = "saga_question"
        private const val LONGEST_MS = 5 * 60_000L

        fun install(context: Context) {
            val app = context.applicationContext
            SagaAsking.keepGoing = { schedule(app) }
        }

        internal fun schedule(context: Context) {
            val request = OneTimeWorkRequestBuilder<SagaAskingWorker>()
            // Older versions would want a notification for it.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) request.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            WorkManager.getInstance(context).enqueueUniqueWork(WORK, ExistingWorkPolicy.REPLACE, request.build())
        }
    }
}
