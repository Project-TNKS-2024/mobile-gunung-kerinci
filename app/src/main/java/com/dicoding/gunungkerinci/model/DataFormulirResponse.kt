package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class DataFormulirResponse(
    val success: Boolean,
    val message: String,
    val data: DataFormulirData
)

data class DataFormulirData(
    val booking: BookingFormulir
)

data class BookingFormulir(
    val id: String,
    val destinasi: DestinasiFormulir,
    val pendakis: List<PendakiFormulir> = emptyList()
)

data class DestinasiFormulir(
    val id: Int,
    val nama: String,
    val sop: String
)

data class PendakiFormulir(
    val id: String,
    @SerializedName("booking_id") val bookingId: String,
    @SerializedName("id_bio") val bioId: String,
    val usia: Int,
    val biodata: BiodataPendakiFormulir,
    val tagihan: Int? = null
)

data class BiodataPendakiFormulir(
    val id: String,
    @SerializedName("first_name") val firstName: String?,
    @SerializedName("last_name") val lastName: String?,
    @SerializedName("no_hp") val noHp: String?,
    @SerializedName("no_hp_darurat") val noHpDarurat: String?,
    @SerializedName("tanggal_lahir") val tanggalLahir: String?,
    val dataNegara: NegaraPendakiFormulir?
)

data class NegaraPendakiFormulir(
    val name: String?,
    val flag: String?,
    val code: String?,
    @SerializedName("dial_code") val dialCode: String?
)