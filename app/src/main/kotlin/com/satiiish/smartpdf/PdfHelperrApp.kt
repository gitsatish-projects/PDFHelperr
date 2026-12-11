package com.satiiish.smartpdf

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.satiiish.smartpdf.work.EntitlementSyncWorker
import com.satiiish.smartpdf.work.TempFileCleanupWorker
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import dagger.hilt.android.HiltAndroidApp
import java.util.concurrent.TimeUnit
import javax.inject.Inject

@HiltAndroidApp
class PdfHelperrApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        PDFBoxResourceLoader.init(applicationContext)
        scheduleBackgroundMaintenance()
    }

    private fun scheduleBackgroundMaintenance() {
        val wm = WorkManager.getInstance(this)
        val syncWork = PeriodicWorkRequestBuilder<EntitlementSyncWorker>(24, TimeUnit.HOURS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build()
            )
            .build()
        wm.enqueueUniquePeriodicWork(
            "entitlement_sync",
            ExistingPeriodicWorkPolicy.KEEP,
            syncWork
        )

        val cleanupWork = PeriodicWorkRequestBuilder<TempFileCleanupWorker>(12, TimeUnit.HOURS).build()
        wm.enqueueUniquePeriodicWork(
            "temp_cleanup",
            ExistingPeriodicWorkPolicy.KEEP,
            cleanupWork
        )
    }
}
