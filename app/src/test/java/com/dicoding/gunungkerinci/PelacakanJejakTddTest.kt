package com.dicoding.gunungkerinci

import com.dicoding.gunungkerinci.data.local.checkpoint.CheckpointLogDao
import com.dicoding.gunungkerinci.data.local.checkpoint.CheckpointLogEntity
import com.dicoding.gunungkerinci.data.local.checkpoint.checkpointId
import com.dicoding.gunungkerinci.data.repository.TrackingRepository
import com.dicoding.gunungkerinci.data.sync.CheckpointSyncResult
import com.dicoding.gunungkerinci.data.sync.classifyCheckpointResponse
import com.dicoding.gunungkerinci.model.*
import com.dicoding.gunungkerinci.network.ApiService
import com.dicoding.gunungkerinci.ui.pelacakan_jejak.*
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import retrofit2.Response
import retrofit2.Retrofit

/**
 * Suite TDD Pelacakan Jejak (tepat 11 kasus uji: 4 Positif, 4 Negatif, 3 Batas).
 * Diselaraskan dengan kode final satria-bahari (format QR berbasis jalur dan nama pos).
 */
class PelacakanJejakTddTest {

    private fun qrCoordinator() = QrCheckInCoordinator(
        isAlreadyRecorded = { false },
        send = { _, _, _ -> error("tidak dipanggil saat prepare") },
        shouldQueue = { _, _ -> false },
        saveToQueue = { _, _, _ -> false }
    )

    private fun qrInput(raw: String?) = QrCheckInInput(
        rawValue = raw,
        latitude = -1.7312,
        longitude = 101.2645,
        altitude = null,
        accuracy = null,
        batteryLevel = null,
        locationRecordedAt = null,
        expectedPostId = null,
        expectedPhase = null,
        activePhase = TrackingPhase.NAIK.serialized,
        nearbyPostId = null,
        nearbyPostName = null,
        postName = { if (it == 4) "Batu Lumut" else null },
        postForQr = { qr -> if (qr == "TNKS_CHECKPOINT:KERSIK-BATU-LUMUT") 4 else null }
    )

    // 1. A01 [Positif]
    @Test
    fun `TDD-A01 Positif - QR pos berformat valid terbaca dan menghasilkan identitas pos`() {
        val hasil = qrCoordinator().prepare(qrInput("TNKS_CHECKPOINT:KERSIK-BATU-LUMUT"))
        assertEquals(QrCheckInPreparation.Ready(postId = 4, phase = TrackingPhase.NAIK.serialized), hasil)
    }

    // 2. A03 [Positif]
    @Test
    fun `TDD-A03 Positif - posisi pendaki di dalam dan di luar radius pos terdeteksi benar`() {
        val dekat = GpsNearestPost(id = 4, nama = "Puncak Kerinci", distanceMeters = 12.0, withinRadius = true, radiusMeter = 50)
        assertTrue(GpsGateMapper.toGateState(dekat) is GpsGateState.DalamRadius)
        assertTrue(GpsGateMapper.toGateState(dekat.copy(distanceMeters = 500.0, withinRadius = false)) is GpsGateState.LuarRadius)
    }

    // 3. A04 [Positif]
    @Test
    fun `TDD-A04 Positif - urutan rute naik dan turun tanpa menggandakan puncak dan progres maju`() {
        val visits = TrackingVisitUiMapper.fromPosts(
            listOf(
                post(3, "Puncak Kerinci", 3).copy(isSummit = true),
                post(1, "Pos 1", 1),
                post(2, "Pos 2", 2)
            )
        )
        assertEquals(listOf("naik:1", "naik:2", "naik:3", "turun:2", "turun:1"), visits.map { it.visitKey })
        assertEquals(1, visits.count { it.isSummit })

        val awal = TrackingVisitUiMapper.project(hiker("p1", "Budi").copy(visits = visits), emptyList())
        val naikSelesai = visits.map { it.copy(completed = it.phase == "naik") }
        val turun = TrackingVisitUiMapper.project(awal.copy(visits = naikSelesai), emptyList())
        assertEquals("turun", turun.trackingPhase)
        assertEquals(PhaseProgress(3, 3, 100), turun.ascentProgress)
        assertEquals(PhaseProgress(0, 2, 0), turun.descentProgress)
        assertEquals(PhaseProgress(3, 5, 60), turun.overallProgress)
        assertEquals("turun:2", turun.nextVisitKey)
    }

