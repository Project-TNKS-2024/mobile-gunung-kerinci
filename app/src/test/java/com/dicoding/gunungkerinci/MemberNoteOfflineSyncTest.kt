package com.dicoding.gunungkerinci

import com.dicoding.gunungkerinci.data.local.checkpoint.CheckpointLogEntity
import com.dicoding.gunungkerinci.data.local.checkpoint.PendingCheckpointMemberNoteDao
import com.dicoding.gunungkerinci.data.local.checkpoint.PendingCheckpointMemberNoteEntity
import com.dicoding.gunungkerinci.data.local.checkpoint.checkpointId
import com.dicoding.gunungkerinci.data.local.sync.SyncStatus
import com.dicoding.gunungkerinci.data.repository.TrackingProgressRepository
import com.dicoding.gunungkerinci.data.sync.MemberNoteSyncCoordinator
import com.dicoding.gunungkerinci.model.BaseResponse
import com.dicoding.gunungkerinci.model.CheckpointMemberNote
import com.dicoding.gunungkerinci.model.PhaseProgress
import com.dicoding.gunungkerinci.model.SaveCheckpointMemberNoteRequest
import com.dicoding.gunungkerinci.model.TrackingProgressData
import com.dicoding.gunungkerinci.model.TrackingProgressHiker
import com.dicoding.gunungkerinci.model.TrackingVisit
import com.dicoding.gunungkerinci.network.ApiService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response
import java.lang.reflect.Proxy

class MemberNoteOfflineSyncTest {

    private class FakeNoteDao : PendingCheckpointMemberNoteDao {
        private val store = LinkedHashMap<String, PendingCheckpointMemberNoteEntity>()
        private val state = MutableStateFlow<List<PendingCheckpointMemberNoteEntity>>(emptyList())

        private fun emit() {
            state.value = store.values.sortedBy { it.updatedAt }
        }

        override suspend fun upsert(note: PendingCheckpointMemberNoteEntity) {
            store[note.id] = note
            emit()
        }

        override suspend fun getById(id: String): PendingCheckpointMemberNoteEntity? = store[id]

        override fun observeByBooking(bookingId: String, owners: List<String>): Flow<List<PendingCheckpointMemberNoteEntity>> =
            state.map { list -> list.filter { it.bookingId == bookingId && it.ownerKey in owners } }

        override suspend fun getByBooking(bookingId: String, owners: List<String>): List<PendingCheckpointMemberNoteEntity> =
            store.values.filter { it.bookingId == bookingId && it.ownerKey in owners }.sortedBy { it.updatedAt }

        override suspend fun getPendingSync(owners: List<String>): List<PendingCheckpointMemberNoteEntity> =
            store.values.filter { it.ownerKey in owners && it.syncStatus in setOf("PENDING", "FAILED") }.sortedBy { it.updatedAt }

        override suspend fun bindOwner(tokenOwner: String, ownerKey: String) {
            store.replaceAll { _, v -> if (v.ownerKey == tokenOwner) v.copy(ownerKey = ownerKey) else v }
            emit()
        }

        override suspend fun resetStuckSyncing() {
            store.replaceAll { _, v -> if (v.syncStatus == "SYNCING") v.copy(syncStatus = "PENDING") else v }
            emit()
        }

        override suspend fun resetRetriableFailures(bookingId: String, owners: List<String>): Int {
            var count = 0
            store.replaceAll { _, v ->
                if (v.bookingId == bookingId && v.ownerKey in owners && v.syncStatus == "FAILED" && v.retryCount < 99) {
                    count++
                    v.copy(syncStatus = "PENDING", retryCount = 0)
                } else v
            }
            emit()
            return count
        }

        override suspend fun markSyncing(id: String, revision: Long): Int {
            val current = store[id] ?: return 0
            if (current.revision != revision) return 0
            store[id] = current.copy(syncStatus = "SYNCING")
            emit()
            return 1
        }

        override suspend fun deleteIfRevision(id: String, revision: Long): Int {
            val current = store[id] ?: return 0
            if (current.revision != revision) return 0
            store.remove(id)
            emit()
            return 1
        }

        override suspend fun advanceBaseVersionIfNewer(id: String, newBaseVersion: Int): Int {
            val current = store[id] ?: return 0
            if (current.baseVersion >= newBaseVersion) return 0
            store[id] = current.copy(baseVersion = newBaseVersion)
            emit()
            return 1
        }

