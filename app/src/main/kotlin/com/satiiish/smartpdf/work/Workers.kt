package com.satiiish.smartpdf.work

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.satiiish.smartpdf.core.filemanager.SafFileManager
import com.satiiish.smartpdf.domain.model.AppFeatureFlags
import com.satiiish.smartpdf.domain.repository.EntitlementRepository
import com.satiiish.smartpdf.domain.repository.RemoteConfigRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class EntitlementSyncWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val featureFlags: AppFeatureFlags,
    private val entitlementRepository: EntitlementRepository,
    private val remoteConfigRepository: RemoteConfigRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!featureFlags.billingEnabled) return Result.success()
        remoteConfigRepository.syncConfig()
        entitlementRepository.refreshFromBackend()
        return Result.success()
    }
}

@HiltWorker
class TempFileCleanupWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted params: WorkerParameters,
    private val safFileManager: SafFileManager
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        safFileManager.cleanupOldWorkFiles()
        return Result.success()
    }
}
