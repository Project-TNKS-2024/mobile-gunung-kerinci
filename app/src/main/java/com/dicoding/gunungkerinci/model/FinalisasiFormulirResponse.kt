package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class FinalisasiFormulirResponse(
    val success: Boolean,
    val message: String,
    val data: BookingFinalisasiData?,
    val errors: Any?
)

data class BookingFinalisasiData(
    val id: String,
    @SerializedName("id_user") val userId: Int,
    @SerializedName("id_tiket") val tiketId: Int,
    @SerializedName("total_hari") val totalHari: Int,
    @SerializedName("total_pendaki_wni") val totalPendakiWni: Int,
    @SerializedName("total_pendaki_wna") val totalPendakiWna: Int
)