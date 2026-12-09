package com.dicoding.gunungkerinci.data.repository

import com.dicoding.gunungkerinci.model.TrackingBatchRequest
import com.dicoding.gunungkerinci.model.TrackingPointRequest
import com.dicoding.gunungkerinci.network.ApiService
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** Mengirim titik GPS ke API dan membaca waktu posisi terakhir.
 * Lokasi perangkat dicari oleh LokasiProvider, bukan oleh repository ini.
 */
internal class TrackingGpsRepository(private val api: ApiService) {

    // Kirim satu titik; respons 403 atau 429 tidak dianggap error di fungsi ini,
    // tetapi tidak menjamin titik tersimpan.
    suspend fun kirimTitik(
        token: String,
        latitude: Double,
        longitude: Double,
        altitude: Double? = null,
        accuracy: Double? = null,
        batteryLevel: Int? = null
    ): Result<Unit> = runCatching {
        val bearer = bearerOf(token)
        val response = api.postTrackingGps(
            bearer,
            TrackingPointRequest(latitude, longitude, altitude, accuracy, batteryLevel)
        )
        if (!response.isSuccessful &&
            response.code() != HTTP_TOO_MANY_REQUESTS &&
            response.code() != HTTP_FORBIDDEN
        ) {
            error(response.body()?.message ?: "Gagal kirim titik posisi (${response.code()})")
        }
    }

    /** Kirim maksimal 100 titik pertama per request; daftar kosong menghasilkan 0. */
    suspend fun kirimTitikBatch(
        token: String,
        points: List<TrackingPointRequest>
    ): Result<Int> = runCatching {
        if (points.isEmpty()) return@runCatching 0
        val bearer = bearerOf(token)
        val response = api.postTrackingGpsBatch(bearer, TrackingBatchRequest(points.take(MAX_BATCH)))
        val body = response.body()
        if (response.isSuccessful && body?.success == true) {
            body.data?.inserted ?: points.size
        } else {
            error(body?.message ?: "Gagal sinkron titik posisi (${response.code()})")
        }
    }

    /** Baca waktu `recorded_at` posisi terakhir dari API; hasilnya bisa null. */
    suspend fun getMyPosition(token: String): Result<String?> = runCatching {
        val bearer = bearerOf(token)
        val response = api.getMyPosition(bearer)
        val body = response.body()
        if (response.isSuccessful && body?.success == true) {
            body.data?.recordedAt
        } else {
            error(body?.message ?: "Gagal mengambil posisi terakhir (${response.code()})")
        }
    }

    // Tambahkan awalan Bearer jika token belum memilikinya.
    private fun bearerOf(token: String) =
        if (token.startsWith("Bearer ")) token else "Bearer $token"

    private companion object {
        const val MAX_BATCH = 100
        const val HTTP_TOO_MANY_REQUESTS = 429
        const val HTTP_FORBIDDEN = 403
    }
}

/**
 * Format waktu epoch menjadi ISO-8601 dengan zona WIB tanpa mengubah momennya.
 * Dipakai sebagai `recorded_at` di jalur offline (wajib diisi di endpoint batch).
 *
 * CATATAN: minSdk 24 — JANGAN pakai java.time (butuh API 26 tanpa desugaring).
 */
internal fun isoWib(millis: Long): String {
    val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US)
    format.timeZone = TimeZone.getTimeZone("Asia/Jakarta")
    return format.format(Date(millis))
}
