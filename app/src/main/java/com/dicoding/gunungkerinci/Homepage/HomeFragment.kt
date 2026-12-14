package com.dicoding.gunungkerinci.Homepage

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.Fragment
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import com.dicoding.gunungkerinci.Homepage.Panduan.PanduanActivity
import com.dicoding.gunungkerinci.Homepage.Pemberitahuan.PemberitahuanActivity
import com.dicoding.gunungkerinci.Homepage.Sop.SopActivity
import com.dicoding.gunungkerinci.Homepage.Wisata.WisataActivity
import com.dicoding.gunungkerinci.Ticket.PilihTiketActivity
import com.dicoding.gunungkerinci.databinding.FragmentHomeBinding
import android.util.Log
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import com.dicoding.gunungkerinci.network.ApiConfig
import android.os.Build
import android.text.Html
import com.dicoding.gunungkerinci.Homepage.Cuaca.CuacaActivity
import com.dicoding.gunungkerinci.R
import com.dicoding.gunungkerinci.model.BookingDetailData
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.dicoding.gunungkerinci.model.WeatherResponse
import com.dicoding.gunungkerinci.network.WeatherApiConfig
import com.dicoding.gunungkerinci.Ticket.Pembayaran.BuktiPembayaranActivity

class HomeFragment : Fragment() {

    private lateinit var binding: FragmentHomeBinding

    // 0 = Kersik Tuo, 1 = Solok Selatan
    private var lokasiCuacaHome = 0
    private var weatherKersikHome: WeatherResponse? = null
    private var weatherSolokHome: WeatherResponse? = null

    private var dataGateKersikHome: com.dicoding.gunungkerinci.model.Gate? = null
    private var dataGateSolokHome: com.dicoding.gunungkerinci.model.Gate? = null

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = FragmentHomeBinding.inflate(inflater, container, false)

        setupMenu()
        getNamaPengguna()
        getDestinasi()
        getTiketAktif()

        // Ambil data awal cuaca dan informasi gunung
        loadCuacaHome()

