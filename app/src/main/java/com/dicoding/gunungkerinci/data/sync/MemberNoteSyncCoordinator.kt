package com.dicoding.gunungkerinci.data.sync

import com.dicoding.gunungkerinci.data.local.checkpoint.CheckpointLogEntity
import com.dicoding.gunungkerinci.data.local.checkpoint.PendingCheckpointMemberNoteDao
import com.dicoding.gunungkerinci.data.local.checkpoint.PendingCheckpointMemberNoteEntity
import com.dicoding.gunungkerinci.data.local.sync.SyncDefaults
import com.dicoding.gunungkerinci.data.local.sync.SyncStatus
import com.dicoding.gunungkerinci.model.CheckpointMemberNote
import com.dicoding.gunungkerinci.model.SaveCheckpointMemberNoteRequest
import com.dicoding.gunungkerinci.model.TrackingProgressData
import com.dicoding.gunungkerinci.model.checkpointException
import com.dicoding.gunungkerinci.network.ApiService
import kotlinx.coroutines.CancellationException
import java.io.IOException

/**
 * Mengirim antrean catatan anggota offline secara aman setelah check-in ketua tersinkron.
 * Dipisah dari WorkManager agar logika urutan, konflik, dan compare-and-swap mudah diuji di JVM.
 */
