package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class KabupatenResponse(
    val success: Boolean,
    val data: Map<String, Kabupaten>
)

data class Kabupaten(
    val id: Int,
    val name: String,
    val type: String,
    @SerializedName("provinsi_id") val provinsiId: Int
)