package com.dicoding.gunungkerinci.ui.pelacakan_jejak

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import com.dicoding.gunungkerinci.util.DateTimeFormat

internal object JejakTimelineMapper {
    private val jakarta = TimeZone.getTimeZone("Asia/Jakarta")

    fun time(iso: String?): String? = DateTimeFormat.apiWibHm(iso)
    fun date(iso: String?): String? = DateTimeFormat.apiWibDate(iso)

    private val NAMA_BULAN_SINGKAT = listOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    )

    /** "2026-10-23T..." atau "2026-10-23" → "23 Okt 2026". */
    fun shortDate(iso: String?): String? {
        val tanggal = date(iso) ?: iso?.takeIf { Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(it) }
        val bagian = tanggal?.split("-") ?: return null
        if (bagian.size != 3) return null
        val bulan = bagian[1].toIntOrNull()?.let(NAMA_BULAN_SINGKAT::getOrNull) ?: return null
        return "${bagian[2].toIntOrNull() ?: return null} $bulan ${bagian[0]}"
    }

    fun millis(iso: String?): Long? = DateTimeFormat.isoToEpochMillis(iso)
    fun timeAt(millis: Long): String = SimpleDateFormat("HH.mm", Locale.US).apply {
        timeZone = jakarta
    }.format(Date(millis))

    fun dateAt(millis: Long): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = jakarta
    }.format(Date(millis))

    fun today(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
        timeZone = jakarta
    }.format(Date())

    fun travelDescription(minutes: Int?): String = minutes?.takeIf { it >= 0 }
        ?.let { "$it menit dari titik sebelumnya" } ?: "Estimasi belum tersedia"

    fun markNext(checkpoints: List<JejakCheckpointUi>): List<JejakCheckpointUi> {
        val next = checkpoints.firstOrNull { it.state != CheckpointState.Completed } ?: return checkpoints
        return checkpoints.map {
            val sameVisit = if (next.visitKey != null) it.visitKey == next.visitKey else it.postId == next.postId
            it.copy(isNext = sameVisit)
        }
    }

    fun canCheckIn(days: List<JejakDayUi>, today: String = today()): Boolean =
        days.firstOrNull { it.selected }?.let { it.isAll || it.isoDate == today } == true

    /** Actual dates drive history; estimates never hide today's next checkpoint. */
    fun forDay(
        checkpoints: List<JejakCheckpointUi>, days: List<JejakDayUi>, today: String = today()
    ): List<JejakCheckpointUi> {
        val selected = days.firstOrNull { it.selected } ?: return emptyList()
        if (selected.isAll) return checkpoints
        return checkpoints.filter { checkpoint ->
            when {
                checkpoint.state == CheckpointState.Completed -> checkpoint.timelineDate == selected.isoDate
                selected.isoDate < today -> false
                selected.isoDate == today && checkpoint.isNext -> true
                else -> checkpoint.timelineDate == selected.isoDate
            }
        }
    }

    fun refreshDays(
        days: List<JejakDayUi>, checkpoints: List<JejakCheckpointUi>,
        today: String = today(), previousToday: String = today
    ): List<JejakDayUi> {
        val dates = days.filterNot { it.isAll }.map { it.isoDate }.filter { it.isNotBlank() }
        if (dates.isEmpty()) return days
        val actualDates = checkpoints.filter { it.state == CheckpointState.Completed }
            .mapNotNull { it.timelineDate }
        val allDates = dates + actualDates
        val selected = days.firstOrNull { it.selected }
        val selectedDate = if (today != previousToday && selected?.isoDate == previousToday) today else selected?.isoDate
        return TicketUiMapper.toDays(allDates.minOrNull(), allDates.maxOrNull(), today, selectedDate, selected?.isAll == true)
    }

    fun millisUntilNextDay(): Long {
        val now = System.currentTimeMillis()
        val midnight = java.util.Calendar.getInstance(jakarta).apply {
            timeInMillis = now
            add(java.util.Calendar.DAY_OF_MONTH, 1)
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }
        return (midnight.timeInMillis - now).coerceAtLeast(1L)
    }
}