    // 4. A07 [Positif]
    @Test
    fun `TDD-A07 Positif - pembatalan menghapus kunjungan terpilih tanpa menghapus fase lain`() = runBlocking {
        val repository = TrackingRepository(apiTidakDipakai(), checkpointLogDao = FakeCheckpointLogDao())
        repository.saveServerLogId("booking-1", "pendaki-1", 4, "naik", serverId = 15, method = "qr")
        repository.saveServerLogId("booking-1", "pendaki-1", 4, "turun", serverId = 16, method = "qr")
        assertTrue(repository.hasCheckedIn("booking-1", "pendaki-1", 4, "naik"))

        repository.deleteCheckInLocal("booking-1", "pendaki-1", 4, "naik")
        assertFalse(repository.hasCheckedIn("booking-1", "pendaki-1", 4, "naik"))
        assertNull(repository.getServerLogId("booking-1", "pendaki-1", 4, "naik"))
        assertTrue(repository.hasCheckedIn("booking-1", "pendaki-1", 4, "turun"))
        assertEquals(16, repository.getServerLogId("booking-1", "pendaki-1", 4, "turun"))
    }

    // 5. A01 [Negatif]
    @Test
    fun `TDD-A01 Negatif - QR kosong atau tidak cocok data pos ditolak`() {
        val coordinator = qrCoordinator()
        assertTrue(coordinator.prepare(qrInput("bukan-qr-checkpoint")) is QrCheckInPreparation.Invalid)
        for (qr in listOf(null, "", "   ")) {
            assertTrue(coordinator.prepare(qrInput(qr)) is QrCheckInPreparation.Invalid)
        }
    }

    // 6. A02 [Negatif]
    @Test
    fun `TDD-A02 Negatif - koordinat kosong NaN tak hingga atau di luar rentang ditolak`() {
        val qr = "TNKS_CHECKPOINT:KERSIK-BATU-LUMUT"
        assertNotNull("Latitude kosong harus ditolak", CheckpointQrCheckInValidator.errorMessage(qr, null, 101.2635))
        assertNotNull("Longitude kosong harus ditolak", CheckpointQrCheckInValidator.errorMessage(qr, -1.6975, null))
        assertEquals("Latitude tidak valid", CheckpointQrCheckInValidator.errorMessage(qr, Double.NaN, 101.2635))
        assertEquals("Longitude tidak valid", CheckpointQrCheckInValidator.errorMessage(qr, -1.6975, Double.POSITIVE_INFINITY))
        assertEquals("Latitude tidak valid", CheckpointQrCheckInValidator.errorMessage(qr, -100.0, 101.2635))
        assertEquals("Longitude tidak valid", CheckpointQrCheckInValidator.errorMessage(qr, -1.6975, 200.0))
    }

    // 7. A05 [Negatif]
    @Test
    fun `TDD-A05 Negatif - identitas kunjungan dan respons server tidak sesuai ditolak`() {
        val log = logCheckpoint("booking-1", "pendaki-1", 4).copy(clientEventId = "event-1")
        val data = CheckpointData(
            checkpointLogId = 15,
            clientEventId = "event-1",
            pendakiId = "pendaki-1",
            phase = "naik",
            post = CheckpointQrPost(4, "Pos 4", 4),
            visitKey = "naik:4"
        )
        assertTrue(runCatching { data.requireIdentity("pendaki-tiket-lain", 4, "naik", "event-1") }.exceptionOrNull() is CheckpointApiException)
        assertEquals(CheckpointSyncResult.Rejected, classifyCheckpointResponse(duplicateResponse("turun:4"), log, "event-1"))
        assertEquals(
            CheckpointSyncResult.Rejected,
            classifyCheckpointResponse(
                Response.success(CheckpointResponse(true, null, data.copy(pendakiId = "pendaki-2"), null)),
                log,
                "event-1"
            )
        )
        assertEquals(
            CheckpointSyncResult.Rejected,
            classifyCheckpointResponse(
                Response.error<CheckpointResponse>(403, "{}".toResponseBody("application/json".toMediaType())),
                log,
                "event-1"
            )
        )
    }

