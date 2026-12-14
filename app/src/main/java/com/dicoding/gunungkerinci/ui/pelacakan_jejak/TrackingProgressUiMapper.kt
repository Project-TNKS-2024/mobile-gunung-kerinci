package com.dicoding.gunungkerinci.ui.pelacakan_jejak

import com.dicoding.gunungkerinci.model.TrackingProgressHiker

internal object TrackingProgressUiMapper {

    /**
     * Daftar anggota tim + status kehadiran mereka di pos + fase tertentu.
     * Sumber: `GET /api/tracking/progress/{booking_id}` → `hikers[]`.
     */
    fun toMembers(
        hikers: List<TrackingProgressHiker>,
        postId: Int?,
        phase: String?,
        localMarks: List<LocalMemberMark> = emptyList(),
        notes: List<com.dicoding.gunungkerinci.model.CheckpointMemberNote> = emptyList(),
        localNotes: List<LocalMemberNote> = emptyList()
    ): List<JejakMemberUi> {
        val marksForPost = if (postId == null) emptyList()
        else localMarks.filter { it.postId == postId && it.phase == phase }
        val localNotesForPost = if (postId == null || phase == null) emptyList()
        else localNotes.filter { it.postId == postId && it.phase == phase }
        return hikers.map { hiker ->
            val serverChecked = postId != null && phase != null &&
                hiker.visits.any { it.postId == postId && it.phase == phase && it.completed }
            val localMark = marksForPost.firstOrNull { it.pendakiId == hiker.pendakiId }
            val localNote = localNotesForPost.firstOrNull { it.pendakiId == hiker.pendakiId }
            val serverNote = notes.firstOrNull { it.pendakiId == hiker.pendakiId && it.postId == postId && it.phase == phase }
            JejakMemberUi(
                pendakiId = hiker.pendakiId,
                name = hiker.nama,
                checked = serverChecked || localMark != null,
                pending = localMark?.pending == true,
                isLeader = hiker.isLeader,
                trackingPhase = hiker.trackingPhase,
                note = localNote?.note ?: serverNote?.note.orEmpty(),
                notePending = localNote?.pending == true,
                noteRejectedReason = localNote?.rejectedReason,
                conflictServerNote = if (localNote?.rejectedReason != null && serverNote != null && serverNote.note != localNote.note) {
                    serverNote.note
                } else null,
                checkedAt = hiker.visits.firstOrNull { it.postId == postId && it.phase == phase && it.completed }?.checkedAt
            )
        }
    }

    /**
     * Bukti ketua berada di pos + fase yang diminta: sedang dalam radius pos,
     * atau sudah check-in di pos itu pada fase yang sama.
     */
    fun ketuaAdaDiPosIni(
        postId: Int?,
        phase: String?,
        myPendakiId: String?,
        hikers: List<TrackingProgressHiker>,
        gpsGateState: GpsGateState
    ): Boolean {
        if (postId == null || phase == null) return false
        if (myPendakiId.isNullOrBlank()) return false
        val milikSaya = hikers.firstOrNull { it.pendakiId == myPendakiId } ?: return false
        return milikSaya.visits.any { it.postId == postId && it.phase == phase && it.completed }
    }
}
