package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class FinalisasiFormulirRequest(
    @SerializedName("id_booking") val bookingId: String,
    @SerializedName("ketua_pendaki_id") val ketuaPendakiId: String? = null,
    val action: String,
    val barangWajib: Boolean,
    val formulir: List<FormulirItem>,
    @SerializedName("barang_bawaan") val barangBawaan: List<BarangBawaan>
)