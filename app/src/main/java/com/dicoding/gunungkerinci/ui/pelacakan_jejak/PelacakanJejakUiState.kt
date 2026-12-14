package com.dicoding.gunungkerinci.ui.pelacakan_jejak

import com.dicoding.gunungkerinci.model.GpsNearestPost
import com.dicoding.gunungkerinci.model.TrackingPhase
import com.dicoding.gunungkerinci.model.TrackingPost
import com.dicoding.gunungkerinci.model.TrackingProgressHiker

internal data class PelacakanJejakUiState(
    val isHistory: Boolean = false,
    val isLoadingTickets: Boolean = false,
    val activeTicket: JejakTicketUi? = null,
    val finishedTickets: List<JejakTicketUi> = emptyList(),
    val days: List<JejakDayUi> = emptyList(),
    val today: String = JejakTimelineMapper.today(),
    val periodeLabel: String? = null,
    val isLoadingPosts: Boolean = false,
    val postCheckpoints: List<JejakCheckpointUi> = emptyList(),
    val postErrorMessage: String? = null,
    val noActiveHikeMessage: String? = null,
    val isLoadingProgress: Boolean = false,
    val progressText: String? = null,
    val progressErrorMessage: String? = null,
    val isCheckingIn: Boolean = false,
    val qrScanMessage: String? = null,
    val qrScanErrorMessage: String? = null,
    // Visit yang sedang dibuka untuk check-in (identitas kunjungan, bukan postId saja).
    val expectedVisitKey: String? = null,
    val expectedPhase: String? = null,
    val expectedPostId: Int? = null,
    val preparedOnDate: String? = null,
    val checkedInVisitKey: String? = null,
    // GPS check state
    val isCheckingGps: Boolean = false,
    val nearbyPost: GpsNearestPost? = null,
    val posTerdekatId: Int? = null,
    val gpsCheckErrorMessage: String? = null,
    val gpsGateState: GpsGateState = GpsGateState.Unknown,
    // Manual check-in state
    val isManualCheckingIn: Boolean = false,
    val manualCheckInMessage: String? = null,
    val manualCheckInErrorMessage: String? = null,
    // Data progres  — dipakai timeline dua fase dan daftar anggota.
    val progressHikers: List<TrackingProgressHiker> = emptyList(),
    val localMemberMarks: List<LocalMemberMark> = emptyList(),
    val isKetua: Boolean? = null,
    val myPendakiId: String? = null,
    // Fase efektif pendaki yang login + tujuan berikutnya.
    val trackingPhase: String = TrackingPhase.NAIK.serialized,
    val nextVisitKey: String? = null,
    // Penandaan kehadiran anggota oleh ketua tim.
    val isMarkingMember: Boolean = false,
    val processingMemberId: String? = null,
    val memberNotes: List<com.dicoding.gunungkerinci.model.CheckpointMemberNote> = emptyList(),
    val localMemberNotes: List<LocalMemberNote> = emptyList(),
    val savingMemberNoteKey: String? = null,
    val memberNoteErrorKey: String? = null,
    val memberNoteError: String? = null,
    val memberMarkMessage: String? = null,
    val memberMarkErrorMessage: String? = null,
    // Daftar pos jalur (untuk jarak antar-pos di layar Location Detail + deteksi puncak).
    val loadedPosts: List<TrackingPost> = emptyList()
)

internal fun PelacakanJejakUiState.withMemberFeedback(
    visitKey: String,
    message: String? = null,
    error: String? = null
): PelacakanJejakUiState = if (expectedVisitKey == visitKey) {
    copy(memberMarkMessage = message, memberMarkErrorMessage = error)
} else this

