package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class TrackingPost(
    @SerializedName("id") val id: Int,
    @SerializedName("nama") val nama: String,
    @SerializedName("urutan") val urutan: Int,
    @SerializedName("latitude") val latitude: String,
    @SerializedName("longitude") val longitude: String,
    @SerializedName("altitude") val altitude: Int? = null,
    @SerializedName("radius_meter") val radiusMeter: Int? = null,
    /** Durasi dari pos INI ke pos berikutnya, bukan durasi menuju pos ini. */
    @SerializedName("estimated_time_minutes") val estimatedTimeMinutes: Int? = null,
    @SerializedName("temperature_c") val temperatureC: Double? = null,
    @SerializedName("distance_to_summit_m") val distanceToSummitM: Int? = null,
    @SerializedName("distance_to_next_m") val distanceToNextM: Int? = null,
    /** Penanda puncak jalur. */
    @SerializedName("is_summit") val isSummit: Boolean = false,
    /** Durasi turun dari pos INI ke pos berurutan tepat sebelumnya. */
    @SerializedName("estimated_descent_time_minutes") val estimatedDescentTimeMinutes: Int? = null,
    /** Kondisi gunung dari status destinasi, disamakan untuk semua pos. */
    @SerializedName("mountain_status") val mountainStatus: String? = null,
    @SerializedName("map_image_url") val mapImageUrl: String? = null,
    @SerializedName("water_source_status") val waterSourceStatus: String? = null,
    @SerializedName("camping_status") val campingStatus: String? = null,
    @SerializedName("map_image_url_turun") val mapImageUrlTurun: String? = null,
    @SerializedName("qr_code_value") val qrCodeValue: String? = null
)

typealias TrackingPostResponse = BaseResponse<List<TrackingPost>>
