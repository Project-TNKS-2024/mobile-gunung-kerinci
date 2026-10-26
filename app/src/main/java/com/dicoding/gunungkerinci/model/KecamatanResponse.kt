package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class KecamatanResponse(
    val success: Boolean,
    val data: Map<String, Kecamatan>
)

data class Kecamatan(
    val id: Int,
    val name: String,
    @SerializedName("kabupaten_id") val kabupatenId: Int
)