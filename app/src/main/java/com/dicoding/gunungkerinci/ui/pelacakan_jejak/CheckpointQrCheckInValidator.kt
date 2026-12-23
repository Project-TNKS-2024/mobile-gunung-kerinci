package com.dicoding.gunungkerinci.ui.pelacakan_jejak

internal object CheckpointQrCheckInValidator {
    // Stub tahap Red TDD (rekonstruksi siklus Red -> Green)
    fun errorMessage(
        qrCodeValue: String?,
        latitude: Double? = null,
        longitude: Double? = null,
        qrPostId: Int? = null,
        qrPostName: String? = null,
        posTerdekatId: Int? = null,
        posTerdekatName: String? = null
    ): String? = null

    fun selectionError(selectedPostId: Int?, scannedPostId: Int?): String? = null

    fun phaseError(selectedPhase: String?, activePhase: String): String? = null
}
