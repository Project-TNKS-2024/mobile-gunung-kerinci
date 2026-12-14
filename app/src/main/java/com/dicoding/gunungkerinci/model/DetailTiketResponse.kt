package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class DetailTiketResponse (
    val success: Boolean,
    val message: String,
    val data: DetailTiketData,
    val errors: Any?
)

data class DetailTiketData(
    val paket: DetailPaketData,
    val destinasi: DestinasiDetailData,
    val tiket: List<TiketPendaki>,
    @SerializedName("booking_bulanan")
    val bookingBulanan: List<BookingBulanan>,
    val events: List<EventTiket>
)

data class BookingBulanan(
    val tanggal: String,
    @SerializedName("id_gate")
    val idGate: Int,
    @SerializedName("gate_masuk")
    val gateMasuk: GateKuota,
    @SerializedName("jumlah_pendaki")
    val jumlahPendaki: Int
)

data class GateKuota(
    val id: Int,
    val nama: String,
    val status: Int,
    @SerializedName("id_destinasi")
    val idDestinasi: Int,
    @SerializedName("max_pendaki_hari")
    val maxPendakiHari: Int,
    @SerializedName("min_pendaki_booking")
    val minPendakiBooking: Int,
    val lokasi: String?,
    @SerializedName("lokasi_maps")
    val lokasiMaps: String?,
    val detail: String?
)