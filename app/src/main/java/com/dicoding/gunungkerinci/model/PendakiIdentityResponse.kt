package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class PendakiIdentityResponse (
    val success: Boolean,
    val message: String,
    val data: PendakiIdentityData?
)

data class PendakiIdentityData (
    @SerializedName("id_user") val userId: Int?,
    @SerializedName("id_bio") val bioId: String?,
    @SerializedName("status_verifikasi") val statusVerifikasi: String?,
    @SerializedName("verified_at") val verifiedAt: String?,
    @SerializedName("pendaki_ids") val pendakiIds: List<String>?
)