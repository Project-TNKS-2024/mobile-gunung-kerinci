package com.dicoding.gunungkerinci.util

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import java.util.concurrent.atomic.AtomicBoolean

// Menyediakan pencarian lokasi dan lokasi terakhir yang masih layak sebagai cadangan.
internal object LokasiProvider {

    // Batas umur lokasi default: 5 menit.
    const val UMUR_MAKS_MS = 5 * 60 * 1000L

    // Batas waktu default menunggu hasil pencarian: 15 detik.
    const val TIMEOUT_MS = 15_000L

    // Periksa apakah penyedia GPS aktif.
    fun gpsAktif(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
    }

    // Pilih catatan lokasi terbaru dari GPS atau jaringan; bisa null jika tidak tersedia.
    @SuppressLint("MissingPermission")
    fun lastKnown(context: Context): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
    }

    // Periksa waktu lokasi: tidak boleh di masa depan atau lebih dari 5 menit.
    fun layak(waktuLokasiMs: Long?, sekarang: Long = System.currentTimeMillis()): Boolean =
        waktuLokasiMs != null && (sekarang - waktuLokasiMs) in 0..UMUR_MAKS_MS

    // Periksa waktu lokasi dan umur berdasarkan waktu perangkat sejak menyala.
    private fun layak(lokasi: Location, umurMaksMs: Long): Boolean {
        val umurNanos = SystemClock.elapsedRealtimeNanos() - lokasi.elapsedRealtimeNanos
        return layak(lokasi.time) && umurNanos >= 0 && umurNanos / 1_000_000 <= umurMaksMs
    }

    // Minta lokasi saat ini dan laporkan hasil melalui callback paling sekali.
    // Saat gagal, habis waktu, atau hasil tidak layak, gunakan cadangan;
    // jika cadangan tidak layak atau tidak tersedia, hasilnya null.
    @SuppressLint("MissingPermission")
    fun cariSekarang(
        context: Context,
        timeoutMs: Long = TIMEOUT_MS,
        umurMaksMs: Long = UMUR_MAKS_MS,
        selesai: (Location?) -> Unit
    ) {
        val sudahDijawab = AtomicBoolean(false)
        val jawabSekali: (Location?) -> Unit = { lokasi ->
            if (sudahDijawab.compareAndSet(false, true)) selesai(lokasi)
        }

        val pembatalan = CancellationTokenSource()
        val handler = Handler(Looper.getMainLooper())
        val batasWaktu = Runnable {
            pembatalan.cancel()
            jawabSekali(cadangan(context, umurMaksMs))
        }

        val klien = runCatching { LocationServices.getFusedLocationProviderClient(context) }.getOrNull()
        val tugas = klien?.let {
            runCatching { it.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, pembatalan.token) }.getOrNull()
        }

        if (tugas == null) {
            jawabSekali(cadangan(context, umurMaksMs))
            return
        }

        tugas
            .addOnSuccessListener { lokasi ->
                handler.removeCallbacks(batasWaktu)
                jawabSekali(lokasi?.takeIf { layak(it, umurMaksMs) } ?: cadangan(context, umurMaksMs))
            }
            .addOnFailureListener {
                handler.removeCallbacks(batasWaktu)
                jawabSekali(cadangan(context, umurMaksMs))
            }

        handler.postDelayed(batasWaktu, timeoutMs)
    }

    // Gunakan lokasi terakhir hanya jika memenuhi batas umur yang berlaku.
    private fun cadangan(context: Context, umurMaksMs: Long): Location? =
        lastKnown(context)?.takeIf { layak(it, umurMaksMs) }
}
