package com.dicoding.gunungkerinci.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.dicoding.gunungkerinci.data.local.TnksDatabase
import com.dicoding.gunungkerinci.data.local.checkpoint.CheckpointLogEntity
import com.dicoding.gunungkerinci.data.local.sync.SyncDefaults
import com.dicoding.gunungkerinci.data.local.sync.SyncStatus
import com.dicoding.gunungkerinci.data.repository.CheckpointSessionStore
import com.dicoding.gunungkerinci.data.repository.SosSessionStore
import com.dicoding.gunungkerinci.data.repository.TrackingProgressRepository
import com.dicoding.gunungkerinci.data.repository.isoWib
import com.dicoding.gunungkerinci.model.CheckpointQrRequest
import com.dicoding.gunungkerinci.model.ManualCheckInRequest
import com.dicoding.gunungkerinci.model.TrackingPhase
import com.dicoding.gunungkerinci.network.ApiConfig
import com.dicoding.gunungkerinci.network.ApiService
import com.dicoding.gunungkerinci.pref.UserPreference
import java.util.UUID

/**
 * Kirim antrean check-in  (fase naik/turun) yang tersimpan saat offline.
 *
 * Aturan:
 *  - Urutkan per booking + pendaki: naik dulu, lalu turun, lalu waktu kejadian.
 *  - Turun tidak dikirim sampai summit naik target sudah terkirim (SENT).
 *  - client_event_id dipakai ulang pada retry; replay identik dianggap sukses.
 *  - GPS pendamping disimpan server dalam transaksi checkpoint yang sama.
 *  - HTTP 409 TIDAK otomatis sukses: parse kode error dan cocokkan identitas canonical.
 */
class CheckpointSyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val db = TnksDatabase.getInstance(applicationContext)
        val dao = db.checkpointLogDao()
        val noteDao = db.pendingCheckpointMemberNoteDao()
        dao.resetStuckSyncing()
        val bookingId = inputData.getString(SyncDefaults.BOOKING_ID).orEmpty()

        val antrean = dao.getPendingSync()
            .filter { it.retryCount < SyncDefaults.MAX_RETRY }
            .filter { bookingId.isBlank() || it.bookingId == bookingId }
            .sortedWith(
                compareBy(
                    { it.bookingId },
                    { if (it.phase == TrackingPhase.TURUN.serialized) 1 else 0 },
                    { it.checkedAt },
                    { it.pendakiId }
                )
            )

        val token = UserPreference(applicationContext).getToken().orEmpty()
        if (token.isBlank()) {
            return if (antrean.isEmpty()) Result.success() else Result.retry()
        }

        val api = ApiConfig.getApiService(applicationContext)
        var masihAdaSisa = false
        val sessions = CheckpointSessionStore(applicationContext)
        val progressRepo = TrackingProgressRepository(api, sessions, noteDao)
        val sosSessions = SosSessionStore(applicationContext)
        val resolvedOwner = sosSessions.resolveOwner(token, api)
        if (resolvedOwner != null) {
            noteDao.bindOwner(progressRepo.tokenOwner(token), resolvedOwner)
        }
        val owners = listOfNotNull(resolvedOwner, progressRepo.tokenOwner(token)).distinct()
        val pendingNotes = noteDao.getPendingSync(owners)
            .filter { it.retryCount < SyncDefaults.MAX_RETRY }
            .filter { bookingId.isBlank() || it.bookingId == bookingId }

        if (antrean.isEmpty() && pendingNotes.isEmpty()) return Result.success()

        // Cache keys include the login token. Old-account events must not be sent as
        // the next person who logs in, even when the worker survives logout.
        val allBookingIds = (antrean.map { it.bookingId } + pendingNotes.map { it.bookingId }).distinct()
        val bookings = allBookingIds.associateWith { id ->
            sessions.readProgress(token, id) ?: runCatching {
                val response = api.getTrackingProgress("Bearer ${token.removePrefix("Bearer ")}", id)
                if (response.code() == 401 || response.code() == 408 || response.code() == 429 || response.code() >= 500) {
                    masihAdaSisa = true
                }
                response.body()?.takeIf { response.isSuccessful && it.success }?.data
                    ?.also { sessions.saveProgress(token, id, it) }
            }.onFailure {
                if (it is kotlinx.coroutines.CancellationException) throw it
                if (it is java.io.IOException) masihAdaSisa = true
            }.getOrNull()
        }

        for (log in antrean) {
            val progress = bookings[log.bookingId] ?: continue
            val currentHiker = progress.hikers.firstOrNull { it.pendakiId == progress.currentPendakiId }
                ?: continue
            if (progress.hikers.none { it.pendakiId == log.pendakiId } ||
                (!currentHiker.isLeader && log.pendakiId != currentHiker.pendakiId)) continue
            val localLogs = dao.getByBooking(log.bookingId)
            val dependencies = mutableListOf<CheckpointLogEntity>()
            // Only local summit events impose an ordering dependency. A summit recorded
            // online/on another device may have no local log; let the server validate it.
            if (log.phase == TrackingPhase.TURUN.serialized) {
                localLogs.firstOrNull {
                    it.pendakiId == log.pendakiId && it.isSummit &&
                        it.phase == TrackingPhase.NAIK.serialized
                }?.let { dependencies += it }
            }
            val leaderId = progress.hikers.firstOrNull { it.isLeader }?.pendakiId
            if (leaderId != null && log.pendakiId != leaderId) {
                localLogs.firstOrNull {
                    it.pendakiId == leaderId && it.postId == log.postId && it.phase == log.phase
                }?.let { dependencies += it }
            }
            val unsent = dependencies.filter { it.syncStatus != SyncStatus.SENT.name }
            if (unsent.isNotEmpty()) {
                if (unsent.any { it.syncStatus == SyncStatus.REJECTED.name || it.retryCount >= 99 }) {
                    dao.markPermanentFailure(log.id)
                } else if (unsent.all { it.retryCount < SyncDefaults.MAX_RETRY }) {
                    masihAdaSisa = true
                }
                // An exhausted transient dependency stays pending until a user retry;
                // don't turn it into a permanent rejection or keep WorkManager spinning.
                continue
            }
            // Log lama (migrasi) belum punya client_event_id: buat sekali lalu simpan.
            var clientEventId = log.clientEventId
            if (clientEventId.isNullOrBlank()) {
                clientEventId = UUID.randomUUID().toString()
                dao.setClientEventId(log.id, clientEventId)
            }

            dao.updateStatus(log.id, SyncStatus.SYNCING.name)
            when (val hasil = kirim(api, token, log, clientEventId)) {
                is CheckpointSyncResult.Sent -> {
                    dao.markSent(log.id, hasil.serverId)
                }
                is CheckpointSyncResult.Retry -> {
                    dao.markFailed(log.id)
                    masihAdaSisa = true
                }
                is CheckpointSyncResult.Rejected -> dao.markPermanentFailure(log.id)
                is CheckpointSyncResult.WaitingForSummit -> dao.markPermanentFailure(log.id)
            }
        }

        val noteCoordinator = MemberNoteSyncCoordinator(
            api = api,
            noteDao = noteDao,
            localLogsProvider = { id -> dao.getByBooking(id) },
            progressProvider = { id -> bookings[id] },
            onSyncedNote = { id, saved ->
                sessions.readProgress(token, id)?.let { cached ->
                    sessions.saveProgress(
                        token, id,
                        cached.copy(memberNotes = cached.memberNotes.orEmpty().filter { it.key != saved.key } + saved)
                    )
                }
            }
        )
        if (noteCoordinator.sync(token, owners, bookingId)) {
            masihAdaSisa = true
        }

        return if (masihAdaSisa) Result.retry() else Result.success()
    }

    private suspend fun kirim(
        api: ApiService,
        token: String,
        log: CheckpointLogEntity,
        clientEventId: String
    ): CheckpointSyncResult = runCatching {
        val bearer = if (token.startsWith("Bearer ")) token else "Bearer $token"
        val recordedAt = isoWib(log.checkedAt)
        when (log.method) {
            METHOD_QR -> {
                val response = api.checkInQr(
                    bearer,
                    CheckpointQrRequest(
                        qrCodeValue = requireNotNull(log.qrCodeValue) { "Nilai QR antrean lama tidak tersedia" },
                        pendakiId = log.pendakiId,
                        latitude = log.latitude,
                        longitude = log.longitude,
                        phase = log.phase,
                        clientEventId = clientEventId,
                        recordedAt = recordedAt,
                        altitude = log.altitude,
                        accuracy = log.accuracy,
                        batteryLevel = log.batteryLevel,
                        positionRecordedAt = log.locationRecordedAt?.let(::isoWib)
                    )
                )
                classifyCheckpointResponse(response, log, clientEventId)
            }

            METHOD_MANUAL -> {
                val latitude = log.latitude
                val longitude = log.longitude
                if (latitude == null || longitude == null) {
                    CheckpointSyncResult.Rejected
                } else {
                    val response = api.checkInManual(
                        bearer,
                        ManualCheckInRequest(
                            postId = log.postId,
                            pendakiId = log.pendakiId,
                            latitude = latitude,
                            longitude = longitude,
                            phase = log.phase,
                            clientEventId = clientEventId,
                            recordedAt = recordedAt,
                            altitude = log.altitude,
                            accuracy = log.accuracy,
                            batteryLevel = log.batteryLevel,
                            positionRecordedAt = log.locationRecordedAt?.let(::isoWib)
                        )
                    )
                    classifyCheckpointResponse(response, log, clientEventId)
                }
            }

            else -> CheckpointSyncResult.Rejected
        }
    }.getOrElse { error ->
        if (error is kotlinx.coroutines.CancellationException) throw error
        if (error is java.io.IOException) CheckpointSyncResult.Retry else CheckpointSyncResult.Rejected
    }

    private companion object {
        const val METHOD_QR = "qr"
        const val METHOD_MANUAL = "manual"
        const val QR_PREFIX = "TNKS_CHECKPOINT:"
    }
}
