package com.dicoding.gunungkerinci.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dicoding.gunungkerinci.data.local.TnksDatabase
import com.dicoding.gunungkerinci.data.local.sync.SyncStatus
import com.dicoding.gunungkerinci.data.repository.SosSessionStore
import com.dicoding.gunungkerinci.model.SosActiveData
import com.dicoding.gunungkerinci.model.SosTriggerRequest
import com.dicoding.gunungkerinci.network.ApiConfig
import com.dicoding.gunungkerinci.pref.UserPreference
import kotlinx.coroutines.CancellationException

class PendingSosSyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val token = UserPreference(applicationContext).getToken().orEmpty()
        if (token.isBlank()) return Result.retry()
        val api = ApiConfig.getApiService(applicationContext)
        val sessions = SosSessionStore(applicationContext)
        val owner = sessions.resolveOwner(token, api) ?: return Result.retry()
        val dao = TnksDatabase.getInstance(applicationContext).pendingSosDao()
        dao.resetStuckSyncing(owner)
        dao.deleteSent(owner)
        var retry = false
        for (sos in dao.getPendingSync(owner)) {
            if (!sessions.isCurrent(token)) return Result.retry()
            dao.updateStatus(sos.id, owner, SyncStatus.SYNCING.name)
            try {
                val response = api.triggerSos(
                    "Bearer ${token.removePrefix("Bearer ").trim()}",
                    SosTriggerRequest(sos.latitude, sos.longitude, sos.severity.lowercase(), sos.message)
                )
                val body = response.body()
                if (response.isSuccessful && body?.success == true && body.data != null) {
                    val data = body.data
                    sessions.saveActive(token, SosActiveData(data.sosId, sos.severity, sos.message, data.status,
                        sos.latitude, sos.longitude, data.createdAt))
                    dao.markSent(sos.id, owner)
                } else if (response.isSuccessful || SosQueueRule.harusKirimUlang(response.code(), null)) {
                    dao.markFailed(sos.id, owner)
                    retry = true
                } else {
                    dao.markPermanentFailure(sos.id, owner, "SOS ditolak server (HTTP ${response.code()}).")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (SosQueueRule.harusKirimUlang(null, error)) {
                    dao.markFailed(sos.id, owner)
                    retry = true
                } else {
                    dao.markPermanentFailure(sos.id, owner, "SOS belum terkirim: ${error.message ?: "proses gagal"}.")
                }
            }
        }
        return if (retry) Result.retry() else Result.success()
    }
}
