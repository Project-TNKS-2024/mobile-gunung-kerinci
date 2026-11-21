package com.dicoding.gunungkerinci.Homepage.Cuaca

import androidx.appcompat.app.AppCompatActivity
import android.os.Bundle
import com.dicoding.gunungkerinci.databinding.ActivityCuacaBinding
import androidx.lifecycle.lifecycleScope
import com.dicoding.gunungkerinci.network.ApiConfig
import kotlinx.coroutines.launch
import android.util.Log
import androidx.recyclerview.widget.LinearLayoutManager
import android.widget.Toast
import com.dicoding.gunungkerinci.R
import com.dicoding.gunungkerinci.model.WeatherResponse
import com.dicoding.gunungkerinci.network.WeatherApiConfig
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout


class CuacaActivity : AppCompatActivity() {

    private lateinit var binding: ActivityCuacaBinding

    private var lokasiCuacaUtama = 0

    private var weatherKersik: WeatherResponse? = null

    private var weatherSolok: WeatherResponse? = null
    private lateinit var adapterKersikTuo: WeatherAdapter
    private lateinit var adapterSolokSelatan: WeatherAdapter

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityCuacaBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // SwipeRefreshLayout hanya memulai refresh jika NestedScrollView sedang berada di posisi paling atas.
        binding.swipeRefreshLayout.setOnChildScrollUpCallback { _, _ ->
            binding.nestedScrollView.canScrollVertically(-1)
        }

        setupRecyclerView()

        // BUTTON BACK
        binding.buttonBack.setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        binding.btnRefresh.setOnClickListener {
            lokasiCuacaUtama = if (lokasiCuacaUtama == 0) {
                1
            } else {
                0
            }

            tampilkanCuacaUtamaBerdasarkanPilihan()
        }

        // Tarik halaman ke bawah untuk memperbarui seluruh data cuaca dan gunung.
        binding.swipeRefreshLayout.setOnRefreshListener {
            refreshAllData()
        }

