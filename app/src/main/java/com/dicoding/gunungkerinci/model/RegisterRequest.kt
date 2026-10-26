package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class RegisterRequest (
    val email: String,
    val password: String,
    @SerializedName("password_confirmation") val passwordConfirmation: String
)