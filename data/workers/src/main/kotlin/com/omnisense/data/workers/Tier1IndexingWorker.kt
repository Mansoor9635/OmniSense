package com.omnisense.data.workers

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.omnisense.core.domain.IndexRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class Tier1IndexingWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val indexRepository: IndexRepository,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result = runCatching {
        indexRepository.ensureTier0Indexed()
        indexRepository.triggerTier1Indexing()
        Result.success()
    }.getOrElse {
        if (runAttemptCount < 3) Result.retry() else Result.failure()
    }

    companion object {
        private const val UNIQUE_NAME = "omnisense_tier1_index"

        fun enqueue(context: Context, requiresCharging: Boolean = false) {
            val constraints = Constraints.Builder()
                .setRequiresBatteryNotLow(true)
                .setRequiresStorageNotLow(true)
                .setRequiresCharging(requiresCharging)
                .build()
            val req = OneTimeWorkRequestBuilder<Tier1IndexingWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.KEEP, req)
        }
    }
}
