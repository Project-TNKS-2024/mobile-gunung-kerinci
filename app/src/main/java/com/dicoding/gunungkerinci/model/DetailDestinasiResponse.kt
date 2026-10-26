package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class DetailDestinasiResponse (
    val success: Boolean,
    val message: String,
    val data: Destinasi,
    val errors: Any?
)

data class DestinasiDetail(
    val id: Int,
    val nama: String,
    val detail: String?,
    val lokasi: String?,
    @SerializedName("status_label") val statusLabel: String?,
    @SerializedName("status_gunung_label") val statusGunungLabel: String?,
    @SerializedName("gambar_destinasi") val gambarDestinasi: List<GambarDestinasi>?
)