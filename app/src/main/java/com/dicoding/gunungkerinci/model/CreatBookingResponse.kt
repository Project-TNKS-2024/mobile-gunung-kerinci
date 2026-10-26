package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class CreateBookingResponse(
    val success: Boolean,
    val message: String,
    val data: BookingData?,
    val errors: Any?
)

data class BookingData (
    val id: String,
    @SerializedName("tanggal_masuk") val tanggalMasuk: String,
    @SerializedName("tanggal_keluar") val tanggalKeluar: String,
    @SerializedName("total_hari") val totalHari: Int,

    @SerializedName("total_pendaki_wni") val totalPendakiWni: Int,
    @SerializedName("total_pendaki_wna") val totalPendakiWna: Int,

    @SerializedName("total_pembayaran") val totalPembayaran: Int,

    @SerializedName("gate_masuk") val gateMasuk: BookingGate,
    @SerializedName("gate_keluar") val gateKeluar: BookingGate,

    val gktiket: BookingJenisTiket,
    val destinasi: BookingDestinasi
)

data class BookingDestinasi (
    val id: Int,
    val nama: String,
    val status: Int
)

data class BookingJenisTiket (
    val id: Int,
    val nama: String,
    @SerializedName("min_pendaki") val minPendaki: Int
)

data class BookingGate (
    val id: Int,
    val nama: String,
    @SerializedName("max_pendaki_hari") val maxPendakiHari: Int
)
