package com.dicoding.gunungkerinci.ui.pelacakan_jejak

import com.dicoding.gunungkerinci.model.MyTiketItem
import java.util.Calendar
import java.util.Locale
import com.dicoding.gunungkerinci.util.DateTimeFormat

/**
 * Memetakan booking dari `GET /mytiket` menjadi kartu tiket di layar Jejak.
 *
 * Arti `status_booking` (backend `gk_bookings`):
 * 1 SNK · 2 Formulir · 3 Menunggu Pembayaran · 4 Sudah Bayar · 5 Konfirmasi ·
 * 6 Check-in (sedang mendaki) · 7 Check-out · 8 Selesai
 */
internal object TicketUiMapper {

    private const val STATUS_MENDAKI = 6
    private val STATUS_SELESAI = listOf(7, 8)

    /** Urutan prioritas booking yang dianggap "Tiket Aktif" (belum selesai). */
    private val STATUS_AKTIF_PRIORITAS = listOf(6, 5, 4)

    /**
     * Label status booking — mengikuti `gk_booking::getStatusBooking()` di backend.
     * Dipakai untuk badge kuning di kartu tiket.
     */
    fun statusLabel(kode: Int?): String = when (kode) {
        0 -> "Menunggu Persetujuan"
        1 -> "Menyetujui SNK"
        2 -> "Mengisi Formulir"
        3 -> "Menunggu Pembayaran"
        4 -> "Sudah Bayar"
        5 -> "Siap Berangkat"
        6 -> "Sedang Mendaki"
        7 -> "Check Out"
        8 -> "Selesai"
        40 -> "Kadarluarsa"
        50 -> "Batal Mendaki"
        51 -> "Perlu Konfirmasi Check-in"
        61 -> "Perlu Konfirmasi Check-out"
        else -> "Tidak Diketahui"
    }

