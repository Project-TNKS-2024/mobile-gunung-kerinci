package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class DestinasiDetailData(
    val id: Int,
    val nama: String,
    val status: Int,

    @SerializedName("statusGunung")
    val statusGunung: Int,

    val kategori: String?,
    val lokasi: String?,
    val detail: String?,
    val sop: String?,

    val gates: List<GateKuota>?
)