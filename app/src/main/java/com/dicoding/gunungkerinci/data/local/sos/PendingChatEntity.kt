package com.dicoding.gunungkerinci.data.local.sos

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.PrimaryKey
import com.dicoding.gunungkerinci.data.local.sync.SyncStatus

/**
 * Pesan chat darurat yang menunggu dikirim.
 * Membutuhkan ID sesi SOS; saat offline status aktif terakhir dapat berasal dari cache.
 */
@Entity(tableName = "pending_sos_chats")
data class PendingChatEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "id_sos") val sosId: Int,
    val type: String,          // "text" | "image"
    val content: String?,      // teks, atau caption gambar
    @ColumnInfo(name = "image_path") val imagePath: String?,    // path file internal (wajib utk type = "image")
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "sync_status") val syncStatus: String = SyncStatus.PENDING.name,
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
    @ColumnInfo(name = "owner_key", defaultValue = "''") val ownerKey: String = "",
    @ColumnInfo(name = "rejection_reason") val rejectionReason: String? = null
)