internal class MemberNoteSyncCoordinator(
    private val api: ApiService,
    private val noteDao: PendingCheckpointMemberNoteDao,
    private val localLogsProvider: suspend (bookingId: String) -> List<CheckpointLogEntity>,
    private val progressProvider: suspend (bookingId: String) -> TrackingProgressData?,
    private val onSyncedNote: suspend (bookingId: String, saved: CheckpointMemberNote) -> Unit = { _, _ -> }
) {
    /** Mengembalikan true jika masih ada catatan yang perlu dicoba ulang oleh WorkManager. */
    suspend fun sync(
        token: String,
        owners: List<String>,
        bookingIdFilter: String = ""
    ): Boolean {
        if (token.isBlank() || owners.isEmpty()) return false
        noteDao.resetStuckSyncing()
        val queue = noteDao.getPendingSync(owners)
            .filter { it.retryCount < SyncDefaults.MAX_RETRY }
            .filter { bookingIdFilter.isBlank() || it.bookingId == bookingIdFilter }
        if (queue.isEmpty()) return false

        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        var hasRemaining = false

        for (note in queue) {
            val progress = progressProvider(note.bookingId)
            if (progress == null) {
                hasRemaining = true
                continue
            }
            val currentHiker = progress.hikers.firstOrNull { it.pendakiId == progress.currentPendakiId }
            if (currentHiker == null || progress.hikers.none { it.pendakiId == note.pendakiId }) {
                continue
            }
            if (!currentHiker.isLeader && note.pendakiId != currentHiker.pendakiId) {
                noteDao.markRejectedIfRevision(
                    note.id, note.revision,
                    "Hanya ketua tim yang dapat mencatat keterangan anggota lain."
                )
                continue
            }

            val localLogs = localLogsProvider(note.bookingId)
            val targetAlreadyCheckedInServer = progress.hikers
                .firstOrNull { it.pendakiId == note.pendakiId }
                ?.visits
                ?.any { it.postId == note.postId && it.phase == note.phase && it.completed } == true
            val targetLocalSent = localLogs.any {
                it.pendakiId == note.pendakiId && it.postId == note.postId &&
                    it.phase == note.phase && it.syncStatus == SyncStatus.SENT.name
            }
            if (targetAlreadyCheckedInServer || targetLocalSent) {
                noteDao.markRejectedIfRevision(
                    note.id, note.revision,
                    "Anggota sudah check-in di pos ini; catatan tidak dapat diubah."
                )
                continue
            }

            // Jika ketua mencatat untuk anggota lain, tunggu check-in lokal ketua di pos+fase sama SENT dulu.
            if (note.pendakiId != currentHiker.pendakiId) {
                val leaderLocalLog = localLogs.firstOrNull {
                    it.pendakiId == currentHiker.pendakiId && it.postId == note.postId && it.phase == note.phase
                }
                if (leaderLocalLog != null && leaderLocalLog.syncStatus != SyncStatus.SENT.name) {
                    if (leaderLocalLog.syncStatus == SyncStatus.REJECTED.name || leaderLocalLog.retryCount >= 99) {
                        noteDao.markRejectedIfRevision(
                            note.id, note.revision,
                            "Check-in ketua di pos ini ditolak server; catatan tidak dapat dikirim."
                        )
                    } else if (leaderLocalLog.retryCount < SyncDefaults.MAX_RETRY) {
                        hasRemaining = true
                    }
                    continue
                }
            }

            if (noteDao.markSyncing(note.id, note.revision) == 0) {
                // Revisi sudah berubah oleh edit pengguna; biarkan siklus berikutnya mengirim versi terbaru.
                hasRemaining = true
                continue
            }

            when (val outcome = send(bearer, note)) {
                is Outcome.Sent -> {
                    onSyncedNote(note.bookingId, outcome.saved)
                    val deleted = noteDao.deleteIfRevision(note.id, note.revision)
                    if (deleted == 0) {
                        // Pengguna mengedit lagi di tengah pengiriman -> majukan base_version
                        // ke versi server yang baru saja ditulis agar revisi terbaru tidak kena 409.
                        noteDao.advanceBaseVersionIfNewer(note.id, outcome.saved.version)
                        hasRemaining = true
                    }
                }
                is Outcome.Retry -> {
                    noteDao.markFailedIfRevision(note.id, note.revision, outcome.reason)
                    hasRemaining = true
                }
                is Outcome.Rejected -> {
                    noteDao.markRejectedIfRevision(note.id, note.revision, outcome.reason)
                }
            }
        }

        return hasRemaining
    }

    private suspend fun send(bearer: String, note: PendingCheckpointMemberNoteEntity): Outcome {
        return try {
            val response = api.saveCheckpointMemberNote(
                bearer,
                SaveCheckpointMemberNoteRequest(
                    pendakiId = note.pendakiId,
                    postId = note.postId,
                    phase = note.phase,
                    note = note.note,
                    clientEventId = note.clientEventId,
                    baseVersion = note.baseVersion
                )
            )
            val body = response.body()
            if (response.isSuccessful && body?.success == true && body.data != null) {
                return Outcome.Sent(body.data)
            }
            val err = response.checkpointException("Catatan belum tersimpan.")
            val errMsg = err.message ?: "Catatan belum tersimpan."
            when (response.code()) {
                401, 408, 429 -> Outcome.Retry(errMsg)
                in 500..599 -> Outcome.Retry(errMsg)
                409 -> when (err.code) {
                    "MEMBER_NOTE_CONFLICT" -> Outcome.Rejected(
                        "Catatan sudah diubah dari perangkat lain. Muat ulang untuk melihat versi terbaru."
                    )
                    "MEMBER_ALREADY_CHECKED_IN" -> Outcome.Rejected(
                        "Anggota sudah check-in di pos ini; catatan tidak dapat diubah."
                    )
                    "BOOKING_NOT_ACTIVE" -> Outcome.Rejected("Pendakian sudah tidak aktif.")
                    else -> Outcome.Rejected(errMsg)
                }
                403 -> Outcome.Rejected(errMsg)
                404, 422 -> Outcome.Rejected(errMsg)
                else -> Outcome.Retry(errMsg)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: IOException) {
            Outcome.Retry("Koneksi terganggu; menunggu sinkronisasi ulang.")
        } catch (error: Exception) {
            Outcome.Rejected(error.message ?: "Catatan gagal dikirim.")
        }
    }

    private sealed interface Outcome {
        data class Sent(val saved: CheckpointMemberNote) : Outcome
        data class Retry(val reason: String?) : Outcome
        data class Rejected(val reason: String) : Outcome
    }
}