        override suspend fun markFailedIfRevision(id: String, revision: Long, reason: String?): Int {
            val current = store[id] ?: return 0
            if (current.revision != revision) return 0
            store[id] = current.copy(syncStatus = "FAILED", retryCount = current.retryCount + 1, rejectionReason = reason)
            emit()
            return 1
        }

        override suspend fun markRejectedIfRevision(id: String, revision: Long, reason: String?): Int {
            val current = store[id] ?: return 0
            if (current.revision != revision) return 0
            store[id] = current.copy(syncStatus = "REJECTED", retryCount = 99, rejectionReason = reason)
            emit()
            return 1
        }

        override suspend fun deleteById(id: String) {
            store.remove(id)
            emit()
        }

        fun all(): List<PendingCheckpointMemberNoteEntity> = store.values.toList()
    }

    private fun fakeApi(
        onSave: (SaveCheckpointMemberNoteRequest) -> Response<BaseResponse<CheckpointMemberNote>>
    ): ApiService = Proxy.newProxyInstance(
        ApiService::class.java.classLoader,
        arrayOf(ApiService::class.java)
    ) { _, method, args ->
        if (method.name == "saveCheckpointMemberNote") {
            val request = args[1] as SaveCheckpointMemberNoteRequest
            onSave(request)
        } else {
            throw UnsupportedOperationException("Unexpected call: ${method.name}")
        }
    } as ApiService

    private fun sampleProgress(
        bookingId: String = "b-1",
        leaderId: String = "p-leader",
        memberId: String = "p-member",
        memberCompleted: Boolean = false
    ): TrackingProgressData {
        val emptyProgress = PhaseProgress(0, 1, 0)
        return TrackingProgressData(
            bookingId = bookingId,
            gate = "Kersik Tuo",
            totalPosts = 1,
            totalVisits = 1,
            currentPendakiId = leaderId,
            hikers = listOf(
                TrackingProgressHiker(
                    pendakiId = leaderId,
                    nama = "Satria",
                    isLeader = true,
                    trackingPhase = "naik",
                    ascentProgress = emptyProgress,
                    descentProgress = emptyProgress,
                    overallProgress = emptyProgress,
                    visits = listOf(TrackingVisit("naik:1", 1, "naik", 1, "Pos 1", 1, false, true))
                ),
                TrackingProgressHiker(
                    pendakiId = memberId,
                    nama = "Mukhtada",
                    isLeader = false,
                    trackingPhase = "naik",
                    ascentProgress = emptyProgress,
                    descentProgress = emptyProgress,
                    overallProgress = emptyProgress,
                    visits = listOf(TrackingVisit("naik:1", 1, "naik", 1, "Pos 1", 1, false, memberCompleted))
                )
            )
        )
    }

    @Test
    fun editBerulangOfflineMenimpaSatuBarisDanMenjagaBaseVersionAwal() = runBlocking {
        val dao = FakeNoteDao()
        val api = fakeApi { error("should not hit network") }
        val repo = TrackingProgressRepository(api, sessionStore = null, pendingNoteDao = dao)

        val first = repo.saveMemberNoteLocal("tok-a", "b-1", "p-member", 1, "naik", "Versi 1", baseVersion = 2)
        val second = repo.saveMemberNoteLocal("tok-a", "b-1", "p-member", 1, "naik", "Versi 2", baseVersion = 99)

        assertNotNull(first)
        assertNotNull(second)
        assertEquals(1, dao.all().size)
        assertEquals(2L, second!!.revision)
        assertEquals(2, second.baseVersion)
        assertEquals("Versi 2", second.note)
        assertNotEquals(first!!.clientEventId, second.clientEventId)
    }

