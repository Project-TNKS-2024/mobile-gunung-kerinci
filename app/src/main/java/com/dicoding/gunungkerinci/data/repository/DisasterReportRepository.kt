package com.dicoding.gunungkerinci.data.repository

import android.content.Context
import android.location.Location
import android.net.Uri
import com.dicoding.gunungkerinci.data.local.TnksDatabase
import com.dicoding.gunungkerinci.data.local.disaster.PendingDisasterReportEntity
import com.dicoding.gunungkerinci.data.sync.SyncScheduler
import com.dicoding.gunungkerinci.model.DisasterReportData
import com.dicoding.gunungkerinci.model.DisasterReportItem
import com.dicoding.gunungkerinci.network.ApiService
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/** Kirim laporan bencana dan muat riwayat laporan pendaki. */
internal class DisasterReportRepository(private val api: ApiService, context: Context) {
    private val context = context.applicationContext
    private val dao = TnksDatabase.getInstance(context).pendingDisasterReportDao()
    private val sessions = SosSessionStore(context)

    fun isCurrent(token: String) = sessions.isCurrent(token)

    private fun tokenOwner(token: String): String = "token:" + MessageDigest.getInstance("SHA-256")
        .digest(token.removePrefix("Bearer ").trim().toByteArray()).joinToString("") { "%02x".format(it) }

    // Gunakan pemilik akun bila diketahui; laporan lama berlabel token dipetakan ke akun.
    suspend fun owners(token: String): List<String> {
        if (!isCurrent(token)) return emptyList()
        val owner = sessions.resolveOwner(token, api)
        if (!isCurrent(token)) return emptyList()
        if (owner != null) dao.bindOwner(tokenOwner(token), owner)
        return listOfNotNull(owner, tokenOwner(token))
    }

    fun observeLocal(owners: List<String>) = dao.observeReports(owners)

    // Salin lampiran wajib dan simpan laporan ke Room sebelum dijadwalkan.
    suspend fun save(
        token: String, potensi: String, deskripsi: String, lokasi: String,
        location: Location, attachmentUri: Uri?, attachmentMime: String?
    ): String = withContext(Dispatchers.IO + NonCancellable) {
        check(isCurrent(token)) { "Sesi berubah. Silakan buka kembali laporan." }
        val id = UUID.randomUUID().toString()
        val owner = sessions.cachedOwner(token)
            ?: CheckpointSessionStore(context).readIdentity(token)?.userId?.let { "user:$it" }
            ?: tokenOwner(token)
        var file: File? = null
        try {
            val uri = requireNotNull(attachmentUri) { "Lampiran foto wajib dipilih" }
            val normalizedMime = attachmentMime?.trim()?.lowercase()
            require(normalizedMime in setOf("image/jpeg", "image/jpg", "image/png")) { "Lampiran tidak valid" }
            val directory = File(context.filesDir, "pending_disaster_reports")
            check(directory.isDirectory || directory.mkdirs()) { "Penyimpanan laporan tidak tersedia." }
            val target = File(directory, "$id.${if (normalizedMime == "image/png") "png" else "jpg"}")
            file = target
            context.contentResolver.openInputStream(uri)?.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(8192)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        require(total <= 5L * 1024 * 1024) { "Ukuran foto maksimal 5 MB." }
                        output.write(buffer, 0, count)
                    }
                    require(total > 0) { "Foto kosong atau tidak dapat dibaca." }
                }
            } ?: error("Foto tidak dapat dibaca. Pilih kembali foto.")
            check(isCurrent(token)) { "Sesi berubah. Laporan belum disimpan." }
            dao.insert(PendingDisasterReportEntity(
                id = id, ownerKey = owner, potensiBencana = potensi.trim(), deskripsi = deskripsi.trim(),
                lokasi = lokasi.trim(), latitude = location.latitude, longitude = location.longitude,
                locationRecordedAt = location.time, accuracy = if (location.hasAccuracy()) location.accuracy else null,
                createdAt = System.currentTimeMillis(), attachmentPath = file.absolutePath, attachmentMime = normalizedMime
            ))
        } catch (error: Exception) {
            file?.delete()
            throw error
        }
        // Setelah tersimpan, penjadwalan tetap diselesaikan meskipun layar ditutup.
        try {
            scheduleSync()
        } catch (error: IllegalStateException) {
            android.util.Log.w("DisasterReportQueue", "Laporan tersimpan; penjadwalan diulang saat aplikasi dibuka.", error)
        }
        id
    }

    fun scheduleSync() = SyncScheduler(context).scheduleDisasterReportSync()

    // Siapkan laporan lokal dan lampirannya untuk dikirim worker.
    suspend fun sendStored(token: String, report: PendingDisasterReportEntity) = submit(
        token, report.potensiBencana, report.deskripsi, report.lokasi, report.latitude, report.longitude,
        report.attachmentPath?.let { path ->
            val file = File(path)
            check(file.isFile) { "Foto laporan tidak ditemukan di HP." }
            MultipartBody.Part.createFormData("lampiran", file.name,
                file.asRequestBody((report.attachmentMime ?: "image/jpeg").toMediaType()))
        }, report.id, report.locationRecordedAt
    )

    // Kirim laporan multipart ke API beserta ID dan waktu lokasi bila tersedia.
    suspend fun submit(
        token: String,
        potensiBencana: String,
        deskripsi: String,
        lokasi: String,
        latitude: Double? = null,
        longitude: Double? = null,
        lampiran: MultipartBody.Part? = null,
        clientEventId: String? = null,
        locationRecordedAt: Long? = null
    ): Result<DisasterReportData> = runCatching {
        val response = api.submitDisasterReport(
            bearerOf(token),
            potensiBencana = potensiBencana.toRequestBody(TEXT),
            deskripsi = deskripsi.toRequestBody(TEXT),
            lokasi = lokasi.toRequestBody(TEXT),
            latitude = latitude?.toString()?.toRequestBody(TEXT),
            longitude = longitude?.toString()?.toRequestBody(TEXT),
            lampiran = lampiran,
            clientEventId = clientEventId?.toRequestBody(TEXT),
            locationRecordedAt = locationRecordedAt?.let {
                java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", java.util.Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }.format(java.util.Date(it)).toRequestBody(TEXT)
            }
        )
        val body = response.body()
        if (response.isSuccessful && body?.success == true && body.data != null) {
            body.data
        } else {
            if (!response.isSuccessful) throw retrofit2.HttpException(response)
            throw Exception(body?.message ?: messageFor(response.code()))
        }
    }

    // Ambil daftar laporan milik pengguna dari server.
    suspend fun getMyReports(token: String): Result<List<DisasterReportItem>> = runCatching {
        val response = api.getMyDisasterReports(bearerOf(token))
        val body = response.body()
        if (response.isSuccessful && body?.success == true) {
            body.data.orEmpty()
        } else {
            throw Exception(body?.message ?: "Gagal memuat laporan (${response.code()})")
        }
    }

    private fun messageFor(code: Int) = when (code) {
        403 -> "Tidak ada pendakian aktif"
        422 -> "Data laporan tidak valid"
        else -> "Gagal mengirim laporan ($code)"
    }

    private fun bearerOf(token: String) =
        if (token.startsWith("Bearer ")) token else "Bearer $token"

    private companion object {
        val TEXT = "text/plain".toMediaType()
    }
}
