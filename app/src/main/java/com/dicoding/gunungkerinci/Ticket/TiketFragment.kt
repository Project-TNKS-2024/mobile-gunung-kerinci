package com.dicoding.gunungkerinci.Ticket

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.dicoding.gunungkerinci.Ticket.Pembayaran.BuktiPembayaranActivity
import com.dicoding.gunungkerinci.Ticket.Pembayaran.PembayaranActivity
import com.dicoding.gunungkerinci.databinding.FragmentTiketBinding
import com.dicoding.gunungkerinci.model.BookingDetailData
import com.dicoding.gunungkerinci.network.ApiConfig
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import android.app.AlertDialog
import android.app.Dialog
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.WindowManager
import android.widget.Button
import android.widget.Toast
import com.dicoding.gunungkerinci.R
import java.util.TimeZone

class TiketFragment : Fragment() {

    private val binding get() = _binding!!
    private var _binding: FragmentTiketBinding? = null
    private val listTiket = mutableListOf<BookingDetailData>()
    private lateinit var tiketAdapter: TiketAdapter
    private var semuaBooking: List<BookingDetailData> = emptyList()
    private var isPendakiVerified = false
    private var adaTiketDiMenuAktif = false


    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentTiketBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.floatingButton.visibility = View.GONE

        // Periksa status ID Pendaki
        cekStatusPendaki()

        // Kondisi awal tombol pemesanan
        updateStatusAksesPemesanan()

        // Menu Kiri ("Draft") dipilih default
        setMenuSelected(true)

        //Ambil daftar tiket dari API
        getMyTiket()


        tiketAdapter = TiketAdapter(listTiket) { booking ->

            val buktiPembayaran = booking.pembayaran
                ?.lastOrNull()
                ?.bukti_pembayaran

            // Kondisi 1: Draft pembayaran melewati 24 jam.
            val draftPembayaranKedaluwarsa =
                isDraftPaymentExpired(booking)

            // Kondisi 2: Draft Data Pendaki melewati 24 jam.
            val draftPendaftaranKedaluwarsa =
                isDraftRegistrationExpired(booking)

            Log.d(
                "KLIK_DRAFT",
                """
                Booking ID: ${booking.id}
                Status Booking: ${booking.status_booking}
                Draft Pembayaran Kedaluwarsa: $draftPembayaranKedaluwarsa
                Draft Pendaftaran Kedaluwarsa: $draftPendaftaranKedaluwarsa
                Draft Registration At: ${'$'}{booking.draft_registration_at}
                Bukti Pembayaran: $buktiPembayaran
                """.trimIndent()
            )

            // Kedua kondisi kedaluwarsa menampilkan popup yang sama.
            if (
                draftPembayaranKedaluwarsa ||
                draftPendaftaranKedaluwarsa
            ) {
                tampilkanPopupDraftKedaluwarsa(booking)
                return@TiketAdapter
            }



            // Booking yang belum kedaluwarsa tetap mengikuti alur sebelumnya.
            val intent = when {

                // Pembayaran ditolak admin.
                buktiPembayaran != null &&
                        booking.pembayaran
                            ?.lastOrNull()
                            ?.status
                            ?.equals("failed", ignoreCase = true) == true -> {

                    Intent(
                        requireContext(),
                        PembayaranActivity::class.java
                    )
                }

                // Booking yang belum kedaluwarsa tetap mengikuti alur sebelumnya.
                else -> when (booking.status_booking) {

                    1, 2 -> Intent(
                        requireContext(),
                        TiketDataPendakiActivity::class.java
                    )

                    3 -> {
                        if (!buktiPembayaran.isNullOrBlank()) {
                            Intent(
                                requireContext(),
                                BuktiPembayaranActivity::class.java
                            )
                        } else {
                            Intent(
                                requireContext(),
                                PembayaranActivity::class.java
                            )
                        }
                    }

                    else -> Intent(
                        requireContext(),
                        BuktiPembayaranActivity::class.java
                    )
                }
            }

            intent.putExtra("booking_id", booking.id)

            startActivity(intent)
        }

        binding.rvLaporan.apply {
            layoutManager = LinearLayoutManager(requireContext())
            adapter = tiketAdapter
        }

        ambilDataTiket()

        binding.tvMenuLeft.setOnClickListener {
            setMenuSelected(true)
            ambilDataTiket(draft = true)
        }

        binding.tvMenuRight.setOnClickListener {
            setMenuSelected(false)
            ambilDataTiket(draft = false)
        }

