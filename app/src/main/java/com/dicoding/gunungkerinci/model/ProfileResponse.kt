package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class ProfileResponse (
    val data: ProfileData
)

data class ProfileData(
    val id: String,
    val email: String?,
    @SerializedName("first_name") val firstName: String?,
    @SerializedName("last_name") val lastName: String?,
    val kenegaraan: String?,
    @SerializedName("no_hp") val noHp: String?,
    @SerializedName("jenis_kelamin") val jenisKelamin: String?,
    @SerializedName("tanggal_lahir") val tanggalLahir: String?,
    val nik: String?,
    @SerializedName("lampiran_identitas") val lampiranIdentitas: String?,
    val provinsi: String?,
    val kabupaten: String?,
    val kec: String?,
    val dataNegara: DataNegara?,
    val dataProvinsi: DataProvinsi?,
    val dataKabupaten: DataKabupaten?,
    val dataKecamatan: DataKecamatan?
)

data class DataNegara(val name: String?, val flag: String?, val code: String?, @SerializedName("dial_code") val dialCode: String?)
data class DataProvinsi(val id: Int?, val name: String?)
data class DataKabupaten(val id: Int?, val name: String?)
data class DataKecamatan(val id: Int?, val name: String?)
