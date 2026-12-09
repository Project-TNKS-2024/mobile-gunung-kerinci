package com.dicoding.gunungkerinci.data.local.disaster

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

// Laporan dan lampiran lokal yang status pengirimannya disimpan di Room.
@Entity(tableName = "pending_disaster_reports")
data class PendingDisasterReportEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "owner_key") val ownerKey: String,
    @ColumnInfo(name = "potensi_bencana") val potensiBencana: String,
    val deskripsi: String,
    val lokasi: String,
    val latitude: Double,
    val longitude: Double,
    @ColumnInfo(name = "location_recorded_at") val locationRecordedAt: Long,
    val accuracy: Float?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "attachment_path") val attachmentPath: String?,
    @ColumnInfo(name = "attachment_mime") val attachmentMime: String?,
    @ColumnInfo(name = "sync_status") val syncStatus: String = "PENDING",
    @ColumnInfo(name = "rejection_reason") val rejectionReason: String? = null
)
