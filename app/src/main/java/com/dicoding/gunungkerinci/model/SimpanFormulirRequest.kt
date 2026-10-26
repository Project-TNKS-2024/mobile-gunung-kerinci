package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class SimpanFormulirRequest(
    @SerializedName("id_booking") val bookingId: String,
    val action: String,
    val formulir: List<FormulirItem>,
    @SerializedName("barang_bawaan") val barangBawaan: List<BarangBawaan>
)

data class FormulirItem(
    @SerializedName("id_pendaki") val pendakiId: String,
    @SerializedName("kode_bio") val kodeBio: String,
    @SerializedName("no_hp_darurat") val noHpDarurat: String
)

data class BarangBawaan(
    @SerializedName("nama_barang") val namaBarang: String,
    val jumlah: Int
)