package com.dicoding.gunungkerinci.data.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.dicoding.gunungkerinci.data.local.sync.SyncDefaults

/** Penjadwal pengiriman ulang antrean lokal saat internet tersedia. */
internal class SyncScheduler(context: Context) {

    private val appContext = context.applicationContext

    private val constraints = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    /** Kirim ulang check-in PENDING/FAILED milik satu booking. Booking kosong = semua. */
    fun scheduleCheckpointSync(bookingId: String = "") {
        val request = OneTimeWorkRequestBuilder<CheckpointSyncWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(SyncDefaults.BOOKING_ID to bookingId))
            .build()
        WorkManager.getInstance(appContext)
            .enqueueUniqueWork(WORK_NAME_CHECKPOINT, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** Kirim ulang SOS yang tersimpan saat offline. */
    fun scheduleSosSync() {
        val request = OneTimeWorkRequestBuilder<PendingSosSyncWorker>()
            .setConstraints(constraints)
            .setInputData(workDataOf(SOS_RECOVERY to true))
            .build()
        WorkManager.getInstance(appContext)
            .enqueueUniqueWork(WORK_NAME_SOS, ExistingWorkPolicy.KEEP, request)
    }

    /** Backoff berjalan terpisah agar login/koneksi pulih dapat memicu recovery segera. */
    fun scheduleSosRetry() {
        val request = OneTimeWorkRequestBuilder<PendingSosSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(appContext)
            // Tambahkan tail agar pemicu yang datang ketika worker hampir selesai tidak hilang.
            .enqueueUniqueWork("tnks_sos_retry", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** Kirim ulang pesan chat darurat yang tersimpan saat offline. */
    fun scheduleChatSync() {
        val request = OneTimeWorkRequestBuilder<PendingChatSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(appContext)
            .enqueueUniqueWork(WORK_NAME_CHAT, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    fun scheduleDisasterReportSync() {
        val request = OneTimeWorkRequestBuilder<PendingDisasterReportSyncWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(appContext)
            .enqueueUniqueWork("tnks_disaster_report_sync", ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    companion object {
        const val SOS_RECOVERY = "sos_recovery"
        const val WORK_NAME_CHECKPOINT = "tnks_checkpoint_sync"
        // Nama baru melewati chain APPEND dari APK lama tanpa membatalkan request aktif.
        const val WORK_NAME_SOS = "tnks_sos_recovery"
        const val WORK_NAME_CHAT = "tnks_chat_sync"
    }
}
