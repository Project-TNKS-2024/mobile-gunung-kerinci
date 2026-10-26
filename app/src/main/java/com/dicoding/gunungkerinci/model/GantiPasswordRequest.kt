package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class GantiPasswordRequest(

    @SerializedName("password_baru")
    val passwordBaru: String,

    @SerializedName("password_baru_confirmation")
    val passwordBaruConfirmation : String
)