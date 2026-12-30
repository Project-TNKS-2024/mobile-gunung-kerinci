
package com.dicoding.gunungkerinci.Homepage.Pemberitahuan

import android.os.Bundle
import android.widget.ImageButton
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.dicoding.gunungkerinci.R
import com.dicoding.gunungkerinci.model.NotifikasiData
import com.dicoding.gunungkerinci.network.ApiConfig
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

class PemberitahuanActivity : AppCompatActivity() {

    private lateinit var adapter: PemberitahuanAdapter
    private val listNotifikasi = mutableListOf<PemberitahuanItem>()

    private val apiService by lazy {
        ApiConfig.getApiService(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_pemberitahuan)

        val rv = findViewById<RecyclerView>(R.id.rvSop)

        adapter = PemberitahuanAdapter(listNotifikasi) { item ->
            tandaiSudahDibaca(item)
        }

        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        findViewById<ImageButton>(R.id.buttonBack).setOnClickListener {
            onBackPressedDispatcher.onBackPressed()
        }

        ambilNotifikasi()
    }

    private fun ambilNotifikasi() {
        lifecycleScope.launch {
            try {
                val response = apiService.getNotifikasi()

                if (response.isSuccessful && response.body()?.success == true) {
                    val data = response.body()?.data.orEmpty()

                    val hasil = data.map { notifikasi ->
                        notifikasi.toPemberitahuanItem()
                    }

                    adapter.updateData(hasil)
                } else {
                    Toast.makeText(
                        this@PemberitahuanActivity,
                        response.body()?.message ?: "Gagal mengambil notifikasi",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (e: Exception) {
                Toast.makeText(
                    this@PemberitahuanActivity,
                    "Terjadi kesalahan: ${e.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun tandaiSudahDibaca(item: PemberitahuanItem) {
        if (!item.isBlue) return

        lifecycleScope.launch {
            try {
                val response = apiService.markNotifikasiAsRead(item.id)

                if (response.isSuccessful && response.body()?.success == true) {
                    item.isBlue = false
                    adapter.notifyDataSetChanged()
                } else {
                    Toast.makeText(
                        this@PemberitahuanActivity,
                        response.body()?.message ?: "Gagal memperbarui notifikasi",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (e: Exception) {
                Toast.makeText(
                    this@PemberitahuanActivity,
                    "Gagal memperbarui notifikasi: ${e.message}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }


    private fun NotifikasiData.toPemberitahuanItem(): PemberitahuanItem {
        return PemberitahuanItem(
            id = id,
            judul = data.title ?: "Pemberitahuan",
            deskripsi = data.body ?: "",
            waktu = formatWaktu(created_at),
            isBlue = read_at == null,
            bookingId = data.booking_id,
            notificationType = data.type,
            reason = data.reason
        )
    }


    private fun formatWaktu(waktu: String?): String {
        if (waktu.isNullOrBlank()) return ""

        val formats = listOf(
            "yyyy-MM-dd'T'HH:mm:ss.SSSSSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
            "yyyy-MM-dd'T'HH:mm:ss'Z'"
        )

        for (pattern in formats) {
            try {
                val inputFormat = SimpleDateFormat(pattern, Locale.US)
                inputFormat.timeZone = TimeZone.getTimeZone("UTC")

                val date = inputFormat.parse(waktu) ?: continue

                val outputFormat = SimpleDateFormat(
                    "dd MMM yyyy, HH:mm",
                    Locale("id", "ID")
                )
                outputFormat.timeZone = TimeZone.getDefault()

                return outputFormat.format(date)
            } catch (_: Exception) {
                // Coba format berikutnya.
            }
        }

        return waktu
    }
}
