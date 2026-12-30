
package com.dicoding.gunungkerinci.Homepage.Pemberitahuan

data class PemberitahuanItem(
    val id: String,
    val judul: String,
    val deskripsi: String,
    val waktu: String,
    var isBlue: Boolean,
    val bookingId: String? = null,
    val notificationType: String? = null,
    val reason: String? = null
)