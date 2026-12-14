package com.dicoding.gunungkerinci.ui.pelacakan_jejak

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dicoding.gunungkerinci.data.local.checkpoint.CheckpointLogEntity
import com.dicoding.gunungkerinci.data.local.checkpoint.checkpointId
import com.dicoding.gunungkerinci.data.local.sync.SyncStatus
import com.dicoding.gunungkerinci.data.repository.ActiveHikeRepository
import com.dicoding.gunungkerinci.data.repository.CheckpointQrRepository
import com.dicoding.gunungkerinci.data.repository.GpsCheckInRepository
import com.dicoding.gunungkerinci.data.repository.ManualCheckInRepository
import com.dicoding.gunungkerinci.data.repository.TrackingProgressRepository
import com.dicoding.gunungkerinci.data.repository.TrackingRepository
import com.dicoding.gunungkerinci.data.repository.isoWib
import com.dicoding.gunungkerinci.data.sync.SyncScheduler
import com.dicoding.gunungkerinci.model.CheckpointApiException
import com.dicoding.gunungkerinci.model.CheckpointData
import com.dicoding.gunungkerinci.model.GpsNearestPost
import com.dicoding.gunungkerinci.model.TrackingPhase
import com.dicoding.gunungkerinci.model.TrackingPost
import com.dicoding.gunungkerinci.model.TrackingProgressHiker
import com.dicoding.gunungkerinci.model.TrackingProgressData
import com.dicoding.gunungkerinci.model.TrackingVisit
import com.dicoding.gunungkerinci.model.PhaseProgress
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

