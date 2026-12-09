package com.dicoding.gunungkerinci.data.local.sos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

// Akses dan ubah status antrean SOS milik akun tertentu.
@Dao
interface PendingSosDao {
    @Query("SELECT * FROM pending_sos WHERE owner_key = :ownerKey AND owner_key != '' ORDER BY created_at DESC LIMIT 1")
    fun observeLatest(ownerKey: String): kotlinx.coroutines.flow.Flow<PendingSosEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(sos: PendingSosEntity)

    @Query("SELECT * FROM pending_sos WHERE owner_key = :ownerKey AND owner_key != '' AND sync_status IN (:pending, :failed) ORDER BY created_at ASC")
    suspend fun getPendingSync(ownerKey: String, pending: String = "PENDING", failed: String = "FAILED"): List<PendingSosEntity>

    @Query("UPDATE pending_sos SET sync_status = :status WHERE id = :id AND owner_key = :ownerKey")
    suspend fun updateStatus(id: String, ownerKey: String, status: String)

    @Query("UPDATE pending_sos SET sync_status = 'SENT' WHERE id = :id AND owner_key = :ownerKey")
    suspend fun markSent(id: String, ownerKey: String)

    @Query("DELETE FROM pending_sos WHERE sync_status = 'SENT' AND owner_key = :ownerKey")
    suspend fun deleteSent(ownerKey: String)

    @Query("UPDATE pending_sos SET sync_status = :status, retry_count = retry_count + 1, rejection_reason = :reason WHERE id = :id AND owner_key = :ownerKey")
    suspend fun markFailed(id: String, ownerKey: String, status: String = "FAILED", reason: String? = null)

    @Query("UPDATE pending_sos SET sync_status = 'REJECTED', rejection_reason = :reason WHERE id = :id AND owner_key = :ownerKey")
    suspend fun markPermanentFailure(id: String, ownerKey: String, reason: String)

    @Query("UPDATE pending_sos SET sync_status = 'PENDING' WHERE sync_status = 'SYNCING' AND owner_key = :ownerKey")
    suspend fun resetStuckSyncing(ownerKey: String)
}
