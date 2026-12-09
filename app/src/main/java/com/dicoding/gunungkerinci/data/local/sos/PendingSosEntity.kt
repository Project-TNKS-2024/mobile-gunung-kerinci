package com.dicoding.gunungkerinci.data.local.sos

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey
import com.dicoding.gunungkerinci.data.local.sync.SyncStatus

/** Catatan SOS lokal beserta status pengirimannya ke server. */
@Entity(tableName = "pending_sos")
data class PendingSosEntity(
    @PrimaryKey val id: String,
    val latitude: Double,
    val longitude: Double,
    val severity: String,
    val message: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "sync_status") val syncStatus: String = SyncStatus.PENDING.name,
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
    @ColumnInfo(name = "owner_key", defaultValue = "''") val ownerKey: String = "",
    @ColumnInfo(name = "rejection_reason") val rejectionReason: String? = null
)