    private val NAMA_BULAN = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    )

    /**
     * Hanya tiket yang sudah dibayar (4–6); draft dan pesanan belum dibayar
     * tetap berada di menu Tiket. Dahulukan perjalanan yang sedang berjalan.
     */
    fun toActiveTicket(bookings: List<MyTiketItem>): JejakTicketUi? {
        val booking = STATUS_AKTIF_PRIORITAS.firstNotNullOfOrNull { kode ->
            bookings.firstOrNull { it.statusBooking == kode }
        } ?: return null

        return JejakTicketUi(
            title = "Tiket Aktif",
            purchaseLabel = "Pembelian",
            purchaseDate = formatTanggal(booking.createdAt),
            status = statusLabel(booking.statusBooking),
            statusType = TicketStatusType.Ongoing,
            masukDate = formatTanggal(booking.tanggalMasuk),
            keluarDate = formatTanggal(booking.tanggalKeluar),
            gateName = booking.gateMasuk?.nama,
            pendakiCount = formatPendaki(booking),
            totalPayment = formatRupiah(booking.totalPembayaran),
            bookingId = "ID Pemesanan: ${shortId(booking.id)}",
            rawBookingId = booking.id,
            statusBooking = booking.statusBooking,
            primaryAction = if (booking.statusBooking == STATUS_MENDAKI) "Check Point" else "Menunggu check-in petugas"
        )
    }

    /** Booking yang sudah check-out / selesai (status 7–8) → kartu "Tiket Selesai". */
    fun toFinishedTickets(bookings: List<MyTiketItem>): List<JejakTicketUi> =
        bookings.filter { it.statusBooking in STATUS_SELESAI }.map { booking ->
            JejakTicketUi(
                title = "Tiket Selesai",
                purchaseLabel = "Tiket",
                purchaseDate = formatTanggal(booking.createdAt),
                status = statusLabel(booking.statusBooking),
                statusType = TicketStatusType.Done,
                masukDate = formatTanggal(booking.tanggalMasuk),
                keluarDate = formatTanggal(booking.tanggalKeluar),
                pendakiCount = formatPendaki(booking),
                totalPayment = formatRupiah(booking.totalPembayaran),
                bookingId = "ID Pemesanan: ${shortId(booking.id)}",
                rawBookingId = booking.id,
                statusBooking = booking.statusBooking,
                primaryAction = "Detail"
            )
        }

    private fun shortId(id: String): String = id.take(8).uppercase(Locale.ROOT)

    private val NAMA_BULAN_SINGKAT = listOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    )

    /**
     * Daftar hari pendakian dari tanggal masuk s.d. keluar → chip "Hari 1 / Hari 2 / …".
     * Tambahkan Semua, pilih hari ini, dan perpanjang untuk pendakian yang belum selesai.
     * Memakai [java.util.Calendar] agar tetap jalan di minSdk 24
     * (java.time baru tersedia API 26 tanpa desugaring).
     */
    fun toDays(
        tanggalMasuk: String?, tanggalKeluar: String?,
        today: String = JejakTimelineMapper.today(),
        selectedDate: String? = null,
        selectAll: Boolean = false
    ): List<JejakDayUi> {
        val mulai = toCalendar(tanggalMasuk) ?: return emptyList()
        val akhirTiket = toCalendar(tanggalKeluar) ?: mulai
        val hariIni = toCalendar(today)
        val selesai = if (hariIni != null && hariIni.after(akhirTiket)) hariIni else akhirTiket
        if (selesai.before(mulai)) return emptyList()
        val hari = mutableListOf<JejakDayUi>()
        var kursor = mulai
        var nomor = 1
        while (!kursor.after(selesai)) {
            hari += JejakDayUi(
                title = "Hari $nomor",
                date = "${kursor.get(Calendar.DAY_OF_MONTH)} ${NAMA_BULAN_SINGKAT[kursor.get(Calendar.MONTH)]}",
                selected = nomor == 1,
                isoDate = String.format(Locale.US, "%04d-%02d-%02d", kursor.get(Calendar.YEAR), kursor.get(Calendar.MONTH) + 1, kursor.get(Calendar.DAY_OF_MONTH))
            )
            kursor = (kursor.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
            nomor++
        }
        val target = selectedDate?.takeIf { date -> hari.any { it.isoDate == date } }
            ?: today.takeIf { date -> hari.any { it.isoDate == date } }
            ?: hari.first().isoDate
        return listOf(JejakDayUi("Semua", "Seluruh rute", selectAll, isAll = true)) +
            hari.map { it.copy(selected = !selectAll && it.isoDate == target) }
    }

    /** "2026-09-13" → "September 2026" (label periode di atas timeline). */
    fun toPeriodeLabel(tanggalMasuk: String?): String? {
        val kalender = toCalendar(tanggalMasuk) ?: return null
        return "${NAMA_BULAN[kalender.get(Calendar.MONTH)]} ${kalender.get(Calendar.YEAR)}"
    }

    private fun toCalendar(iso: String?): Calendar? {
        val bagian = iso?.take(10)?.split("-") ?: return null
        if (bagian.size != 3) return null
        val tahun = bagian[0].toIntOrNull() ?: return null
        val bulan = bagian[1].toIntOrNull() ?: return null
        val tanggal = bagian[2].toIntOrNull() ?: return null
        return runCatching {
            Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Jakarta")).apply {
                clear()
                isLenient = false
                set(tahun, bulan - 1, tanggal)
                timeInMillis // Force strict validation.
            }
        }.getOrNull()
    }

    /** Calendar date or API WIB timestamp, formatted without shifting its date. */
    fun formatTanggal(iso: String?): String {
        val tanggal = DateTimeFormat.calendarDate(iso) ?: DateTimeFormat.apiWibDate(iso) ?: return "-"
        val bagian = tanggal.split("-")
        if (bagian.size != 3) return tanggal
        val bulan = bagian[1].toIntOrNull()?.minus(1)?.let { NAMA_BULAN.getOrNull(it) } ?: return tanggal
        val hari = bagian[2].toIntOrNull() ?: return tanggal
        return "$hari $bulan ${bagian[0]}"
    }

    /** 2 pendaki (WNI + WNA) → "2 Orang". */
    private fun formatPendaki(booking: MyTiketItem): String {
        val jumlah = (booking.totalPendakiWni ?: 0) + (booking.totalPendakiWna ?: 0)
        return if (jumlah > 0) "$jumlah Orang" else "-"
    }

    /** 105000 → "Rp 105.000". */
    fun formatRupiah(nilai: Int?): String {
        val angka = nilai ?: 0
        val ribuan = angka.toString().reversed().chunked(3).joinToString(".").reversed()
        return "Rp $ribuan"
    }
}
