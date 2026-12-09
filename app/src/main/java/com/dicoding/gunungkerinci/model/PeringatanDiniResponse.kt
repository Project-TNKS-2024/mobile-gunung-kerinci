package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

/** Respons GET /api/emergency/active (peringatan dini bahaya untuk pendaki aktif). */
// membungkus respons API
data class PeringatanDiniResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: List<PeringatanDiniDto>?,
    @SerializedName("errors") val errors: Any?
)

// data dari API
data class PeringatanDiniDto(
    @SerializedName("id") val id: Int,
    @SerializedName("type") val type: String?,
    @SerializedName("title") val title: String?,
    @SerializedName("description") val description: String?,
    @SerializedName("latitude") val latitude: Double?,
    @SerializedName("longitude") val longitude: Double?,
    @SerializedName("severity") val severity: String?,
    @SerializedName("created_at") val createdAt: String?
)
