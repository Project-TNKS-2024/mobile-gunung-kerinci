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

/** Skenario TDD-A01 sampai TDD-A10; satu metode per skenario. */
class PelacakanJejakTddTest {

    @Test
    fun `TDD-A01 - QR valid terbaca sedangkan format salah dan kosong ditolak`() {
        assertEquals(4, CheckpointQrParser.parse("TNKS_CHECKPOINT:4")?.postId)
        assertNull(CheckpointQrCheckInValidator.errorMessage("TNKS_CHECKPOINT:4"))
        assertNull(CheckpointQrParser.parse("bukan-qr-checkpoint"))
        for (qr in listOf(null, "", "   ")) {
            assertNull(CheckpointQrParser.parse(qr))
            assertEquals("QR code tidak boleh kosong", CheckpointQrCheckInValidator.errorMessage(qr))
        }
    }

    @Test
    fun `TDD-A02 - koordinat valid diterima dan koordinat QR boleh tidak diisi`() {
        assertNull(CheckpointQrCheckInValidator.errorMessage("TNKS_CHECKPOINT:4", -1.6975, 101.2635))
        assertNull(CheckpointQrCheckInValidator.errorMessage("TNKS_CHECKPOINT:4"))
        assertEquals("Latitude tidak valid", CheckpointQrCheckInValidator.errorMessage("TNKS_CHECKPOINT:4", -100.0, 101.2635))
        assertEquals("Longitude tidak valid", CheckpointQrCheckInValidator.errorMessage("TNKS_CHECKPOINT:4", -1.6975, 200.0))
    }

    @Test
    fun `TDD-A03 - hasil radius dipetakan sebagai dasar konfirmasi GPS`() {
        val dekat = GpsNearestPost(id = 4, nama = "Puncak Kerinci", distanceMeters = 12.0, withinRadius = true, radiusMeter = 50)
        assertTrue(GpsGateMapper.toGateState(dekat) is GpsGateState.DalamRadius)
        assertTrue(GpsGateMapper.toGateState(dekat.copy(distanceMeters = 500.0, withinRadius = false)) is GpsGateState.LuarRadius)
    }

