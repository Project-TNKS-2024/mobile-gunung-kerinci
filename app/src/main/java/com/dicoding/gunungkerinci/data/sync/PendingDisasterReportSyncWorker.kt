package com.dicoding.gunungkerinci.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dicoding.gunungkerinci.data.local.TnksDatabase
import com.dicoding.gunungkerinci.data.repository.DisasterReportRepository
import com.dicoding.gunungkerinci.network.ApiConfig
import com.dicoding.gunungkerinci.pref.UserPreference
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.File
import java.io.IOException

// Kirim laporan lokal akun saat ini dan simpan status hasilnya.
class PendingDisasterReportSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val token = UserPreference(applicationContext).getToken().orEmpty()
        if (token.isBlank()) return Result.retry()
        val repository = DisasterReportRepository(ApiConfig.getApiService(applicationContext), applicationContext)
        val owners = repository.owners(token)
        if (owners.isEmpty()) return Result.retry()
        val dao = TnksDatabase.getInstance(applicationContext).pendingDisasterReportDao()
        dao.resetInterrupted(owners)
        var retry = false
        for (report in dao.pending(owners)) {
            if (!repository.isCurrent(token)) return Result.retry()
            dao.setStatus(report.id, report.ownerKey, "SYNCING")
            try {
                repository.sendStored(token, report).getOrThrow()
                dao.setStatus(report.id, report.ownerKey, "SENT")
                report.attachmentPath?.let { File(it).delete() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val code = (error as? HttpException)?.code()
                if (error is IOException || code == 401 || code == 408 || code == 429 || (code != null && code >= 500)) {
                    dao.setStatus(report.id, report.ownerKey, "FAILED")
                    retry = true
                } else {
                    val message = when (code) {
                        403 -> "Laporan ditolak: tidak ada pendakian aktif."
                        422 -> "Data laporan ditolak server. Periksa kembali isi laporan."
                        null -> error.message ?: "Laporan belum dapat dikirim."
                        else -> "Laporan ditolak server (HTTP $code)."
                    }
                    dao.setStatus(report.id, report.ownerKey, "REJECTED", message)
                }
            }
        }
        return if (retry) Result.retry() else Result.success()
    }
}