    @Test
    fun sinkronisasiMenungguCheckInKetuaSentLaluMengirimCatatan() = runBlocking {
        val dao = FakeNoteDao()
        var apiCalls = 0
        val api = fakeApi { req ->
            apiCalls++
            Response.success(
                BaseResponse(
                    success = true,
                    message = "Catatan tersimpan.",
                    data = CheckpointMemberNote(req.pendakiId, req.postId, req.phase, req.note, version = 1)
                )
            )
        }
        val repo = TrackingProgressRepository(api, null, dao)
        val owners = repo.ownersFor("tok-a")
        repo.saveMemberNoteLocal("tok-a", "b-1", "p-member", 1, "naik", "Tertinggal di Pos 1", baseVersion = 0)

        var leaderStatus = SyncStatus.PENDING.name
        val coordinator = MemberNoteSyncCoordinator(
            api = api,
            noteDao = dao,
            localLogsProvider = {
                listOf(
                    CheckpointLogEntity(
                        id = checkpointId("b-1", "p-leader", 1, "naik"),
                        serverId = null,
                        bookingId = "b-1",
                        pendakiId = "p-leader",
                        postId = 1,
                        phase = "naik",
                        method = "qr",
                        latitude = null,
                        longitude = null,
                        checkedAt = 1000L,
                        syncStatus = leaderStatus
                    )
                )
            },
            progressProvider = { sampleProgress() }
        )

        // Saat check-in ketua masih PENDING, catatan ditahan (tidak hit API).
        val retry1 = coordinator.sync("tok-a", owners, "b-1")
        assertTrue(retry1)
        assertEquals(0, apiCalls)
        assertEquals(1, dao.all().size)

        // Setelah check-in ketua SENT, catatan terkirim dan antrean bersih.
        leaderStatus = SyncStatus.SENT.name
        val retry2 = coordinator.sync("tok-a", owners, "b-1")
        assertFalse(retry2)
        assertEquals(1, apiCalls)
        assertTrue(dao.all().isEmpty())
    }

    @Test
    fun editSaatWorkerBerjalanTidakHilangDanSiklusKeduaTidakKena409() = runBlocking {
        val dao = FakeNoteDao()
        val id = checkpointId("b-1", "p-member", 1, "naik")
        lateinit var repo: TrackingProgressRepository
        var serverVersion = 0
        var serverText = ""
        val receivedBaseVersions = mutableListOf<Int?>()
        val api = fakeApi { req ->
            receivedBaseVersions += req.baseVersion
            if (req.baseVersion != null && req.baseVersion != serverVersion) {
                val conflictJson = """{"success":false,"message":"Catatan sudah diubah.","errors":{"code":"MEMBER_NOTE_CONFLICT"}}"""
                return@fakeApi Response.error(409, conflictJson.toResponseBody("application/json".toMediaType()))
            }
            if (serverVersion == 0) {
                // Simulasikan pengguna mengedit lagi ketika request revisi 1 sedang berjalan.
                runBlocking {
                    repo.saveMemberNoteLocal("tok-a", "b-1", "p-member", 1, "naik", "Edit terbaru saat kirim", baseVersion = 0)
                }
            }
            serverVersion++
            serverText = req.note
            Response.success(
                BaseResponse(
                    success = true,
                    message = "OK",
                    data = CheckpointMemberNote(req.pendakiId, req.postId, req.phase, req.note, version = serverVersion)
                )
            )
        }
        repo = TrackingProgressRepository(api, null, dao)
        repo.saveMemberNoteLocal("tok-a", "b-1", "p-member", 1, "naik", "Edit awal", baseVersion = 0)

        val coordinator = MemberNoteSyncCoordinator(
            api = api,
            noteDao = dao,
            localLogsProvider = { emptyList() },
            progressProvider = { sampleProgress() }
        )
        val needsRetry = coordinator.sync("tok-a", repo.ownersFor("tok-a"), "b-1")

        assertTrue(needsRetry)
        val remaining = dao.getById(id)
        assertNotNull(remaining)
        assertEquals(2L, remaining!!.revision)
        assertEquals(1, remaining.baseVersion)
        assertEquals("Edit terbaru saat kirim", remaining.note)
        assertEquals("PENDING", remaining.syncStatus)

        // Siklus kedua harus sukses dengan baseVersion = 1 (tidak kena 409 konflik palsu).
        val needsRetry2 = coordinator.sync("tok-a", repo.ownersFor("tok-a"), "b-1")
        assertFalse(needsRetry2)
        assertTrue(dao.all().isEmpty())
        assertEquals(listOf(0, 1), receivedBaseVersions)
        assertEquals(2, serverVersion)
        assertEquals("Edit terbaru saat kirim", serverText)
    }