    // 8. A06 [Negatif]
    @Test
    fun `TDD-A06 Negatif - check-in pos dan fase tidak sesuai seleksi atau fase aktif ditolak`() {
        assertNotNull(CheckpointQrCheckInValidator.selectionError(selectedPostId = 4, scannedPostId = 5))
        assertNotNull(CheckpointQrCheckInValidator.phaseError(selectedPhase = "turun", activePhase = "naik"))
        assertNotNull(
            CheckpointQrCheckInValidator.errorMessage(
                qrCodeValue = "TNKS_CHECKPOINT:KERSIK-BATU-LUMUT",
                latitude = -1.6975,
                longitude = 101.2635,
                qrPostId = 4,
                qrPostName = "Batu Lumut",
                posTerdekatId = 5,
                posTerdekatName = "Pondok Panorama"
            )
        )
    }

    // 9. A03 [Batas]
    @Test
    fun `TDD-A03 Batas - jarak tepat pada batas radius tetap terdeteksi sesuai status radius`() {
        val tepatBatas = GpsNearestPost(id = 4, nama = "Batu Lumut", distanceMeters = 50.0, withinRadius = true, radiusMeter = 50)
        val state = GpsGateMapper.toGateState(tepatBatas)
        assertTrue(state is GpsGateState.DalamRadius)
        assertEquals(50.0, (state as GpsGateState.DalamRadius).distanceMeters, 0.0)
    }

    // 10. A06 [Batas]
    @Test
    fun `TDD-A06 Batas - kehadiran server dan antrean lokal hanya berlaku pada pos dan fase yang sesuai`() {
        val visits = TrackingVisitUiMapper.fromPosts(listOf(post(1, "Pos 1", 1), post(4, "Puncak", 2).copy(isSummit = true)))
        val hikers = listOf(
            hiker("anggota-1", "Ani"),
            hiker("anggota-2", "Budi").copy(visits = visits.map { it.copy(completed = it.visitKey == "naik:4") }),
            hiker("anggota-3", "Cici")
        )
        val marks = listOf(LocalMemberMark(postId = 4, pendakiId = "anggota-1", pending = true, phase = "naik"))
        val members = TrackingProgressUiMapper.toMembers(
            hikers = hikers,
            postId = 4,
            phase = "naik",
            localMarks = marks,
            notes = emptyList(),
            localNotes = emptyList()
        )
        assertTrue(members[0].checked && members[0].pending)
        assertTrue(members[1].checked && !members[1].pending)
        assertFalse(members[2].checked)

        val faseLain = TrackingProgressUiMapper.toMembers(hikers, 4, "turun", marks, emptyList(), emptyList())
        assertTrue(faseLain.none { it.checked || it.pending })
    }

    // 11. A04/A06 [Batas]
    @Test
    fun `TDD-A04 dan A06 Batas - kunjungan naik dan turun di pos sama tersimpan terpisah per fase`() = runBlocking {
        val dao = FakeCheckpointLogDao()
        val repository = TrackingRepository(apiTidakDipakai(), checkpointLogDao = dao)
        dao.upsert(logCheckpoint("booking-1", "pendaki-1", 4).copy(phase = "naik"))
        assertTrue(repository.hasCheckedIn("booking-1", "pendaki-1", 4, "naik"))
        assertFalse(repository.hasCheckedIn("booking-1", "pendaki-1", 4, "turun"))
        assertFalse(repository.hasCheckedIn("booking-1", "pendaki-1", 5, "naik"))
    }

    private fun duplicateResponse(visitKey: String) = Response.error<CheckpointResponse>(
        409,
        """{"success":false,"errors":{"code":"CHECKPOINT_ALREADY_RECORDED","visit_key":"$visitKey","checkpoint_log_id":15}}"""
            .toResponseBody("application/json".toMediaType())
    )

    private fun post(id: Int, nama: String, urutan: Int) = TrackingPost(
        id = id,
        nama = nama,
        urutan = urutan,
        latitude = "-1.6975",
        longitude = "101.2635",
        altitude = null,
        radiusMeter = null
    )

