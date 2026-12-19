package com.dicoding.gunungkerinci

import com.dicoding.gunungkerinci.data.local.sos.PendingChatDao
import com.dicoding.gunungkerinci.data.local.sos.PendingChatEntity
import com.dicoding.gunungkerinci.data.repository.SosChatRepository
import com.dicoding.gunungkerinci.data.sync.SosQueueRule
import com.dicoding.gunungkerinci.network.ApiService
import com.dicoding.gunungkerinci.ui.panic_button.DisasterReportValidator
import com.dicoding.gunungkerinci.ui.panic_button.SosCallTarget
import com.dicoding.gunungkerinci.model.SosCallOption
import com.dicoding.gunungkerinci.ui.panic_button.SosTriggerValidator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Retrofit
import java.io.IOException

/** Enam skenario skripsi TDD-C01 sampai TDD-C06; antrean lokal bukan bukti penerimaan server. */
class SosTddTest {

    // C01: periksa koordinat dan tingkat SOS yang valid maupun tidak valid.
    @Test
    fun `TDD-C01 - lokasi dan tingkat bahaya SOS harus valid`() {
        for (severity in listOf("low", "medium", "high")) {
            assertNull(SosTriggerValidator.error(-1.6975, 101.2635, severity, null))
        }
        for ((lat, lon) in listOf(null to 101.2635, -1.6975 to null, 999.0 to 101.2635, -1.6975 to 200.0, Double.NaN to 101.2635)) {
            assertNotNull("Koordinat tidak valid harus ditolak", SosTriggerValidator.error(lat, lon, "high", null))
        }
        assertNotNull("Tingkat bahaya di luar ketentuan harus ditolak", SosTriggerValidator.error(-1.6975, 101.2635, "extreme", null))
    }

    // C02: periksa pilihan tautan kontak pertama dan kondisi kosong.
    @Test
    fun `TDD-C02 - kontak petugas menyiapkan nomor tujuan dan kontak kosong tidak menghasilkan tujuan`() {
        val contact = SosCallOption("Petugas", "+628123456789", null, "tel:+628123456789")
        assertEquals("tel:+628123456789", SosCallTarget.prepare(listOf(contact)))
        assertNull(SosCallTarget.prepare(emptyList()))
        assertNull(SosCallTarget.prepare(listOf(contact.copy(telLink = null))))
        assertNull(SosCallTarget.prepare(listOf(contact.copy(telLink = ""))))
    }

    // C03: periksa isian wajib serta kehadiran, format, dan ukuran lampiran.
    @Test
    fun `TDD-C03 - laporan memerlukan isian wajib dan lampiran yang sesuai`() {
        assertNull(DisasterReportValidator.error("Banjir", "Deskripsi", "Pos 1", "image/jpeg", 5L * 1024 * 1024))
        assertNull(DisasterReportValidator.error("Banjir", "Deskripsi", "Pos 1", "image/png", 1024L))
        assertNotNull("Jenis bencana kosong harus ditolak", DisasterReportValidator.error("", "Deskripsi", "Pos 1", "image/jpeg", 1000L))
        assertNotNull("Deskripsi kosong harus ditolak", DisasterReportValidator.error("Banjir", "", "Pos 1", "image/jpeg", 1000L))
        assertNotNull("Keterangan lokasi kosong harus ditolak", DisasterReportValidator.error("Banjir", "Deskripsi", "", "image/jpeg", 1000L))
        assertNotNull("Laporan tanpa lampiran harus ditolak", DisasterReportValidator.error("Banjir", "Deskripsi", "Pos 1", null, null))
        assertNotNull("Lampiran kosong harus ditolak", DisasterReportValidator.error("Banjir", "Deskripsi", "Pos 1", "   ", 1000L))
        assertNotNull("Format lampiran tidak sesuai harus ditolak", DisasterReportValidator.error("Banjir", "Deskripsi", "Pos 1", "application/pdf", 1000L))
        assertNotNull("Ukuran lampiran 0 byte harus ditolak", DisasterReportValidator.error("Banjir", "Deskripsi", "Pos 1", "image/jpeg", 0L))
        assertNotNull("Ukuran lampiran melebihi batas harus ditolak", DisasterReportValidator.error("Banjir", "Deskripsi", "Pos 1", "image/jpeg", 6L * 1024 * 1024))
    }

    // C04: periksa aturan pemilihan error jaringan untuk antrean.
    @Test
    fun `TDD-C04 - hanya kegagalan jaringan memutuskan penyimpanan SOS ke antrean`() {
        assertTrue(SosQueueRule.simpanOffline(IOException("no network")))
        assertFalse(SosQueueRule.simpanOffline(RuntimeException("server menolak")))
    }

    // C05: bedakan kode yang dapat dicoba ulang dari penolakan permanen.
    @Test
    fun `TDD-C05 - kegagalan sementara dicoba ulang dan penolakan permanen tidak dianggap terkirim`() {
        assertTrue(SosQueueRule.harusKirimUlang(code = null, error = IOException("timeout")))
        for (code in listOf(401, 408, 429, 500, 503)) {
            assertTrue("HTTP $code dapat dicoba kembali", SosQueueRule.harusKirimUlang(code, error = null))
        }
        for (code in listOf(403, 422)) {
            assertFalse("HTTP $code tidak dicoba ulang", SosQueueRule.harusKirimUlang(code, error = null))
        }
    }

    // C06: gunakan DAO palsu untuk memeriksa pemisahan antrean per sesi.
    @Test
    fun `TDD-C06 - antrean chat terikat sesi SOS dan dapat dihapus tanpa menyatakan terkirim`() = runBlocking {
        val api = Retrofit.Builder().baseUrl("http://localhost/").build().create(ApiService::class.java)
        val repository = SosChatRepository(api, pendingChatDao = FakePendingChatDao())
        assertTrue(repository.savePendingChat("user:test", 7, "text", "Tolong, butuh bantuan", null))
        assertTrue(repository.savePendingChat("user:test", 8, "text", "Pesan sesi lain", null))
        val pesan = repository.observePendingChats("user:test", 7).first().single()
        assertEquals(7, pesan.sosId)
        assertEquals("Tolong, butuh bantuan", pesan.content)
        assertEquals("PENDING", pesan.syncStatus)
        repository.deletePendingChat(pesan.id, "user:test")
        assertTrue(repository.observePendingChats("user:test", 7).first().isEmpty())
        assertEquals("Pesan sesi lain", repository.observePendingChats("user:test", 8).first().single().content)
    }

    private class FakePendingChatDao : PendingChatDao {
        private val chats = mutableListOf<PendingChatEntity>()

        override suspend fun upsert(chat: PendingChatEntity) {
            chats.removeAll { it.id == chat.id }
            chats += chat
        }

        override suspend fun delete(id: String, ownerKey: String) {
            chats.removeAll { it.id == id && it.ownerKey == ownerKey }
        }

        override suspend fun getPendingSync(ownerKey: String, pending: String, failed: String) = emptyList<PendingChatEntity>()
        override suspend fun getPendingForSos(sosId: Int, ownerKey: String) = chats.filter { it.sosId == sosId && it.ownerKey == ownerKey }
        override fun observePendingForSos(sosId: Int, ownerKey: String) = flowOf(chats.filter { it.sosId == sosId && it.ownerKey == ownerKey })
        override suspend fun markFailed(id: String, ownerKey: String) = Unit
        override suspend fun markRejected(id: String, ownerKey: String, reason: String) = Unit
    }
}
