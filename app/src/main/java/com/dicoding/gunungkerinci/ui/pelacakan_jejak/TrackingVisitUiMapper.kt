package com.dicoding.gunungkerinci.ui.pelacakan_jejak

import com.dicoding.gunungkerinci.model.TrackingProgressHiker
import com.dicoding.gunungkerinci.model.TrackingVisit
import com.dicoding.gunungkerinci.model.TrackingPost
import com.dicoding.gunungkerinci.model.PhaseProgress
import com.dicoding.gunungkerinci.data.local.checkpoint.CheckpointLogEntity
import com.dicoding.gunungkerinci.data.local.sync.SyncStatus
import com.dicoding.gunungkerinci.data.repository.isoWib
import kotlin.math.roundToInt

/**
 * Memetakan itinerary  (naik + turun) menjadi daftar kartu timeline.
 * Warna mengikuti status kunjungan (hijau/merah/abu-abu); label "Berikutnya"
 * ditandai terpisah lewat `isNext`.
 */
internal object TrackingVisitUiMapper {

    fun toCheckpointUi(
        visits: List<TrackingVisit>,
        nextVisitKey: String?,
        hikers: List<TrackingProgressHiker>,
        pendingVisitKeys: Set<String> = emptySet()
    ): List<JejakCheckpointUi> {
        val items = visits.map { visit ->
            val members = hikers.filter { hiker ->
                hiker.visits.any { it.visitKey == visit.visitKey && it.completed }
            }.map { it.nama }
            val checkedTime = JejakTimelineMapper.time(visit.checkedAt)
            val estimatedTime = JejakTimelineMapper.time(visit.estimatedArrivalAt)
            val isKersikTuo = visit.nama.equals("Kersik Tuo", ignoreCase = true)
            val clockLabel = when {
                visit.completed -> checkedTime ?: "—"
                estimatedTime != null -> estimatedTime
                isKersikTuo -> "Belum check-in"
                else -> "—"
            }

            JejakCheckpointUi(
                times = listOf(clockLabel),
                name = visit.nama,
                description = JejakTimelineMapper.travelDescription(visit.travelMinutesFromPrevious),
                state = CheckpointVisitRules.stateOf(visit),
                isNext = visit.visitKey == (nextVisitKey ?: visits.firstOrNull { it.isNext }?.visitKey),
                postId = visit.postId,
                order = visit.urutan,
                memberNames = members,
                checkedAtLabel = if (visit.visitKey in pendingVisitKeys) {
                    "Menunggu sinkronisasi" + (checkedTime?.let { " · $it WIB" } ?: "")
                } else if (visit.completed) {
                    checkedTime?.let { "Checkpoint pada $it WIB" } ?: "Sudah check-in"
                } else null,
                checkedDateLabel = if (visit.completed) JejakTimelineMapper.shortDate(visit.checkedAt) else null,
                timelineDate = JejakTimelineMapper.date(
                    if (visit.completed) visit.checkedAt else visit.estimatedArrivalAt
                ),
                visitKey = visit.visitKey,
                phase = visit.phase,
                isSummit = visit.isSummit,
                distanceToNextM = visit.distanceToNextM,
                estimatedTimeToNextMinutes = visit.estimatedTimeToNextMinutes,
                travelMinutesFromPrevious = visit.travelMinutesFromPrevious
            )
        }

        return items
    }

    /** Bentuk yang sama dengan itinerary server, hanya dari konfigurasi backend yang dicache. */
    fun fromPosts(posts: List<TrackingPost>): List<TrackingVisit> {
        // Stub tahap Red TDD (rekonstruksi siklus Red -> Green)
        if (posts.isNotEmpty()) return emptyList()
        val sorted = posts.sortedBy { it.urutan }
        if (sorted.isEmpty() || sorted.count { it.isSummit } != 1 || !sorted.last().isSummit ||
            sorted.map { it.urutan }.distinct().size != sorted.size) return emptyList()
        val path = sorted.map { "naik" to it } + sorted.dropLast(1).reversed().map { "turun" to it }
        return path.mapIndexed { index, (phase, post) ->
            val postIndex = sorted.indexOfFirst { it.id == post.id }
            val outgoingDown = phase == "turun" || post.isSummit
            val next = path.getOrNull(index + 1)
            val distance = if (next == null) null else if (outgoingDown) {
                sorted.getOrNull(postIndex - 1)?.distanceToNextM
            } else post.distanceToNextM
            val minutes = if (next == null) null else if (outgoingDown) {
                post.estimatedDescentTimeMinutes
            } else post.estimatedTimeMinutes
            TrackingVisit(
                visitKey = "$phase:${post.id}", visitOrder = index + 1, phase = phase,
                postId = post.id, nama = post.nama, urutan = post.urutan,
                isSummit = post.isSummit, completed = false,
                nextVisitKey = next?.let { "${it.first}:${it.second.id}" },
                distanceToNextM = distance, estimatedTimeToNextMinutes = minutes,
            )
        }
    }

    /** Overlay data lokal yang belum ditolak; identitas selalu pos + fase. */
    fun project(hiker: TrackingProgressHiker, logs: List<CheckpointLogEntity>): TrackingProgressHiker {
        val local = logs.filter {
            it.pendakiId == hiker.pendakiId && it.syncStatus != SyncStatus.REJECTED.name && it.retryCount < 99
        }.associateBy { "${it.phase}:${it.postId}" }
        var arrival: Long? = null
        var previous: TrackingVisit? = null
        val visits = hiker.visits.sortedBy { it.visitOrder }.map { visit ->
            val log = local[visit.visitKey]
            val current = if (!visit.completed && log != null) visit.copy(
                completed = true, checkedAt = isoWib(log.checkedAt), method = log.method,
                checkpointLogId = log.serverId
            ) else visit
            val incoming = previous?.estimatedTimeToNextMinutes?.takeIf { it >= 0 }
            arrival = if (arrival != null && incoming != null) arrival + incoming * 60_000L else null
            val result = current.copy(
                estimatedArrivalAt = arrival?.let(::isoWib), travelMinutesFromPrevious = incoming
            )
            arrival = JejakTimelineMapper.millis(current.checkedAt) ?: arrival
            previous = current
            result
        }
        // Aturan yang sama dengan backend: status dan tujuan dihitung ulang dari
        // catatan yang sudah ada, sehingga urutan kedatangan sinkronisasi tidak
        // mengubah hasil akhir.
        val projected = CheckpointVisitRules.apply(visits)
        val phase = if (projected.any { it.isSummit && it.completed }) "turun" else "naik"
        fun progress(items: List<TrackingVisit>): PhaseProgress {
            val done = items.count { it.completed }
            return PhaseProgress(done, items.size, if (items.isEmpty()) 0 else (done * 100.0 / items.size).roundToInt())
        }
        return hiker.copy(
            visits = projected, trackingPhase = phase,
            nextVisitKey = projected.firstOrNull { it.isNext }?.visitKey,
            ascentProgress = progress(projected.filter { it.phase == "naik" }),
            descentProgress = progress(projected.filter { it.phase == "turun" }),
            overallProgress = progress(projected),
            routeReturnCompleted = projected.lastOrNull()?.let { it.phase == "turun" && it.completed } == true
        )
    }
}
