package com.dicoding.gunungkerinci.data.repository

import android.content.Context
import com.dicoding.gunungkerinci.model.SosActiveData
import com.dicoding.gunungkerinci.model.SosChatMessage
import com.dicoding.gunungkerinci.network.ApiService
import com.dicoding.gunungkerinci.pref.UserPreference
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.CancellationException
import java.security.MessageDigest

/** Identitas dan sesi SOS disimpan terpisah per akun, bukan memakai token sebagai pemilik data. */
internal class SosSessionStore(context: Context) {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences("sos_sessions", Context.MODE_PRIVATE)
    private val gson = Gson()

    // Pastikan token cocok dengan sesi login saat ini.
    fun isCurrent(token: String): Boolean = token.isNotBlank() &&
        UserPreference(appContext).getToken()?.removePrefix("Bearer ")?.trim() == token.removePrefix("Bearer ").trim()

    // Baca identitas pemilik yang pernah dipetakan untuk token saat ini.
    fun cachedOwner(token: String): String? = if (isCurrent(token)) {
        preferences.getString(ownerPreference(token), null)
    } else null

    // Cari identitas dari cache lokal atau API; dapat null jika tidak tersedia.
    suspend fun resolveOwner(token: String, api: ApiService): String? {
        cachedOwner(token)?.let { return it }
        if (!isCurrent(token)) return null
        CheckpointSessionStore(appContext).readIdentity(token)?.userId?.let { identity ->
            return "user:$identity".also { preferences.edit().putString(ownerPreference(token), it).commit() }
        }
        return try {
            val response = api.getPendakiIdentity("Bearer ${token.removePrefix("Bearer ").trim()}")
            val identity = response.body()?.takeIf { response.isSuccessful && it.success }?.data?.userId
            if (identity == null || !isCurrent(token)) return null
            "user:$identity".also { preferences.edit().putString(ownerPreference(token), it).commit() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }

    // Baca cache sesi SOS untuk pemilik saat ini.
    fun active(token: String): SosActiveData? {
        val owner = cachedOwner(token) ?: return null
        return runCatching {
            gson.fromJson(preferences.getString("active:$owner", null), SosActiveData::class.java)
        }.getOrNull()
    }

    // Simpan sesi terakhir; saat ditutup, tandai cache sebagai closed.
    fun saveActive(token: String, active: SosActiveData?) {
        val owner = cachedOwner(token) ?: return
        val editor = preferences.edit()
        // Sesi terakhir tetap disimpan agar pesan tertolak dapat dibaca setelah sesi ditutup.
        val value = active ?: this.active(token)?.copy(status = "closed")
        if (value == null) editor.remove("active:$owner") else editor.putString("active:$owner", gson.toJson(value))
        editor.commit()
    }

    // Baca riwayat chat tersimpan untuk akun dan ID SOS ini.
    fun messages(token: String, sosId: Int): List<SosChatMessage> {
        val owner = cachedOwner(token) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<SosChatMessage>>() {}.type
            gson.fromJson<List<SosChatMessage>>(preferences.getString("messages:$owner:$sosId", null), type)
                ?: emptyList()
        }.getOrDefault(emptyList())
    }

    // Simpan paling banyak 200 pesan terakhir sebagai cache.
    fun saveMessages(token: String, sosId: Int, messages: List<SosChatMessage>) {
        val owner = cachedOwner(token) ?: return
        preferences.edit().putString("messages:$owner:$sosId", gson.toJson(messages.takeLast(200))).commit()
    }

    // Bentuk kunci preferensi dari hash token untuk mencari pemetaan pemilik.
    private fun ownerPreference(token: String): String {
        val normalized = token.removePrefix("Bearer ").trim()
        val fingerprint = MessageDigest.getInstance("SHA-256").digest(normalized.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return "owner:$fingerprint"
    }
}
