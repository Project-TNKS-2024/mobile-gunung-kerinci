
package com.dicoding.gunungkerinci.Ticket

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.dicoding.gunungkerinci.R
import com.dicoding.gunungkerinci.databinding.ItemTiketBinding
import com.dicoding.gunungkerinci.model.BookingDetailData
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

class TiketAdapter(
    private val listTiket: List<BookingDetailData>,
    private val bookingKuotaPenuhIds: Set<String>,
    private val onItemClick: (BookingDetailData) -> Unit
) : RecyclerView.Adapter<TiketAdapter.TiketViewHolder>() {

    inner class TiketViewHolder(
        private val binding: ItemTiketBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(data: BookingDetailData) {

            // Status Pembayaran
            val statusPembayaran = data.pembayaran
                ?.lastOrNull()
                ?.status
                ?.lowercase()

            // Periksa apakah Draft sudah melewati 24 jam
            val draftKedaluwarsa = isDraftPaymentExpired(data)

            // Periksa kedaluwarsa tanggal masuk untuk pengisian data pendaki
            val pendaftaranKedaluwarsa = isTanggalMasukSudahLewat(data)

            val kuotaGerbangPenuh =
                data.id in bookingKuotaPenuhIds

            binding.textStatusTiket.text = when {
                // Pembatalan khusus karena status gunung.
                data.keterangan.equals(
                    "mountain_status",
                    ignoreCase = true
                ) -> "Dibatalkan"

                // Draft pembayaran sudah melewati 24 jam
                draftKedaluwarsa -> "Dibatalkan"

                // Draft pengisian data pendaki sudah melewati tanggal masuk
                pendaftaranKedaluwarsa || kuotaGerbangPenuh -> "Dibatalkan"

                statusPembayaran == "pending" -> "Menunggu Konfirmasi"
                statusPembayaran == "failed" -> "Dibatalkan"
                statusPembayaran == "success" -> getStatusTiket(data)

                else -> {
                    if (
                        data.status_pembayaran == 0 &&
                        data.pembayaran.isNullOrEmpty()
                    ) {
                        "Selesaikan Pendaftaran"
                    } else {
                        "-"
                    }
                }
            }

            // Tanggal booking
            binding.tanggalBooking.text =
                formatTanggal(data.created_at)

            // Gate masuk & keluar
            binding.tanggalMasuk.text =
                formatTanggal(data.tanggal_masuk)

            binding.tanggalKeluar.text =
                formatTanggal(data.tanggal_keluar)

            // Jumlah pendaki berdasarkan total pesanan WNI + WNA
            val totalPendaki = data.total_pendaki_wni + data.total_pendaki_wna

            binding.jumlahPendaki.text =
                "$totalPendaki Orang"

            // Total pembayaran
            binding.Total.text =
                formatRupiah(data.total_pembayaran)

            // Card Info Tiket
            aturCardInfoTiket(data)

            // Klik card tiket
            binding.root.setOnClickListener {
                onItemClick(data)
            }
        }

        private fun aturCardInfoTiket(data: BookingDetailData) {

            // Sembunyikan terlebih dahulu agar tidak terjadi
            // tampilan Card Info yang tertinggal akibat RecyclerView.
            binding.cardInfoTiket.visibility = View.GONE

            // PEMBATALAN KHUSUS KARENA STATUS GUNUNG.
            if (
                data.keterangan.equals(
                    "mountain_status",
                    ignoreCase = true
                )
            ) {

                binding.cardInfoTiket.setBackgroundResource(
                    R.drawable.border_bgbatal
                )

                binding.backgroundInfoTiket.setBackgroundResource(
                    R.drawable.border_batal
                )

                binding.iconInfoTiket.setImageResource(
                    R.drawable.ic_batal
                )

                binding.textInfoTiket.text =
                    "Pesanan dibatalkan akibat status gunung tidak memungkinkan aktivitas pendakian."

                binding.cardInfoTiket.visibility = View.VISIBLE

                return
            }

            val uniqueCode = data.unique_code

            val pembayaranTerakhir = data.pembayaran
                ?.lastOrNull()

            val statusPembayaran = pembayaranTerakhir
                ?.status
                ?.lowercase()

            val buktiPembayaran = pembayaranTerakhir
                ?.bukti_pembayaran


            // KONDISI KHUSUS 1:
            // Draft pembayaran sudah melewati 24 jam
            // dan belum mengunggah bukti pembayaran.
            if (isDraftPaymentExpired(data)) {

                binding.cardInfoTiket.setBackgroundResource(
                    R.drawable.border_bgbatal
                )

                binding.backgroundInfoTiket.setBackgroundResource(
                    R.drawable.border_batal
                )

                binding.iconInfoTiket.setImageResource(
                    R.drawable.ic_batal
                )

                binding.textInfoTiket.text =
                    "Masa pembayaran telah habis"

                binding.cardInfoTiket.visibility = View.VISIBLE

                return
            }

            // KONDISI KHUSUS 2:
            // Pembayaran ditolak oleh admin.
            if (statusPembayaran == "failed") {

                binding.cardInfoTiket.setBackgroundResource(
                    R.drawable.border_bgbatal
                )

                binding.backgroundInfoTiket.setBackgroundResource(
                    R.drawable.border_batal
                )

                binding.iconInfoTiket.setImageResource(
                    R.drawable.ic_batal
                )

                binding.textInfoTiket.text =
                    "Pembayaran di tolak, lakukan pengiriman ulang bukti pembayaran untuk tiket ini"

                binding.cardInfoTiket.visibility = View.VISIBLE

                return
            }

            // KONDISI 1:
            // Tiket sudah disetujui dan memiliki unique_code.
            if (!uniqueCode.isNullOrBlank()) {

                binding.cardInfoTiket.setBackgroundResource(
                    R.drawable.border_bgdownsuk
                )

                binding.backgroundInfoTiket.setBackgroundResource(
                    R.drawable.border_sukses
                )

                binding.iconInfoTiket.setImageResource(
                    R.drawable.ic_check
                )

                binding.textInfoTiket.text =
                    "Kode Tiket: $uniqueCode"

                binding.cardInfoTiket.visibility = View.VISIBLE

                return
            }

            // KONDISI 2:
            // Booking sudah mengunggah bukti pembayaran
            // dan sedang menunggu konfirmasi admin.
            val menungguKonfirmasiAdmin =
                data.status_booking == 3 &&
                        statusPembayaran == "pending" &&
                        !buktiPembayaran.isNullOrBlank()

            if (menungguKonfirmasiAdmin) {
                binding.cardInfoTiket.visibility = View.GONE
                return
            }

            // KONDISI 3:
            // Draft pada tahap pengisian data pendaki.
            if (data.status_booking == 1 || data.status_booking == 2) {

                val tanggalMasukSudahLewat =
                    isTanggalMasukSudahLewat(data)

                val kuotaGerbangPenuh =
                    data.id in bookingKuotaPenuhIds

                if (isTanggalMasukSudahLewat(data) || kuotaGerbangPenuh) {

                    binding.cardInfoTiket.setBackgroundResource(
                        R.drawable.border_bgpastikan
                    )

                    binding.backgroundInfoTiket.setBackgroundResource(
                        R.drawable.border_pastikan
                    )

                    binding.iconInfoTiket.setImageResource(
                        R.drawable.ic_perhatikan
                    )

                    binding.textInfoTiket.text = when {
                        tanggalMasukSudahLewat ->
                            "Tanggal masuk sudah tidak tersedia, silahkan ubah pesanan Anda"

                        kuotaGerbangPenuh ->
                            "Kuota gerbang masuk pada tanggal pendakian telah penuh, silahkan ubah pesanan Anda"

                        else -> ""
                    }

                    binding.cardInfoTiket.visibility = View.VISIBLE

                } else {
                    binding.cardInfoTiket.visibility = View.GONE
                }

                return
            }

            // Kondisi lain belum menampilkan Card Info.
            binding.cardInfoTiket.visibility = View.GONE
        }
    }

    private fun isDraftPaymentExpired(
        data: BookingDetailData
    ): Boolean {

        if (data.status_booking != 3) return false

        val buktiPembayaran = data.pembayaran
            ?.lastOrNull()
            ?.bukti_pembayaran

        if (!buktiPembayaran.isNullOrBlank()) return false

        val draftPaymentAt = data.draft_payment_at
            ?: return false

        val waktuDraft = parseDraftPaymentTime(draftPaymentAt)
            ?: return false

        val batasWaktu = waktuDraft + (24 * 60 * 60 * 1000L)

        return System.currentTimeMillis() >= batasWaktu
    }

    private fun isTanggalMasukSudahLewat(
        data: BookingDetailData
    ): Boolean {

        // Hanya berlaku untuk Draft Data Pendaki.
        if (data.status_booking !in listOf(1, 2)) return false

        return try {
            val formatter = SimpleDateFormat(
                "yyyy-MM-dd",
                Locale.getDefault()
            )

            val tanggalMasuk = formatter.parse(data.tanggal_masuk)
                ?: return false

            val hariIni = formatter.parse(
                formatter.format(Date())
            ) ?: return false

            tanggalMasuk.before(hariIni)

        } catch (e: Exception) {
            android.util.Log.e(
                "TIKET_ADAPTER",
                "Gagal membaca tanggal masuk: ${data.tanggal_masuk}",
                e
            )
            false
        }
    }

    private fun parseDraftPaymentTime(
        value: String
    ): Long? {

        return try {

            /*
             * Format API:
             * 2026-12-12T14:43:54.930118Z
             *
             * atau:
             * 2026-12-12 14:43:54
             *
             * Waktu dari server diinterpretasikan sebagai UTC.
             */

            val tanggal = value
                .trim()
                .replace("T", " ")
                .substring(0, 19)

            val formatter = SimpleDateFormat(
                "yyyy-MM-dd HH:mm:ss",
                Locale.US
            ).apply {
                timeZone = TimeZone.getTimeZone("UTC")
                isLenient = false
            }

            formatter.parse(tanggal)?.time

        } catch (e: Exception) {

            android.util.Log.e(
                "DRAFT_TIMER",
                "Gagal membaca waktu Draft: $value",
                e
            )

            null
        }
    }


    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): TiketViewHolder {

        val binding = ItemTiketBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )

        return TiketViewHolder(binding)
    }

    override fun onBindViewHolder(
        holder: TiketViewHolder,
        position: Int
    ) {
        holder.bind(listTiket[position])
    }

    override fun getItemCount(): Int {
        return listTiket.size
    }

    private fun getStatusTiket(data: BookingDetailData): String {
        return when (data.status_booking) {
            4, 5 -> "Disetujui"
            6 -> "Aktif"
            7 -> "Check-out"
            8 -> "Selesai"
            40 -> "Kedaluwarsa"
            50 -> "Batal Mendaki"
            51 -> "Perlu Konfirmasi Check-in"
            61 -> "Perlu Konfirmasi Check-out"
            else -> "-"
        }
    }

    private fun formatTanggal(tanggal: String?): String {

        if (tanggal.isNullOrBlank()) return "-"

        return try {
            val inputFormat =
                SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

            val outputFormat =
                SimpleDateFormat("dd MMMM yyyy", Locale("id", "ID"))

            val date = inputFormat.parse(tanggal)

            outputFormat.format(date!!)
        } catch (e: Exception) {
            tanggal
        }
    }

    private fun formatRupiah(nominal: Int): String {

        return NumberFormat
            .getNumberInstance(Locale("id", "ID"))
            .format(nominal)
    }
}
