package com.dicoding.gunungkerinci.ui.peringatan_dini

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.dicoding.gunungkerinci.pref.UserPreference
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

// Pusat pengaturan, status, dan komunikasi layanan pemantauan peringatan dini.
internal object WarningMonitoring {
    internal data class FetchedWarnings(val token: String, val warnings: List<PeringatanDini>)
    private val fetchedWarningsState = MutableSharedFlow<FetchedWarnings>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    internal val fetchedWarnings = fetchedWarningsState.asSharedFlow()

    // Teruskan hasil terbaru dan token ke layanan hanya saat pemantauan berjalan.
    // Tanpa replay, data lama tidak dikirim ulang saat layanan mulai mendengarkan.
    internal fun reportFetchedWarnings(token: String, warnings: List<PeringatanDini>) {
        if (runningState.value) fetchedWarningsState.tryEmit(FetchedWarnings(token, warnings))
    }

    // Status layanan, alarm, dan peringatan aktif dapat diamati oleh bagian lain aplikasi.
    private val runningState = MutableStateFlow(false)
    val running = runningState.asStateFlow()
    private val ringingState = MutableStateFlow(false)
    val ringing = ringingState.asStateFlow()
    private val alertState = MutableStateFlow<PeringatanDini?>(null)
    val alert = alertState.asStateFlow()

    // memperbarui peringatan yang sedang ditangani
    internal fun setAlert(warning: PeringatanDini?) { alertState.value = warning }

    // Memperbarui status apakah layanan pemantauan berjalan.
    internal fun setRunning(value: Boolean) { runningState.value = value }

    // Memperbarui status apakah alarm berbunyi.
    internal fun setRinging(value: Boolean) { ringingState.value = value }

    // Membuka penyimpanan pengaturan pemantauan di perangkat
    private fun prefs(context: Context) = context.getSharedPreferences("warning_monitor", Context.MODE_PRIVATE)

    // Memeriksa apakah pengaturan pemantauan diaktifkan.
    fun enabled(context: Context) = prefs(context).getBoolean("enabled", true)

    // Menyimpan pengaturan bahwa pemantauan diaktifkan.
    fun enable(context: Context) { prefs(context).edit().putBoolean("enabled", true).apply() }

    // Mulai layanan jika pemantauan aktif, notifikasi diizinkan, dan token tersedia.
    // Dipanggil saat Activity terlihat. true berarti permintaan mulai berhasil dikirim,
    // tetapi belum memastikan layanan terus berjalan.
    fun start(context: Context): Boolean {
        WarningNotifications.createChannels(context)
        if (!enabled(context) || !WarningNotifications.allowed(context) ||
            UserPreference(context).getToken().isNullOrBlank()) return false
        return runCatching {
            ContextCompat.startForegroundService(context, Intent(context, WarningMonitoringService::class.java))
            true
        }.getOrDefault(false)
    }

    // Minta layanan menghentikan alarm jika layanan sedang berjalan.
    fun stopAlarm(context: Context) {
        if (runningState.value) context.startService(
            Intent(context, WarningMonitoringService::class.java).setAction(WarningMonitoringService.STOP_ALARM)
        )
    }

    // Nonaktifkan pemantauan, hentikan layanan, dan kosongkan statusnya.
    fun disable(context: Context) {
        prefs(context).edit().putBoolean("enabled", false).apply()
        context.stopService(Intent(context, WarningMonitoringService::class.java))
        setRunning(false)
        setRinging(false)
        setAlert(null)
    }

    // Bersihkan pemantauan, catatan penerimaan, pengaturan, dan notifikasi saat sesi berakhir.
    fun clearSession(context: Context) {
        disable(context)
        WarningReceiptStore(context).clear()
        prefs(context).edit().clear().apply()
        androidx.core.app.NotificationManagerCompat.from(context).cancel(WarningNotifications.ALERT_ID)
    }
}