    @Test
    fun konflikMempertahankanTeksLokalDanMenampilkanVersiServerUntukDipulihkan() = runBlocking {
        val dao = FakeNoteDao()
        val api = fakeApi { error("should not hit network") }
        val repo = TrackingProgressRepository(api, null, dao)
        val rejected = repo.saveRejectedMemberNoteLocal(
            token = "tok-a",
            bookingId = "b-1",
            pendakiId = "p-member",
            postId = 1,
            phase = "naik",
            note = "Teks lokal yang harus tetap pulih",
            baseVersion = 1,
            reason = "Catatan sudah diubah dari perangkat lain."
        )
        assertNotNull(rejected)
        assertEquals("REJECTED", rejected!!.syncStatus)

        val progress = sampleProgress()
        val serverNotes = listOf(
            CheckpointMemberNote("p-member", 1, "naik", "Versi server dari perangkat lain", version = 2)
        )
        val localNotes = listOf(
            com.dicoding.gunungkerinci.ui.pelacakan_jejak.LocalMemberNote(
                postId = 1,
                pendakiId = "p-member",
                phase = "naik",
                note = rejected.note,
                pending = false,
                rejectedReason = rejected.rejectionReason
            )
        )
        val members = com.dicoding.gunungkerinci.ui.pelacakan_jejak.TrackingProgressUiMapper.toMembers(
            hikers = progress.hikers,
            postId = 1,
            phase = "naik",
            notes = serverNotes,
            localNotes = localNotes
        )
        val memberUi = members.first { it.pendakiId == "p-member" }
        assertEquals("Teks lokal yang harus tetap pulih", memberUi.note)
        assertEquals("Versi server dari perangkat lain", memberUi.conflictServerNote)
        assertEquals("Catatan sudah diubah dari perangkat lain.", memberUi.noteRejectedReason)

        // Saat pengguna klik Simpan Ulang, saveMemberNoteLocal memakai baseVersion server terbaru (2).
        val resent = repo.saveMemberNoteLocal(
            token = "tok-a",
            bookingId = "b-1",
            pendakiId = "p-member",
            postId = 1,
            phase = "naik",
            note = "Teks lokal yang harus tetap pulih",
            baseVersion = 2
        )
        assertNotNull(resent)
        assertEquals(2, resent!!.baseVersion)
        assertEquals("PENDING", resent.syncStatus)
        assertNull(resent.rejectionReason)
    }

    @Test
    fun konflikVersiLintasPerangkatDanAnggotaSudahCheckInDitandaiRejectedTanpaRetry() = runBlocking {
        val dao = FakeNoteDao()
        val json = """{"success":false,"message":"Catatan sudah diubah dari perangkat lain.","errors":{"code":"MEMBER_NOTE_CONFLICT"}}"""
        val api = fakeApi {
            Response.error(409, json.toResponseBody("application/json".toMediaType()))
        }
        val repo = TrackingProgressRepository(api, null, dao)
        val saved = repo.saveMemberNoteLocal("tok-a", "b-1", "p-member", 1, "naik", "Catatan lama", baseVersion = 1)!!

        val coordinator = MemberNoteSyncCoordinator(
            api = api,
            noteDao = dao,
            localLogsProvider = { emptyList() },
            progressProvider = { sampleProgress() }
        )
        val retry = coordinator.sync("tok-a", repo.ownersFor("tok-a"), "b-1")

        assertFalse(retry)
        val updated = dao.getById(saved.id)!!
        assertEquals("REJECTED", updated.syncStatus)
        assertTrue(updated.rejectionReason.orEmpty().contains("perangkat lain", ignoreCase = true))
    }

    @Test
    fun isolasiAkunMencegahAntreanAkunLamaDikirimOlehAkunBaru() = runBlocking {
        val dao = FakeNoteDao()
        var apiCalls = 0
        val api = fakeApi { req ->
            apiCalls++
            Response.success(BaseResponse(true, "OK", CheckpointMemberNote(req.pendakiId, req.postId, req.phase, req.note, 1)))
        }
        val repo = TrackingProgressRepository(api, null, dao)
        repo.saveMemberNoteLocal("tok-akun-a", "b-1", "p-member", 1, "naik", "Milik A", baseVersion = 0)

        val coordinator = MemberNoteSyncCoordinator(
            api = api,
            noteDao = dao,
            localLogsProvider = { emptyList() },
            progressProvider = { sampleProgress() }
        )
        val retry = coordinator.sync("tok-akun-b", repo.ownersFor("tok-akun-b"), "b-1")

        assertFalse(retry)
        assertEquals(0, apiCalls)
        assertEquals(1, dao.all().size)
        assertNull(dao.all().first().rejectionReason)
    }
}