        // ➜ BUTTON PESAN TIKET
        binding.buttonPesanTiket.setOnClickListener {
            if (isPendakiVerified) {
                val intent = Intent(
                    requireContext(),
                    PilihTiketActivity::class.java
                )
                startActivity(intent)
            }
        }

        binding.floatingButton.setOnClickListener {
            val intent = Intent(
                requireContext(),
                PilihTiketActivity::class.java
            )
            startActivity(intent)
        }
    }

    private fun perbaruiFloatingButton(adaTiket: Boolean) {
        binding.floatingButton.visibility =
            if (adaTiket) View.VISIBLE else View.GONE
    }

    private fun getMyTiket() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {

                val response = ApiConfig.getApiService(requireContext())
                    .getMyTiket()

                Log.d("MY_TIKET_API", "HTTP Code: ${response.code()}")

                if (response.isSuccessful) {

                    val body = response.body()

                    Log.d(
                        "MY_TIKET_API",
                        "Success: ${body?.success}"
                    )

                    Log.d(
                        "MY_TIKET_API",
                        "Message: ${body?.message}"
                    )

                    Log.d(
                        "MY_TIKET_API",
                        "Jumlah booking: ${body?.data?.size ?: 0}"
                    )

                    body?.data?.forEach { booking ->

                        Log.d(
                            "MY_TIKET_API",
                            """
                        Booking ID: ${booking.id}
                        Tanggal Masuk: ${booking.tanggal_masuk}
                        Tanggal Keluar: ${booking.tanggal_keluar}
                        Gate Masuk: ${booking.gate_masuk.nama}
                        Gate Keluar: ${booking.gate_keluar.nama}
                        Status Booking: ${booking.status_booking}
                        Status Pembayaran: ${booking.status_pembayaran}
                        Total Pembayaran: ${booking.total_pembayaran}
                        Jumlah Pendaki: ${booking.pendakis.size}
                        """.trimIndent()
                        )
                    }

                } else {

                    Log.e(
                        "MY_TIKET_API",
                        "HTTP Error: ${response.code()}"
                    )

                    Log.e(
                        "MY_TIKET_API",
                        "Error Body: ${response.errorBody()?.string()}"
                    )
                }

            } catch (e: Exception) {

                Log.e(
                    "MY_TIKET_API",
                    "Exception: ${e.message}",
                    e
                )
            }
        }
    }

    private fun ambilDataTiket(draft: Boolean = true) {

        // Sembunyikan FAB selama data submenu sedang diperbarui.
        binding.floatingButton.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val response = ApiConfig.getApiService(requireContext())
                    .getMyTiket()

                Log.d("MY_TIKET_FRAGMENT", "HTTP Code: ${response.code()}")

                if (response.isSuccessful) {

                    val body = response.body()

                    Log.d(
                        "MY_TIKET_FRAGMENT",
                        "Success: ${body?.success}"
                    )

                    if (body?.success == true) {

                        semuaBooking = body.data ?: emptyList()

                        // Periksa semua booking, bukan hanya tab yang aktif
                        //PerbaruiFloatingButton()

                        Log.d(
                            "MY_TIKET_FRAGMENT",
                            "Total booking: ${semuaBooking.size}"
                        )

                        val tiketDraft = semuaBooking.filter { booking ->
                            if (draft) {
                                isDraftBooking(booking)
                            } else {
                                booking.status_booking in listOf(4, 5, 6, 7, 8, 40, 50)
                            }
                        }


                        // FAB hanya muncul jika submenu yang sedang aktif memiliki tiket.
                        perbaruiFloatingButton(tiketDraft.isNotEmpty())


                        Log.d(
                            "MY_TIKET_FRAGMENT",
                            if (draft) {
                                "Tiket draft: ${tiketDraft.size}"
                            } else {
                                "Tiket saya: ${tiketDraft.size}"
                            }
                        )

                        listTiket.clear()
                        listTiket.addAll(tiketDraft)
                        tiketAdapter.notifyDataSetChanged()

                        if (listTiket.isEmpty()) {
                            binding.rvLaporan.visibility = View.GONE
                            binding.layoutBelumAda.visibility = View.VISIBLE
                            binding.buttonPesanTiket.visibility = View.VISIBLE
                        } else {
                            binding.rvLaporan.visibility = View.VISIBLE
                            binding.layoutBelumAda.visibility = View.GONE
                            binding.buttonPesanTiket.visibility = View.GONE
                        }

                    } else {

                        Log.e(
                            "MY_TIKET_FRAGMENT",
                            "API gagal: ${body?.message}"
                        )
                    }

                } else {

                    Log.e(
                        "MY_TIKET_FRAGMENT",
                        "HTTP Error: ${response.code()}"
                    )
                }

            } catch (e: Exception) {

                Log.e(
                    "MY_TIKET_FRAGMENT",
                    "Exception mengambil tiket",
                    e
                )
            }
        }
    }

    private fun setMenuSelected(isLeftSelected: Boolean) {
        if (isLeftSelected) {
            // Draft aktif
            binding.tvMenuLeft.setTextColor(resources.getColor(com.dicoding.gunungkerinci.R.color.primary))
            binding.tvMenuRight.setTextColor(resources.getColor(com.dicoding.gunungkerinci.R.color.darkgrey))

            moveIndicatorTo(binding.tvMenuLeft)
        } else {
            // Tiket Saya aktif
            binding.tvMenuRight.setTextColor(resources.getColor(com.dicoding.gunungkerinci.R.color.primary))
            binding.tvMenuLeft.setTextColor(resources.getColor(com.dicoding.gunungkerinci.R.color.darkgrey))

            moveIndicatorTo(binding.tvMenuRight)
        }
    }

    private fun moveIndicatorTo(targetView: View) {
        targetView.post {
            val params = binding.viewIndicator.layoutParams
            params.width = targetView.width
            binding.viewIndicator.layoutParams = params

            binding.viewIndicator.animate()
                .x(targetView.x)
                .setDuration(150)
                .start()
        }
    }

    private fun isDraftBooking(booking: BookingDetailData): Boolean {
        val statusPembayaran = booking.pembayaran
            ?.lastOrNull()
            ?.status
            ?.lowercase()

        return (
                booking.status_pembayaran == 0 &&
                        booking.pembayaran.isNullOrEmpty()
                ) || statusPembayaran == "pending" ||
                statusPembayaran == "failed"
    }


    private fun isDraftPaymentExpired(
        booking: BookingDetailData
    ): Boolean {

        // Hanya berlaku untuk booking tahap pembayaran.
        if (booking.status_booking != 3) return false

        // Jangan kedaluwarsa jika bukti pembayaran sudah diunggah.
        val buktiPembayaran = booking.pembayaran
            ?.lastOrNull()
            ?.bukti_pembayaran

        if (!buktiPembayaran.isNullOrBlank()) return false

        // Ambil waktu pertama kali menyimpan Draft.
        val draftPaymentAt = booking.draft_payment_at
            ?: return false

        val waktuDraft = try {
            val tanggal = draftPaymentAt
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
            Log.e(
                "DRAFT_TIMER",
                "Gagal membaca waktu Draft: $draftPaymentAt",
                e
            )
            null
        } ?: return false

        val batasWaktu = waktuDraft + (24 * 60 * 60 * 1000L)

        return System.currentTimeMillis() >= batasWaktu
    }


    private fun isDraftRegistrationExpired(
        booking: BookingDetailData
    ): Boolean {

        // Hanya berlaku untuk Draft Data Pendaki.
        if (booking.status_booking !in listOf(1, 2)) return false

        // Ambil waktu terakhir pengguna menyimpan Draft.
        val draftRegistrationAt = booking.draft_registration_at
            ?: return false

        val waktuDraft = try {
            val tanggal = draftRegistrationAt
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
            Log.e(
                "DRAFT_TIMER",
                "Gagal membaca draft_registration_at: $draftRegistrationAt",
                e
            )
            null
        } ?: return false

        val batasWaktu = waktuDraft + (24 * 60 * 60 * 1000L)

        return System.currentTimeMillis() >= batasWaktu
    }


    private fun tampilkanPopupDraftKedaluwarsa(
        booking: BookingDetailData
    ) {
        val dialog = Dialog(requireContext())
        dialog.setContentView(R.layout.popup_tiket)

        dialog.window?.setBackgroundDrawable(
            ColorDrawable(Color.TRANSPARENT)
        )

        val btnBatalkan = dialog.findViewById<Button>(
            R.id.btnBatalDraft
        )

        val btnRebooking = dialog.findViewById<Button>(
            R.id.btnYakinDraft
        )

        // Tombol Batalkan Tiket
        btnBatalkan.setOnClickListener {
            batalkanBookingKedaluwarsa(
                booking = booking,
                dialog = dialog,
                button = btnBatalkan
            )
        }

        // Tombol Rebooking Tiket
        btnRebooking.setOnClickListener {
            dialog.dismiss()

            val intent = Intent(
                requireContext(),
                CekKuotaTiketActivity::class.java
            ).apply {
                putExtra("booking_id", booking.id)
                putExtra("paket_id", booking.gktiket?.id ?: 0)
                putExtra("mode_rebooking", true)
            }

            startActivity(intent)
        }

        dialog.show()

        dialog.window?.setLayout(
            (360 * resources.displayMetrics.density).toInt(),
            WindowManager.LayoutParams.WRAP_CONTENT
        )
    }

    private fun batalkanBookingKedaluwarsa(
        booking: BookingDetailData,
        dialog: Dialog,
        button: Button
    ) {
        viewLifecycleOwner.lifecycleScope.launch {

            button.isEnabled = false

            try {
                Log.d(
                    "CANCEL_BOOKING",
                    "Mulai membatalkan booking: ${booking.id}"
                )

                val response = ApiConfig
                    .getApiService(requireContext())
                    .cancelBooking(booking.id)

                Log.d(
                    "CANCEL_BOOKING",
                    "HTTP Code: ${response.code()}"
                )

                if (response.isSuccessful) {

                    val body = response.body()

                    Log.d(
                        "CANCEL_BOOKING",
                        "Success: ${body?.success}"
                    )

                    Log.d(
                        "CANCEL_BOOKING",
                        "Message: ${body?.message}"
                    )

                    if (body?.success == true) {

                        dialog.dismiss()

                        Toast.makeText(
                            requireContext(),
                            "Booking berhasil dibatalkan",
                            Toast.LENGTH_SHORT
                        ).show()

                        // Perbarui daftar Draft setelah pembatalan.
                        ambilDataTiket(draft = true)

                    } else {

                        button.isEnabled = true

                        Toast.makeText(
                            requireContext(),
                            body?.message ?: "Booking gagal dibatalkan",
                            Toast.LENGTH_SHORT
                        ).show()
                    }

                } else {

                    val errorBody = response.errorBody()?.string()

                    Log.e(
                        "CANCEL_BOOKING",
                        "HTTP Error: ${response.code()}"
                    )

                    Log.e(
                        "CANCEL_BOOKING",
                        "Error Body: $errorBody"
                    )

                    button.isEnabled = true

                    Toast.makeText(
                        requireContext(),
                        "Gagal membatalkan booking (${response.code()})",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (e: Exception) {

                Log.e(
                    "CANCEL_BOOKING",
                    "Exception saat membatalkan booking",
                    e
                )

                button.isEnabled = true

                Toast.makeText(
                    requireContext(),
                    "Terjadi kesalahan: ${e.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun cekStatusPendaki() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val token = requireContext()
                    .getSharedPreferences("auth", 0)
                    .getString("token", null)

                if (token.isNullOrBlank()) {
                    isPendakiVerified = false
                    updateStatusAksesPemesanan()
                    return@launch
                }

                val response = ApiConfig
                    .getApiService(requireContext())
                    .getPendakiIdentity("Bearer $token")

                if (response.isSuccessful && response.body()?.success == true) {
                    val identity = response.body()?.data

                    isPendakiVerified =
                        !identity?.id_bio.isNullOrBlank() &&
                                identity?.status_verifikasi.equals(
                                    "verified",
                                    ignoreCase = true
                                )
                } else {
                    isPendakiVerified = false
                }

                updateStatusAksesPemesanan()

                Log.d(
                    "TIKET_PENDAKI",
                    "Status verifikasi: $isPendakiVerified"
                )

            } catch (e: Exception) {
                isPendakiVerified = false
                updateStatusAksesPemesanan()

                Log.e(
                    "TIKET_PENDAKI",
                    "Gagal mengambil status ID Pendaki",
                    e
                )
            }
        }
    }

    private fun updateStatusAksesPemesanan() {

        // Tombol Pesan Tiket
        binding.buttonPesanTiket.isEnabled = isPendakiVerified

        binding.buttonPesanTiket.alpha =
            if (isPendakiVerified) 1f else 0.5f

        // Floating Button
        binding.floatingButton.visibility =
            if (isPendakiVerified && adaTiketDiMenuAktif) {
                View.VISIBLE
            } else {
                View.GONE
            }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onResume() {
        super.onResume()
        cekStatusPendaki()
    }

}