package com.dicoding.gunungkerinci.ui.pelacakan_jejak

import com.dicoding.gunungkerinci.model.TrackingVisitV2

/**
 * Aturan status dan tujuan berikutnya yang dipakai bersama oleh backend dan
 * tampilan sementara offline.
 *
 * Status diturunkan dari catatan check-in berdasarkan urutan itinerary naik–turun:
 *  - completed: kunjungan punya catatan,
 *  - skipped: belum tercatat, tetapi ada catatan pada kunjungan sesudahnya,
 *  - upcoming: belum tercatat dan belum ada catatan yang lebih jauh.
 *
 * Tujuan berikutnya adalah kunjungan tepat setelah posisi terjauh yang tercatat,
 * bukan pos kosong pertama. Karena itu check-in susulan pada pos yang dilewati
 * tidak memundurkan tujuan.
 */
internal object CheckpointVisitRules {

    private const val STATUS_COMPLETED = "completed"
    private const val STATUS_SKIPPED = "skipped"
    private const val STATUS_UPCOMING = "upcoming"

    fun stateOf(visit: TrackingVisitV2): CheckpointState = when (visit.status) {
        STATUS_COMPLETED -> CheckpointState.Completed
        STATUS_SKIPPED -> CheckpointState.Skipped
        STATUS_UPCOMING -> CheckpointState.Upcoming
        else -> if (visit.completed) CheckpointState.Completed else CheckpointState.Upcoming
    }

    fun furthestCompletedOrder(visits: List<TrackingVisitV2>): Int? =
        visits.filter { it.completed }.maxOfOrNull { it.visitOrder }

    /**
     * Hitung ulang status + penanda tujuan setelah overlay lokal, pembatalan,
     * penolakan sinkronisasi, atau data baru dari server.
     */
    fun apply(visits: List<TrackingVisitV2>): List<TrackingVisitV2> {
        if (visits.isEmpty()) return visits

        val furthest = furthestCompletedOrder(visits)
        val nextOrder = furthest?.plus(1) ?: visits.minOf { it.visitOrder }

        return visits.map { visit ->
            val status = when {
                visit.completed -> STATUS_COMPLETED
                furthest != null && visit.visitOrder < furthest -> STATUS_SKIPPED
                else -> STATUS_UPCOMING
            }
            visit.copy(status = status, isNext = visit.visitOrder == nextOrder)
        }
    }
}