    @Test
    fun `TDD-A04 - itinerary dan progres membedakan naik turun tanpa menggandakan puncak`() {
        val visits = TrackingVisitUiMapper.fromPosts(listOf(
            post(3, "Puncak Kerinci", 3).copy(isSummit = true),
            post(1, "Pos 1", 1), post(2, "Pos 2", 2)
        ))
        assertEquals(listOf("naik:1", "naik:2", "naik:3", "turun:2", "turun:1"), visits.map { it.visitKey })
        assertEquals(1, visits.count { it.isSummit })
        val awal = TrackingVisitUiMapper.project(hikerV2("p1", "Budi").copy(visits = visits), emptyList())
        val uiAwal = TrackingVisitUiMapper.toCheckpointUi(awal.visits, awal.nextVisitKey, listOf(awal))
        assertEquals("naik:1", uiAwal.single { it.isNext }.visitKey)
        assertTrue(uiAwal.filter { it.phase == "turun" }.all { it.state == CheckpointState.Upcoming })

        val naikSelesai = visits.map { it.copy(completed = it.phase == "naik") }
        val turun = TrackingVisitUiMapper.project(awal.copy(visits = naikSelesai), emptyList())
        assertEquals("turun", turun.trackingPhase)
        assertEquals(PhaseProgress(3, 3, 100), turun.ascentProgress)
        assertEquals(PhaseProgress(0, 2, 0), turun.descentProgress)
        assertEquals(PhaseProgress(3, 5, 60), turun.overallProgress)
        assertEquals("turun:2", turun.nextVisitKey)
        val uiTurun = TrackingVisitUiMapper.toCheckpointUi(turun.visits, turun.nextVisitKey, listOf(turun))
        assertEquals("turun:2", uiTurun.single { it.isNext }.visitKey)
        assertEquals(3, uiTurun.count { it.state == CheckpointState.Completed })

        // Day tabs filter actual history/estimates without changing visit identity or event time.
        val today = "2026-10-21"
        val yesterday = "2026-10-20"
        val tomorrow = "2026-10-22"
        val days = TicketUiMapper.toDays(yesterday, tomorrow, today)
        assertTrue(days.first().isAll)
        assertEquals(today, days.single { it.selected }.isoDate)
        fun select(date: String) = days.map { it.copy(selected = !it.isAll && it.isoDate == date) }
        val dated = listOf(
            uiAwal[0].copy(visitKey = "naik:1", state = CheckpointState.Completed, timelineDate = yesterday),
            uiAwal[1].copy(visitKey = "naik:2", state = CheckpointState.Completed, timelineDate = today),
            uiAwal[2].copy(visitKey = "naik:3", state = CheckpointState.Upcoming, isNext = true, timelineDate = tomorrow),
            uiAwal[3].copy(visitKey = "turun:2", state = CheckpointState.Upcoming, timelineDate = today),
            uiAwal[4].copy(visitKey = "turun:1", state = CheckpointState.Upcoming, timelineDate = tomorrow),
            uiAwal[4].copy(visitKey = "turun:0", state = CheckpointState.Upcoming, timelineDate = null)
        )
        assertEquals(listOf("naik:1"), JejakTimelineMapper.forDay(dated, select(yesterday), today).map { it.visitKey })
        assertFalse(JejakTimelineMapper.canCheckIn(select(yesterday), today))
        assertEquals(listOf("naik:2", "naik:3", "turun:2"),
            JejakTimelineMapper.forDay(dated, select(today), today).map { it.visitKey })
        assertTrue(JejakTimelineMapper.canCheckIn(select(today), today))
        assertEquals(listOf("naik:3", "turun:1"),
            JejakTimelineMapper.forDay(dated, select(tomorrow), today).map { it.visitKey })
        assertFalse(JejakTimelineMapper.canCheckIn(select(tomorrow), today))
        val all = days.map { it.copy(selected = it.isAll) }
        assertEquals(dated, JejakTimelineMapper.forDay(dated, all, today))
        assertTrue(JejakTimelineMapper.canCheckIn(all, today))
        assertTrue(JejakTimelineMapper.forDay(listOf(dated[2].copy(timelineDate = null)), days, today).isNotEmpty())
        assertTrue(JejakTimelineMapper.forDay(listOf(dated[2].copy(timelineDate = yesterday)), days, today).isNotEmpty())

        val rollover = JejakTimelineMapper.refreshDays(days, dated, tomorrow, today)
        assertEquals(tomorrow, rollover.single { it.selected }.isoDate)
        // A dialog prepared yesterday cannot remain actionable when today's date changes.
        assertFalse(JejakTimelineMapper.canCheckIn(select(today), tomorrow))
        assertEquals(yesterday, JejakTimelineMapper.refreshDays(select(yesterday), dated, tomorrow, today)
            .single { it.selected }.isoDate)
        assertTrue(JejakTimelineMapper.refreshDays(all, dated, tomorrow, today).single { it.selected }.isAll)
        val extended = JejakTimelineMapper.refreshDays(days, dated + dated[0].copy(timelineDate = "2026-10-23"), today)
        assertTrue(extended.any { it.isoDate == "2026-10-23" })
        assertEquals("Hari 4", TicketUiMapper.toDays(yesterday, today, "2026-10-23").single { it.selected }.title)
        // Pending offline events retain their actual date, even when synchronized on a later day.
        val pendingYesterday = dated[0].copy(checkedAtLabel = "Menunggu sinkronisasi")
        assertEquals(listOf(pendingYesterday), JejakTimelineMapper.forDay(listOf(pendingYesterday), select(yesterday), today))
        assertNotNull(trailMapFallback("https://tnks.satriabahari.my.id/images/trail-maps/kersik-tuo/kersik-tuo.png"))
        assertEquals(
            trailMapFallback("https://tnks.satriabahari.my.id/images/trail-maps/kersik-tuo/pos-3-pondok-panorama.png"),
            trailMapFallback("https://tnks.satriabahari.my.id/images/trail-maps/kersik-tuo/pos-3-pondok-panorama.webp")
        )
        assertEquals(
            trailMapFallback("https://tnks.satriabahari.my.id/images/trail-maps/kersik-tuo/pos-3-pondok-panorama.png"),
            trailMapFallback("https://tnks.satriabahari.my.id/images/trail-maps/kersik-tuo/pos-3-pondok-panorama.webp")
        )
        assertNull(trailMapFallback("https://tnks.satriabahari.my.id/images/other-map.png"))
    }

