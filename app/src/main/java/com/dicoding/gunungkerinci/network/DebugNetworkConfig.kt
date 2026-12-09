package com.dicoding.gunungkerinci.network

/**
 * Konfigurasi alamat backend; BASE_URL saat ini menggunakan backend online.
 *
 * Pilih BASE_URL sesuai cara menjalankan aplikasi:
 * - Emulator Android Studio    : "http://10.0.2.2:8000/"    (10.0.2.2 = localhost PC dilihat dari emulator)
 * - Real device + adb reverse  : "http://127.0.0.1:8000/"    (jalankan dulu: adb reverse tcp:8000 tcp:8000)
 * - Real device tanpa adb      : "http://192.168.x.x:8000/"  (IP Wi-Fi laptop/PC)
 * - Online                     : "https://tnks-api.satriabahari.my.id/"
 *
 * Backend dijalankan dengan: php artisan serve --host=127.0.0.1 --port=8000
 *
 * Catatan:
 * - FALLBACK_TOKEN debug di repo itu TIDAK disalin ke sini — token tidak boleh hard-code di aplikasi.
 */
object DebugNetworkConfig {
    const val LOCAL_BASE_URL = "http://127.0.0.1:8000/"
    const val ONLINE_BASE_URL = "https://tnks-api.satriabahari.my.id/"
    const val EMULATOR_BASE_URL = "http://10.0.2.2:8000/"
    const val BASE_URL = EMULATOR_BASE_URL
}
