package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class CreateBookingRequest(
    @SerializedName("date_start") val dateStart: String,
    @SerializedName("date_end") val dateEnd: String,
    val wni: Int,
    val wna: Int,
    @SerializedName("jenis_tiket") val jenisTiket: Int,
    @SerializedName("gerbang_masuk") val gerbangMasuk: Int,
    @SerializedName("gerbang_keluar") val gerbangKeluar: Int
)