        // Ambil data awal saat halaman cuaca dibuka
        lifecycleScope.launch {
            loadWeatherData()
            loadInfoGunung()
        }
    }

    private fun refreshAllData() {
        lifecycleScope.launch {
            try {
                // Perbarui cuaca kedua gerbang beserta prakiraan hariannya.
                loadWeatherData()

                // Perbarui status gunung dan jumlah pendaki kedua gerbang.
                loadInfoGunung()

            } finally {
                // Pastikan indikator loading berhenti setelah proses selesai.
                binding.swipeRefreshLayout.isRefreshing = false
            }
        }
    }

    private fun setupRecyclerView() {

        adapterKersikTuo = WeatherAdapter()
        adapterSolokSelatan = WeatherAdapter()

        binding.rvKersikTuo.apply {
            layoutManager = LinearLayoutManager(this@CuacaActivity)
            adapter = adapterKersikTuo
            setHasFixedSize(true)
        }

        binding.rvSolokSelatan.apply {
            layoutManager = LinearLayoutManager(this@CuacaActivity)
            adapter = adapterSolokSelatan
            setHasFixedSize(true)
        }
    }

    private suspend fun loadWeatherData() {
        try {
            Log.d("CUACA", "Mulai mengambil data cuaca")

            val weatherService = WeatherApiConfig.getApiService()

            // DATA CUACA KERSIK TUO
            val responseKersik = weatherService.getWeather(
                latitude = -1.7672880610440485,
                longitude = 101.26872718330677,
                current = "temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m",
                hourly = "temperature_2m,precipitation_probability,weather_code,wind_speed_10m",
                daily = "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,wind_speed_10m_max"
            )

            if (responseKersik.isSuccessful) {
                weatherKersik = responseKersik.body()

                if (weatherKersik != null) {
                    Log.d("CUACA", "Data Kersik Tuo berhasil diterima")

                    weatherKersik?.daily?.let {
                        adapterKersikTuo.updateData(it)
                    }

                    tampilkanCuacaUtamaBerdasarkanPilihan()
                }
            } else {
                Log.e("CUACA", "Kersik Tuo gagal: ${responseKersik.code()}")
            }

            // DATA CUACA SOLOK SELATAN
            val responseSolok = weatherService.getWeather(
                latitude = -1.5729001130376974,
                longitude = 101.23692055352313,
                current = "temperature_2m,relative_humidity_2m,apparent_temperature,precipitation,weather_code,wind_speed_10m",
                hourly = "temperature_2m,precipitation_probability,weather_code,wind_speed_10m",
                daily = "weather_code,temperature_2m_max,temperature_2m_min,precipitation_probability_max,precipitation_sum,wind_speed_10m_max"
            )

            if (responseSolok.isSuccessful) {
                weatherSolok = responseSolok.body()

                if (weatherSolok != null) {
                    Log.d("CUACA", "Data Solok Selatan berhasil diterima")

                    weatherSolok?.daily?.let {
                        adapterSolokSelatan.updateData(it)
                    }

                    // Pastikan header mengikuti pilihan lokasi saat ini
                    tampilkanCuacaUtamaBerdasarkanPilihan()
                }
            } else {
                Log.e("CUACA", "Solok Selatan gagal: ${responseSolok.code()}")
            }

        } catch (e: Exception) {
            Log.e("CUACA", "Gagal mengambil data cuaca", e)

            Toast.makeText(
                this@CuacaActivity,
                "Gagal mengambil data cuaca. Periksa koneksi internet.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun tampilkanCuacaUtamaBerdasarkanPilihan() {

        val weather = if (lokasiCuacaUtama == 0) {
            weatherKersik
        } else {
            weatherSolok
        }

        weather?.current?.let { current ->
            tampilkanCuacaUtama(
                current.weatherCode,
                current.temperature
            )
        }
    }

    private fun tampilkanCuacaUtama(
        weatherCode: Int?,
        temperature: Double?
    ) {

        binding.textTemperature.text =
            temperature?.let { "${it.toInt()}°C" } ?: "--°C"

        binding.textWeatherStatus.text =
            getWeatherDescription(weatherCode ?: -1)

        binding.imageWeather.setImageResource(
            getWeatherIcon(weatherCode ?: -1)
        )
    }

    private fun getWeatherDescription(code: Int): String {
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

    private fun getWeatherIcon(code: Int): Int {
        return when (code) {
            0, 1 -> R.drawable.sun
            2, 3 -> R.drawable.cloud
            45, 48 -> R.drawable.cloud
            51, 53, 55 -> R.drawable.rain
            61, 63, 65, 80, 81, 82 -> R.drawable.rain
            95, 96, 99 -> R.drawable.storm_heavy_rain
            else -> R.drawable.cloud
        }
    }


    private suspend fun loadInfoGunung() {
        try {
            Log.d("CUACA", "Mulai mengambil data informasi gunung")

            val response = ApiConfig.getApiService(this@CuacaActivity)
                .getDetailDestinasi(1)

            Log.d("CUACA", "Response code = ${response.code()}")

            if (response.isSuccessful) {
                val destinasi = response.body()?.data

                if (destinasi != null) {
                    // Status gunung
                    binding.textStatusGunung.text =
                        destinasi.status_gunung_label

                    // Data gerbang Kersik Tuo
                    val gateKersik = destinasi.gates
                        .firstOrNull { it.id == 1 }

                    // Data gerbang Solok Selatan
                    val gateSolok = destinasi.gates
                        .firstOrNull { it.id == 2 }

                    // Tampilkan jumlah pendaki dan kapasitas Kersik Tuo
                    binding.textNamaGateA.text =
                        gateKersik?.nama ?: "Kersik Tuo"

                    binding.textPendakiHariIniA.text =
                        (gateKersik?.pendaki_saat_ini ?: 0).toString()

                    binding.textMaxPendakiA.text =
                        (gateKersik?.max_pendaki_hari ?: 0).toString()

                    // Tampilkan jumlah pendaki dan kapasitas Solok Selatan
                    binding.textNamaGateB.text =
                        gateSolok?.nama ?: "Solok Selatan"

                    binding.textPendakiHariIniB.text =
                        (gateSolok?.pendaki_saat_ini ?: 0).toString()

                    binding.textMaxPendakiB.text =
                        (gateSolok?.max_pendaki_hari ?: 0).toString()

                    Log.d("CUACA", "Status gunung: ${destinasi.status_gunung_label}")
                    Log.d("CUACA", "Kersik Tuo: ${gateKersik?.pendaki_saat_ini}/${gateKersik?.max_pendaki_hari}")
                    Log.d("CUACA", "Solok Selatan: ${gateSolok?.pendaki_saat_ini}/${gateSolok?.max_pendaki_hari}")

                } else {
                    Log.e("CUACA", "Data destinasi kosong")

                    Toast.makeText(
                        this@CuacaActivity,
                        "Data informasi gunung tidak tersedia",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } else {
                Log.e("CUACA", "Gagal mengambil informasi gunung: ${response.code()}")

                Toast.makeText(
                    this@CuacaActivity,
                    "Gagal mengambil informasi gunung",
                    Toast.LENGTH_SHORT
                ).show()
            }

        } catch (e: Exception) {
            Log.e("CUACA", "Error mengambil informasi gunung", e)

            Toast.makeText(
                this@CuacaActivity,
                "Terjadi kesalahan saat mengambil informasi gunung",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
