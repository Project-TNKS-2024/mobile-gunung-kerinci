package com.dicoding.gunungkerinci.ui.panic_button

/**
 * Validasi pemicu SOS.
 * @param wajibPesan true untuk jalur kirim pesan darurat.
 */
internal object SosTriggerValidator {

    private const val MAX_MESSAGE = 1000
    private val LATITUDE_RANGE = -90.0..90.0
    private val LONGITUDE_RANGE = -180.0..180.0
    private val SEVERITIES = setOf("low", "medium", "high")

    private const val ERROR_INVALID_LOCATION = "Lokasi GPS tidak valid"
    private const val ERROR_INVALID_SEVERITY = "Tingkat SOS tidak valid"
    private const val ERROR_INVALID_MESSAGE = "Pesan darurat tidak valid"

    // Kembalikan pesan kesalahan untuk input tidak valid; null berarti lolos validasi.
    fun error(
        latitude: Double?,
        longitude: Double?,
        severity: String?,
        message: String?,
        wajibPesan: Boolean = false
    ): String? = when {
        !isLocationValid(latitude, longitude) -> ERROR_INVALID_LOCATION
        !isSeverityValid(severity) -> ERROR_INVALID_SEVERITY
        !isMessageValid(message, wajibPesan) -> ERROR_INVALID_MESSAGE
        else -> null
    }

    // Pastikan koordinat tersedia, berupa angka hingga, dan berada dalam rentang bumi.
    private fun isLocationValid(latitude: Double?, longitude: Double?): Boolean =
        latitude != null && longitude != null &&
            latitude.isFinite() && longitude.isFinite() &&
            latitude in LATITUDE_RANGE &&
            longitude in LONGITUDE_RANGE

    private fun isSeverityValid(severity: String?): Boolean =
        !severity.isNullOrBlank() && severity.lowercase() in SEVERITIES

    // Pesan wajib hanya jika diminta dan panjangnya maksimal 1.000 karakter.
    private fun isMessageValid(message: String?, wajibPesan: Boolean): Boolean {
        val pesan = message?.trim().orEmpty()
        return (!wajibPesan || pesan.isNotEmpty()) && pesan.length <= MAX_MESSAGE
    }
}
