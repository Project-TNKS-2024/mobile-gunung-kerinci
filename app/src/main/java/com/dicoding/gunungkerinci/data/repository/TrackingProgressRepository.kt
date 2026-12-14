package com.dicoding.gunungkerinci.data.repository

import com.dicoding.gunungkerinci.data.local.checkpoint.PendingCheckpointMemberNoteDao
import com.dicoding.gunungkerinci.data.local.checkpoint.PendingCheckpointMemberNoteEntity
import com.dicoding.gunungkerinci.data.local.checkpoint.checkpointId
import com.dicoding.gunungkerinci.data.local.sync.SyncStatus
import com.dicoding.gunungkerinci.model.CheckpointMemberNote
import com.dicoding.gunungkerinci.model.SaveCheckpointMemberNoteRequest
import com.dicoding.gunungkerinci.model.checkpointException
import com.dicoding.gunungkerinci.model.TrackingProgressData
import com.dicoding.gunungkerinci.network.ApiService
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.security.MessageDigest
import java.util.UUID

internal class TrackingProgressRepository(
    private val api: ApiService,
    private val sessionStore: CheckpointSessionStore? = null,
    private val pendingNoteDao: PendingCheckpointMemberNoteDao? = null
) {

    fun removeCachedVisit(token: String, bookingId: String, pendakiId: String, visitKey: String) {
        val cached = sessionStore?.readProgress(token, bookingId) ?: return
        val hikers = cached.hikers.map { hiker ->
            if (hiker.pendakiId != pendakiId) hiker else hiker.copy(
                visits = hiker.visits.map { visit ->
                    if (visit.visitKey != visitKey) visit else visit.copy(
                        completed = false, checkedAt = null, checkpointLogId = null, method = null
                    )
                }
            )
        }
        sessionStore.saveProgress(token, bookingId, cached.copy(hikers = hikers))
    }

    fun tokenOwner(token: String): String = "token:" + MessageDigest.getInstance("SHA-256")
        .digest(token.removePrefix("Bearer ").trim().toByteArray())
        .joinToString("") { "%02x".format(it) }

    fun ownersFor(token: String): List<String> {
        if (token.isBlank()) return emptyList()
        val userId = sessionStore?.readIdentity(token)?.userId
        val userOwner = userId?.let { "user:$it" }
        return listOfNotNull(userOwner, tokenOwner(token))
    }

    suspend fun bindOwnerIfKnown(token: String): List<String> {
        val owners = ownersFor(token)
        val userOwner = owners.firstOrNull { it.startsWith("user:") }
        if (userOwner != null) {
            pendingNoteDao?.bindOwner(tokenOwner(token), userOwner)
        }
        return owners
    }

    fun observePendingMemberNotes(token: String, bookingId: String): Flow<List<PendingCheckpointMemberNoteEntity>> {
        val dao = pendingNoteDao ?: return flowOf(emptyList())
        val owners = ownersFor(token)
        if (bookingId.isBlank() || owners.isEmpty()) return flowOf(emptyList())
        return dao.observeByBooking(bookingId, owners)
    }

    suspend fun resetRetriableNoteFailures(token: String, bookingId: String): Int {
        val dao = pendingNoteDao ?: return 0
        val owners = bindOwnerIfKnown(token)
        if (bookingId.isBlank() || owners.isEmpty()) return 0
        return dao.resetRetriableFailures(bookingId, owners)
    }

    /**
     * Simpan atau perbarui catatan anggota secara lokal (1 baris per booking+pendaki+pos+fase).
     * Edit berulang menaikkan [revision] dan mempertahankan [baseVersion] server awal.
     */
    suspend fun saveMemberNoteLocal(
        token: String,
        bookingId: String,
        pendakiId: String,
        postId: Int,
        phase: String,
        note: String,
        baseVersion: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): PendingCheckpointMemberNoteEntity? {
        val dao = pendingNoteDao ?: return null
        val owners = bindOwnerIfKnown(token)
        val ownerKey = owners.firstOrNull() ?: return null
        val id = checkpointId(bookingId, pendakiId, postId, phase)
        val existing = dao.getById(id)
        val sameOwnerAndActive = existing != null &&
            existing.ownerKey in owners &&
            existing.syncStatus != SyncStatus.REJECTED.name
        val preservedBaseVersion = if (sameOwnerAndActive) existing!!.baseVersion else baseVersion
        val nextRevision = (existing?.revision ?: 0L) + 1L
        val entity = PendingCheckpointMemberNoteEntity(
            id = id,
            ownerKey = ownerKey,
            bookingId = bookingId,
            pendakiId = pendakiId,
            postId = postId,
            phase = phase,
            note = note.trim().take(500),
            baseVersion = preservedBaseVersion,
            clientEventId = UUID.randomUUID().toString(),
            revision = nextRevision,
            updatedAt = nowMillis,
            syncStatus = SyncStatus.PENDING.name,
            retryCount = 0,
            rejectionReason = null
        )
        dao.upsert(entity)
        return entity
    }

    /**
     * Simpan teks catatan lokal berstatus REJECTED agar tidak hilang saat konflik 409
     * dan pengguna tetap bisa memulihkan atau mengirim ulang setelah progress dimuat ulang.
     */
    suspend fun saveRejectedMemberNoteLocal(
        token: String,
        bookingId: String,
        pendakiId: String,
        postId: Int,
        phase: String,
        note: String,
        baseVersion: Int,
        reason: String,
        nowMillis: Long = System.currentTimeMillis()
    ): PendingCheckpointMemberNoteEntity? {
        val dao = pendingNoteDao ?: return null
        val owners = bindOwnerIfKnown(token)
        val ownerKey = owners.firstOrNull() ?: return null
        val id = checkpointId(bookingId, pendakiId, postId, phase)
        val existing = dao.getById(id)
        val nextRevision = (existing?.revision ?: 0L) + 1L
        val entity = PendingCheckpointMemberNoteEntity(
            id = id,
            ownerKey = ownerKey,
            bookingId = bookingId,
            pendakiId = pendakiId,
            postId = postId,
            phase = phase,
            note = note.trim().take(500),
            baseVersion = baseVersion,
            clientEventId = UUID.randomUUID().toString(),
            revision = nextRevision,
            updatedAt = nowMillis,
            syncStatus = SyncStatus.REJECTED.name,
            retryCount = 99,
            rejectionReason = reason
        )
        dao.upsert(entity)
        return entity
    }

    suspend fun deletePendingMemberNote(bookingId: String, pendakiId: String, postId: Int, phase: String) {
        pendingNoteDao?.deleteById(checkpointId(bookingId, pendakiId, postId, phase))
    }

    suspend fun saveMemberNote(token: String, bookingId: String, request: SaveCheckpointMemberNoteRequest): Result<CheckpointMemberNote> = runCatching {
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val response = api.saveCheckpointMemberNote(bearer, request)
        val body = response.body()
        if (!response.isSuccessful || body?.success != true || body.data == null) {
            throw response.checkpointException("Catatan belum tersimpan. Coba simpan lagi.")
        }
        val saved = body.data
        pendingNoteDao?.deleteById(checkpointId(bookingId, request.pendakiId, request.postId, request.phase))
        sessionStore?.readProgress(token, bookingId)?.let { cached ->
            sessionStore.saveProgress(token, bookingId, cached.copy(memberNotes = cached.memberNotes.orEmpty().filter { it.key != saved.key } + saved))
        }
        saved
    }

    /** Progres : itinerary naik–turun per pendaki. */
    suspend fun getProgress(token: String, bookingId: String): Result<TrackingProgressData> = runCatching {
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val response = api.getTrackingProgress(bearer, bookingId)
        val body = response.body()
        if (response.isSuccessful && body?.success == true && body.data != null) {
            sessionStore?.saveProgress(token, bookingId, body.data)
            body.data
        } else {
            throw response.checkpointException("Gagal mengambil progress pendakian")
        }
    }.recoverCatching { error ->
        if (error is java.io.IOException) sessionStore?.readProgress(token, bookingId)?.copy(fromCache = true) ?: throw error
        else throw error
    }
}
