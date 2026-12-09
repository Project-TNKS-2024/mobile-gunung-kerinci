package com.dicoding.gunungkerinci.ui.panic_button

import com.dicoding.gunungkerinci.data.local.sos.PendingSosEntity

/** Teks mengikuti status pengiriman tersimpan, bukan menganggap semua kegagalan sebagai offline. */
internal fun pendingSosMessage(pending: PendingSosEntity?): String? = when (pending?.syncStatus) {
    "PENDING" -> "SOS tersimpan di perangkat, menunggu pengiriman otomatis saat jaringan tersedia."
    "SYNCING" -> "Sedang mengirim SOS ke server…"
    "FAILED" -> "SOS belum terkirim. ${pending.rejectionReason ?: "Pengiriman gagal sementara."} Akan dicoba ulang otomatis."
    "SENT" -> "SOS terkirim ke server."
    "REJECTED" -> pending.rejectionReason ?: "SOS ditolak server. Periksa status pendakian."
    else -> null
}
