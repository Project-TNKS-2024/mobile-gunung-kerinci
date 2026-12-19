package com.dicoding.gunungkerinci

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.dicoding.gunungkerinci.data.repository.PeringatanDiniApiException
import com.dicoding.gunungkerinci.pref.UserPreference
import com.dicoding.gunungkerinci.ui.peringatan_dini.*
import kotlinx.coroutines.awaitCancellation
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode

/** Enam skenario skripsi TDD-B01 sampai TDD-B06, termasuk layanan alarm Android. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@LooperMode(LooperMode.Mode.PAUSED)
class PeringatanDiniTddTest {
    private lateinit var context: Context
    private val token = "tdd-warning-session"

    // Siapkan sesi, tanda terima, dan notifikasi untuk simulasi layanan.
    private fun prepareMonitoring() {
        context = ApplicationProvider.getApplicationContext()
        UserPreference(context).saveToken(token)
        WarningReceiptStore(context).clear()
        WarningMonitoring.enable(context)
        shadowOf(context.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(true)
        WarningNotifications.createChannels(context)
    }

    // Bersihkan sesi dan status setelah tes agar tidak memengaruhi tes lain.
    @After
    fun cleanup() {
        if (!this::context.isInitialized) return
        WarningReceiptStore(context).clear()
        WarningMonitoring.disable(context)
        WarningMonitoring.setRinging(false)
        WarningMonitoring.setRunning(false)
        WarningMonitoring.setAlert(null)
        UserPreference(context).clearToken()
    }

    // B01: daftar kosong atau pencabutan menghapus peringatan dan menutup popup pada state.
    @Test
    fun `TDD-B01 - daftar kosong dan pencabutan membersihkan peringatan serta popup`() {
        val (kosong, kosongShownId) = PeringatanDiniReducer.onNewWarnings(PeringatanDiniUiState(), emptyList(), null)
        assertNull(kosong.activeWarning)
        assertFalse(kosong.popupVisible)
        assertNull(kosong.errorMessage)
        assertNull(kosongShownId)
        val (sebelumnya, shownIdSebelum) = PeringatanDiniReducer.onNewWarnings(
            PeringatanDiniUiState(),
            listOf(warning(5, "high")),
            null
        )
        assertEquals(5, shownIdSebelum)
        val (hasil, shownId) = PeringatanDiniReducer.onNewWarnings(sebelumnya, emptyList(), shownIdSebelum)
        assertNull(hasil.activeWarning)
        assertFalse(hasil.popupVisible)
        assertNull(hasil.errorMessage)
        assertNull(shownId)
    }

    // B02: pilih critical lebih dahulu; jika tingkat sama, pilih waktu terbaru.
    @Test
    fun `TDD-B02 - prioritas tingkat bahaya didahulukan lalu waktu terbaru`() {
        val lama = warning(1, "high", "2026-09-18T03:00:00.000000Z")
        val baru = warning(2, "high", "2026-09-18T05:00:00.000000Z")
        assertEquals(3, PeringatanDiniSelector.select(listOf(lama, baru, warning(3, "critical")))?.id)
        assertEquals(2, PeringatanDiniSelector.select(listOf(lama, baru))?.id)
    }

    // B03: tutup popup, proses data yang sama, lalu buka lagi; periksa state tiap langkah.
    @Test
    fun `TDD-B03 - popup yang ditutup tidak berulang dan dapat dibuka kembali`() {
        val warning = warning(5, "high")
        val (awal, shownId) = PeringatanDiniReducer.onNewWarnings(PeringatanDiniUiState(), listOf(warning), null)
        assertTrue(awal.popupVisible)
        assertEquals(5, shownId)
        val ditutup = PeringatanDiniReducer.dismissPopup(awal)
        assertFalse(ditutup.popupVisible)
        assertEquals(warning, ditutup.activeWarning)
        val (polling, _) = PeringatanDiniReducer.onNewWarnings(ditutup, listOf(warning), shownId)
        assertFalse(polling.popupVisible)
        assertEquals(warning, polling.activeWarning)
        val dibuka = PeringatanDiniReducer.showPopup(polling)
        assertTrue(dibuka.popupVisible)
        assertEquals(warning, dibuka.activeWarning)
    }

    // B04: saat pembaruan sementara gagal, cache tetap ada dan state ditandai usang.
    @Test
    fun `TDD-B04 - cache dipertahankan dan ditandai usang saat pembaruan gagal sementara`() {
        val cache = PeringatanDiniReducer.fromCache(listOf(warning(5, "high")), "14.30")
        val gagal = PeringatanDiniReducer.fromError(cache, "timeout", isTerminal = false)
        assertEquals(5, gagal.activeWarning?.id)
        assertEquals("14.30", gagal.lastUpdatedAt)
        assertTrue(gagal.isStale)
    }

    // B05: simulasikan respons 401/403; periksa pembersihan state dan permintaan layanan berhenti.
    @Test
    fun `TDD-B05 - sesi atau pendakian tidak berlaku membersihkan peringatan dan menghentikan pemantauan`() {
        prepareMonitoring()
        for (code in listOf(401, 403)) {
            WarningReceiptStore(context).clear()
            val awal = PeringatanDiniReducer.showPopup(
                PeringatanDiniReducer.fromCache(listOf(warning(5, "high")), "14.30")
            )
            assertTrue(awal.popupVisible)
            val ditolak = PeringatanDiniReducer.fromError(awal, "Tidak dapat diakses ($code)", isTerminal = true)
            assertNull(ditolak.activeWarning)
            assertFalse(ditolak.popupVisible)
            assertFalse(ditolak.isStale)
            val controller = Robolectric.buildService(WarningMonitoringService::class.java).create()
            try {
                val service = controller.get()
                service.acceptWarnings(token, listOf(warning(5, "high")))
                assertTrue(WarningMonitoring.ringing.value)
                service.warningSource = { Result.failure(PeringatanDiniApiException(code, "Sesi tidak berlaku")) }
                service.onStartCommand(Intent(context, WarningMonitoringService::class.java), 0, 1)
                assertTrue("Respons HTTP $code meminta layanan berhenti", shadowOf(service).isStoppedBySelf)
            } finally {
                // Android menjalankan onDestroy setelah stopSelf untuk membersihkan status layanan.
                controller.destroy()
            }
            assertFalse(WarningMonitoring.running.value)
            assertFalse(WarningMonitoring.ringing.value)
            assertNull(WarningMonitoring.alert.value)
        }
    }

    // B06: simulasikan alarm dihentikan, peringatan lama dan baru, lalu pencabutan;
    // periksa status alarm, peringatan aktif, dan notifikasi pada Robolectric.
    @Test
    fun `TDD-B06 - alarm baru dapat dihentikan tidak berulang dan dicabut bersama notifikasi`() {
        prepareMonitoring()
        val controller = Robolectric.buildService(WarningMonitoringService::class.java).create()
        val manager = context.getSystemService(NotificationManager::class.java)
        try {
            val service = controller.get()
            service.warningSource = { awaitCancellation() }
            service.acceptWarnings(token, listOf(warning(5, "high")))
            assertTrue(WarningMonitoring.ringing.value)
            assertNotNull(shadowOf(manager).getNotification(WarningNotifications.ALERT_ID))
            service.onStartCommand(Intent(context, WarningMonitoringService::class.java).setAction(WarningMonitoringService.STOP_ALARM), 0, 1)
            assertFalse(WarningMonitoring.ringing.value)
            assertEquals(5, WarningMonitoring.alert.value?.id)
            assertNotNull(shadowOf(manager).getNotification(WarningNotifications.ALERT_ID))
            service.acceptWarnings(token, listOf(warning(5, "high")))
            assertFalse(WarningMonitoring.ringing.value)
            service.acceptWarnings(token, listOf(warning(5, "high"), warning(6, "critical")))
            assertTrue(WarningMonitoring.ringing.value)
            assertEquals(6, WarningMonitoring.alert.value?.id)
            service.acceptWarnings(token, emptyList())
            assertFalse(WarningMonitoring.ringing.value)
            assertNull(WarningMonitoring.alert.value)
            assertNull(shadowOf(manager).getNotification(WarningNotifications.ALERT_ID))
        } finally {
            controller.destroy()
        }
    }

    // Buat data contoh peringatan untuk berbagai skenario tes.
    private fun warning(id: Int, severity: String, createdAt: String = "2026-09-18T03:00:00.000000Z") =
        PeringatanDini(id = id, type = "admin_broadcast", title = "Peringatan $id",
            description = "Deskripsi peringatan $id", severity = severity, createdAt = createdAt)
}
