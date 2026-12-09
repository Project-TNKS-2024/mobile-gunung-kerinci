package com.dicoding.gunungkerinci.data.repository

import com.dicoding.gunungkerinci.data.local.sos.PendingSosDao
import com.dicoding.gunungkerinci.data.local.sos.PendingSosEntity
import com.dicoding.gunungkerinci.model.SosActiveData
import com.dicoding.gunungkerinci.model.SosTriggerData
import com.dicoding.gunungkerinci.model.SosTriggerRequest
import com.dicoding.gunungkerinci.network.ApiService
import java.util.UUID

/** Kirim sinyal SOS dan cek SOS yang sedang aktif. */
internal class SosRepository(
    private val api: ApiService,
    private val pendingSosDao: PendingSosDao? = null,
    private val sessions: SosSessionStore? = null
) {

    fun observeLatestPending(ownerKey: String): kotlinx.coroutines.flow.Flow<PendingSosEntity?> =
        pendingSosDao?.observeLatest(ownerKey) ?: kotlinx.coroutines.flow.flowOf(null)

    suspend fun resolveOwner(token: String): String? = sessions?.resolveOwner(token, api)
    fun cachedOwner(token: String): String? = sessions?.cachedOwner(token)
    fun cachedActive(token: String): SosActiveData? = sessions?.active(token)
    fun isCurrentSession(token: String): Boolean = sessions?.isCurrent(token) ?: false

    // Kirim koordinat dan tingkat SOS; sukses memerlukan data yang dikonfirmasi server.
    suspend fun trigger(
        token: String,
        latitude: Double,
        longitude: Double,
        severity: String,
        message: String?
    ): Result<SosTriggerData> = runCatching {
        sessions?.resolveOwner(token, api)
        check(sessions == null || sessions.isCurrent(token)) { "Akun telah berubah. Buka kembali SOS." }
        val response = api.triggerSos(
            bearerOf(token),
            SosTriggerRequest(
                latitude = latitude,
                longitude = longitude,
                // Backend hanya menerima huruf kecil (low/medium/high).
                severity = severity.lowercase(),
                message = message
            )
        )
        val body = response.body()
        if (response.isSuccessful && body?.success == true && body.data != null) {
            sessions?.saveActive(token, SosActiveData(body.data.sosId, severity, message, body.data.status,
                latitude, longitude, body.data.createdAt))
            body.data
        } else {
            if (response.code() == HTTP_TOO_MANY_REQUESTS) {
                throw SosCooldownException(
                    SosApiErrorParser.waitSeconds(response.errorBody()?.string()) ?: 0
                )
            }
            throw Exception(body?.message ?: messageFor(response.code()))
        }
    }

    // Ambil status SOS dari server dan perbarui cache sesi akun.
    suspend fun getActive(token: String): Result<SosActiveData?> = runCatching {
        sessions?.resolveOwner(token, api)
        check(sessions == null || sessions.isCurrent(token)) { "Akun telah berubah. Buka kembali SOS." }
        val response = api.getActiveSos(bearerOf(token))
        val body = response.body()
        if (response.isSuccessful && body?.success == true) {
            sessions?.saveActive(token, body.data)
            body.data
        } else {
            if (response.code() in listOf(401, 403, 404)) sessions?.saveActive(token, null)
            throw Exception(body?.message ?: messageFor(response.code()))
        }
    }

    /** Simpan SOS lokal jika DAO dan identitas akun tersedia; belum berarti server menerima. */
    suspend fun savePendingSos(
        token: String,
        latitude: Double,
        longitude: Double,
        severity: String,
        message: String?,
        createdAt: Long = System.currentTimeMillis()
    ): Boolean {
        val dao = pendingSosDao ?: return false
        val owner = sessions?.cachedOwner(token) ?: return false
        return runCatching {
            dao.upsert(
                PendingSosEntity(
                    id = UUID.randomUUID().toString(),
                    latitude = latitude,
                    longitude = longitude,
                    severity = severity.lowercase(),
                    message = message,
                    createdAt = createdAt,
                    ownerKey = owner
                )
            )
            true
        }.getOrDefault(false)
    }

    private fun messageFor(code: Int) = when (code) {
        403 -> "Tidak ada pendakian aktif"
        404 -> "Destinasi tidak ditemukan"
        422 -> "Data SOS tidak valid"
        else -> "Gagal mengirim SOS ($code)"
    }

    private fun bearerOf(token: String) =
        if (token.startsWith("Bearer ")) token else "Bearer $token"

    private companion object {
        const val HTTP_TOO_MANY_REQUESTS = 429
    }
}
