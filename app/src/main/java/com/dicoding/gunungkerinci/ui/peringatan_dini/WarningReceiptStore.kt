package com.dicoding.gunungkerinci.ui.peringatan_dini

import android.content.Context
import java.security.MessageDigest

/** Tanda terima terpisah dari cache; daftar kosong tidak mereset peringatan yang sudah diterima. */
// Contoh per sesi: ID 5 tingkat high dicatat sebagai 5:high.
// ID dan tingkat yang sama tidak dianggap baru; jika tingkat berubah menjadi
// critical, penandanya 5:critical dan dianggap belum tercatat.
internal class WarningReceiptStore(context: Context) {
    private val prefs = context.getSharedPreferences("warning_receipts", Context.MODE_PRIVATE)

    // Ambil peringatan yang tanda terimanya belum tersimpan untuk token ini.
    fun unseen(token: String, warnings: List<PeringatanDini>): List<PeringatanDini> {
        val seen = prefs.getStringSet(sessionKey(token), emptySet()).orEmpty()
        return warnings.filter { receiptKey(it) !in seen }
    }

    // Tambahkan tanda terima peringatan ke penyimpanan untuk token ini.
    fun markReceived(token: String, warnings: List<PeringatanDini>) {
        val key = sessionKey(token)
        val seen = prefs.getStringSet(key, emptySet()).orEmpty().toMutableSet()
        seen.addAll(warnings.map(::receiptKey))
        prefs.edit().putStringSet(key, seen).apply()
    }

    // Hapus semua tanda terima yang tersimpan.
    fun clear() = prefs.edit().clear().apply()
    // Bentuk kunci tanda terima dari ID dan tingkat severity dalam huruf kecil.
    private fun receiptKey(warning: PeringatanDini) = "${warning.id}:${warning.severity.lowercase()}"

    companion object {
        // Ubah token menjadi hash SHA-256 untuk digunakan sebagai kunci penyimpanan.
        fun sessionKey(token: String): String = MessageDigest.getInstance("SHA-256")
            .digest(token.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
