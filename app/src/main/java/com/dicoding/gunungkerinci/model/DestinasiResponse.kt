package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class DestinasiResponse(
    val success: Boolean,
    val message: String,
    val data: List<Destinasi>,
    val errors: Any?
)

data class Destinasi(
    val id: Int,
    val nama: String,
    val status: Int,
    @SerializedName("status_gunung") val statusGunung: Int,
    val kategori: String,
    val lokasi: String,
    val detail: String,
    val sop: String,
    @SerializedName("status_label") val statusLabel: String,
    @SerializedName("status_gunung_label") val statusGunungLabel: String,
    @SerializedName("gambar_destinasi") val gambarDestinasi: List<GambarDestinasi>,
    val gates: List<Gate>
)

data class GambarDestinasi(
    val id: Int,
    val src: String,
    val nama: String,
    val detail: String,
    @SerializedName("id_destinasi") val destinasiId: Int
)

data class Gate(
    val id: Int,
    val nama: String,
    val status: Int,
    @SerializedName("id_destinasi") val destinasiId: Int,
    @SerializedName("max_pendaki_hari") val maxPendakiHari: Int,
    @SerializedName("min_pendaki_booking") val minPendakiBooking: Int,
    val lokasi: String,
    @SerializedName("lokasi_maps") val lokasiMaps: String?,
    val detail: String?,
    val qris: String
)