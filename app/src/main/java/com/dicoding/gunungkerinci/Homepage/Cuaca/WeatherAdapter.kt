
package com.dicoding.gunungkerinci.Homepage.Cuaca

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.dicoding.gunungkerinci.R
import com.dicoding.gunungkerinci.model.DailyWeather
import java.text.SimpleDateFormat
import java.util.Locale

class WeatherAdapter(
    private var dailyWeather: DailyWeather? = null
) : RecyclerView.Adapter<WeatherAdapter.WeatherViewHolder>() {

    private val dateInputFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

    private val dateOutputFormat =
        SimpleDateFormat("EEEE, dd MMMM yyyy", Locale("id", "ID"))

    inner class WeatherViewHolder(itemView: View) :
        RecyclerView.ViewHolder(itemView) {

        val imgCuaca: ImageView =
            itemView.findViewById(R.id.imgCuaca)

        val txtTanggal: TextView =
            itemView.findViewById(R.id.txtTanggal)

        val txtStatus: TextView =
            itemView.findViewById(R.id.txtStatus)

        val txtSuhu: TextView =
            itemView.findViewById(R.id.txtSuhu)
    }

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int
    ): WeatherViewHolder {

        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_cuaca, parent, false)

        return WeatherViewHolder(view)
    }

    override fun onBindViewHolder(
        holder: WeatherViewHolder,
        position: Int
    ) {
        val weather = dailyWeather ?: return

        val tanggal = weather.time?.getOrNull(position) ?: "-"
        val kodeCuaca = weather.weatherCode?.getOrNull(position) ?: -1
        val suhuMin = weather.temperatureMin?.getOrNull(position)
        val suhuMax = weather.temperatureMax?.getOrNull(position)

        holder.txtTanggal.text = formatTanggal(tanggal)

        holder.txtStatus.text = getWeatherDescription(kodeCuaca)

        holder.txtSuhu.text = if (suhuMin != null && suhuMax != null) {
            "${suhuMin.toInt()}°/${suhuMax.toInt()}°"
        } else {
            "--°/--°"
        }

        holder.imgCuaca.setImageResource(getWeatherIcon(kodeCuaca))
    }

    override fun getItemCount(): Int {
        return dailyWeather?.time?.size ?: 0
    }

    fun updateData(newData: DailyWeather) {
        dailyWeather = newData
        notifyDataSetChanged()
    }

    private fun formatTanggal(tanggal: String): String {
        return try {
            val date = dateInputFormat.parse(tanggal)
            date?.let { dateOutputFormat.format(it) } ?: tanggal
        } catch (e: Exception) {
            tanggal
        }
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
            71, 73, 75 -> "Salju"
            80 -> "Hujan Lokal Ringan"
            81 -> "Hujan Lokal Sedang"
            82 -> "Hujan Lokal Lebat"
            95 -> "Hujan Petir"
            96, 99 -> "Hujan Petir dan Es"
            else -> "Tidak diketahui"
        }
    }

    private fun getWeatherIcon(code: Int): Int {
        return when (code) {
            0, 1 -> R.drawable.sun
            2, 3 -> R.drawable.rain_cloud
            45, 48 -> R.drawable.cloud
            51, 53, 55,
            61, 63, 65, 80, 81, 82 -> R.drawable.rain
            71, 73, 75 -> R.drawable.cloud
            95, 96, 99 -> R.drawable.storm_heavy_rain
            else -> R.drawable.cloud
        }
    }
}