    @Test
    fun `TDD-A05 - identitas kunjungan dan respons ulang harus sesuai sebelum dianggap terkirim`() = runBlocking {
        val dao = FakeCheckpointLogDao()
        val repository = TrackingRepository(apiTidakDipakai(), checkpointLogDao = dao)
        val log = logCheckpoint("booking-1", "pendaki-1", 4).copy(clientEventId = "event-1")
        dao.upsert(log)
        assertTrue(repository.hasCheckedIn("booking-1", "pendaki-1", 4, "naik"))
        assertFalse(repository.hasCheckedIn("booking-2", "pendaki-1", 4, "naik"))
        assertFalse(repository.hasCheckedIn("booking-1", "pendaki-2", 4, "naik"))
        assertFalse(repository.hasCheckedIn("booking-1", "pendaki-1", 5, "naik"))
        assertFalse(repository.hasCheckedIn("booking-1", "pendaki-1", 4, "turun"))

        val data = CheckpointV2Data(checkpointLogId = 15, clientEventId = "event-1", pendakiId = "pendaki-1",
            phase = "naik", post = CheckpointQrPost(4, "Pos 4", 4), visitKey = "naik:4")
        val sukses = Response.success(CheckpointV2Response(true, null, data, null))
        assertSame(data, data.requireIdentity("pendaki-1", 4, "naik", "event-1"))
        assertTrue(runCatching { data.requireIdentity("pendaki-tiket-lain", 4, "naik", "event-1") }
            .exceptionOrNull() is CheckpointApiException)
        assertTrue(runCatching { data.requireIdentity("pendaki-1", 5, "naik", "event-1") }.isFailure)
        assertTrue(runCatching { data.requireIdentity("pendaki-1", 4, "turun", "event-1") }.isFailure)
        assertTrue(runCatching { data.requireIdentity("pendaki-1", 4, "naik", "event-lain") }.isFailure)
        assertEquals(CheckpointSyncResult.Sent(15), classifyCheckpointResponse(sukses, log, "event-1"))
        assertEquals(CheckpointSyncResult.Sent(15), classifyCheckpointResponse(duplicateResponse("naik:4"), log, "event-1"))
        assertEquals(CheckpointSyncResult.Rejected, classifyCheckpointResponse(duplicateResponse("turun:4"), log, "event-1"))
        assertEquals(CheckpointSyncResult.Rejected, classifyCheckpointResponse(
            Response.success(CheckpointV2Response(true, null, data.copy(pendakiId = "pendaki-2"), null)), log, "event-1"))
        assertEquals(CheckpointSyncResult.Rejected, classifyCheckpointResponse(
            Response.error<CheckpointV2Response>(403, "{}".toResponseBody("application/json".toMediaType())), log, "event-1"))
    }

    @Test
    fun `TDD-A06 - kehadiran server dan antrean lokal hanya berlaku pada pos dan fase yang sesuai`() {
        val visits = TrackingVisitUiMapper.fromPosts(listOf(post(1, "Pos 1", 1), post(4, "Puncak", 2).copy(isSummit = true)))
        val hikers = listOf(
            hikerV2("anggota-1", "Ani"),
            hikerV2("anggota-2", "Budi").copy(visits = visits.map { it.copy(completed = it.visitKey == "naik:4") }),
            hikerV2("anggota-3", "Cici")
        )
        val marks = listOf(LocalMemberMark(postId = 4, pendakiId = "anggota-1", pending = true, phase = "naik"))
        val members = TrackingProgressUiMapper.toMembers(hikers, 4, "naik", marks)
        assertTrue(members[0].checked)
        assertTrue(members[0].pending)
        assertTrue(members[1].checked)
        assertFalse(members[1].pending)
        assertFalse(members[2].checked)
        assertFalse(members[2].pending)
        assertTrue(TrackingProgressUiMapper.toMembers(hikers, 4, "turun", marks).none { it.checked || it.pending })
        assertTrue(TrackingProgressUiMapper.toMembers(hikers, 1, "naik", marks).none { it.checked || it.pending })

        // A successful QR/radius log immediately drives the self toggle and the next visit.
        val self = hikerV2("saya", "Saya").copy(visits = visits)
        val projected = TrackingVisitUiMapper.project(self, listOf(logCheckpoint("booking", "saya", 1)))
        val timeline = TrackingVisitUiMapper.toCheckpointUi(projected.visits, projected.nextVisitKey, listOf(projected))
        assertEquals(CheckpointState.Completed, timeline.single { it.visitKey == "naik:1" }.state)
        assertEquals("naik:4", timeline.single { it.isNext }.visitKey)
        assertTrue(TrackingProgressUiMapper.toMembers(listOf(projected), 1, "naik").single().checked)

        // A delayed member response belongs only to the post and phase where it started.
        val currentPost = PelacakanJejakUiState(expectedVisitKey = "naik:75")
        assertEquals("Tercatat", currentPost.withMemberFeedback("naik:75", message = "Tercatat").memberMarkMessage)
        assertNull(currentPost.withMemberFeedback("naik:74", message = "Pesan pos sebelumnya").memberMarkMessage)
        assertNull(currentPost.withMemberFeedback("turun:75", message = "Pesan fase lain").memberMarkMessage)
        assertNull(currentPost.withMemberFeedback("naik:74", error = "Gagal di pos sebelumnya").memberMarkErrorMessage)
        val currentMessage = currentPost.withMemberFeedback("naik:75", message = "Pesan pos ini")
        assertEquals(currentMessage, currentMessage.withMemberFeedback("naik:74", message = "Respons terlambat"))
    }

