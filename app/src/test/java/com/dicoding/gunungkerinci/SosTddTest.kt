package com.dicoding.gunungkerinci

import com.dicoding.gunungkerinci.data.local.sos.PendingChatDao
import com.dicoding.gunungkerinci.data.local.sos.PendingChatEntity
import com.dicoding.gunungkerinci.data.repository.SosChatRepository
import com.dicoding.gunungkerinci.data.sync.SosQueueRule
import com.dicoding.gunungkerinci.model.SosCallOption
import com.dicoding.gunungkerinci.network.ApiService
import com.dicoding.gunungkerinci.ui.panic_button.DisasterReportValidator
import com.dicoding.gunungkerinci.ui.panic_button.SosCallTarget
import com.dicoding.gunungkerinci.ui.panic_button.SosTriggerValidator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Retrofit
import java.io.IOException

/**
 * Suite TDD SOS (tepat 9 kasus uji: 3 Positif, 4 Negatif, 2 Batas).
 * Diselaraskan dengan kode final satria-bahari.
 */
class SosTddTest {

    // 1. C01 [Positif]
    @Test
    fun `TDD-C01 Positif - pemicu SOS dengan koordinat dan tingkat bahaya valid diterima`() {
        for (severity in listOf("low", "medium", "high")) {
            assertNull(SosTriggerValidator.error(-1.6975, 101.2635, severity, null))
        }
    }

    // 2. C02 [Positif]
    @Test
    fun `TDD-C02 Positif - kontak petugas dengan tautan telepon valid menghasilkan nomor tujuan`() {
        val contact = SosCallOption("Petugas", "+628123456789", null, "tel:+628123456789")
        assertEquals("tel:+628123456789", SosCallTarget.prepare(listOf(contact)))
    }

    // 3. C06 [Positif]
    @Test
    fun `TDD-C06 Positif - pesan chat SOS valid tersimpan di antrean sesuai sesi dan bisa dihapus`() = runBlocking {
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

    // 4. C01 [Negatif]
    @Test
    fun `TDD-C01 Negatif - koordinat NaN di luar rentang atau tingkat bahaya tidak valid ditolak`() {
        for ((lat, lon) in listOf(null to 101.2635, -1.6975 to null, 999.0 to 101.2635, -1.6975 to 200.0, Double.NaN to 101.2635)) {
            assertEquals("Lokasi GPS tidak valid", SosTriggerValidator.error(lat, lon, "high", null))
        }
        assertEquals("Tingkat SOS tidak valid", SosTriggerValidator.error(-1.6975, 101.2635, "extreme", null))
    }

    // 5. C02 [Negatif]
    @Test
    fun `TDD-C02 Negatif - daftar kontak kosong atau tautan telepon kosong ditolak`() {
        val contact = SosCallOption("Petugas", "+628123456789", null, "tel:+628123456789")
        assertNull(SosCallTarget.prepare(emptyList()))
        assertNull(SosCallTarget.prepare(listOf(contact.copy(telLink = null))))
        assertNull(SosCallTarget.prepare(listOf(contact.copy(telLink = ""))))
    }

    // 6. C03 [Negatif]
    @Test
    fun `TDD-C03 Negatif - laporan bencana tanpa isian wajib tanpa lampiran format salah atau 0 byte ditolak`() {
        assertNotNull("Jenis bencana kosong harus ditolak", DisasterReportValidator.error("", "Deskripsi", "Pos 1", "image/jpeg", 1000L))
        assertNotNull("Deskripsi kosong harus ditolak", DisasterReportValidator.error("Banjir", "", "Pos 1", "image/jpeg", 1000L))
        assertNotNull("Keterangan lokasi kosong harus ditolak", DisasterReportValidator.error("Banjir", "Deskripsi", "", "image/jpeg", 1000L))
        assertNotNull("Laporan tanpa lampiran harus ditolak", DisasterReportValidator.error("Banjir", "Deskripsi", "Pos 1", null, null))
        assertNotNull("Format lampiran tidak sesuai harus ditolak", DisasterReportValidator.error("Banjir", "Deskripsi", "Pos 1", "application/pdf", 1000L))
        assertNotNull("Ukuran lampiran 0 byte harus ditolak", DisasterReportValidator.error("Banjir", "Deskripsi", "Pos 1", "image/jpeg", 0L))
        assertNotNull("Ukuran lampiran melebihi batas harus ditolak", DisasterReportValidator.error("Banjir", "Deskripsi", "Pos 1", "image/jpeg", 6L * 1024 * 1024))
    }

    // 7. C06 [Negatif]
    @Test
    fun `TDD-C06 Negatif - antrean chat SOS tanpa identitas pemilik ditolak`() = runBlocking {
        val api = Retrofit.Builder().baseUrl("http://localhost/").build().create(ApiService::class.java)
        val repository = SosChatRepository(api, pendingChatDao = FakePendingChatDao())
        assertFalse(repository.savePendingChat("   ", 7, "text", "Tolong", null))
        assertFalse(repository.savePendingChat("", 7, "text", "Tolong", null))
    }

    // 8. C04 [Batas]
    @Test
    fun `TDD-C04 Batas - hanya kegagalan jaringan yang menyimpan SOS ke antrean offline`() {
        assertTrue(SosQueueRule.simpanOffline(IOException("no network")))
        assertFalse(SosQueueRule.simpanOffline(RuntimeException("server menolak")))
    }

    // 9. C05 [Batas]
    @Test
    fun `TDD-C05 Batas - gagal sementara dicoba ulang dan penolakan permanen menghentikan pengiriman ulang`() {
        assertTrue(SosQueueRule.harusKirimUlang(code = null, error = IOException("timeout")))
        for (code in listOf(401, 408, 429, 500, 503)) {
            assertTrue("HTTP $code dapat dicoba kembali", SosQueueRule.harusKirimUlang(code, error = null))
        }
        for (code in listOf(403, 422)) {
            assertFalse("HTTP $code tidak dicoba ulang", SosQueueRule.harusKirimUlang(code, error = null))
        }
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