internal class PelacakanJejakViewModel(
    private val activeHikeRepository: ActiveHikeRepository,
    private val trackingRepository: TrackingRepository,
    private val checkpointQrRepository: CheckpointQrRepository,
    private val trackingProgressRepository: TrackingProgressRepository,
    private val gpsCheckInRepository: GpsCheckInRepository,
    private val manualCheckInRepository: ManualCheckInRepository,
    private val syncScheduler: SyncScheduler? = null
) : ViewModel() {

    private val _uiState = MutableStateFlow(PelacakanJejakUiState())
    val uiState: StateFlow<PelacakanJejakUiState> = _uiState.asStateFlow()

    private var loadedPosts: List<TrackingPost> = emptyList()
    private var serverHikers: List<TrackingProgressHiker> = emptyList()
    private var currentToken: String = ""
    private var currentGateId: Int = 0
    private var currentBookingId: String = ""
    private var currentPendakiId: String = ""
    private var checkpointLogsJob: Job? = null
    private var pendingNotesJob: Job? = null

    fun showNoActiveHike() {
        checkpointLogsJob?.cancel()
        checkpointLogsJob = null
        pendingNotesJob?.cancel()
        pendingNotesJob = null
        loadedPosts = emptyList()
        serverHikers = emptyList()
        currentGateId = 0
        currentBookingId = ""
        currentPendakiId = ""
        _uiState.update {
            it.copy(
                isLoadingPosts = false,
                postCheckpoints = emptyList(),
                postErrorMessage = null,
                noActiveHikeMessage = "Belum ada pendakian aktif. Check-in tiket dulu untuk memakai Pelacakan Jejak.",
                isLoadingProgress = false,
                progressText = null,
                progressErrorMessage = null,
                isKetua = null,
                myPendakiId = null,
                progressHikers = emptyList(),
                localMemberMarks = emptyList(),
                localMemberNotes = emptyList(),
                loadedPosts = emptyList(),
                trackingPhase = TrackingPhase.NAIK.serialized,
                nextVisitKey = null,
                expectedVisitKey = null,
                expectedPhase = null,
                expectedPostId = null,
                preparedOnDate = null,
                checkedInVisitKey = null
            )
        }
    }

    fun start(token: String) {
        currentToken = token
        if (_uiState.value.isLoadingTickets) return
        _uiState.update { it.copy(isLoadingTickets = true) }
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isLoadingTickets = true, noActiveHikeMessage = null) }
                activeHikeRepository.getBookings(token)
                    .onSuccess { bookings ->
                        val activeBooking = bookings.firstOrNull { it.statusBooking == 6 }
                        _uiState.update {
                            it.copy(
                                isLoadingTickets = false,
                                activeTicket = TicketUiMapper.toActiveTicket(bookings),
                                finishedTickets = TicketUiMapper.toFinishedTickets(bookings),
                                days = TicketUiMapper.toDays(
                                    activeBooking?.tanggalMasuk,
                                    activeBooking?.tanggalKeluar,
                                    selectedDate = it.days.firstOrNull { day -> day.selected }?.isoDate
                                        ?.takeIf { _ -> it.activeTicket?.rawBookingId == activeBooking?.id },
                                    selectAll = it.activeTicket?.rawBookingId == activeBooking?.id &&
                                        it.days.any { day -> day.selected && day.isAll }
                                ),
                                periodeLabel = TicketUiMapper.toPeriodeLabel(activeBooking?.tanggalMasuk)
                            )
                        }
                        val hike = ActiveHikeRepository.toActiveHike(bookings)
                        if (hike == null) {
                            showNoActiveHike()
                        } else {
                            val identitas = activeHikeRepository.getMyIdentity(token)
                            currentPendakiId = ActiveHikeRepository.pilihPendakiSaya(
                                hike.pendakiIds,
                                identitas.pendakiIds
                            )
                            val ketua = if (hike.ketuaUserId != null && identitas.userId != null) {
                                hike.ketuaUserId == identitas.userId
                            } else null
                            _uiState.update {
                                it.copy(isKetua = ketua, myPendakiId = currentPendakiId.ifBlank { null })
                            }
                            loadPosts(token, hike.gateId, hike.bookingId)
                        }
                    }
                    .onFailure { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        _uiState.update {
                            it.copy(
                                isLoadingTickets = false,
                                noActiveHikeMessage = if (it.activeTicket == null) error.message ?: "Gagal memuat data pendakian" else null,
                                postErrorMessage = if (it.activeTicket != null) error.message ?: "Gagal memperbarui pendakian" else it.postErrorMessage
                            )
                        }
                    }

            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(noActiveHikeMessage = error.message ?: "Proses gagal. Coba lagi.") }
            } finally {
                _uiState.update { it.copy(isLoadingTickets = false) }
            }
        }
    }

    fun selectDay(index: Int) {
        refreshCalendar()
        _uiState.update { state ->
            if (index !in state.days.indices || state.isCheckingIn || state.isManualCheckingIn ||
                state.isMarkingMember || state.savingMemberNoteKey != null) state else state.copy(
                days = state.days.mapIndexed { dayIndex, day -> day.copy(selected = dayIndex == index) },
                expectedVisitKey = null, expectedPhase = null, expectedPostId = null, preparedOnDate = null,
                nearbyPost = null, gpsGateState = GpsGateState.Unknown
            )
        }
    }

    fun refreshCalendar() {
        val today = JejakTimelineMapper.today()
        _uiState.update { state ->
            val changed = state.today != today
            state.copy(
                today = today,
                days = JejakTimelineMapper.refreshDays(state.days, state.postCheckpoints, today, state.today),
                expectedVisitKey = if (changed) null else state.expectedVisitKey,
                expectedPhase = if (changed) null else state.expectedPhase,
                expectedPostId = if (changed) null else state.expectedPostId,
                preparedOnDate = if (changed) null else state.preparedOnDate,
                nearbyPost = if (changed) null else state.nearbyPost,
                gpsGateState = if (changed) GpsGateState.Unknown else state.gpsGateState
            )
        }
    }

    private fun selectedDayAllowsChanges(): Boolean {
        refreshCalendar()
        return JejakTimelineMapper.canCheckIn(_uiState.value.days)
    }

    private fun checkInContextValid(): Boolean {
        val state = _uiState.value
        val selected = state.postCheckpoints.firstOrNull { it.visitKey == state.expectedVisitKey }
        return selectedDayAllowsChanges() &&
            state.preparedOnDate == JejakTimelineMapper.today() &&
            selected != null &&
            selected.state != CheckpointState.Completed &&
            state.expectedPhase == state.trackingPhase
    }

    fun loadPosts(token: String, gateId: Int, bookingId: String = "") {
        if (_uiState.value.isLoadingPosts) return
        currentToken = token
        currentGateId = gateId
        if (currentBookingId != bookingId) {
            checkpointLogsJob?.cancel()
            checkpointLogsJob = null
            serverHikers = emptyList()
            _uiState.update {
                it.copy(
                    postCheckpoints = emptyList(), progressHikers = emptyList(),
                    localMemberMarks = emptyList(), expectedVisitKey = null,
                    expectedPhase = null, expectedPostId = null, preparedOnDate = null, checkedInVisitKey = null
                )
            }
        }
        currentBookingId = bookingId
        _uiState.update { it.copy(isLoadingPosts = true) }
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isLoadingPosts = true, postErrorMessage = null, noActiveHikeMessage = null) }
                trackingRepository.getPosts(token, gateId)
                    .onSuccess { posts ->
                        loadedPosts = posts
                        _uiState.update {
                            it.copy(loadedPosts = posts, postErrorMessage = null)
                        }
                        refreshLocalMemberMarks()
                        rebuildTimeline()
                        observeCheckpointLogs(bookingId)
                        if (bookingId.isNotBlank()) {
                            loadProgress(token, bookingId)
                        } else {
                            rebuildTimeline()
                        }
                    }
                    .onFailure { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        _uiState.update {
                            it.copy(
                                postErrorMessage = error.message ?: "Gagal mengambil data post"
                            )
                        }
                    }

            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(postErrorMessage = error.message ?: "Proses gagal. Coba lagi.") }
            } finally {
                _uiState.update { it.copy(isLoadingPosts = false) }
            }
        }
    }

    fun loadProgress(token: String = currentToken, bookingId: String = currentBookingId) {
        if (token.isBlank() || bookingId.isBlank()) return
        if (_uiState.value.isLoadingProgress) return
        _uiState.update { it.copy(isLoadingProgress = true) }
        viewModelScope.launch {
            try {
                val dibuka = trackingRepository.resetRetriableFailures(bookingId)
                val catatanDibuka = trackingProgressRepository.resetRetriableNoteFailures(token, bookingId)
                if (dibuka > 0 || catatanDibuka > 0) syncScheduler?.scheduleCheckpointSync(bookingId)

                _uiState.update { it.copy(isLoadingProgress = true, progressErrorMessage = null) }
                trackingProgressRepository.getProgress(token, bookingId)
                    .onSuccess { progress ->
                        applyLoadedProgress(progress, bookingId)
                    }
                    .onFailure { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        val message = if (error is CheckpointApiException && error.code == "ROUTE_CONFIGURATION_INVALID") {
                            "Jalur belum dikonfigurasi untuk fitur turun: ${error.message}"
                        } else {
                            error.message ?: "Gagal mengambil progress pendakian"
                        }
                        _uiState.update {
                            it.copy(progressErrorMessage = message)
                        }
                        rebuildTimeline()
                    }

            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(progressErrorMessage = error.message ?: "Proses gagal. Coba lagi.") }
            } finally {
                _uiState.update { it.copy(isLoadingProgress = false) }
            }
        }
    }

    private suspend fun applyLoadedProgress(progress: TrackingProgressData, bookingId: String) {
        progress.currentPendakiId?.takeIf { it.isNotBlank() }?.let { currentPendakiId = it }
        serverHikers = progress.hikers
        _uiState.update { it.copy(memberNotes = progress.memberNotes.orEmpty()) }
        if (!progress.fromCache) {
            for (hiker in progress.hikers) {
                trackingRepository.removeStaleServerLogs(bookingId, hiker.pendakiId,
                    hiker.visits.filter { it.completed }.mapNotNull { it.checkpointLogId })
                for (visit in hiker.visits.filter { it.completed }) {
                    val serverId = visit.checkpointLogId ?: continue
                    trackingRepository.saveServerLogId(
                        bookingId, hiker.pendakiId, visit.postId, visit.phase, serverId,
                        visit.method ?: METHOD_QR, isSummit = visit.isSummit,
                        checkedAt = JejakTimelineMapper.millis(visit.checkedAt) ?: continue
                    )
                }
            }
        }
        _uiState.update {
            it.copy(
                progressHikers = progress.hikers,
                myPendakiId = currentPendakiId.ifBlank { null },
                progressErrorMessage = null
            )
        }
        refreshLocalMemberMarks()
        rebuildTimeline()
    }

    fun prepareCheckpointCheckIn(visitKey: String, phase: String, postId: Int) {
        refreshCalendar()
        _uiState.update {
            it.copy(
                expectedVisitKey = visitKey,
                expectedPhase = phase,
                expectedPostId = postId,
                preparedOnDate = JejakTimelineMapper.today(),
                memberMarkMessage = null,
                memberMarkErrorMessage = null,
                checkedInVisitKey = null,
                nearbyPost = null,
                posTerdekatId = null,
                gpsGateState = GpsGateState.Unknown,
                gpsCheckErrorMessage = null
            )
        }
    }

    fun clearCheckInNavigation() {
        _uiState.update { it.copy(checkedInVisitKey = null) }
    }

    private val qrCheckInCoordinator = QrCheckInCoordinator(
        isAlreadyRecorded = { ready ->
            currentBookingId.isNotBlank() && currentPendakiId.isNotBlank() &&
                trackingRepository.hasCheckedIn(currentBookingId, currentPendakiId, ready.postId, ready.phase)
        },
        send = { input, ready, attempt ->
            checkpointQrRepository.checkIn(
                token = currentToken, qrCodeValue = input.rawValue?.trim().orEmpty(), phase = ready.phase,
                clientEventId = attempt.clientEventId, recordedAt = isoWib(attempt.checkedAt),
                latitude = input.latitude, longitude = input.longitude, pendakiId = currentPendakiId,
                expectedPostId = ready.postId, altitude = input.altitude, accuracy = input.accuracy,
                batteryLevel = input.batteryLevel, positionRecordedAt = input.locationRecordedAt?.let(::isoWib)
            )
        },
        shouldQueue = { error, ready -> shouldQueueCheckIn(error, ready.phase, currentPendakiId, ready.postId) },
        saveToQueue = { input, ready, attempt ->
            saveToQueue(
                postId = ready.postId, phase = ready.phase, method = METHOD_QR,
                latitude = input.latitude, longitude = input.longitude, altitude = input.altitude,
                accuracy = input.accuracy, locationRecordedAt = input.locationRecordedAt,
                batteryLevel = input.batteryLevel, clientEventId = attempt.clientEventId,
                checkedAt = attempt.checkedAt, qrCodeValue = input.rawValue?.trim()
            )
        }
    )

    fun onQrScanned(
        rawValue: String?, latitude: Double? = null, longitude: Double? = null,
        altitude: Double? = null, accuracy: Double? = null, batteryLevel: Int? = null,
        locationRecordedAt: Long? = null
    ) {
        if (_uiState.value.isCheckingIn || _uiState.value.isManualCheckingIn) return
        if (!checkInContextValid()) {
            _uiState.update { it.copy(qrScanErrorMessage = "Buka Hari Ini atau Semua, lalu pilih checkpoint yang belum selesai pada fase aktif untuk check-in.") }
            return
        }
        val state = _uiState.value
        val nearbyName = when (val gate = state.gpsGateState) {
            is GpsGateState.DalamRadius -> gate.postName
            is GpsGateState.LuarRadius -> gate.postName
            else -> null
        }
        val input = QrCheckInInput(
            rawValue, latitude, longitude, altitude, accuracy, batteryLevel, locationRecordedAt,
            state.expectedPostId, state.expectedPhase, state.trackingPhase,
            state.posTerdekatId, nearbyName, { id -> loadedPosts.firstOrNull { it.id == id }?.nama },
            { qr -> loadedPosts.singleOrNull { it.qrCodeValue == qr }?.id }
        )
        val ready = when (val prepared = qrCheckInCoordinator.prepare(input)) {
            is QrCheckInPreparation.Invalid -> {
                _uiState.update { it.copy(qrScanMessage = if (prepared.clearMessage) null else it.qrScanMessage, qrScanErrorMessage = prepared.message) }
                return
            }
            is QrCheckInPreparation.Ready -> prepared
        }
        val attempt = QrCheckInAttempt(UUID.randomUUID().toString(), System.currentTimeMillis())
        _uiState.update { it.copy(isCheckingIn = true) }
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isCheckingIn = true, qrScanMessage = null, qrScanErrorMessage = null) }
                when (val result = qrCheckInCoordinator.execute(input, ready, attempt)) {
                    is QrCheckInResult.Success ->
                        applyQrCheckInSuccess(result.data, ready.phase, attempt.clientEventId, attempt.checkedAt)
                    QrCheckInResult.AlreadyRecorded -> _uiState.update {
                        it.copy(isCheckingIn = false, qrScanMessage = "Pos ini sudah tercatat check-in.",
                            checkedInVisitKey = "${ready.phase}:${ready.postId}", qrScanErrorMessage = null)
                    }
                    QrCheckInResult.Queued -> _uiState.update {
                        it.copy(qrScanMessage = "Check-in disimpan dan akan disinkronkan otomatis.",
                            checkedInVisitKey = "${ready.phase}:${ready.postId}", qrScanErrorMessage = null)
                    }
                    is QrCheckInResult.Failed -> _uiState.update {
                        it.copy(qrScanMessage = null, qrScanErrorMessage = if (result.queueAttempted)
                            result.error.message ?: "Check-in gagal" else checkpointErrorMessage(result.error))
                    }
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(qrScanErrorMessage = error.message ?: "Proses gagal. Coba lagi.") }
            } finally {
                _uiState.update { it.copy(isCheckingIn = false) }
            }
        }
    }

    private suspend fun applyQrCheckInSuccess(
        data: CheckpointData, phase: String, clientEventId: String, checkedAt: Long
    ) {
        if (currentBookingId.isNotBlank() && currentPendakiId.isNotBlank()) {
            trackingRepository.saveServerLogId(
                bookingId = currentBookingId,
                pendakiId = currentPendakiId,
                postId = data.post.id,
                phase = data.phase,
                serverId = data.checkpointLogId,
                method = METHOD_QR,
                clientEventId = clientEventId,
                isSummit = loadedPosts.firstOrNull { it.id == data.post.id }?.isSummit == true,
                checkedAt = JejakTimelineMapper.millis(data.checkedAt) ?: checkedAt
            )
        }
        _uiState.update {
            it.copy(
                checkedInVisitKey = data.visitKey ?: "$phase:${data.post.id}",
                trackingPhase = data.trackingPhase ?: it.trackingPhase,
                qrScanMessage = "Check-in berhasil di ${data.post.nama}",
                qrScanErrorMessage = null
            )
        }
        rebuildTimeline()
        if (currentBookingId.isNotBlank()) loadProgress()
    }

    fun clearQrMessage() {
        _uiState.update { it.copy(qrScanMessage = null, qrScanErrorMessage = null) }
    }

    fun tandaiKehadiranAnggota(pendakiId: String, checked: Boolean, postId: Int?, phase: String?) {
        if (!selectedDayAllowsChanges()) {
            _uiState.update { it.copy(memberMarkErrorMessage = "Riwayat dan estimasi hanya dapat dilihat. Buka Hari Ini atau Semua untuk mengubah kehadiran.") }
            return
        }
        if (_uiState.value.isMarkingMember) return
        if (postId == null || phase == null) {
            _uiState.update { it.copy(memberMarkMessage = null, memberMarkErrorMessage = "Pos belum diketahui") }
            return
        }
        if (pendakiId.isBlank()) {
            _uiState.update { it.copy(memberMarkMessage = null, memberMarkErrorMessage = "Anggota tidak dikenali") }
            return
        }

        val pendingCancellation = !checked && _uiState.value.localMemberMarks.any {
            it.postId == postId && it.pendakiId == pendakiId && it.phase == phase && it.pending
        }
        val ketuaAda = TrackingProgressUiMapper.ketuaAdaDiPosIni(
            postId, phase, currentPendakiId, _uiState.value.progressHikers, _uiState.value.gpsGateState
        )
        if (pendakiId == currentPendakiId || (!pendingCancellation && !ketuaAda)) {
            _uiState.update {
                it.copy(
                    memberMarkMessage = null,
                    memberMarkErrorMessage = if (pendakiId == currentPendakiId) {
                        "Gunakan scan QR atau check-in GPS untuk kehadiran sendiri."
                    } else {
                        "Hanya ketua tim yang sudah check-in di pos ini pada fase yang sama yang dapat menandai anggota."
                    }
                )
            }
            return
        }

        if (!checked) {
            batalkanKehadiranAnggota(pendakiId, postId, phase)
            return
        }

        _uiState.update { it.copy(isMarkingMember = true) }
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isMarkingMember = true, processingMemberId = pendakiId, memberMarkMessage = null, memberMarkErrorMessage = null) }

                if (currentBookingId.isNotBlank() &&
                    trackingRepository.hasCheckedIn(currentBookingId, pendakiId, postId, phase)
                ) {
                    _uiState.update {
                        it.withMemberFeedback("$phase:$postId", message = "Anggota ini sudah tercatat di pos ini.")
                    }
                    return@launch
                }

                val clientEventId = UUID.randomUUID().toString()
                val checkedAt = System.currentTimeMillis()
                val recordedAt = isoWib(checkedAt)

                val postQr = loadedPosts.firstOrNull { it.id == postId }?.qrCodeValue
                if (postQr.isNullOrBlank()) {
                    _uiState.update { it.withMemberFeedback("$phase:$postId", error = "Data QR pos belum tersedia. Muat data pos saat terhubung internet.") }
                    return@launch
                }
                checkpointQrRepository.checkIn(
                    token = currentToken,
                    qrCodeValue = postQr,
                    phase = phase,
                    clientEventId = clientEventId,
                    recordedAt = recordedAt,
                    pendakiId = pendakiId,
                    expectedPostId = postId
                )
                    .onSuccess { data ->
                        applyMemberCheckInSuccess(data, pendakiId, postId, phase, clientEventId, checkedAt)
                    }
                    .onFailure { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        if (shouldQueueCheckIn(error, phase, pendakiId, postId)) {
                            val namaAnggota = serverHikers.firstOrNull { it.pendakiId == pendakiId }?.nama
                            val tersimpan = saveToQueue(
                                postId = postId,
                                phase = phase,
                                method = METHOD_QR,
                                latitude = null,
                                longitude = null,
                                pendakiId = pendakiId,
                                tandaiTimeline = false,
                                clientEventId = clientEventId,
                                checkedAt = checkedAt, qrCodeValue = postQr
                            )
                            _uiState.update {
                                it.withMemberFeedback(
                                    "$phase:$postId",
                                    message = if (tersimpan) "Kehadiran ${namaAnggota ?: "anggota"} disimpan dan akan disinkronkan otomatis." else null,
                                    error = if (tersimpan) null else error.message ?: "Gagal mencatat kehadiran anggota"
                                )
                            }
                        } else {
                            _uiState.update {
                                it.withMemberFeedback("$phase:$postId", error = checkpointErrorMessage(error))
                            }
                        }
                    }

            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.withMemberFeedback("$phase:$postId", error = error.message ?: "Proses gagal. Coba lagi.") }
            } finally {
                _uiState.update { it.copy(isMarkingMember = false, processingMemberId = null) }
            }
        }
    }

    private suspend fun applyMemberCheckInSuccess(
        data: CheckpointData, pendakiId: String, postId: Int, phase: String,
        clientEventId: String, checkedAt: Long
    ) {
        if (currentBookingId.isNotBlank()) {
            trackingRepository.saveServerLogId(
                bookingId = currentBookingId,
                pendakiId = pendakiId,
                postId = data.post.id,
                phase = data.phase,
                serverId = data.checkpointLogId,
                method = METHOD_QR,
                clientEventId = clientEventId,
                isSummit = loadedPosts.firstOrNull { it.id == data.post.id }?.isSummit == true,
                checkedAt = JejakTimelineMapper.millis(data.checkedAt) ?: checkedAt
            )
        }
        _uiState.update {
            it.withMemberFeedback("$phase:$postId", message = "Kehadiran tercatat di ${data.post.nama}.")
        }
        if (currentBookingId.isNotBlank()) loadProgress()
    }

    fun saveMemberNote(pendakiId: String, note: String, postId: Int?, phase: String?) {
        if (!selectedDayAllowsChanges()) return
        val state = _uiState.value
        if (state.savingMemberNoteKey != null || state.isMarkingMember || postId == null || phase == null || currentBookingId.isBlank()) return
        val key = "$phase:$postId:$pendakiId"
        val bookingId = currentBookingId
        val token = currentToken
        val trimmed = note.trim().take(500)
        val baseVersion = state.memberNotes.firstOrNull { it.key == key }?.version ?: 0
        _uiState.update { it.copy(savingMemberNoteKey = key, memberNoteErrorKey = null, memberNoteError = null) }
        viewModelScope.launch {
            try {
                // Jika ketua mencatat untuk anggota lain saat check-in ketua masih antre lokal,
                // langsung simpan catatan lokal agar tersinkron berurutan setelah check-in ketua.
                val leaderWaiting = pendakiId != currentPendakiId &&
                    hasPendingLeaderCheckIn(bookingId, postId, phase)
                if (leaderWaiting) {
                    val savedLocal = trackingProgressRepository.saveMemberNoteLocal(
                        token, bookingId, pendakiId, postId, phase, trimmed, baseVersion
                    )
                    if (savedLocal != null) {
                        syncScheduler?.scheduleCheckpointSync(bookingId)
                        if (currentBookingId == bookingId) _uiState.update {
                            it.copy(
                                localMemberNotes = it.localMemberNotes.filterNot { old ->
                                    old.pendakiId == pendakiId && old.postId == postId && old.phase == phase
                                } + LocalMemberNote(postId, pendakiId, phase, savedLocal.note, pending = true)
                            )
                        }
                        return@launch
                    }
                }

                val request = com.dicoding.gunungkerinci.model.SaveCheckpointMemberNoteRequest(
                    pendakiId = pendakiId,
                    postId = postId,
                    phase = phase,
                    note = trimmed,
                    clientEventId = UUID.randomUUID().toString(),
                    baseVersion = baseVersion
                )
                trackingProgressRepository.saveMemberNote(token, bookingId, request)
                    .onSuccess { saved ->
                        if (currentBookingId == bookingId) _uiState.update {
                            it.copy(
                                memberNotes = it.memberNotes.filter { old -> old.key != saved.key } + saved,
                                localMemberNotes = it.localMemberNotes.filterNot { old ->
                                    old.pendakiId == pendakiId && old.postId == postId && old.phase == phase
                                }
                            )
                        }
                    }
                    .onFailure { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        if (shouldQueueMemberNote(error, bookingId, postId, phase, pendakiId)) {
                            val savedLocal = trackingProgressRepository.saveMemberNoteLocal(
                                token, bookingId, pendakiId, postId, phase, trimmed, baseVersion
                            )
                            if (savedLocal != null) {
                                syncScheduler?.scheduleCheckpointSync(bookingId)
                                if (currentBookingId == bookingId) _uiState.update {
                                    it.copy(
                                        localMemberNotes = it.localMemberNotes.filterNot { old ->
                                            old.pendakiId == pendakiId && old.postId == postId && old.phase == phase
                                        } + LocalMemberNote(postId, pendakiId, phase, savedLocal.note, pending = true)
                                    )
                                }
                                return@onFailure
                            }
                        }
                        val isConflict = error is CheckpointApiException && error.code == "MEMBER_NOTE_CONFLICT"
                        val errMsg = error.message ?: "Catatan belum tersimpan. Coba simpan lagi."
                        if (isConflict) {
                            // Simpan teks pengguna sebagai REJECTED lokal agar tidak terhapus
                            // saat loadProgress() memperbarui data server & baseVersion terbaru.
                            val savedRejected = trackingProgressRepository.saveRejectedMemberNoteLocal(
                                token, bookingId, pendakiId, postId, phase, trimmed, baseVersion, errMsg
                            )
                            if (currentBookingId == bookingId) _uiState.update {
                                it.copy(
                                    memberNoteErrorKey = key,
                                    memberNoteError = errMsg,
                                    localMemberNotes = it.localMemberNotes.filterNot { old ->
                                        old.pendakiId == pendakiId && old.postId == postId && old.phase == phase
                                    } + LocalMemberNote(
                                        postId = postId,
                                        pendakiId = pendakiId,
                                        phase = phase,
                                        note = savedRejected?.note ?: trimmed,
                                        pending = false,
                                        rejectedReason = errMsg
                                    )
                                )
                            }
                            if (currentBookingId == bookingId) {
                                loadProgress(token, bookingId)
                            }
                        } else if (currentBookingId == bookingId) {
                            _uiState.update {
                                it.copy(
                                    memberNoteErrorKey = key,
                                    memberNoteError = errMsg
                                )
                            }
                        }
                    }
            } finally {
                if (currentBookingId == bookingId) _uiState.update { it.copy(savingMemberNoteKey = null) }
            }
        }
    }

    fun discardRejectedMemberNote(pendakiId: String, postId: Int?, phase: String?) {
        val bookingId = currentBookingId
        if (bookingId.isBlank() || postId == null || phase == null) return
        val key = "$phase:$postId:$pendakiId"
        viewModelScope.launch {
            trackingProgressRepository.deletePendingMemberNote(bookingId, pendakiId, postId, phase)
            if (currentBookingId == bookingId) {
                _uiState.update {
                    it.copy(
                        localMemberNotes = it.localMemberNotes.filterNot { old ->
                            old.pendakiId == pendakiId && old.postId == postId && old.phase == phase
                        },
                        memberNoteErrorKey = if (it.memberNoteErrorKey == key) null else it.memberNoteErrorKey,
                        memberNoteError = if (it.memberNoteErrorKey == key) null else it.memberNoteError
                    )
                }
            }
        }
    }

    private suspend fun hasPendingLeaderCheckIn(bookingId: String, postId: Int, phase: String): Boolean {
        if (currentPendakiId.isBlank()) return false
        return trackingRepository.getCheckpointLogs(bookingId).any {
            it.pendakiId == currentPendakiId && it.postId == postId && it.phase == phase &&
                it.syncStatus != SyncStatus.SENT.name && it.syncStatus != SyncStatus.REJECTED.name && it.retryCount < 99
        }
    }

    private suspend fun shouldQueueMemberNote(
        error: Throwable,
        bookingId: String,
        postId: Int,
        phase: String,
        pendakiId: String
    ): Boolean {
        if (isNetworkError(error)) return true
        if (error !is CheckpointApiException) return false
        if (error.httpStatus == 408 || error.httpStatus == 429 || error.httpStatus >= 500) return true
        return error.httpStatus == 403 && pendakiId != currentPendakiId &&
            hasPendingLeaderCheckIn(bookingId, postId, phase)
    }

    private fun batalkanKehadiranAnggota(pendakiId: String, postId: Int, phase: String) {
        _uiState.update { it.copy(isMarkingMember = true) }
        viewModelScope.launch {
            try {
                _uiState.update { it.copy(isMarkingMember = true, processingMemberId = pendakiId, memberMarkMessage = null, memberMarkErrorMessage = null) }

                val localLog = if (currentBookingId.isNotBlank()) {
                    trackingRepository.getCheckpointLog(currentBookingId, pendakiId, postId, phase)
                } else null
                val serverVisit = serverHikers.firstOrNull { it.pendakiId == pendakiId }
                    ?.visits?.firstOrNull { it.postId == postId && it.phase == phase && it.completed }
                val logId = serverVisit?.checkpointLogId ?: localLog?.serverId

                if (localLog != null && logId == null) {
                    // Timeout/SYNCING bisa sudah diterima server. Jangan menghapus bukti lokal sepihak.
                    if (localLog.syncStatus != SyncStatus.REJECTED.name) {
                        _uiState.update {
                            it.withMemberFeedback("$phase:$postId", error = "Sinkronkan kehadiran dahulu sebelum membatalkannya.")
                        }
                        return@launch
                    }
                    trackingRepository.deleteCheckInLocal(currentBookingId, pendakiId, postId, phase)
                    _uiState.update {
                        it.withMemberFeedback("$phase:$postId", message = "Kehadiran dibatalkan (belum terkirim ke server)")
                    }
                    refreshLocalMemberMarks()
                    rebuildTimeline()
                    return@launch
                }

                if (logId == null) {
                    _uiState.update {
                        it.withMemberFeedback("$phase:$postId", error = "Tidak dapat membatalkan: catatan kehadiran tidak ditemukan di perangkat ini")
                    }
                    return@launch
                }

                checkpointQrRepository.cancelCheckIn(currentToken, logId)
                    .onSuccess { data ->
                        if (currentBookingId.isNotBlank()) {
                            trackingRepository.deleteCheckInLocal(currentBookingId, pendakiId, postId, phase)
                            trackingProgressRepository.removeCachedVisit(currentToken, currentBookingId, pendakiId, "$phase:$postId")
                        }
                        serverHikers = serverHikers.map { hiker ->
                            if (hiker.pendakiId != pendakiId) hiker else hiker.copy(visits = hiker.visits.map { visit ->
                                if (visit.visitKey == "$phase:$postId") visit.copy(
                                    completed = false, checkedAt = null, checkpointLogId = null, method = null
                                ) else visit
                            })
                        }
                        refreshLocalMemberMarks()
                        rebuildTimeline()
                        _uiState.update {
                            it.withMemberFeedback("$phase:$postId", message = "Kehadiran dibatalkan di ${data.post.nama}")
                        }
                        if (currentBookingId.isNotBlank()) loadProgress()
                    }
                    .onFailure { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        _uiState.update {
                            it.withMemberFeedback("$phase:$postId", error = error.message ?: "Gagal membatalkan kehadiran")
                        }
                    }

            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.withMemberFeedback("$phase:$postId", error = error.message ?: "Proses gagal. Coba lagi.") }
            } finally {
                _uiState.update { it.copy(isMarkingMember = false, processingMemberId = null) }
            }
        }
    }

    fun checkNearbyPostGps(
        latitude: Double,
        longitude: Double,
        accuracy: Double? = null,
        silent: Boolean = false
    ) {
        if (_uiState.value.isCheckingGps) return
        if (!silent && !checkInContextValid()) {
            _uiState.update { it.copy(gpsCheckErrorMessage = "Pilih checkpoint yang belum selesai pada Hari Ini atau Semua.") }
            return
        }
        _uiState.update { it.copy(isCheckingGps = true) }
        viewModelScope.launch {
            try {
                _uiState.update {
                    it.copy(isCheckingGps = true, nearbyPost = null, posTerdekatId = null, gpsCheckErrorMessage = null, gpsGateState = GpsGateState.Unknown)
                }
                gpsCheckInRepository.checkNearbyPost(currentToken, latitude, longitude, accuracy, currentPendakiId)
                    .onSuccess { data ->
                        applyNearbyPost(data.nearestPost, silent)
                    }
                    .onFailure { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        _uiState.update {
                            it.copy(
                                isCheckingGps = false, nearbyPost = null, posTerdekatId = null,
                                gpsGateState = GpsGateState.GagalCek,
                                gpsCheckErrorMessage = if (silent) null
                                else if (isNetworkError(error)) "Tidak ada jaringan. Cek posisi butuh internet, pakai Scan QR atau coba lagi."
                                else error.message ?: "Gagal cek posisi GPS"
                            )
                        }
                    }

            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(gpsCheckErrorMessage = error.message ?: "Proses gagal. Coba lagi.") }
            } finally {
                _uiState.update { it.copy(isCheckingGps = false) }
            }
        }
    }

    private fun applyNearbyPost(nearest: GpsNearestPost, silent: Boolean) {
        _uiState.update {
            it.copy(
                isCheckingGps = false,
                nearbyPost = if (!silent && nearest.withinRadius) nearest else null,
                posTerdekatId = nearest.id,
                gpsGateState = GpsGateMapper.toGateState(nearest),
                gpsCheckErrorMessage = if (!nearest.withinRadius && !silent) {
                    "Kamu belum berada dalam radius pos terdekat (${nearest.nama}). Jarak: ${nearest.distanceMeters.toInt()} m, radius: ${nearest.radiusMeter} m."
                } else null
            )
        }
    }

    fun onLocationUnavailable(message: String? = null, silent: Boolean = false) {
        _uiState.update {
            it.copy(
                nearbyPost = null, posTerdekatId = null, gpsGateState = GpsGateState.GpsOff,
                gpsCheckErrorMessage = if (silent) null else message ?: "GPS tidak aktif. Aktifkan GPS untuk check-in."
            )
        }
    }

    fun checkInManual(
        postId: Int,
        latitude: Double,
        longitude: Double,
        altitude: Double? = null,
        accuracy: Double? = null,
        batteryLevel: Int? = null,
        locationRecordedAt: Long? = null
    ) {
        if (_uiState.value.isManualCheckingIn || _uiState.value.isCheckingIn) return
        if (!checkInContextValid()) {
            _uiState.update { it.copy(manualCheckInErrorMessage = "Buka Hari Ini atau Semua, lalu pilih checkpoint yang belum selesai pada fase aktif untuk check-in.") }
            return
        }
        val expectedPostId = _uiState.value.expectedPostId
        if (expectedPostId != null && postId != expectedPostId) {
            _uiState.update { it.copy(manualCheckInErrorMessage = "Pos tidak sesuai dengan pilihan check-in.") }
            return
        }
        val phase = _uiState.value.expectedPhase ?: TrackingPhase.NAIK.serialized
        if (phase != _uiState.value.trackingPhase) {
            _uiState.update { it.copy(manualCheckInErrorMessage = "Fase check-in tidak sesuai perjalanan saat ini.") }
            return
        }

        _uiState.update { it.copy(isManualCheckingIn = true) }
        viewModelScope.launch {
            try {
                _uiState.update {
                    it.copy(isManualCheckingIn = true, manualCheckInMessage = null, manualCheckInErrorMessage = null)
                }
                val clientEventId = UUID.randomUUID().toString()
                val checkedAt = System.currentTimeMillis()
                val recordedAt = isoWib(checkedAt)
                manualCheckInRepository.checkIn(
                    currentToken, postId, phase, clientEventId, recordedAt, latitude, longitude, currentPendakiId,
                    altitude = altitude, accuracy = accuracy, batteryLevel = batteryLevel,
                    positionRecordedAt = locationRecordedAt?.let(::isoWib)
                )
                    .onSuccess { data ->
                        applyManualCheckInSuccess(data, postId, phase, clientEventId, checkedAt)
                    }
                    .onFailure { error ->
                        if (error is kotlinx.coroutines.CancellationException) throw error
                        if (shouldQueueCheckIn(error, phase, currentPendakiId, postId)) {
                            val tersimpan = saveToQueue(
                                postId = postId, phase = phase, method = METHOD_MANUAL,
                                latitude = latitude, longitude = longitude, altitude = altitude,
                                accuracy = accuracy, batteryLevel = batteryLevel, clientEventId = clientEventId,
                                locationRecordedAt = locationRecordedAt,
                                checkedAt = checkedAt
                            )
                            _uiState.update {
                                it.copy(
                                    nearbyPost = null, posTerdekatId = null,
                                    manualCheckInMessage = if (tersimpan) "Check-in manual disimpan dan akan disinkronkan otomatis." else null,
                                    checkedInVisitKey = if (tersimpan) "$phase:$postId" else null,
                                    manualCheckInErrorMessage = if (tersimpan) null else error.message ?: "Check-in manual gagal"
                                )
                            }
                        } else {
                            _uiState.update {
                                it.copy(manualCheckInMessage = null, manualCheckInErrorMessage = checkpointErrorMessage(error))
                            }
                        }
                    }

            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                _uiState.update { it.copy(manualCheckInErrorMessage = error.message ?: "Proses gagal. Coba lagi.") }
            } finally {
                _uiState.update { it.copy(isManualCheckingIn = false) }
            }
        }
    }

    private suspend fun applyManualCheckInSuccess(
        data: CheckpointData, postId: Int, phase: String, clientEventId: String, checkedAt: Long
    ) {
        if (currentBookingId.isNotBlank() && currentPendakiId.isNotBlank()) {
            trackingRepository.saveServerLogId(
                currentBookingId, currentPendakiId, data.post.id, data.phase,
                data.checkpointLogId, METHOD_MANUAL, clientEventId,
                loadedPosts.firstOrNull { it.id == data.post.id }?.isSummit == true,
                JejakTimelineMapper.millis(data.checkedAt) ?: checkedAt
            )
        }
        _uiState.update {
            it.copy(
                nearbyPost = null,
                checkedInVisitKey = data.visitKey ?: "$phase:$postId",
                posTerdekatId = null,
                trackingPhase = data.trackingPhase ?: it.trackingPhase,
                manualCheckInMessage = "Check-in manual berhasil di ${data.post.nama}" + if (data.isManualOverride) " (override, kamu jauh dari pos)" else "",
                manualCheckInErrorMessage = null
            )
        }
        rebuildTimeline()
        if (currentBookingId.isNotBlank()) loadProgress()
    }

    fun clearGpsAndManualMessages() {
        _uiState.update {
            it.copy(
                nearbyPost = null, posTerdekatId = null, gpsCheckErrorMessage = null,
                manualCheckInMessage = null, manualCheckInErrorMessage = null
            )
        }
    }

    private suspend fun saveToQueue(
        postId: Int,
        phase: String,
        method: String,
        latitude: Double?,
        longitude: Double?,
        altitude: Double? = null,
        accuracy: Double? = null,
        batteryLevel: Int? = null,
        pendakiId: String? = null,
        tandaiTimeline: Boolean = true,
        clientEventId: String? = null,
        checkedAt: Long = System.currentTimeMillis(),
        locationRecordedAt: Long? = null,
        qrCodeValue: String? = null
    ): Boolean {
        val targetPendaki = pendakiId ?: currentPendakiId
        if (currentBookingId.isBlank() || targetPendaki.isBlank()) return false

        val isSummit = loadedPosts.firstOrNull { it.id == postId }?.isSummit == true
        val eventId = clientEventId ?: UUID.randomUUID().toString()
        val log = CheckpointLogEntity(
            id = checkpointId(currentBookingId, targetPendaki, postId, phase),
            serverId = null,
            bookingId = currentBookingId,
            pendakiId = targetPendaki,
            postId = postId,
            phase = phase,
            clientEventId = eventId,
            isSummit = isSummit,
            method = method,
            latitude = latitude,
            longitude = longitude,
            altitude = altitude,
            accuracy = accuracy,
            batteryLevel = batteryLevel,
            checkedAt = checkedAt,
            locationRecordedAt = locationRecordedAt,
            qrCodeValue = qrCodeValue
        )
        val tersimpan = runCatching { trackingRepository.saveCheckpointPending(log) }.isSuccess
        if (tersimpan) {
            syncScheduler?.scheduleCheckpointSync(currentBookingId)
            if (tandaiTimeline) {
                _uiState.update { it.copy(trackingPhase = if (isSummit && phase == TrackingPhase.NAIK.serialized) TrackingPhase.TURUN.serialized else it.trackingPhase) }
                rebuildTimeline()
                refreshLocalMemberMarks()
            } else {
                refreshLocalMemberMarks()
            }
        }
        return tersimpan
    }

    private fun observeCheckpointLogs(bookingId: String) {
        checkpointLogsJob?.cancel()
        checkpointLogsJob = null
        if (bookingId.isBlank()) return
        checkpointLogsJob = viewModelScope.launch {
            trackingRepository.observeCheckpointLogs(bookingId)
                .distinctUntilChanged()
                .catch { error ->
                    if (currentBookingId == bookingId) {
                        _uiState.update { it.copy(progressErrorMessage = error.message ?: "Gagal memantau sinkronisasi check-in") }
                    }
                }
                .collect { logs ->
                    if (currentBookingId == bookingId) {
                        refreshLocalMemberMarks(logs)
                        rebuildTimeline(logs)
                    }
                }
        }
        observePendingMemberNotes(currentToken, bookingId)
    }

    private fun observePendingMemberNotes(token: String, bookingId: String) {
        pendingNotesJob?.cancel()
        pendingNotesJob = null
        if (token.isBlank() || bookingId.isBlank()) return
        pendingNotesJob = viewModelScope.launch {
            var previousPendingCount = 0
            trackingProgressRepository.observePendingMemberNotes(token, bookingId)
                .distinctUntilChanged()
                .catch { /* Jangan ganggu timeline bila observer catatan gagal */ }
                .collect { items ->
                    if (currentBookingId != bookingId) return@collect
                    val mapped = items.map { entity ->
                        val pending = entity.syncStatus != SyncStatus.SENT.name &&
                            entity.syncStatus != SyncStatus.REJECTED.name &&
                            entity.retryCount < 99
                        LocalMemberNote(
                            postId = entity.postId,
                            pendakiId = entity.pendakiId,
                            phase = entity.phase,
                            note = entity.note,
                            pending = pending,
                            rejectedReason = if (entity.syncStatus == SyncStatus.REJECTED.name) entity.rejectionReason else null
                        )
                    }
                    val currentPendingCount = mapped.count { it.pending }
                    _uiState.update { it.copy(localMemberNotes = mapped) }
                    if (currentPendingCount < previousPendingCount && currentToken.isNotBlank()) {
                        loadProgress(currentToken, bookingId)
                    }
                    previousPendingCount = currentPendingCount
                }
        }
    }

    private suspend fun refreshLocalMemberMarks(checkpointLogs: List<CheckpointLogEntity>? = null) {
        if (currentBookingId.isBlank()) {
            _uiState.update { it.copy(localMemberMarks = emptyList()) }
            return
        }
        val logs = checkpointLogs ?: trackingRepository.getCheckpointLogs(currentBookingId)
        val marks = logs.filter { it.syncStatus != SyncStatus.REJECTED.name && it.retryCount < 99 }.map { log ->
            LocalMemberMark(postId = log.postId, pendakiId = log.pendakiId, pending = log.syncStatus != SyncStatus.SENT.name, phase = log.phase)
        }
        _uiState.update { it.copy(localMemberMarks = marks) }
    }

    /**
     * Bangun timeline dua fase dari progres server + overlay antrean lokal.
     * Fase efektif tidak turun ke "naik" selama summit naik lokal masih pending.
     */
    private suspend fun rebuildTimeline(checkpointLogs: List<CheckpointLogEntity>? = null) {
        if (currentBookingId.isBlank() || currentPendakiId.isBlank()) {
            _uiState.update { it.copy(postCheckpoints = emptyList()) }
            return
        }
        val localLogs = (checkpointLogs ?: trackingRepository.getCheckpointLogs(currentBookingId))
            .filter { it.syncStatus != SyncStatus.REJECTED.name && it.retryCount < 99 }
        val baseHikers = serverHikers.ifEmpty {
            val visits = TrackingVisitUiMapper.fromPosts(loadedPosts)
            listOf(TrackingProgressHiker(
                pendakiId = currentPendakiId, nama = "Saya", isLeader = _uiState.value.isKetua == true,
                trackingPhase = "naik", ascentProgress = PhaseProgress(0, loadedPosts.size, 0),
                descentProgress = PhaseProgress(0, (loadedPosts.size - 1).coerceAtLeast(0), 0),
                overallProgress = PhaseProgress(0, visits.size, 0), visits = visits
            ))
        }
        val hikers = baseHikers.map { TrackingVisitUiMapper.project(it, localLogs) }
        val my = hikers.firstOrNull { it.pendakiId == currentPendakiId }
        if (my == null) {
            _uiState.update { it.copy(postCheckpoints = emptyList(), progressHikers = hikers) }
            return
        }
        val pendingKeys = localLogs.filter {
            it.pendakiId == currentPendakiId && it.syncStatus != SyncStatus.SENT.name
        }.map { "${it.phase}:${it.postId}" }.toSet()
        val ui = TrackingVisitUiMapper.toCheckpointUi(my.visits, my.nextVisitKey, hikers, pendingKeys)
        _uiState.update {
            it.copy(
                postCheckpoints = ui, progressHikers = hikers,
                days = JejakTimelineMapper.refreshDays(it.days, ui, it.today),
                trackingPhase = my.trackingPhase, nextVisitKey = my.nextVisitKey,
                progressText = "Naik ${my.ascentProgress.completed}/${my.ascentProgress.total} · " +
                    "Turun ${my.descentProgress.completed}/${my.descentProgress.total} · " +
                    "Total ${my.overallProgress.completed}/${my.overallProgress.total} (${my.overallProgress.percentage}%)"
            )
        }
    }
    private fun checkpointErrorMessage(error: Throwable): String {
        if (error is CheckpointApiException) {
            return when (error.code) {
                "DESCENT_REQUIRES_SUMMIT" -> "Check-in turun membutuhkan check-in puncak terlebih dahulu."
                "CHECKPOINT_PHASE_CONFLICT" -> "Fase atau waktu check-in tidak cocok. Muat ulang progress."
                "SUMMIT_HAS_DESCENT_CHECKINS" -> "Puncak tidak dapat dibatalkan karena sudah ada check-in turun."
                "CLIENT_EVENT_CONFLICT" -> "Konflik kejadian; periksa sinkronisasi."
                "ROUTE_CONFIGURATION_INVALID" -> "Jalur belum dikonfigurasi untuk fitur turun."
                else -> error.message ?: "Check-in gagal"
            }
        }
        return error.message ?: "Check-in gagal"
    }

    private suspend fun shouldQueueCheckIn(error: Throwable, phase: String, target: String, postId: Int): Boolean {
        if (isNetworkError(error)) return true
        if (error !is CheckpointApiException) return false
        if (error.httpStatus == 408 || error.httpStatus == 429 || error.httpStatus >= 500) return true
        val logs = trackingRepository.getCheckpointLogs(currentBookingId)
        fun waiting(log: CheckpointLogEntity) = log.syncStatus != SyncStatus.SENT.name &&
            log.syncStatus != SyncStatus.REJECTED.name && log.retryCount < 99
        return (error.code == "DESCENT_REQUIRES_SUMMIT" && phase == "turun" && logs.any {
            it.pendakiId == target && it.isSummit && it.phase == "naik" && waiting(it)
        }) || (error.httpStatus == 403 && target != currentPendakiId && logs.any {
            it.pendakiId == currentPendakiId && it.postId == postId && it.phase == phase && waiting(it)
        })
    }

    private fun isNetworkError(error: Throwable): Boolean =
        error is java.io.IOException ||
            error.cause is java.io.IOException ||
            error.message?.contains("Unable to resolve host", ignoreCase = true) == true ||
            error.message?.contains("Failed to connect", ignoreCase = true) == true ||
            error.message?.contains("timeout", ignoreCase = true) == true

    private companion object {
        const val METHOD_QR = "qr"
        const val METHOD_MANUAL = "manual"
        const val QR_PREFIX = "TNKS_CHECKPOINT:"
    }
}

internal class PelacakanJejakViewModelFactory(
    private val activeHikeRepository: ActiveHikeRepository,
    private val trackingRepository: TrackingRepository,
    private val checkpointQrRepository: CheckpointQrRepository,
    private val trackingProgressRepository: TrackingProgressRepository,
    private val gpsCheckInRepository: GpsCheckInRepository,
    private val manualCheckInRepository: ManualCheckInRepository,
    private val syncScheduler: SyncScheduler? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PelacakanJejakViewModel::class.java)) {
            return PelacakanJejakViewModel(
                activeHikeRepository,
                trackingRepository,
                checkpointQrRepository,
                trackingProgressRepository,
                gpsCheckInRepository,
                manualCheckInRepository,
                syncScheduler
            ) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
