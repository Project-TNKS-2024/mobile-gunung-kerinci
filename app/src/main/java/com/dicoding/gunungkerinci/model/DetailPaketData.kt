package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class DetailPaketData(
    val id: Int,
    @SerializedName("id_destinasi")
    val idDestinasi: Int,
    val nama: String,
    @SerializedName("min_pendaki")
    val minPendaki: Int,
    val penugasan: String?,
    val keterangan: String?,
    val destinasi: DestinasiDetailData?,
    @SerializedName("tiket_pendaki")
    val tiketPendaki: List<TiketPendaki>?
)