package com.dicoding.gunungkerinci.data.local.sos

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

// Akses antrean chat berdasarkan pemilik dan ID sesi SOS.
@Dao
interface PendingChatDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(chat: PendingChatEntity)

    @Query("SELECT * FROM pending_sos_chats WHERE owner_key = :ownerKey AND owner_key != '' AND sync_status IN (:pending, :failed) ORDER BY created_at ASC")
    suspend fun getPendingSync(ownerKey: String, pending: String = "PENDING", failed: String = "FAILED"): List<PendingChatEntity>

    @Query("SELECT * FROM pending_sos_chats WHERE id_sos = :sosId AND owner_key = :ownerKey AND owner_key != '' AND sync_status IN ('PENDING','FAILED','REJECTED') ORDER BY created_at ASC")
    suspend fun getPendingForSos(sosId: Int, ownerKey: String): List<PendingChatEntity>

    @Query("SELECT * FROM pending_sos_chats WHERE id_sos = :sosId AND owner_key = :ownerKey AND owner_key != '' AND sync_status IN ('PENDING','FAILED','REJECTED') ORDER BY created_at ASC")
    fun observePendingForSos(sosId: Int, ownerKey: String): Flow<List<PendingChatEntity>>

    @Query("UPDATE pending_sos_chats SET retry_count = retry_count + 1, sync_status = 'FAILED' WHERE id = :id AND owner_key = :ownerKey")
    suspend fun markFailed(id: String, ownerKey: String)

    @Query("UPDATE pending_sos_chats SET sync_status = 'REJECTED', rejection_reason = :reason WHERE id = :id AND owner_key = :ownerKey")
    suspend fun markRejected(id: String, ownerKey: String, reason: String)

    @Query("DELETE FROM pending_sos_chats WHERE id = :id AND owner_key = :ownerKey")
    suspend fun delete(id: String, ownerKey: String)
}
