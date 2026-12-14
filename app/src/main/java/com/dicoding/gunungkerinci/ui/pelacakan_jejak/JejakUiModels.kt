package com.dicoding.gunungkerinci.ui.pelacakan_jejak

/**
 * Model UI layar Jejak.
 *
 * Semua kelas di file ini dipetakan dari respons API (lihat [TicketUiMapper],
 * [TrackingPostUiMapper], [TrackingProgressUiMapper]) — bukan data statis.
 */

internal data class JejakTicketUi(
    val title: String,
    val purchaseLabel: String,
    val purchaseDate: String,
    val status: String,
    val statusType: TicketStatusType,
    val masukDate: String,
    val keluarDate: String,
    /** Nama gate masuk dari booking. Dipakai kartu ringkasan di timeline. */
    val gateName: String? = null,
    val pendakiCount: String,
    val totalPayment: String,
    val bookingId: String? = null,
    /** ID booking mentah untuk navigasi ke halaman tiket. */
    val rawBookingId: String? = null,
    /** Angka `status_booking` mentah dari backend (lihat TicketUiMapper). */
    val statusBooking: Int? = null,
    val primaryAction: String
)

internal enum class TicketStatusType { Ongoing, WaitingPayment, Done }

internal data class JejakDayUi(
    val title: String,
    val date: String,
    val selected: Boolean,
    val isoDate: String = "",
    val isAll: Boolean = false
)

internal data class JejakCheckpointUi(
    val times: List<String>,
    val name: String,
    val description: String,
    val state: CheckpointState,
    val postId: Int? = null,
    val order: Int? = null,
    val altitude: Int? = null,
    /** Nama anggota yang sudah check-in di pos ini — dipakai avatar bertumpuk di timeline. */
    val memberNames: List<String> = emptyList(),
    /** Contoh: "checkpoint pada 10:30 wib". Null kalau pos belum di-check-in. */
    val checkedAtLabel: String? = null,
    /** Tanggal absen ("23 Okt 2026"), hanya untuk kunjungan yang sudah tercatat. */
    val checkedDateLabel: String? = null,
    val timelineDate: String? = null,
    /** Identitas kunjungan unik "naik:8" / "turun:8" (). */
    val visitKey: String? = null,
    /** Fase kunjungan (): "naik"/"turun". */
    val phase: String? = null,
    /** Penanda puncak jalur (). */
    val isSummit: Boolean = false,
    /** Jarak segmen keluar yang telah dinormalisasi arah itinerary (). */
    val distanceToNextM: Int? = null,
    /** Durasi segmen keluar yang telah dinormalisasi arah itinerary (). */
    val estimatedTimeToNextMinutes: Int? = null,
    /** Durasi masuk menuju kunjungan ini dari segmen sebelumnya. */
    val travelMinutesFromPrevious: Int? = null,
    /**
     * Label "Berikutnya" terpisah dari warna: kunjungan setelah posisi terjauh
     * yang tercatat. Warna kartu tetap mengikuti [state].
     */
    val isNext: Boolean = false
)

/**
 * Warna status kunjungan:
 *  - [Completed] hijau (sudah check-in),
 *  - [Skipped] merah (dilewati, ada check-in lebih jauh),
 *  - [Upcoming] abu-abu (belum check-in dan masih di depan).
 *
 * "Berikutnya" bukan state warna — lihat [JejakCheckpointUi.isNext].
 */
internal enum class CheckpointState { Completed, Skipped, Upcoming }

/**
 * Status gerbang (gate) check-in GPS — penegakan aturan keselamatan:
 * check-in hanya boleh saat GPS aktif DAN pendaki berada dalam radius pos.
 *
 * Dipakai untuk mengunci tombol check-in (lihat PelacakanJejakLocationDetailScreen).
 */
internal sealed interface GpsGateState {

    /** Belum ada hasil deteksi (layar baru dibuka / sedang memeriksa posisi). */
    data object Unknown : GpsGateState

    /** GPS mati, izin ditolak, atau lokasi tidak tersedia → check-in terkunci. */
    data object GpsOff : GpsGateState

    /** Server gagal dihubungi saat cek posisi (biasanya tidak ada jaringan). */
    data object GagalCek : GpsGateState

    /** GPS aktif, tetapi pendaki di luar radius pos terdekat → check-in terkunci. */
    data class LuarRadius(
        /** Id pos yang terdeteksi — dibandingkan dengan pos yang sedang dibuka. */
        val postId: Int,
        val postName: String,
        val distanceMeters: Double,
        val radiusMeter: Int
    ) : GpsGateState

    /** GPS aktif + berada dalam radius pos terdekat → check-in boleh dilakukan. */
    data class DalamRadius(
        /** Id pos yang terdeteksi — dibandingkan dengan pos yang sedang dibuka. */
        val postId: Int,
        val postName: String,
        val distanceMeters: Double,
        val radiusMeter: Int
    ) : GpsGateState
}

/** Anggota tim pada satu pos — dipakai di section "Cek Anggota" layar Location Detail. */
internal data class JejakMemberUi(
    val pendakiId: String,
    val name: String,
    val checked: Boolean,
    /** True bila kehadiran baru dicatat lokal (antrean offline) dan belum sampai server. */
    val pending: Boolean = false,
    val isLeader: Boolean = false,
    val trackingPhase: String? = null,
    val note: String = "",
    val notePending: Boolean = false,
    val noteRejectedReason: String? = null,
    val conflictServerNote: String? = null,
    val checkedAt: String? = null
)

internal data class LocalMemberNote(
    val postId: Int,
    val pendakiId: String,
    val phase: String,
    val note: String,
    val pending: Boolean,
    val rejectedReason: String? = null
)

/**
 * Penanda kehadiran lokal dari tabel `checkpoint_logs` — dipakai sebagai overlay
 * pada daftar anggota supaya penandaan offline langsung terlihat ("menunggu kirim").
 */
internal data class LocalMemberMark(
    val postId: Int,
    val pendakiId: String,
    val pending: Boolean,
    /** Fase kunjungan () — membedakan kehadiran naik vs turun di pos yang sama. */
    val phase: String? = null
)
