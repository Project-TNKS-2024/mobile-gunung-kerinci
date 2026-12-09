package com.dicoding.gunungkerinci.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dicoding.gunungkerinci.data.local.TnksDatabase
import com.dicoding.gunungkerinci.data.repository.SosSessionStore
import com.dicoding.gunungkerinci.network.ApiConfig
import com.dicoding.gunungkerinci.pref.UserPreference

// WorkManager menjalankan pengiriman antrean SOS melalui synchronizer.
class PendingSosSyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val synchronizer = SosOutboxSynchronizer(
            ApiConfig.getApiService(applicationContext),
            TnksDatabase.getInstance(applicationContext).pendingSosDao(),
            SosSessionStore(applicationContext)
        )
        val token = UserPreference(applicationContext).getToken().orEmpty()
        var retry = synchronizer.sync(token)
        val latestToken = UserPreference(applicationContext).getToken().orEmpty()
        if (latestToken.isNotBlank() && latestToken != token) retry = synchronizer.sync(latestToken)
        if (inputData.getBoolean(SyncScheduler.SOS_RECOVERY, false)) {
            // Recovery tidak ikut backoff; percobaan berikutnya disimpan pada jalur retry.
            if (retry) SyncScheduler(applicationContext).scheduleSosRetry()
            return Result.success()
        }
        return if (retry) Result.retry() else Result.success()
    }
}
