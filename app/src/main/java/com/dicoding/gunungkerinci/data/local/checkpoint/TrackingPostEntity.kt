package com.dicoding.gunungkerinci.data.local.checkpoint

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracking_posts")
data class TrackingPostEntity(
    @PrimaryKey val id: Int,
    @ColumnInfo(name = "id_gate") val gateId: Int,
    val nama: String,
    val urutan: Int,
    val latitude: Double,
    val longitude: Double,
    val altitude: Double?,
    @ColumnInfo(name = "radius_meter") val radiusMeter: Double,
    @ColumnInfo(name = "qr_code_value") val qrCodeValue: String?,
    val status: String,
    @ColumnInfo(name = "estimated_time_minutes") val estimatedTimeMinutes: Int? = null,
    @ColumnInfo(name = "temperature_c") val temperatureC: Double? = null,
    @ColumnInfo(name = "distance_to_summit_m") val distanceToSummitM: Int? = null,
    @ColumnInfo(name = "distance_to_next_m") val distanceToNextM: Int? = null,
    @ColumnInfo(name = "is_summit", defaultValue = "0") val isSummit: Boolean = false,
    @ColumnInfo(name = "estimated_descent_time_minutes") val estimatedDescentTimeMinutes: Int? = null,
    @ColumnInfo(name = "mountain_status") val mountainStatus: String? = null,
    @ColumnInfo(name = "map_image_url") val mapImageUrl: String? = null,
    @ColumnInfo(name = "water_source_status") val waterSourceStatus: String? = null,
    @ColumnInfo(name = "camping_status") val campingStatus: String? = null
)
