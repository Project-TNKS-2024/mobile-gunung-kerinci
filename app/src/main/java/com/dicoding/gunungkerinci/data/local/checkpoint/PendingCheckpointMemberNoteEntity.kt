package com.dicoding.gunungkerinci.data.local.checkpoint

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.dicoding.gunungkerinci.data.local.sync.SyncStatus

/**
 * Antrean lokal catatan anggota per pos + fase (1 baris per booking + pendaki + pos + fase).
 * Edit berulang menimpa baris yang sama sambil menaikkan [revision] agar sinkronisasi
 * selalu mengirim teks terbaru tanpa kehilangan perubahan saat worker berjalan.
 */
@Entity(tableName = "pending_checkpoint_member_notes")
data class PendingCheckpointMemberNoteEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "owner_key") val ownerKey: String,
    @ColumnInfo(name = "id_booking") val bookingId: String,
    @ColumnInfo(name = "id_pendaki") val pendakiId: String,
    @ColumnInfo(name = "id_post") val postId: Int,
    val phase: String,
    val note: String,
    @ColumnInfo(name = "base_version") val baseVersion: Int = 0,
    @ColumnInfo(name = "id_client_event") val clientEventId: String,
    val revision: Long = 1L,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "sync_status") val syncStatus: String = SyncStatus.PENDING.name,
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
    @ColumnInfo(name = "rejection_reason") val rejectionReason: String? = null
) {
    val visitMemberKey: String get() = "$phase:$postId:$pendakiId"
}
