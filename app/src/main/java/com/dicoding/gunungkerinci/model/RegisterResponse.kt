package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class RegisterResponse (
    val success: Boolean,
    val message: String,
    val data: RegisterData?,
    val errors: Map<String, List<String>>?
)

data class RegisterData(
    val user: User,
    val token: String
)

data class User(
    val id: Int,
    val email: String,
    @SerializedName("gauth_type") val gauthType: String,
    @SerializedName("created_at") val createdAt: String,
    @SerializedName("updated_at") val updatedAt: String
)