    private fun hiker(id: String, nama: String) = TrackingProgressHiker(
        pendakiId = id,
        nama = nama,
        isLeader = false,
        trackingPhase = TrackingPhase.NAIK.serialized,
        nextVisitKey = null,
        ascentProgress = PhaseProgress(0, 3, 0),
        descentProgress = PhaseProgress(0, 2, 0),
        overallProgress = PhaseProgress(0, 5, 0),
        routeReturnCompleted = false,
        visits = emptyList()
    )

    private fun logCheckpoint(bookingId: String, pendakiId: String, postId: Int) =
        CheckpointLogEntity(
            id = checkpointId(bookingId, pendakiId, postId, TrackingPhase.NAIK.serialized),
            serverId = null,
            bookingId = bookingId,
            pendakiId = pendakiId,
            postId = postId,
            phase = TrackingPhase.NAIK.serialized,
            method = "qr",
            latitude = -1.6975,
            longitude = 101.2635,
            checkedAt = 1_000L
        )

    private fun apiTidakDipakai(): ApiService =
        Retrofit.Builder().baseUrl("http://localhost/").build().create(ApiService::class.java)

    private class FakeCheckpointLogDao : CheckpointLogDao {
        private val logs = mutableListOf<CheckpointLogEntity>()

        override suspend fun upsert(log: CheckpointLogEntity) {
            logs.removeAll { it.id == log.id }
            logs += log
        }

        override suspend fun countExistingCheckIn(bookingId: String, pendakiId: String, postId: Int, phase: String): Int =
            logs.count { it.bookingId == bookingId && it.pendakiId == pendakiId && it.postId == postId && it.phase == phase }

        override suspend fun getPendingSync(pending: String, failed: String) = error("tidak dipakai")
        override suspend fun getLastCheckpoint(bookingId: String) = error("tidak dipakai")
        override suspend fun updateStatus(id: String, status: String) = error("tidak dipakai")
        override suspend fun setClientEventId(id: String, clientEventId: String) = error("tidak dipakai")
        override suspend fun markSent(id: String, serverId: Int?, status: String) = error("tidak dipakai")
        override suspend fun markFailed(id: String, status: String) = error("tidak dipakai")
        override suspend fun markPermanentFailure(id: String) = error("tidak dipakai")
        override suspend fun resetStuckSyncing() = error("tidak dipakai")
        override suspend fun resetRetriableFailures(bookingId: String): Int = error("tidak dipakai")
        override suspend fun getAscentLogs(bookingId: String, pendakiId: String) = error("tidak dipakai")
        override suspend fun countSentSummit(bookingId: String, pendakiId: String): Int = error("tidak dipakai")

        override suspend fun getServerId(bookingId: String, pendakiId: String, postId: Int, phase: String): Int? =
            logs.firstOrNull {
                it.bookingId == bookingId && it.pendakiId == pendakiId &&
                    it.postId == postId && it.phase == phase && it.serverId != null
            }?.serverId

        override suspend fun deleteCheckIn(bookingId: String, pendakiId: String, postId: Int, phase: String) {
            logs.removeAll { it.bookingId == bookingId && it.pendakiId == pendakiId && it.postId == postId && it.phase == phase }
        }

        override suspend fun getLog(bookingId: String, pendakiId: String, postId: Int, phase: String): CheckpointLogEntity? =
            logs.lastOrNull { it.bookingId == bookingId && it.pendakiId == pendakiId && it.postId == postId && it.phase == phase }

        override suspend fun getByBooking(bookingId: String): List<CheckpointLogEntity> =
            logs.filter { it.bookingId == bookingId }

        override fun observeByBooking(bookingId: String) =
            kotlinx.coroutines.flow.flowOf(logs.filter { it.bookingId == bookingId })

        override suspend fun removeStaleServerLogs(bookingId: String, pendakiId: String, serverIds: List<Int>) {
            logs.removeAll { it.bookingId == bookingId && it.pendakiId == pendakiId && it.syncStatus == "SENT" && it.serverId !in serverIds }
        }
    }
}
