package com.dicoding.gunungkerinci.Ticket.Pembayaran

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.dicoding.gunungkerinci.R
import com.dicoding.gunungkerinci.databinding.ActivityBuktiPembayaranBinding
import android.util.Log
import androidx.lifecycle.lifecycleScope
import com.dicoding.gunungkerinci.MainActivity
import com.dicoding.gunungkerinci.model.BookingDetailData
import com.dicoding.gunungkerinci.network.ApiConfig
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import com.dicoding.gunungkerinci.Ticket.Barcode.BarcodeTiketActivity

class BuktiPembayaranActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBuktiPembayaranBinding

    private var bookingId = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBuktiPembayaranBinding.inflate(layoutInflater)
        setContentView(binding.root)

        bookingId =
            intent.getStringExtra("booking_id").orEmpty()

        if (bookingId.isBlank()) {

            Toast.makeText(
                this,
                "Booking ID tidak ditemukan",
                Toast.LENGTH_SHORT
            ).show()

            finish()
            return
        }

        setupButtonLihatTiket()
        ambilStatusPembayaran()

        // BUTTON BACK
        binding.buttonBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        // BUTTON BERANDA
        binding.btnBeranda.setOnClickListener {
            val intent = Intent(this, MainActivity::class.java)
            intent.putExtra("navigate_home", true)
            intent.flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            startActivity(intent)
            finish()
        }

        binding.textUnduh.setOnClickListener {
            val url = ApiConfig.getInvoiceUrl(bookingId)

            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
            startActivity(intent)
        }

    }

    private fun setupButtonLihatTiket() {
        binding.btnLihatTiket.setOnClickListener {
            if (bookingId.isBlank()) {
                Toast.makeText(
                    this,
                    "Booking ID tidak ditemukan",
                    Toast.LENGTH_SHORT
                ).show()
                return@setOnClickListener
            }

            val intent = Intent(
                this,
                BarcodeTiketActivity::class.java
            )

            intent.putExtra("booking_id", bookingId)
            startActivity(intent)
        }
    }

    private fun ambilStatusPembayaran() {

        lifecycleScope.launch {

            try {

                Log.d(
                    "STATUS_PEMBAYARAN",
                    "Booking ID: $bookingId"
                )

                val response =
                    ApiConfig
                        .getApiService(
                            this@BuktiPembayaranActivity
                        )
                        .getPayment(bookingId)

                Log.d(
                    "STATUS_PEMBAYARAN",
                    "HTTP Code: ${response.code()}"
                )

                if (!response.isSuccessful) {

                    Log.e(
                        "STATUS_PEMBAYARAN",
                        "Error: ${response.errorBody()?.string()}"
                    )

                    Toast.makeText(
                        this@BuktiPembayaranActivity,
                        "Gagal mengambil status pembayaran",
                        Toast.LENGTH_SHORT
                    ).show()

                    return@launch
                }

                val body = response.body()

                Log.d(
                    "STATUS_PEMBAYARAN",
                    "Response: $body"
                )

                if (body?.success != true) {

                    Toast.makeText(
                        this@BuktiPembayaranActivity,
                        body?.message
                            ?: "Status pembayaran tidak ditemukan",
                        Toast.LENGTH_SHORT
                    ).show()

                    return@launch
                }

                val data = body.data

                if (data == null) {

                    Toast.makeText(
                        this@BuktiPembayaranActivity,
                        "Data pembayaran kosong",
                        Toast.LENGTH_SHORT
                    ).show()

                    return@launch
                }

                tampilkanRincianPemesanan(data.booking)

                val pembayaran =
                    data.booking.pembayaran
                        ?.lastOrNull()

                if (pembayaran == null) {

                    Log.d(
                        "STATUS_PEMBAYARAN",
                        "Belum ada data pembayaran"
                    )

                    return@launch
                }

                Log.d(
                    "STATUS_PEMBAYARAN",
                    "Payment ID: ${pembayaran.id}"
                )

                Log.d(
                    "STATUS_PEMBAYARAN",
                    "Status: ${pembayaran.status}"
                )

                Log.d(
                    "STATUS_PEMBAYARAN",
                    "Metode: ${pembayaran.payment_method}"
                )

                Log.d(
                    "STATUS_PEMBAYARAN",
                    "Deadline: ${pembayaran.deadline}"
                )

                tampilkanStatusPembayaran(
                    pembayaran.status
                )

                tampilkanRiwayatPembayaran(
                    data.booking,
                    pembayaran.status
                )

                binding.btnLihatBukti.setOnClickListener {

                    if (pembayaran.status?.lowercase() == "success") {

                        val buktiPembayaran =
                            pembayaran.bukti_pembayaran

                        if (buktiPembayaran.isNullOrBlank()) {

                            Toast.makeText(
                                this@BuktiPembayaranActivity,
                                "Bukti pembayaran tidak ditemukan",
                                Toast.LENGTH_SHORT
                            ).show()

                            return@setOnClickListener
                        }

                        bukaBuktiPembayaran(
                            buktiPembayaran
                        )

                    } else {

                        Toast.makeText(
                            this@BuktiPembayaranActivity,
                            "Bukti pembayaran belum disetujui",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }

            } catch (e: Exception) {

                Log.e(
                    "STATUS_PEMBAYARAN",
                    "Exception: ${e.message}",
                    e
                )

                Toast.makeText(
                    this@BuktiPembayaranActivity,
                    "Terjadi kesalahan: ${e.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun tampilkanStatusPembayaran(status: String?) {

        when (status?.lowercase()) {
            "pending" -> {
                binding.tvStatus.text =
                    "Menunggu"

                binding.tvStatus.setBackgroundResource(
                    R.drawable.bg_status_menunggu
                )

                binding.layoutApproved.visibility =
                    View.GONE

                binding.btnLihatTiket.visibility =
                    View.GONE

                binding.btnBeranda.visibility =
                    View.VISIBLE
            }

            "success" -> {
                binding.tvStatus.text =
                    "Disetujui"

                binding.tvStatus.setBackgroundResource(
                    R.drawable.bg_status_disetujui
                )

                binding.tvStatus.setTextColor(
                    Color.WHITE
                )

                binding.layoutApproved.visibility =
                    View.VISIBLE

                binding.btnLihatTiket.visibility =
                    View.VISIBLE

                binding.btnBeranda.visibility =
                    View.GONE

                Toast.makeText(
                    this,
                    "Pembayaran berhasil diverifikasi",
                    Toast.LENGTH_SHORT
                ).show()
            }

            "failed" -> {
                binding.tvStatus.text =
                    "Dibatalkan"

                binding.tvStatus.setBackgroundResource(
                    R.drawable.bg_status_dibatalkan
                )

                binding.tvStatus.setTextColor(
                    Color.WHITE
                )

                binding.layoutApproved.visibility =
                    View.GONE

                binding.btnLihatTiket.visibility =
                    View.GONE
            }

            else -> {
                binding.tvStatus.text =
                    "Menunggu"

                binding.tvStatus.setBackgroundResource(
                    R.drawable.bg_status_menunggu
                )

                binding.layoutApproved.visibility =
                    View.GONE

                binding.btnLihatTiket.visibility =
                    View.GONE
            }
        }
    }

    private fun tampilkanRiwayatPembayaran(
        booking: BookingDetailData,
        status: String?
    ) {
        val pembayaranTerakhir = booking.pembayaran
            ?.lastOrNull()

        if (pembayaranTerakhir == null) {
            binding.tvTanggal.text = "-"
            binding.tvKet.text = "-"
            return
        }

        val statusPembayaran = status
            ?.lowercase()
            .orEmpty()

        // Gunakan updated_at untuk menampilkan waktu perubahan pembayaran.
        // Jika updated_at kosong, gunakan created_at sebagai cadangan.
        val tanggalYangDipakai =
            pembayaranTerakhir.updated_at
                ?.takeIf { it.isNotBlank() }
                ?: pembayaranTerakhir.created_at

        binding.tvTanggal.text =
            formatTanggalPembayaran(tanggalYangDipakai)

        binding.tvKet.text =
            pembayaranTerakhir.keterangan
                ?.takeIf { it.isNotBlank() }
                ?: "-"

        Log.d(
            "RIWAYAT_PEMBAYARAN",
            "Created At: ${pembayaranTerakhir.created_at}"
        )

        Log.d(
            "RIWAYAT_PEMBAYARAN",
            "Updated At: ${pembayaranTerakhir.updated_at}"
        )

        Log.d(
            "RIWAYAT_PEMBAYARAN",
            "Tanggal ditampilkan: $tanggalYangDipakai"
        )

        binding.tvTanggal.text =
            formatTanggalPembayaran(tanggalYangDipakai)

        binding.tvKet.text =
            pembayaranTerakhir.keterangan
                ?.takeIf { it.isNotBlank() }
                ?: "-"

        Log.d(
            "RIWAYAT_PEMBAYARAN",
            "Tanggal: $tanggalYangDipakai, Status: $statusPembayaran"
        )
    }

    private fun formatTanggalPembayaran(
        tanggal: String?
    ): String {
        if (tanggal.isNullOrBlank()) return "-"

        return try {
            val pola = listOf(
                "yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
                "yyyy-MM-dd'T'HH:mm:ss'Z'",
                "yyyy-MM-dd HH:mm:ss"
            )

            var hasil: java.util.Date? = null

            for (format in pola) {
                try {
                    val parser = SimpleDateFormat(format, Locale.US)
                    parser.isLenient = false
                    hasil = parser.parse(tanggal)
                    if (hasil != null) break
                } catch (_: Exception) {
                    // Coba format berikutnya.
                }
            }

            if (hasil != null) {
                SimpleDateFormat(
                    "dd/MM/yyyy",
                    Locale("id", "ID")
                ).format(hasil)
            } else {
                tanggal
            }
        } catch (e: Exception) {
            Log.e("FORMAT_TANGGAL", "Gagal: $tanggal", e)
            tanggal
        }
    }

    private fun tampilkanRincianPemesanan(
        booking: BookingDetailData
    ) {

        // ==============================
        // NAMA PEMESAN
        // ==============================

        try {

            val dataStrukJson =
                booking.dataStruk

            if (!dataStrukJson.isNullOrBlank()) {

                val jsonObject =
                    org.json.JSONObject(dataStrukJson)

                val user =
                    jsonObject.optJSONObject("user")

                val biodata =
                    user?.optJSONObject("biodata")

                val namaPemesan =
                    biodata?.optString(
                        "fullName",
                        ""
                    ).orEmpty()

                binding.tvNamaPemesan.text =
                    if (namaPemesan.isNotBlank()) {
                        namaPemesan
                    } else {
                        "-"
                    }
            } else {

                binding.tvNamaPemesan.text =
                    "-"
            }

        } catch (e: Exception) {

            Log.e(
                "RINCIAN_PEMESANAN",
                "Gagal mengambil nama pemesan: ${e.message}",
                e
            )

            binding.tvNamaPemesan.text =
                "-"
        }


        // ==============================
        // GERBANG MASUK
        // ==============================

        binding.tvGerbangMasuk.text =
            booking.gate_masuk.nama


        // ==============================
        // GERBANG KELUAR
        // ==============================

        binding.tvGerbangKeluar.text =
            booking.gate_keluar.nama


        // ==============================
        // TANGGAL MASUK
        // ==============================

        binding.tvTanggalMasuk.text =
            formatTanggal(
                booking.tanggal_masuk
            )


        // ==============================
        // TANGGAL KELUAR
        // ==============================

        binding.tvTanggalKeluar.text =
            formatTanggal(
                booking.tanggal_keluar
            )


        Log.d(
            "RINCIAN_PEMESANAN",
            "Nama Pemesan: ${binding.tvNamaPemesan.text}"
        )

        Log.d(
            "RINCIAN_PEMESANAN",
            "Gerbang Masuk: ${binding.tvGerbangMasuk.text}"
        )

        Log.d(
            "RINCIAN_PEMESANAN",
            "Gerbang Keluar: ${binding.tvGerbangKeluar.text}"
        )

        Log.d(
            "RINCIAN_PEMESANAN",
            "Tanggal Masuk: ${binding.tvTanggalMasuk.text}"
        )

        Log.d(
            "RINCIAN_PEMESANAN",
            "Tanggal Keluar: ${binding.tvTanggalKeluar.text}"
        )

        // ==============================
        // JUMLAH ANGGOTA WNI DAN WNA
        // ==============================

        val jumlahWNI = booking.total_pendaki_wni
        val jumlahWNA = booking.total_pendaki_wna

        val jumlahAnggota = when {
            jumlahWNI > 0 && jumlahWNA > 0 ->
                "$jumlahWNI WNI + $jumlahWNA WNA"

            jumlahWNI > 0 ->
                "$jumlahWNI WNI"

            jumlahWNA > 0 ->
                "$jumlahWNA WNA"

            else ->
                "-"
        }

        binding.tvJumlahAnggota.text = jumlahAnggota
    }

    private fun formatTanggal(
        tanggal: String?
    ): String {

        if (tanggal.isNullOrBlank()) {
            return "-"
        }

        return try {

            val input =
                SimpleDateFormat(
                    "yyyy-MM-dd",
                    Locale.getDefault()
                )

            val output =
                SimpleDateFormat(
                    "dd MMMM yyyy",
                    Locale("id", "ID")
                )

            output.format(
                input.parse(tanggal)!!
            )

        } catch (e: Exception) {

            tanggal
        }
    }

    private fun bukaBuktiPembayaran(
        pathBukti: String
    ) {

        try {

            val baseUrl =
                "http://192.168.137.51:8000/"

            val url =
                baseUrl + pathBukti

            Log.d(
                "BUKTI_PEMBAYARAN",
                "URL bukti: $url"
            )

            val intent =
                Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(url)
                )

            startActivity(intent)

        } catch (e: Exception) {

            Log.e(
                "BUKTI_PEMBAYARAN",
                "Gagal membuka bukti pembayaran: ${e.message}",
                e
            )

            Toast.makeText(
                this,
                "Tidak dapat membuka bukti pembayaran",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}