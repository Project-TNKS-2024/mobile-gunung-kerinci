package com.dicoding.gunungkerinci.data.sync

import com.dicoding.gunungkerinci.data.local.sos.PendingSosDao
import com.dicoding.gunungkerinci.data.local.sync.SyncStatus
import com.dicoding.gunungkerinci.data.repository.SosSessionStore
import com.dicoding.gunungkerinci.model.SosActiveData
import com.dicoding.gunungkerinci.model.SosTriggerRequest
import com.dicoding.gunungkerinci.network.ApiService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Satu pengiriman pada satu waktu, termasuk antara worker recovery dan retry. */
internal class SosOutboxSynchronizer(
    private val api: ApiService,
    private val dao: PendingSosDao,
    private val sessions: SosSessionStore
) {
    // Kirim antrean akun secara berurutan; true menandakan perlu percobaan ulang.
    suspend fun sync(token: String): Boolean = lock.withLock {
        if (token.isBlank() || !sessions.isCurrent(token)) return@withLock true
        val owner = sessions.resolveOwner(token, api) ?: return@withLock true
        dao.resetStuckSyncing(owner)
        dao.deleteSent(owner)
        var retry = false
        for (sos in dao.getPendingSync(owner)) {
            if (!sessions.isCurrent(token)) return@withLock true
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
                    dao.markFailed(sos.id, owner, reason = "Server belum mengonfirmasi SOS (HTTP ${response.code()}).")
                    retry = true
                } else {
                    dao.markPermanentFailure(sos.id, owner, "SOS ditolak server (HTTP ${response.code()}).")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (SosQueueRule.harusKirimUlang(null, error)) {
                    dao.markFailed(sos.id, owner, reason = "Koneksi ke server terganggu.")
                    retry = true
                } else {
                    dao.markPermanentFailure(sos.id, owner, "SOS belum terkirim: ${error.message ?: "proses gagal"}.")
                }
            }
        }
        retry
    }

    private companion object {
        val lock = Mutex()
    }
}
