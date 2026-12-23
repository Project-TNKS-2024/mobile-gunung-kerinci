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

/**
 * Suite TDD Peringatan Dini Bahaya (tepat 9 kasus uji: 3 Positif, 2 Negatif, 4 Batas).
 * Diselaraskan dengan kode final satria-bahari.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
@LooperMode(LooperMode.Mode.PAUSED)
class PeringatanDiniTddTest {
    private lateinit var context: Context
    private val token = "tdd-warning-session"

    private fun prepareMonitoring() {
        context = ApplicationProvider.getApplicationContext()
        UserPreference(context).saveToken(token)
        WarningReceiptStore(context).clear()
        WarningMonitoring.enable(context)
        shadowOf(context.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(true)
        WarningNotifications.createChannels(context)
    }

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

    // 1. B02 [Positif]
    @Test
    fun `TDD-B02 Positif - peringatan tingkat bahaya tertinggi dan terbaru dipilih`() {
        val lama = warning(1, "high", "2026-09-18T03:00:00.000000Z")
        val baru = warning(2, "high", "2026-09-18T05:00:00.000000Z")
        assertEquals(3, PeringatanDiniSelector.select(listOf(lama, baru, warning(3, "critical")))?.id)
        assertEquals(2, PeringatanDiniSelector.select(listOf(lama, baru))?.id)
    }

    // 2. B03 [Positif]
    @Test
    fun `TDD-B03 Positif - popup ditutup tidak muncul ulang otomatis data tetap ada dan bisa dibuka manual`() {
        val w = warning(5, "high")
        val (awal, shownId) = PeringatanDiniReducer.onNewWarnings(PeringatanDiniUiState(), listOf(w), null)
        assertTrue(awal.popupVisible)
        assertEquals(5, shownId)
        val ditutup = PeringatanDiniReducer.dismissPopup(awal)
        assertFalse(ditutup.popupVisible)
        assertEquals(w, ditutup.activeWarning)
        val (polling, _) = PeringatanDiniReducer.onNewWarnings(ditutup, listOf(w), shownId)
        assertFalse(polling.popupVisible)
        val dibuka = PeringatanDiniReducer.showPopup(polling)
        assertTrue(dibuka.popupVisible)
    }

    // 3. B06 [Positif]
    @Test
    fun `TDD-B06 Positif - peringatan baru menyalakan alarm dan alarm bisa dihentikan tanpa hapus notifikasi`() {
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
        } finally {
            controller.destroy()
        }
    }

    // 4. B05 [Negatif]
    @Test
    fun `TDD-B05 Negatif - respons HTTP 401 dan 403 membersihkan peringatan dan menghentikan pemantauan`() {
        prepareMonitoring()
        for (code in listOf(401, 403)) {
            WarningReceiptStore(context).clear()
            val awal = PeringatanDiniReducer.showPopup(PeringatanDiniReducer.fromCache(listOf(warning(5, "high")), "14.30"))
            val ditolak = PeringatanDiniReducer.fromError(awal, "Tidak dapat diakses ($code)", isTerminal = true)
            assertNull(ditolak.activeWarning)
            assertFalse(ditolak.popupVisible)
            assertFalse(ditolak.isStale)
            val controller = Robolectric.buildService(WarningMonitoringService::class.java).create()
            try {
                val service = controller.get()
                service.acceptWarnings(token, listOf(warning(5, "high")))
                service.warningSource = { Result.failure(PeringatanDiniApiException(code, "Sesi tidak berlaku")) }
                service.onStartCommand(Intent(context, WarningMonitoringService::class.java), 0, 1)
                assertTrue("Respons HTTP $code meminta layanan berhenti", shadowOf(service).isStoppedBySelf)
            } finally {
                controller.destroy()
            }
        }
    }

    // 5. B04 [Negatif]
    @Test
    fun `TDD-B04 Negatif - gangguan jaringan tidak menghapus peringatan aktif terakhir`() {
        val cache = PeringatanDiniReducer.fromCache(listOf(warning(5, "high")), "14.30")
        val gagal = PeringatanDiniReducer.fromError(cache, "timeout", isTerminal = false)
        assertEquals(5, gagal.activeWarning?.id)
        assertEquals("14.30", gagal.lastUpdatedAt)
    }

    // 6. B01 [Batas]
    @Test
    fun `TDD-B01 Batas - daftar peringatan kosong dan pencabutan membersihkan peringatan serta popup`() {
        val (kosong, kosongShownId) = PeringatanDiniReducer.onNewWarnings(PeringatanDiniUiState(), emptyList(), null)
        assertNull(kosong.activeWarning)
        assertFalse(kosong.popupVisible)
        assertNull(kosongShownId)

        val (sebelumnya, shownIdSebelum) = PeringatanDiniReducer.onNewWarnings(PeringatanDiniUiState(), listOf(warning(5, "high")), null)
        val (hasil, shownId) = PeringatanDiniReducer.onNewWarnings(sebelumnya, emptyList(), shownIdSebelum)
        assertNull(hasil.activeWarning)
        assertFalse(hasil.popupVisible)
        assertNull(shownId)
    }

    // 7. B02 [Batas]
    @Test
    fun `TDD-B02 Batas - urutan waktu peringatan akurat lintas zona waktu ISO-8601`() {
        val wibLama = warning(1, "high", "2026-09-18T06:00:00+07:00") // 23:00Z sebelumnya
        val utcBaru = warning(2, "high", "2026-09-18T01:00:00Z")     // 08:00+07:00 (lebih baru)
        assertEquals(2, PeringatanDiniSelector.select(listOf(wibLama, utcBaru))?.id)
    }

    // 8. B04 [Batas]
    @Test
    fun `TDD-B04 Batas - pembaruan gagal sementara menandai cache sebagai usang`() {
        val cache = PeringatanDiniReducer.fromCache(listOf(warning(5, "high")), "14.30")
        val gagal = PeringatanDiniReducer.fromError(cache, "timeout", isTerminal = false)
        assertTrue(gagal.isStale)
    }

    // 9. B03/B06 [Batas]
    @Test
    fun `TDD-B03 dan B06 Batas - peringatan baru menyalakan alarm ulang dan pencabutan membersihkan notifikasi`() {
        prepareMonitoring()
        val controller = Robolectric.buildService(WarningMonitoringService::class.java).create()
        val manager = context.getSystemService(NotificationManager::class.java)
        try {
            val service = controller.get()
            service.warningSource = { awaitCancellation() }
            service.acceptWarnings(token, listOf(warning(5, "high")))
            service.onStartCommand(Intent(context, WarningMonitoringService::class.java).setAction(WarningMonitoringService.STOP_ALARM), 0, 1)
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

    private fun warning(id: Int, severity: String, createdAt: String = "2026-09-18T03:00:00.000000Z") =
        PeringatanDini(
            id = id,
            type = "admin_broadcast",
            title = "Peringatan $id",
            description = "Deskripsi peringatan $id",
            severity = severity,
            createdAt = createdAt
        )
}
