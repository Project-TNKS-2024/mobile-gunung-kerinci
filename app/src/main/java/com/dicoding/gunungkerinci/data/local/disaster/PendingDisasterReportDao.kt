package com.dicoding.gunungkerinci.data.local.disaster

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

// Akses laporan lokal, pemilik, dan status sinkronisasinya.
@Dao
interface PendingDisasterReportDao {
    @Insert
    suspend fun insert(report: PendingDisasterReportEntity)

    @Query("UPDATE pending_disaster_reports SET owner_key = :owner WHERE owner_key = :tokenOwner")
    suspend fun bindOwner(tokenOwner: String, owner: String)

    @Query("SELECT * FROM pending_disaster_reports WHERE owner_key IN (:owners) ORDER BY created_at DESC LIMIT 20")
    fun observeReports(owners: List<String>): Flow<List<PendingDisasterReportEntity>>

    @Query("SELECT * FROM pending_disaster_reports WHERE owner_key IN (:owners) AND sync_status IN ('PENDING', 'FAILED') ORDER BY created_at ASC")
    suspend fun pending(owners: List<String>): List<PendingDisasterReportEntity>

    @Query("UPDATE pending_disaster_reports SET sync_status = 'PENDING' WHERE owner_key IN (:owners) AND sync_status = 'SYNCING'")
    suspend fun resetInterrupted(owners: List<String>)

    @Query("UPDATE pending_disaster_reports SET sync_status = :status, rejection_reason = :reason WHERE id = :id AND owner_key = :owner")
    suspend fun setStatus(id: String, owner: String, status: String, reason: String? = null)
}
