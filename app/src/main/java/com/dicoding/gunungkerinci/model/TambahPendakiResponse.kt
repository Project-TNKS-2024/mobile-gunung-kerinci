package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class TambahPendakiResponse (
    val success: Boolean,
    val message: String,
    val data: PendakiTambahData?
)

data class PendakiTambahData(
    val id: String,
    @SerializedName("booking_id") val bookingId: String,
    val tagihan: Int,
    @SerializedName("id_bio") val bioId: String,
    val usia: Int,
    @SerializedName("lampiran_surat_izin_ortu") val lampiranSuratIzinOrtu: String?
)