        // Swipe ke bawah untuk memperbarui data dan mengganti jalur
        binding.swipeRefreshHome.setOnRefreshListener {
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    refreshCuacaHome()
                } finally {
                    binding.swipeRefreshHome.isRefreshing = false
                }
            }
        }
        return binding.root
    }

    override fun onResume() {
        super.onResume()
        getNamaPengguna()
    }

    private fun getNamaPengguna() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val response = ApiConfig
                    .getApiService(requireContext())
                    .getProfile(
                        "Bearer " + (
                                requireContext()
                                    .getSharedPreferences("auth", 0)
                                    .getString("token", null) ?: return@launch
                                )
                    )

                if (response.isSuccessful) {
                    val namaDepan = response.body()
                        ?.data
                        ?.first_name
                        ?.trim()
                        .orEmpty()

                    binding.User.text = namaDepan.ifBlank {
                        "Pengguna"
                    }
                }
            } catch (e: Exception) {
                Log.e(
                    "HOME_PROFILE",
                    "Gagal mengambil nama pengguna",
                    e
                )
            }
        }
    }

    private fun getDestinasi() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val response = ApiConfig.getApiService(requireContext())
                    .getDestinasi()
                if (response.isSuccessful) {

                    val result = response.body()

                    val listWisata = mutableListOf<WisataItem>()

                    result?.data?.forEach { destinasi ->

                        val imageUrl =
                            if (destinasi.gambar_destinasi.isNotEmpty()) {
                                "https://eticket-tnks.fst.unja.ac.id/${destinasi.gambar_destinasi[0].src}"
                            } else {
                                ""
                            }

                        val plainText =
                            htmlToText(destinasi.detail)

                        val shortDesc =
                            if (plainText.length > 80)
                                plainText.substring(0, 80) + "..."
                            else
                                plainText

                        listWisata.add(
                            WisataItem(
                                id = destinasi.id,
                                title = destinasi.nama,
                                shortDesc = shortDesc,
                                longDesc = plainText,
                                imageUrl = imageUrl
                            )
                        )
                    }

                    val adapter = WisataAdapter(listWisata)

                    binding.recyclerViewWisata.layoutManager =
                        LinearLayoutManager(
                            requireContext(),
                            LinearLayoutManager.HORIZONTAL,
                            false
                        )

                    binding.recyclerViewWisata.adapter = adapter
                }
            } catch (e: Exception) {
                Log.d("DESTINASI_API", e.message.toString())
            }
        }
    }

    private fun getTiketAktif() {

        viewLifecycleOwner.lifecycleScope.launch {

            try {

                val response = ApiConfig
                    .getApiService(requireContext())
                    .getMyTiket()

                Log.d(
                    "HOME_TIKET",
                    "HTTP Code: ${response.code()}"
                )

                if (!response.isSuccessful) {

                    Log.e(
                        "HOME_TIKET",
                        "HTTP Error: ${response.code()}"
                    )

                    tampilkanTidakAdaTiket()
                    return@launch
                }

                val body = response.body()

                if (body?.success != true) {

                    Log.e(
                        "HOME_TIKET",
                        "API gagal: ${body?.message}"
                    )

                    tampilkanTidakAdaTiket()
                    return@launch
                }

                val semuaBooking = body.data ?: emptyList()

                /*val hariIni = SimpleDateFormat(
                    "yyyy-MM-dd",
                    Locale.getDefault()
                ).format(Date())

                val tiketAktif = semuaBooking.firstOrNull { booking ->

                    val statusPembayaran = booking.pembayaran
                        ?.lastOrNull()
                        ?.status
                        ?.equals("success", ignoreCase = true) == true

                    val tanggalAktif =
                        hariIni >= booking.tanggal_masuk &&
                                hariIni <= booking.tanggal_keluar

                    statusPembayaran && tanggalAktif
                }*/

                val tiketAktif = semuaBooking.firstOrNull { booking ->
                    booking.status_booking == 6
                }

                if (tiketAktif != null) {

                    Log.d(
                        "HOME_TIKET",
                        "Tiket aktif ditemukan: ${tiketAktif.id}"
                    )

                    tampilkanTiketAktif(tiketAktif)

                } else {

                    Log.d(
                        "HOME_TIKET",
                        "Tidak ada tiket aktif"
                    )

                    tampilkanTidakAdaTiket()
                }

            } catch (e: Exception) {

                Log.e(
                    "HOME_TIKET",
                    "Exception mengambil tiket aktif",
                    e
                )

                tampilkanTidakAdaTiket()
            }
        }
    }

    private fun tampilkanTiketAktif(
        booking: BookingDetailData
    ) {

        binding.layoutBelumAda.removeAllViews()
        binding.layoutBelumAda.background = null

        val view = layoutInflater.inflate(
            R.layout.item_tiketnow,
            binding.layoutBelumAda,
            false
        )

        val textPembelian =
            view.findViewById<android.widget.TextView>(R.id.textPembelian)

        val dateBeli =
            view.findViewById<android.widget.TextView>(R.id.dateBeli)

        val dateMasuk =
            view.findViewById<android.widget.TextView>(R.id.dateMasuk)

        val dateKeluar =
            view.findViewById<android.widget.TextView>(R.id.dateKeluar)

        val jumlahPendaki =
            view.findViewById<android.widget.TextView>(R.id.jmlhPendaki)

        val total =
            view.findViewById<android.widget.TextView>(R.id.Total)

        // Mengisi informasi tiket
        textPembelian.text = "Pembelian"

        dateBeli.text =
            formatTanggal(booking.tanggal_masuk)

        dateMasuk.text =
            formatTanggal(booking.tanggal_masuk)

        dateKeluar.text =
            formatTanggal(booking.tanggal_keluar)

        jumlahPendaki.text =
            booking.pendakis.size.toString()

        total.text =
            formatRupiah(booking.total_pembayaran)

        // Navigasi ketika kartu tiket aktif diklik
        view.setOnClickListener {

            val intent = Intent(
                requireContext(),
                BuktiPembayaranActivity::class.java
            )

            intent.putExtra("booking_id", booking.id)

            Log.d(
                "HOME_TIKET_CLICK",
                """
            Kartu tiket aktif diklik
            Booking ID: ${booking.id}
            Status Booking: ${booking.status_booking}
            Tujuan: BuktiPembayaranActivity
            """.trimIndent()
            )

            startActivity(intent)
        }

        // Menambahkan kartu ke layout Home
        binding.layoutBelumAda.addView(view)
    }


    private fun formatTanggal(
        tanggal: String?
    ): String {

        if (tanggal.isNullOrBlank()) {
            return "-"
        }

        return try {

            val inputFormat =
                SimpleDateFormat(
                    "yyyy-MM-dd",
                    Locale.getDefault()
                )

            val outputFormat =
                SimpleDateFormat(
                    "dd MMMM yyyy",
                    Locale("id", "ID")
                )

            val date =
                inputFormat.parse(tanggal)

            outputFormat.format(date!!)

        } catch (e: Exception) {

            tanggal
        }
    }

    private fun formatRupiah(
        nominal: Int
    ): String {

        return java.text.NumberFormat
            .getNumberInstance(Locale("id", "ID"))
            .format(nominal)
    }

    private fun tampilkanTidakAdaTiket() {

        binding.layoutBelumAda.removeAllViews()

        binding.layoutBelumAda.background =
            resources.getDrawable(
                R.drawable.border_ticket,
                null
            )

        val imageView = android.widget.ImageView(requireContext())

        imageView.layoutParams =
            android.widget.LinearLayout.LayoutParams(
                150,
                120
            )

        imageView.setImageResource(
            R.drawable.not_ticket
        )

        val textView =
            android.widget.TextView(requireContext())

        textView.text =
            "Anda belum memiliki tiket aktif"

        textView.setTextColor(
            resources.getColor(
                R.color.grey,
                null
            )
        )

        textView.textSize = 14f
        textView.textAlignment =
            android.view.View.TEXT_ALIGNMENT_CENTER

        binding.layoutBelumAda.addView(imageView)
        binding.layoutBelumAda.addView(textView)
    }

    /*
    private fun setupWisataList() {
        val listWisata = listOf(
            WisataItem(
                "Danau Gunung Tujuh",
                "Danau tertinggi di Asia Tenggara, destinasi favorit pendaki.",
                "Danau Gunung Tujuh adalah danau vulkanik di ketinggian 1.950 mdpl yang dikelilingi tujuh puncak gunung. Panorama alamnya sangat indah dan menjadi favorit pendaki dari berbagai daerah.",
                R.drawable.splash4
            ),
            WisataItem(
                "Gunung Kerinci",
                "Gunung Kerinci adalah gunung berapi tertinggi di Indonesia",
                "Gunung Kerinci adalah gunung berapi tertinggi di Indonesia dengan ketinggian 3.805 meter di atas permukaan laut. Terletak di Provinsi Jambi, gunung ini menjadi bagian dari Taman Nasional Kerinci Seblat.",
                R.drawable.splash1
            )
        )

        val adapter = WisataAdapter(listWisata)

        binding.recyclerViewWisata.layoutManager =
            LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)

        binding.recyclerViewWisata.adapter = adapter
    } */

    private fun setupMenu() {
        binding.cardSOP.setOnClickListener {
            startActivity(Intent(requireContext(), SopActivity::class.java))
        }

        binding.cardPanduan.setOnClickListener {
            startActivity(Intent(requireContext(), PanduanActivity::class.java))
        }

        binding.textViewSelengkapnya.setOnClickListener {
            startActivity(Intent(requireContext(), WisataActivity::class.java))
        }

        // 👉 BUTTON PESAN TIKET
        binding.buttonPesanTiket.setOnClickListener {
            startActivity(Intent(requireContext(), PilihTiketActivity::class.java))
        }

        binding.buttonNotif.setOnClickListener {
            startActivity(Intent(requireContext(), PemberitahuanActivity::class.java))
        }

        binding.cardCuaca.setOnClickListener {
            startActivity(Intent(requireContext(), CuacaActivity::class.java))
        }

    }

    private fun loadCuacaHome() {
        viewLifecycleOwner.lifecycleScope.launch {
            ambilDataCuacaHome()
            ambilInfoGunungHome()
            tampilkanCuacaHome()
        }
    }

    private suspend fun ambilDataCuacaHome() {
        try {
            Log.d("HOME_CUACA", "Mulai mengambil data cuaca Home")

            val weatherService = WeatherApiConfig.getApiService()

            // CUACA KERSIK TUO
            val responseKersik = weatherService.getWeather(
                latitude = -1.7672880610440485,
                longitude = 101.26872718330677,
                current = "temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m",
                hourly = "temperature_2m,precipitation_probability,weather_code,wind_speed_10m",
                daily = "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,wind_speed_10m_max"
            )

            if (responseKersik.isSuccessful) {
                weatherKersikHome = responseKersik.body()

                Log.d(
                    "HOME_CUACA",
                    "Cuaca Kersik Tuo berhasil: ${responseKersik.code()}"
                )
            } else {
                Log.e(
                    "HOME_CUACA",
                    "Cuaca Kersik Tuo gagal: ${responseKersik.code()}"
                )
            }

            // CUACA SOLOK SELATAN
            val responseSolok = weatherService.getWeather(
                latitude = -1.5729001130376974,
                longitude = 101.23692055352313,
                current = "temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m",
                hourly = "temperature_2m,precipitation_probability,weather_code,wind_speed_10m",
                daily = "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,wind_speed_10m_max"
            )

            if (responseSolok.isSuccessful) {
                weatherSolokHome = responseSolok.body()

                Log.d(
                    "HOME_CUACA",
                    "Cuaca Solok Selatan berhasil: ${responseSolok.code()}"
                )
            } else {
                Log.e(
                    "HOME_CUACA",
                    "Cuaca Solok Selatan gagal: ${responseSolok.code()}"
                )
            }

        } catch (e: Exception) {
            Log.e(
                "HOME_CUACA",
                "Gagal mengambil data cuaca Home",
                e
            )
        }
    }

    private suspend fun ambilInfoGunungHome() {
        try {
            Log.d("HOME_CUACA", "Mulai mengambil informasi gunung")

            val response = ApiConfig
                .getApiService(requireContext())
                .getDetailDestinasi(1)

            Log.d(
                "HOME_CUACA",
                "Response informasi gunung: ${response.code()}"
            )

            if (response.isSuccessful) {
                val destinasi = response.body()?.data

                if (destinasi != null) {

                    // Status gunung dari API
                    binding.statusGunung.text =
                        destinasi.status_gunung_label

                    Log.d(
                        "HOME_CUACA",
                        "Status gunung: ${destinasi.status_gunung_label}"
                    )

                    // Data kedua gerbang
                    val gateKersik = destinasi.gates
                        .firstOrNull { it.id == 1 }

                    val gateSolok = destinasi.gates
                        .firstOrNull { it.id == 2 }

                    Log.d(
                        "HOME_CUACA",
                        "Kersik Tuo: ${gateKersik?.pendaki_saat_ini}/${gateKersik?.max_pendaki_hari}"
                    )

                    Log.d(
                        "HOME_CUACA",
                        "Solok Selatan: ${gateSolok?.pendaki_saat_ini}/${gateSolok?.max_pendaki_hari}"
                    )

                    // Simpan data kedua gerbang untuk ditampilkan bergantian
                    dataGateKersikHome = gateKersik
                    dataGateSolokHome = gateSolok

                    tampilkanJumlahPendakiHome()
                } else {
                    Log.e("HOME_CUACA", "Data destinasi kosong")
                }
            } else {
                Log.e(
                    "HOME_CUACA",
                    "Gagal mengambil informasi gunung: ${response.code()}"
                )
            }

        } catch (e: Exception) {
            Log.e(
                "HOME_CUACA",
                "Error mengambil informasi gunung",
                e
            )
        }
    }

    private fun tampilkanJumlahPendakiHome() {

        val gate = if (lokasiCuacaHome == 0) {
            dataGateKersikHome
        } else {
            dataGateSolokHome
        }

        binding.pendakiNow.text =
            (gate?.pendaki_saat_ini ?: 0).toString()

        binding.JmlpendakiNow.text =
            (gate?.max_pendaki_hari ?: 0).toString()
    }


    private fun tampilkanCuacaHome() {

        // Ambil data cuaca sesuai lokasi yang sedang dipilih
        val weather = if (lokasiCuacaHome == 0) {
            weatherKersikHome
        } else {
            weatherSolokHome
        }

        val current = weather?.current

        if (current == null) {
            Log.e("HOME_CUACA", "Data cuaca lokasi terpilih kosong")
            return
        }

        val weatherCode = current.weatherCode ?: -1

        // Perbarui suhu
        binding.suhu.text = current.temperature?.let {
            "${it.toInt()}°C"
        } ?: "--°C"

        // Perbarui keterangan cuaca
        binding.ketSuhu.text = getWeatherDescriptionHome(weatherCode)

        // Perbarui nama lokasi
        binding.ketKota.text = if (lokasiCuacaHome == 0) {
            "Kersik Tuo"
        } else {
            "Solok Selatan"
        }

        // Perbarui jumlah pendaki dan kapasitas
        tampilkanJumlahPendakiHome()

        Log.d(
            "HOME_CUACA",
            "Tampilan diperbarui: ${binding.ketKota.text}, " +
                    "${binding.suhu.text}, ${binding.ketSuhu.text}"
        )
    }



    private suspend fun refreshCuacaHome() {

        Log.d("HOME_CUACA", "Memulai refresh card Home")

        // Ambil ulang data cuaca kedua lokasi
        ambilDataCuacaHome()

        // Ambil ulang status gunung dan data gerbang
        ambilInfoGunungHome()

        // Ganti lokasi yang ditampilkan
        lokasiCuacaHome = if (lokasiCuacaHome == 0) {
            1
        } else {
            0
        }

        // WAJIB: Perbarui seluruh tampilan card
        tampilkanCuacaHome()

        Log.d(
            "HOME_CUACA",
            "Refresh selesai. Lokasi sekarang: ${binding.ketKota.text}"
        )
    }


    private fun getWeatherDescriptionHome(code: Int): String {
        return when (code) {
            0 -> "Cerah"
            1 -> "Cerah Berawan"
            2 -> "Berawan Sebagian"
            3 -> "Berawan Tebal"
            45, 48 -> "Kabut"
            51 -> "Gerimis Ringan"
            53 -> "Gerimis Sedang"
            55 -> "Gerimis Lebat"
            61 -> "Hujan Ringan"
            63 -> "Hujan Sedang"
            65 -> "Hujan Lebat"
            80 -> "Hujan Lokal Ringan"
            81 -> "Hujan Lokal Sedang"
            82 -> "Hujan Lokal Lebat"
            95, 96, 99 -> "Hujan Petir"
            else -> "Tidak diketahui"
        }
    }

    private fun htmlToText(html: String): String {

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            Html.fromHtml(html, Html.FROM_HTML_MODE_COMPACT).toString()
        } else {
            Html.fromHtml(html).toString()
        }

    }
}