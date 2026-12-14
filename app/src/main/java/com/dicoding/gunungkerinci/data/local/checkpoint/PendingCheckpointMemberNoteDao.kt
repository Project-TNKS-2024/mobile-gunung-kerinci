package com.dicoding.gunungkerinci.data.local.checkpoint

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingCheckpointMemberNoteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: PendingCheckpointMemberNoteEntity)

    @Query("SELECT * FROM pending_checkpoint_member_notes WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PendingCheckpointMemberNoteEntity?

    @Query("SELECT * FROM pending_checkpoint_member_notes WHERE id_booking = :bookingId AND owner_key IN (:owners) ORDER BY updated_at ASC")
    fun observeByBooking(bookingId: String, owners: List<String>): Flow<List<PendingCheckpointMemberNoteEntity>>

    @Query("SELECT * FROM pending_checkpoint_member_notes WHERE id_booking = :bookingId AND owner_key IN (:owners) ORDER BY updated_at ASC")
    suspend fun getByBooking(bookingId: String, owners: List<String>): List<PendingCheckpointMemberNoteEntity>

    @Query("SELECT * FROM pending_checkpoint_member_notes WHERE owner_key IN (:owners) AND sync_status IN ('PENDING', 'FAILED') ORDER BY updated_at ASC")
    suspend fun getPendingSync(owners: List<String>): List<PendingCheckpointMemberNoteEntity>

    @Query("UPDATE pending_checkpoint_member_notes SET owner_key = :ownerKey WHERE owner_key = :tokenOwner")
    suspend fun bindOwner(tokenOwner: String, ownerKey: String)

    @Query("UPDATE pending_checkpoint_member_notes SET sync_status = 'PENDING' WHERE sync_status = 'SYNCING'")
    suspend fun resetStuckSyncing()

    @Query("UPDATE pending_checkpoint_member_notes SET sync_status = 'PENDING', retry_count = 0 WHERE id_booking = :bookingId AND owner_key IN (:owners) AND sync_status = 'FAILED' AND retry_count < 99")
    suspend fun resetRetriableFailures(bookingId: String, owners: List<String>): Int

    @Query("UPDATE pending_checkpoint_member_notes SET sync_status = 'SYNCING' WHERE id = :id AND revision = :revision")
    suspend fun markSyncing(id: String, revision: Long): Int

    /** Hapus antrean hanya jika belum ada edit baru (compare-and-swap pada [revision]). */
    @Query("DELETE FROM pending_checkpoint_member_notes WHERE id = :id AND revision = :revision")
    suspend fun deleteIfRevision(id: String, revision: Long): Int

    /** Majukan base_version saat revisi sebelumnya berhasil terkirim di tengah edit baru. */
    @Query("UPDATE pending_checkpoint_member_notes SET base_version = :newBaseVersion WHERE id = :id AND base_version < :newBaseVersion")
    suspend fun advanceBaseVersionIfNewer(id: String, newBaseVersion: Int): Int

    @Query("UPDATE pending_checkpoint_member_notes SET sync_status = 'FAILED', retry_count = retry_count + 1, rejection_reason = :reason WHERE id = :id AND revision = :revision")
    suspend fun markFailedIfRevision(id: String, revision: Long, reason: String?): Int

    @Query("UPDATE pending_checkpoint_member_notes SET sync_status = 'REJECTED', retry_count = 99, rejection_reason = :reason WHERE id = :id AND revision = :revision")
    suspend fun markRejectedIfRevision(id: String, revision: Long, reason: String?): Int

    @Query("DELETE FROM pending_checkpoint_member_notes WHERE id = :id")
    suspend fun deleteById(id: String)
}
