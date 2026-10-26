package com.dicoding.gunungkerinci.ui.pelacakan_jejak

internal object CheckpointQrCheckInValidator {
    fun errorMessage(
        qrCodeValue: String?,
        latitude: Double? = null,
        longitude: Double? = null,
        qrPostId: Int? = null,
        qrPostName: String? = null,
        posTerdekatId: Int? = null,
        posTerdekatName: String? = null
    ): String? {
        if (qrCodeValue.isNullOrBlank()) return "QR code tidak boleh kosong"
        if (latitude != null && (latitude < -90.0 || latitude > 90.0)) return "Latitude tidak valid"
        if (longitude != null && (longitude < -180.0 || longitude > 180.0)) return "Longitude tidak valid"

        // QR = bukti fisik keberadaan, jadi QR yang di-scan harus milik pos yang sedang
        // didatangi pendaki (pos terdekat menurut deteksi GPS yang sudah berjalan).
        //
        // Kalau pos terdekat belum diketahui — GPS mati, atau pendaki sedang di luar semua
        // radius pos — check-in tetap diloloskan supaya pendaki tidak gagal absen di gunung.
        // Validasi jarak penuh tetap tanggung jawab server.
        if (qrPostId != null && posTerdekatId != null && qrPostId != posTerdekatId) {
            return "QR ini milik ${qrPostName ?: "pos lain"}, bukan " +
                "${posTerdekatName ?: "pos terdekatmu"}. " +
                "Scan QR pos yang kamu datangi, atau pakai Check-in Manual."
        }

        return null
    }

    /**
     * QR hanya boleh untuk pos yang sedang dipilih, bukan pos lain yang
     * kebetulan terbaca. Dipisah dari [errorMessage] agar mudah diuji.
     */
    fun selectionError(selectedPostId: Int?, scannedPostId: Int?): String? =
        if (selectedPostId != null && scannedPostId != null && selectedPostId != scannedPostId) {
            "QR tidak sesuai dengan pos yang dipilih."
        } else null

    /** Check-in hanya untuk fase yang sedang aktif (naik/turun). */
    fun phaseError(selectedPhase: String?, activePhase: String): String? =
        if (selectedPhase != null && selectedPhase != activePhase) {
            "Fase check-in tidak sesuai perjalanan saat ini."
        } else null
}
