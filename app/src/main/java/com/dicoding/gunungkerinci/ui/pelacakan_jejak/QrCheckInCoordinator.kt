package com.dicoding.gunungkerinci.ui.pelacakan_jejak

import com.dicoding.gunungkerinci.model.CheckpointData
import com.dicoding.gunungkerinci.model.TrackingPhase
import kotlinx.coroutines.CancellationException

/** Informasi yang diperlukan untuk memeriksa dan mencatat satu kunjungan QR. */
internal data class QrCheckInInput(
    val rawValue: String?,
    val latitude: Double?,
    val longitude: Double?,
    val altitude: Double?,
    val accuracy: Double?,
    val batteryLevel: Int?,
    val locationRecordedAt: Long?,
    val expectedPostId: Int?,
    val expectedPhase: String?,
    val activePhase: String,
    val nearbyPostId: Int?,
    val nearbyPostName: String?,
    val postName: (Int) -> String?,
    val postForQr: (String) -> Int? = { null }
)

internal sealed interface QrCheckInPreparation {
    data class Ready(val postId: Int, val phase: String) : QrCheckInPreparation
    data class Invalid(val message: String, val clearMessage: Boolean = true) : QrCheckInPreparation
}

internal data class QrCheckInAttempt(val clientEventId: String, val checkedAt: Long)

internal sealed interface QrCheckInResult {
    data class Success(val data: CheckpointData) : QrCheckInResult
    data object AlreadyRecorded : QrCheckInResult
    data object Queued : QrCheckInResult
    data class Failed(val error: Throwable, val queueAttempted: Boolean) : QrCheckInResult
}

/** Pemeriksaan, pengiriman, dan keputusan antrean QR; keadaan layar tetap di ViewModel. */
internal class QrCheckInCoordinator(
    private val isAlreadyRecorded: suspend (QrCheckInPreparation.Ready) -> Boolean,
    private val send: suspend (QrCheckInInput, QrCheckInPreparation.Ready, QrCheckInAttempt) -> Result<CheckpointData>,
    private val shouldQueue: suspend (Throwable, QrCheckInPreparation.Ready) -> Boolean,
    private val saveToQueue: suspend (QrCheckInInput, QrCheckInPreparation.Ready, QrCheckInAttempt) -> Boolean
) {
    fun prepare(input: QrCheckInInput): QrCheckInPreparation {
        val raw = input.rawValue?.trim().orEmpty()
        if (raw.isEmpty()) return QrCheckInPreparation.Invalid(ERROR_EMPTY_QR)

        val postId = input.postForQr(raw)
            ?: return QrCheckInPreparation.Invalid(ERROR_UNKNOWN_QR)

        CheckpointQrCheckInValidator.selectionError(input.expectedPostId, postId)?.let {
            return QrCheckInPreparation.Invalid(it)
        }

        val phase = input.expectedPhase ?: TrackingPhase.NAIK.serialized
        CheckpointQrCheckInValidator.phaseError(phase, input.activePhase)?.let {
            return QrCheckInPreparation.Invalid(it, clearMessage = false)
        }

        validateLocationAndPost(input, postId)?.let {
            return QrCheckInPreparation.Invalid(it)
        }

        return QrCheckInPreparation.Ready(postId, phase)
    }

    private fun validateLocationAndPost(input: QrCheckInInput, postId: Int): String? =
        CheckpointQrCheckInValidator.errorMessage(
            qrCodeValue = input.rawValue,
            latitude = input.latitude,
            longitude = input.longitude,
            qrPostId = postId,
            qrPostName = input.postName(postId),
            posTerdekatId = input.nearbyPostId,
            posTerdekatName = input.nearbyPostName
        )

    private companion object {
        const val ERROR_EMPTY_QR = "QR code tidak boleh kosong"
        const val ERROR_UNKNOWN_QR =
            "QR tidak sesuai dengan data pos. Muat data pos saat terhubung internet lalu coba lagi."
    }

    suspend fun execute(
        input: QrCheckInInput,
        ready: QrCheckInPreparation.Ready,
        attempt: QrCheckInAttempt
    ): QrCheckInResult {
        if (isAlreadyRecorded(ready)) return QrCheckInResult.AlreadyRecorded
        val result = send(input, ready, attempt)
        val error = result.exceptionOrNull() ?: return QrCheckInResult.Success(result.getOrThrow())
        if (error is CancellationException) throw error
        if (!shouldQueue(error, ready)) return QrCheckInResult.Failed(error, queueAttempted = false)
        return if (saveToQueue(input, ready, attempt)) QrCheckInResult.Queued
        else QrCheckInResult.Failed(error, queueAttempted = true)
    }
}
