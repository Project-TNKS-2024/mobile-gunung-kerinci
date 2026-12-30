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
import java.util.Locale
import com.dicoding.gunungkerinci.model.WeatherResponse
import com.dicoding.gunungkerinci.network.WeatherApiConfig
import com.dicoding.gunungkerinci.Ticket.Pembayaran.BuktiPembayaranActivity
import android.graphics.Color
import android.widget.TextView
import android.view.Gravity
import androidx.viewpager2.widget.ViewPager2
import com.dicoding.gunungkerinci.model.PendakiIdentityResponse
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

class HomeFragment : Fragment() {

    private lateinit var binding: FragmentHomeBinding

    // 0 = Kersik Tuo, 1 = Solok Selatan
    private var lokasiCuacaHome = 0
    private var weatherKersikHome: WeatherResponse? = null
    private var weatherSolokHome: WeatherResponse? = null

    private var dataGateKersikHome: com.dicoding.gunungkerinci.model.Gate? = null
    private var dataGateSolokHome: com.dicoding.gunungkerinci.model.Gate? = null

    private var statusGunungHome: String = "Tidak diketahui"
    private lateinit var cuacaAdapter: CuacaHomeAdapter
    private var isPendakiVerified = false
    private var viewTiketAktif: View? = null


    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        binding = FragmentHomeBinding.inflate(inflater, container, false)

        // Sembunyikan badge notifikasi saat pertama kali Home dibuka
        binding.tandaNotif.visibility = View.GONE

        setupCuacaViewPager()

        setupMenu()

        cekStatusPendaki()

        getNamaPengguna()
        getDestinasi()

        viewLifecycleOwner.lifecycleScope.launch {
            getTiketAktif()
        }

        // Ambil data awal cuaca dan informasi gunung
        loadCuacaHome()

