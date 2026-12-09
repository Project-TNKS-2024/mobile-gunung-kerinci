package com.dicoding.gunungkerinci.ui.panic_button

/**
 * Validasi pemicu SOS.
 * @param wajibPesan true untuk jalur kirim pesan darurat.
 */
internal object SosTriggerValidator {

    private const val MAX_MESSAGE = 1000
    private val SEVERITIES = setOf("low", "medium", "high")

    // Kembalikan pesan kesalahan untuk input tidak valid; null berarti lolos validasi.
    fun error(
        latitude: Double?,
        longitude: Double?,
        severity: String?,
        message: String?,
        wajibPesan: Boolean = false
    ): String? {
        if (!isLocationValid(latitude, longitude)) {
            return "Lokasi GPS tidak valid"
        }

        if (severity.isNullOrBlank() || severity.lowercase() !in SEVERITIES) {
            return "Tingkat SOS tidak valid"
        }

        // Pesan wajib hanya jika diminta dan panjangnya maksimal 1.000 karakter.
        val pesan = message?.trim().orEmpty()
        if (wajibPesan && pesan.isEmpty()) return "Pesan darurat tidak valid"
        if (pesan.length > MAX_MESSAGE) return "Pesan darurat tidak valid"

        return null
    }

    // Pastikan koordinat tersedia, berupa angka hingga, dan berada dalam rentang bumi.
    private fun isLocationValid(latitude: Double?, longitude: Double?): Boolean {
        return latitude != null && longitude != null &&
            latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0
    }
}
