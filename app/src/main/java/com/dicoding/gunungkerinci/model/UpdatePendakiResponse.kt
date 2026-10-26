package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class UpdatePendakiResponse(
    val success: Boolean,
    val message: String,
    val data: BookingUpdateData
)

data class BookingUpdateData(
    val id: String,
    @SerializedName("id_user") val userId: Int,
    @SerializedName("id_tiket") val tiketId: Int,
    @SerializedName("tanggal_masuk") val tanggalMasuk: String,
    @SerializedName("tanggal_keluar") val tanggalKeluar: String,
    @SerializedName("total_hari") val totalHari: Int,
    @SerializedName("total_pendaki_wni") val totalPendakiWni: Int,
    @SerializedName("total_pendaki_wna") val totalPendakiWna: Int
)