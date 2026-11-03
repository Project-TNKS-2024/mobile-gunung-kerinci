package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class ManualCheckInRequest(
    @SerializedName("post_id") val postId: Int,
    @SerializedName("latitude") val latitude: Double,
    @SerializedName("longitude") val longitude: Double,
    @SerializedName("phase") val phase: String? = null,
    @SerializedName("id_client_event") val clientEventId: String? = null,
    @SerializedName("recorded_at") val recordedAt: String? = null,
    @SerializedName("pendaki_id") val pendakiId: String? = null,
    @SerializedName("altitude") val altitude: Double? = null,
    @SerializedName("accuracy") val accuracy: Double? = null,
    @SerializedName("battery_level") val batteryLevel: Int? = null,
    @SerializedName("position_recorded_at") val positionRecordedAt: String? = null
)
