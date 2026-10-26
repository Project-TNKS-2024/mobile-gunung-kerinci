package com.dicoding.gunungkerinci.ui.pelacakan_jejak

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.dicoding.gunungkerinci.data.repository.ActiveHikeRepository
import com.dicoding.gunungkerinci.data.repository.TrackingProgressRepository
import com.dicoding.gunungkerinci.data.repository.TrackingRepository
import com.dicoding.gunungkerinci.model.TrackingProgressV2Hiker
import com.dicoding.gunungkerinci.network.ApiConfig
import com.dicoding.gunungkerinci.pref.UserPreference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Membaca satu perjalanan selesai tanpa memakai layanan pencatatan pendakian aktif. */
class JejakHistoryActivity : AppCompatActivity() {
    private var state by mutableStateOf(PelacakanJejakUiState(isHistory = true))
    private var loadJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            PelacakanJejakScreen(
                uiState = state,
                onLeaveHistory = { finish() },
                onRetryLoadPosts = { loadHistory() },
                onDaySelected = { index ->
                    if (index in state.days.indices) {
                        val days = state.days.mapIndexed { i, day -> day.copy(selected = i == index) }
                        val date = days[index].takeUnless { it.isAll }?.isoDate
                        state = state.copy(days = days, postCheckpoints = historyCheckpoints(state.progressHikers, date))
                    }
                }
            )
        }
        loadHistory()
    }

    private fun loadHistory() {
        loadJob?.cancel()
        state = PelacakanJejakUiState(isHistory = true, isLoadingPosts = true)
        val bookingId = intent.getStringExtra("booking_id").orEmpty()
        val token = UserPreference(this).getToken().orEmpty()
        if (bookingId.isBlank() || token.isBlank()) {
            state = state.copy(isLoadingPosts = false, postErrorMessage = "Tiket atau sesi login tidak tersedia.")
            return
        }
        loadJob = lifecycleScope.launch {
            try {
                val api = ApiConfig.getApiService(this@JejakHistoryActivity)
                val bookings = ActiveHikeRepository(api).getBookings(token).getOrThrow()
                val booking = bookings.firstOrNull { it.id == bookingId && it.statusBooking in listOf(7, 8) }
                    ?: error("Riwayat tiket selesai tidak ditemukan atau tidak dapat diakses.")
                val progress = TrackingProgressRepository(api).getProgressV2(token, bookingId).getOrThrow()
                check(progress.bookingId == bookingId) { "Respons riwayat tidak sesuai tiket." }
                val gateId = booking.gateMasuk?.id ?: error("Jalur perjalanan tidak tersedia.")
                val posts = TrackingRepository(api).getPosts(token, gateId).getOrThrow()
                if (UserPreference(this@JejakHistoryActivity).getToken() != token) {
                    finish()
                    return@launch
                }
                val checkpoints = historyCheckpoints(progress.hikers)
                val dates = progress.hikers.flatMap { hiker -> hiker.visits }
                    .filter { it.completed }.mapNotNull { JejakTimelineMapper.date(it.checkedAt) }
                val allDates = dates + listOfNotNull(booking.tanggalMasuk, booking.tanggalKeluar)
                state = PelacakanJejakUiState(
                    isHistory = true,
                    activeTicket = TicketUiMapper.toFinishedTickets(listOf(booking)).firstOrNull(),
                    days = TicketUiMapper.toDays(allDates.minOrNull(), allDates.maxOrNull(), selectAll = true),
                    periodeLabel = TicketUiMapper.toPeriodeLabel(booking.tanggalMasuk),
                    postCheckpoints = checkpoints,
                    progressHikers = progress.hikers,
                    memberNotes = progress.memberNotes.orEmpty(),
                    loadedPosts = posts,
                    myPendakiId = progress.currentPendakiId
                )
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                state = state.copy(isLoadingPosts = false, postErrorMessage = error.message ?: "Riwayat belum dapat dimuat. Coba lagi.")
            }
        }
    }

    private fun historyCheckpoints(hikers: List<TrackingProgressV2Hiker>, date: String? = null): List<JejakCheckpointUi> {
        val allVisits = hikers.flatMap { it.visits }
        val visits = hikers.firstOrNull()?.visits.orEmpty().map { visit ->
            val recorded = allVisits.filter { it.visitKey == visit.visitKey && it.completed }
            val onSelectedDate = recorded.filter {
                date == null || JejakTimelineMapper.date(it.checkedAt) == date
            }
            val first = onSelectedDate.ifEmpty { recorded }
                .minByOrNull { JejakTimelineMapper.millis(it.checkedAt) ?: Long.MAX_VALUE }
            visit.copy(
                completed = recorded.isNotEmpty(), checkedAt = first?.checkedAt,
                status = if (recorded.isNotEmpty()) "completed" else "upcoming",
                isNext = false, nextVisitKey = null, estimatedArrivalAt = null
            )
        }
        // Status memakai seluruh perjalanan; filter tanggal tidak membuat pos tercatat terlihat dilewati.
        val historyVisits = CheckpointVisitRules.apply(visits).map { it.copy(isNext = false, nextVisitKey = null) }
        return TrackingVisitUiMapper.toCheckpointUi(historyVisits, null, hikers).map { checkpoint ->
            checkpoint.copy(
                isNext = false,
                times = if (checkpoint.state == CheckpointState.Completed) checkpoint.times else listOf("—"),
                description = "Riwayat kehadiran pos",
                checkedAtLabel = when (checkpoint.state) {
                    CheckpointState.Completed -> checkpoint.checkedAtLabel
                    CheckpointState.Skipped -> "Dilewati · Tidak tercatat"
                    CheckpointState.Upcoming -> "Tidak tercatat"
                }
            )
        }
    }
}
