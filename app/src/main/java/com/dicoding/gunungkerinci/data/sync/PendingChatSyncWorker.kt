package com.dicoding.gunungkerinci.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dicoding.gunungkerinci.data.local.TnksDatabase
import com.dicoding.gunungkerinci.data.local.sos.PendingChatEntity
import com.dicoding.gunungkerinci.data.repository.SosSessionStore
import com.dicoding.gunungkerinci.network.ApiConfig
import com.dicoding.gunungkerinci.network.ApiService
import com.dicoding.gunungkerinci.pref.UserPreference
import kotlinx.coroutines.CancellationException
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

// Kirim antrean chat setelah memeriksa akun dan sesi SOS di server.
class PendingChatSyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val token = UserPreference(applicationContext).getToken().orEmpty()
        if (token.isBlank()) return Result.retry()
        val api = ApiConfig.getApiService(applicationContext)
        val sessions = SosSessionStore(applicationContext)
        val owner = sessions.resolveOwner(token, api) ?: return Result.retry()
        val dao = TnksDatabase.getInstance(applicationContext).pendingChatDao()
        val queue = dao.getPendingSync(owner)
        if (queue.isEmpty()) return Result.success()
        val active = try {
            val response = api.getActiveSos("Bearer ${token.removePrefix("Bearer ").trim()}")
            if (!sessions.isCurrent(token)) return Result.retry()
            if (response.code() in setOf(401, 408, 429) || response.code() >= 500) return Result.retry()
            if (response.isSuccessful && response.body()?.success != true) return Result.retry()
            if (!response.isSuccessful && response.code() !in setOf(403, 404)) return Result.retry()
            response.body()?.data.also { sessions.saveActive(token, it) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return Result.retry()
        }
        var retry = false
        for (chat in queue) {
            if (!sessions.isCurrent(token)) return Result.retry()
            if (active == null || active.id != chat.sosId || active.status !in setOf("active", "acknowledged", "dispatched")) {
                dao.markRejected(chat.id, owner, "Sesi SOS sudah tidak aktif. Pesan belum terkirim.")
                continue
            }
            when (val outcome = send(api, token, chat)) {
                Outcome.Sent -> {
                    dao.delete(chat.id, owner)
                    if (chat.type == "image") runCatching { File(chat.imagePath.orEmpty()).delete() }
                }
                Outcome.Retry -> {
                    dao.markFailed(chat.id, owner)
                    retry = true
                }
                is Outcome.Rejected -> dao.markRejected(chat.id, owner, outcome.reason)
            }
        }
        return if (retry) Result.retry() else Result.success()
    }

    // Bedakan pesan diterima, perlu dicoba lagi, atau ditolak beserta alasannya.
    private suspend fun send(api: ApiService, token: String, chat: PendingChatEntity): Outcome {
        return try {
            val text = "text/plain".toMediaType()
            val image = if (chat.type == "image") {
                val file = File(chat.imagePath.orEmpty())
                if (!file.isFile) return Outcome.Rejected("Foto tidak ditemukan. Pesan belum terkirim.")
                val mime = if (file.extension.equals("png", true)) "image/png" else "image/jpeg"
                MultipartBody.Part.createFormData("image", file.name, file.asRequestBody(mime.toMediaType()))
            } else null
            val response = api.sendSosChat("Bearer ${token.removePrefix("Bearer ").trim()}", chat.sosId,
                chat.type.toRequestBody(text), chat.content?.toRequestBody(text), image)
            if (response.isSuccessful && response.body()?.success == true && response.body()?.data != null) Outcome.Sent
            else when (response.code()) {
                403 -> Outcome.Rejected("Akses percakapan ditolak server. Pesan belum terkirim.")
                404 -> Outcome.Rejected("Percakapan SOS tidak ditemukan. Pesan belum terkirim.")
                409, 422 -> Outcome.Rejected("Sesi atau pesan ditolak server. Pesan belum terkirim.")
                else -> Outcome.Retry
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (error is java.io.IOException) Outcome.Retry
            else Outcome.Rejected("Pesan belum terkirim: ${error.message ?: "proses gagal"}.")
        }
    }

    private sealed interface Outcome {
        data object Sent : Outcome
        data object Retry : Outcome
        data class Rejected(val reason: String) : Outcome
    }
}
