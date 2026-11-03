package com.dicoding.gunungkerinci.data.local.checkpoint

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CheckpointLogDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(log: CheckpointLogEntity)

    @Query("SELECT * FROM checkpoint_logs WHERE sync_status IN (:pending, :failed) ORDER BY checked_at ASC")
    suspend fun getPendingSync(
        pending: String = "PENDING",
        failed: String = "FAILED"
    ): List<CheckpointLogEntity>

    @Query("SELECT * FROM checkpoint_logs WHERE id_booking = :bookingId ORDER BY checked_at DESC LIMIT 1")
    suspend fun getLastCheckpoint(bookingId: String): CheckpointLogEntity?

    @Query("SELECT COUNT(*) FROM checkpoint_logs WHERE id_booking = :bookingId AND id_pendaki = :pendakiId AND id_post = :postId AND phase = :phase AND sync_status != 'REJECTED' AND retry_count < 99")
    suspend fun countExistingCheckIn(bookingId: String, pendakiId: String, postId: Int, phase: String): Int

    /**
     * Ambil ID log di server untuk satu pos + fase + pendaki.
     * `serverId` diisi saat kirim berhasil, dan dipakai untuk membatalkan kehadiran.
     */
    @Query("SELECT server_id FROM checkpoint_logs WHERE id_booking = :bookingId AND id_pendaki = :pendakiId AND id_post = :postId AND phase = :phase AND server_id IS NOT NULL ORDER BY checked_at DESC LIMIT 1")
    suspend fun getServerId(bookingId: String, pendakiId: String, postId: Int, phase: String): Int?

    /** Ambil satu catatan lokal — dipakai memeriksa status sebelum membatalkan kehadiran. */
    @Query("SELECT * FROM checkpoint_logs WHERE id_booking = :bookingId AND id_pendaki = :pendakiId AND id_post = :postId AND phase = :phase ORDER BY checked_at DESC LIMIT 1")
    suspend fun getLog(bookingId: String, pendakiId: String, postId: Int, phase: String): CheckpointLogEntity?

    /** Semua catatan lokal satu booking — dipakai overlay "menunggu kirim" di daftar anggota. */
    @Query("SELECT * FROM checkpoint_logs WHERE id_booking = :bookingId")
    suspend fun getByBooking(bookingId: String): List<CheckpointLogEntity>

    @Query("SELECT * FROM checkpoint_logs WHERE id_booking = :bookingId ORDER BY id")
    fun observeByBooking(bookingId: String): Flow<List<CheckpointLogEntity>>

    @Query("DELETE FROM checkpoint_logs WHERE id_booking = :bookingId AND id_pendaki = :pendakiId AND sync_status = 'SENT' AND (server_id IS NULL OR server_id NOT IN (:serverIds))")
    suspend fun removeStaleServerLogs(bookingId: String, pendakiId: String, serverIds: List<Int>)

    /** Hapus catatan lokal satu pos + fase setelah kehadirannya dibatalkan di server. */
    @Query("DELETE FROM checkpoint_logs WHERE id_booking = :bookingId AND id_pendaki = :pendakiId AND id_post = :postId AND phase = :phase")
    suspend fun deleteCheckIn(bookingId: String, pendakiId: String, postId: Int, phase: String)

    @Query("UPDATE checkpoint_logs SET sync_status = :status WHERE id = :id")
    suspend fun updateStatus(id: String, status: String)

    @Query("UPDATE checkpoint_logs SET id_client_event = :clientEventId WHERE id = :id")
    suspend fun setClientEventId(id: String, clientEventId: String)

    @Query("UPDATE checkpoint_logs SET sync_status = :status, server_id = :serverId WHERE id = :id")
    suspend fun markSent(id: String, serverId: Int?, status: String = "SENT")

    @Query("UPDATE checkpoint_logs SET sync_status = :status, retry_count = retry_count + 1 WHERE id = :id")
    suspend fun markFailed(id: String, status: String = "FAILED")

    @Query("UPDATE checkpoint_logs SET sync_status = 'REJECTED', retry_count = 99 WHERE id = :id")
    suspend fun markPermanentFailure(id: String)

    /**
     * Reset baris yang tertinggal di status SYNCING (worker mati di tengah kirim)
     * kembali ke PENDING agar ikut dikirim ulang.
     */
    @Query("UPDATE checkpoint_logs SET sync_status = 'PENDING' WHERE sync_status = 'SYNCING'")
    suspend fun resetStuckSyncing()

    /**
     * Buka percobaan baru untuk catatan yang sudah menyerah karena habis percobaan.
     */
    @Query("UPDATE checkpoint_logs SET sync_status = 'PENDING', retry_count = 0 WHERE id_booking = :bookingId AND sync_status = 'FAILED' AND retry_count < 99")
    suspend fun resetRetriableFailures(bookingId: String): Int

    /** Catatan naik di satu pos (semua fase) — dipakai cek dependensi summit. */
    @Query("SELECT * FROM checkpoint_logs WHERE id_booking = :bookingId AND id_pendaki = :pendakiId AND phase = 'naik' ORDER BY checked_at ASC")
    suspend fun getAscentLogs(bookingId: String, pendakiId: String): List<CheckpointLogEntity>

    /** Apakah pendaki sudah punya log naik puncak (server terkirim) untuk booking ini. */
    @Query("SELECT COUNT(*) FROM checkpoint_logs WHERE id_booking = :bookingId AND id_pendaki = :pendakiId AND is_summit = 1 AND phase = 'naik' AND sync_status = 'SENT'")
    suspend fun countSentSummit(bookingId: String, pendakiId: String): Int
}
