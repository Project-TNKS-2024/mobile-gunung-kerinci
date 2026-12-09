package com.dicoding.gunungkerinci.data.local.checkpoint

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.dicoding.gunungkerinci.data.local.sync.SyncStatus
import com.dicoding.gunungkerinci.model.TrackingPhase

@Entity(tableName = "checkpoint_logs")
data class CheckpointLogEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "server_id") val serverId: Int?,
    @ColumnInfo(name = "id_booking") val bookingId: String,
    @ColumnInfo(name = "id_pendaki") val pendakiId: String,
    @ColumnInfo(name = "id_post") val postId: Int,
    /** Fase kunjungan "naik"/"turun". Log lama migrasi ke "naik". */
    val phase: String = TrackingPhase.NAIK.serialized,
    /** Identitas kejadian untuk retry idempoten; dibuat sekali dan tidak diubah. */
    @ColumnInfo(name = "id_client_event") val clientEventId: String? = null,
    /** Penanda puncak jalur — dipakai worker untuk dependensi summit→turun. */
    @ColumnInfo(name = "is_summit", defaultValue = "0") val isSummit: Boolean = false,
    val method: String,
    val latitude: Double?,
    val longitude: Double?,
    val altitude: Double? = null,
    val accuracy: Double? = null,
    /** Persen baterai saat check-in (0..100) — dikirim sebagai battery_level. */
    @ColumnInfo(name = "battery_level") val batteryLevel: Int? = null,
    @ColumnInfo(name = "checked_at") val checkedAt: Long,
    @ColumnInfo(name = "sync_status") val syncStatus: String = SyncStatus.PENDING.name,
    @ColumnInfo(name = "retry_count") val retryCount: Int = 0,
    @ColumnInfo(name = "location_recorded_at") val locationRecordedAt: Long? = null,
    @ColumnInfo(name = "qr_code_value") val qrCodeValue: String? = null
)

/**
 * Kunci utama lokal satu kunjungan: booking + pendaki + pos + fase.
 * Fase di akhir agar migrasi lama cukup menambahkan "_naik" tanpa parsing UUID.
 */
internal fun checkpointId(bookingId: String, pendakiId: String, postId: Int, phase: String): String =
    "${bookingId}_${pendakiId}_${postId}_$phase"
