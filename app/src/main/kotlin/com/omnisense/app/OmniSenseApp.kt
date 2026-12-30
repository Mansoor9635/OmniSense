package com.omnisense.app

import android.app.Application
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.omnisense.core.common.SafeLogger
import com.omnisense.data.workers.Tier1IndexingWorker
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class OmniSenseApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            SafeLogger.sink = { tag, msg -> Log.d("OmniSense/$tag", msg) }
        }
        Tier1IndexingWorker.enqueue(this, requiresCharging = false)
    }
}