        // Swipe ke bawah untuk memperbarui data dan mengganti jalur
        binding.swipeRefreshHome.setOnRefreshListener {
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    // Refresh cuaca dan informasi gunung
                    refreshCuacaHome()

                    // Refresh data tiket dari Laravel
                    getTiketAktif()

                    Log.d(
                        "HOME_REFRESH",
                        "Refresh Home berhasil diselesaikan"
                    )

                } catch (e: Exception) {
                    Log.e(
                        "HOME_REFRESH",
                        "Gagal melakukan refresh Home",
                        e
                    )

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
        cekStatusPendaki()
        cekNotifikasiBelumDibaca()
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
                                ApiConfig.getImageUrl(
                                    destinasi.gambar_destinasi[0].src
                                )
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

    private suspend fun getTiketAktif() {
        try {
            Log.d("HOME_TIKET", "Mulai mengambil data tiket Home")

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
                return
            }

            val body = response.body()

            if (body?.success != true) {
                Log.e(
                    "HOME_TIKET",
                    "API gagal: ${body?.message}"
                )
                return
            }

            val semuaBooking = body.data ?: emptyList()

            Log.d(
                "HOME_TIKET",
                "Jumlah booking diterima: ${semuaBooking.size}"
            )

            val tiketAktif = semuaBooking.firstOrNull { booking ->
                booking.status_booking == 6
            }

            if (tiketAktif != null) {
                Log.d(
                    "HOME_TIKET",
                    "Tiket aktif ditemukan: ${tiketAktif.id}, status: ${tiketAktif.status_booking}"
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
        }
    }

    private fun tampilkanTiketAktif(
        booking: BookingDetailData
    ) {
        // Sembunyikan tombol Pesan Tiket jika ada tiket aktif
        binding.buttonPesanTiket.visibility = View.GONE

        binding.layoutBelumAda.visibility = View.VISIBLE

        // Hapus kartu tiket sebelumnya jika ada
        viewTiketAktif?.let {
            binding.layoutBelumAda.removeView(it)
        }

        // Sembunyikan ilustrasi dan teks bawaan, tetapi jangan menghapusnya dari layout.
        for (i in 0 until binding.layoutBelumAda.childCount) {
            binding.layoutBelumAda.getChildAt(i).visibility = View.GONE
        }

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

        // Simpan referensi kartu untuk proses refresh berikutnya
        viewTiketAktif = view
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

        binding.layoutBelumAda.visibility = View.VISIBLE

        // Hapus kartu tiket aktif yang sebelumnya ditampilkan
        viewTiketAktif?.let {
            binding.layoutBelumAda.removeView(it)
        }

        viewTiketAktif = null

        // Tampilkan kembali ilustrasi dan tulisan bawaan XML
        for (i in 0 until binding.layoutBelumAda.childCount) {
            binding.layoutBelumAda.getChildAt(i).visibility = View.VISIBLE
        }

        // Kembalikan background bawaan
        binding.layoutBelumAda.setBackgroundResource(
            R.drawable.border_ticket
        )

        // Tampilkan kembali tombol Pesan Tiket
        binding.buttonPesanTiket.visibility = View.VISIBLE
    }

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
            if (isPendakiVerified) {
                startActivity(Intent(requireContext(), PilihTiketActivity::class.java))
            } else {
                binding.cardPerhatian.visibility = View.VISIBLE
            }
        }

        binding.buttonNotif.setOnClickListener {
            startActivity(Intent(requireContext(), PemberitahuanActivity::class.java))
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

                    statusGunungHome = destinasi.status_gunung_label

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

    private fun tampilkanCuacaHome() {

        val currentKersik = weatherKersikHome?.current
        val currentSolok = weatherSolokHome?.current

        val itemKersik = CuacaHomeItem(
            lokasi = "Kersik Tuo",
            suhu = currentKersik?.temperature?.let {
                "${it.toInt()}°C"
            } ?: "--°C",
            keteranganCuaca = getWeatherDescriptionHome(
                currentKersik?.weatherCode ?: -1
            ),
            jumlahPendaki = (
                    dataGateKersikHome?.pendaki_saat_ini ?: 0
                    ).toString(),
            kapasitasPendaki = (
                    dataGateKersikHome?.max_pendaki_hari ?: 0
                    ).toString(),
            statusGunung = statusGunungHome
        )

        val itemSolok = CuacaHomeItem(
            lokasi = "Solok Selatan",
            suhu = currentSolok?.temperature?.let {
                "${it.toInt()}°C"
            } ?: "--°C",
            keteranganCuaca = getWeatherDescriptionHome(
                currentSolok?.weatherCode ?: -1
            ),
            jumlahPendaki = (
                    dataGateSolokHome?.pendaki_saat_ini ?: 0
                    ).toString(),
            kapasitasPendaki = (
                    dataGateSolokHome?.max_pendaki_hari ?: 0
                    ).toString(),
            statusGunung = statusGunungHome
        )

        val daftarCuaca = listOf(
            itemKersik,
            itemSolok
        )

        cuacaAdapter.updateData(daftarCuaca)

        // Kembalikan ke posisi yang sebelumnya dipilih.
        // Saat pertama kali dibuka, posisi default adalah Kersik Tuo.
        binding.viewPagerCuaca.setCurrentItem(
            lokasiCuacaHome,
            false
        )

        updateIndicatorCuaca(lokasiCuacaHome)

        Log.d(
            "HOME_CUACA",
            "Card cuaca diperbarui. Lokasi aktif: $lokasiCuacaHome"
        )
    }


    private suspend fun refreshCuacaHome() {

        Log.d("HOME_CUACA", "Memulai refresh card Home")

        // Ambil ulang data cuaca kedua lokasi
        ambilDataCuacaHome()

        // Ambil ulang status gunung dan data kedua gerbang
        ambilInfoGunungHome()

        // Perbarui data kedua card tanpa mengganti lokasi aktif
        tampilkanCuacaHome()

        Log.d(
            "HOME_CUACA",
            "Refresh selesai. Lokasi aktif: $lokasiCuacaHome"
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

    private fun setupCuacaViewPager() {

        binding.viewPagerCuaca.apply {
            orientation = ViewPager2.ORIENTATION_HORIZONTAL
            offscreenPageLimit = 2
            isUserInputEnabled = true
            getChildAt(0).overScrollMode = View.OVER_SCROLL_NEVER
        }

        cuacaAdapter = CuacaHomeAdapter(emptyList()) {
            startActivity(
                Intent(requireContext(), CuacaActivity::class.java)
            )
        }

        binding.viewPagerCuaca.adapter = cuacaAdapter

        binding.viewPagerCuaca.registerOnPageChangeCallback(
            object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    lokasiCuacaHome = position
                    updateIndicatorCuaca(position)
                }
            }
        )

        updateIndicatorCuaca(0)
    }

    private fun updateIndicatorCuaca(positionAktif: Int) {

        binding.indicatorCuaca.removeAllViews()

        repeat(2) { index ->

            val dot = TextView(requireContext()).apply {
                text = "●"
                textSize = 9f
                gravity = Gravity.CENTER

                setTextColor(
                    if (index == positionAktif) {
                        resources.getColor(R.color.primary, null)
                    } else {
                        Color.LTGRAY
                    }
                )

                val params = ViewGroup.MarginLayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )

                params.marginStart = 4
                params.marginEnd = 4

                layoutParams = params
            }

            binding.indicatorCuaca.addView(dot)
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
                    updateStatusTombolTiket()
                    return@launch
                }

                val response = ApiConfig
                    .getApiService(requireContext())
                    .getPendakiIdentity("Bearer $token")

                if (response.isSuccessful && response.body()?.success == true) {
                    val identity = response.body()?.data

                    isPendakiVerified =
                        !identity?.id_bio.isNullOrBlank() &&
                                identity?.status_verifikasi.equals("verified", ignoreCase = true)

                } else {
                    isPendakiVerified = false
                }

                updateStatusTombolTiket()

                Log.d(
                    "HOME_PENDAKI",
                    "Status verifikasi: $isPendakiVerified"
                )

            } catch (e: Exception) {
                isPendakiVerified = false
                updateStatusTombolTiket()

                Log.e(
                    "HOME_PENDAKI",
                    "Gagal mengambil status ID Pendaki",
                    e
                )
            }
        }
    }

    private fun updateStatusTombolTiket() {
        binding.cardPerhatian.visibility =
            if (isPendakiVerified) View.GONE else View.VISIBLE

        binding.buttonPesanTiket.isEnabled = isPendakiVerified

        binding.buttonPesanTiket.alpha =
            if (isPendakiVerified) 1f else 0.5f
    }

    private fun cekNotifikasiBelumDibaca() {
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                val response = ApiConfig
                    .getApiService(requireContext())
                    .getUnreadNotifikasiCount()

                if (response.isSuccessful &&
                    response.body()?.success == true
                ) {
                    val jumlahBelumDibaca =
                        response.body()?.data?.unread_count ?: 0

                    binding.tandaNotif.visibility =
                        if (jumlahBelumDibaca > 0) {
                            View.VISIBLE
                        } else {
                            View.GONE
                        }

                    Log.d(
                        "HOME_NOTIF",
                        "Jumlah notifikasi belum dibaca: $jumlahBelumDibaca"
                    )
                } else {
                    Log.e(
                        "HOME_NOTIF",
                        "Gagal mengambil jumlah notifikasi: ${response.message()}"
                    )
                }

            } catch (e: Exception) {
                Log.e(
                    "HOME_NOTIF",
                    "Kesalahan mengambil jumlah notifikasi",
                    e
                )
            }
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