package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class PaketTiketResponse(
    val success: Boolean,
    val message: String,
    val data: PaketData
)

data class PaketData(
    val destinasi: DestinasiPaket,
    val paket: List<PaketTiket>
)

data class DestinasiPaket(
    val id: Int,
    val nama: String
)

data class PaketTiket(
    val id: Int,
    val nama: String,
    val keterangan: String,
    @SerializedName("min_pendaki") val minPendaki: Int,
    @SerializedName("max_pendaki") val maxPendaki: Int,
    @SerializedName("tiket_pendaki") val tiketPendaki: List<TiketPendaki>
)

data class TiketPendaki(
    val id: Int,
    @SerializedName("id_paket_tiket") val paketTiketId: Int,
    @SerializedName("kategori_pendaki") val kategoriPendaki: String,
    @SerializedName("harga_masuk_wk") val hargaMasukWk: Int,
    @SerializedName("harga_masuk_wd") val hargaMasukWd: Int,
    @SerializedName("harga_kemah") val hargaKemah: Int,
    @SerializedName("harga_traking") val hargaTraking: Int,
    @SerializedName("harga_ansuransi") val hargaAnsuransi: Int,
    @SerializedName("masa_ansuransi") val masaAnsuransi: Int
)