    @Test
    fun `TDD-A07 - pembatalan menghapus kunjungan terpilih tanpa menghapus fase lain`() = runBlocking {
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

    private fun duplicateResponse(visitKey: String) = Response.error<CheckpointV2Response>(409,
        """{"success":false,"errors":{"code":"CHECKPOINT_ALREADY_RECORDED","visit_key":"$visitKey","checkpoint_log_id":15}}"""
            .toResponseBody("application/json".toMediaType()))



    private fun post(id: Int, nama: String, urutan: Int) = TrackingPost(
        id = id,
        nama = nama,
        urutan = urutan,
        latitude = "-1.6975",
        longitude = "101.2635",
        altitude = null,
        radiusMeter = null
    )

    private fun hiker(id: String, nama: String, postId: Int) = TrackingProgressHiker(
        pendakiId = id,
        nama = nama,
        completed = 1,
        total = 3,
        percentage = 33,
        checkpoints = listOf(
            TrackingProgressCheckpoint(
                postId = postId, nama = "Pos $postId", urutan = postId,
                completed = true, checkedAt = null, method = "qr"
            )
        )
    )

    private fun hikerV2(id: String, nama: String) = TrackingProgressV2Hiker(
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

    /**
     * `hasCheckedIn()` hanya membaca DAO, jadi instance `ApiService` di sini
     * tidak pernah dipanggil — cukup dibuat lewat Retrofit tanpa server.
     */
    private fun apiTidakDipakai(): ApiService =
        Retrofit.Builder().baseUrl("http://localhost/").build().create(ApiService::class.java)

    /** DAO in-memory minimal untuk tes Pelacakan Jejak. */
    private class FakeCheckpointLogDao : CheckpointLogDao {

        private val logs = mutableListOf<CheckpointLogEntity>()

        override suspend fun upsert(log: CheckpointLogEntity) {
            logs.removeAll { it.id == log.id }
            logs += log
        }

        override suspend fun countExistingCheckIn(bookingId: String, pendakiId: String, postId: Int, phase: String): Int =
            logs.count {
                it.bookingId == bookingId && it.pendakiId == pendakiId && it.postId == postId && it.phase == phase
            }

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

        // Dipakai saat membatalkan kehadiran (toggle dimatikan).
        override suspend fun getServerId(bookingId: String, pendakiId: String, postId: Int, phase: String): Int? =
            logs.firstOrNull {
                it.bookingId == bookingId && it.pendakiId == pendakiId &&
                    it.postId == postId && it.phase == phase && it.serverId != null
            }?.serverId

        override suspend fun deleteCheckIn(bookingId: String, pendakiId: String, postId: Int, phase: String) {
            logs.removeAll {
                it.bookingId == bookingId && it.pendakiId == pendakiId && it.postId == postId && it.phase == phase
            }
        }

        override suspend fun getLog(bookingId: String, pendakiId: String, postId: Int, phase: String): CheckpointLogEntity? =
            logs.lastOrNull {
                it.bookingId == bookingId && it.pendakiId == pendakiId && it.postId == postId && it.phase == phase
            }

        override suspend fun getByBooking(bookingId: String): List<CheckpointLogEntity> =
            logs.filter { it.bookingId == bookingId }

        override fun observeByBooking(bookingId: String) =
            kotlinx.coroutines.flow.flowOf(logs.filter { it.bookingId == bookingId })

        override suspend fun removeStaleServerLogs(bookingId: String, pendakiId: String, serverIds: List<Int>) {
            logs.removeAll { it.bookingId == bookingId && it.pendakiId == pendakiId &&
                it.syncStatus == "SENT" && it.serverId !in serverIds }
        }
    }
}
