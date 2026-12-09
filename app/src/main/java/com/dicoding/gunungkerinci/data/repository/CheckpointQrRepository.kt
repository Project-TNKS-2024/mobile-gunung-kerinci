package com.dicoding.gunungkerinci.data.repository

import com.dicoding.gunungkerinci.model.CancelCheckpointData
import com.dicoding.gunungkerinci.model.checkpointException
import com.dicoding.gunungkerinci.model.CheckpointQrRequest
import com.dicoding.gunungkerinci.model.CheckpointData
import com.dicoding.gunungkerinci.model.requireIdentity
import com.dicoding.gunungkerinci.network.ApiService

internal class CheckpointQrRepository(private val api: ApiService) {

    /** Check-in QR kontrak  (fase + idempotensi event). */
    suspend fun checkIn(
        token: String,
        qrCodeValue: String,
        phase: String,
        clientEventId: String,
        recordedAt: String,
        latitude: Double? = null,
        longitude: Double? = null,
        pendakiId: String? = null,
        expectedPostId: Int? = null,
        altitude: Double? = null,
        accuracy: Double? = null,
        batteryLevel: Int? = null,
        positionRecordedAt: String? = null
    ): Result<CheckpointData> = runCatching {
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val response = api.checkInQr(
            bearer,
            CheckpointQrRequest(
                qrCodeValue = qrCodeValue,
                pendakiId = pendakiId,
                latitude = latitude,
                longitude = longitude,
                phase = phase,
                clientEventId = clientEventId,
                recordedAt = recordedAt,
                altitude = altitude,
                accuracy = accuracy,
                batteryLevel = batteryLevel,
                positionRecordedAt = positionRecordedAt
            )
        )
        val body = response.body()
        if (response.isSuccessful && body?.success == true && body.data != null) {
            body.data.requireIdentity(pendakiId, expectedPostId, phase, clientEventId)
        } else {
            throw response.checkpointException("Check-in gagal")
        }
    }

    /** Batalkan kehadiran () pada satu pos + fase. */
    suspend fun cancelCheckIn(token: String, checkpointLogId: Int): Result<CancelCheckpointData> =
        runCatching {
            val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
            val response = api.cancelCheckpoint(bearer, checkpointLogId)
            val body = response.body()
            if (response.isSuccessful && body?.success == true && body.data != null) {
                body.data
            } else {
                throw response.checkpointException("Gagal membatalkan kehadiran")
            }
        }

}
