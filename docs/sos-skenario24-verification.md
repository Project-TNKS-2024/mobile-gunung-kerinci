# Perbaikan SOS — BBT Skenario 24

Tanggal: 16 November 2026.
Proyek: /Users/macos/Documents/Coding/mobile-gunung-kerinci

## Perubahan

- Pemulihan SOS memakai pekerjaan unik `tnks_sos_recovery`, terpisah dari jeda percobaan ulang (`tnks_sos_retry`) dan chain `tnks_sos_sync` milik APK lama. Recovery tidak membatalkan request yang sedang dikirim.
- MainActivity memicu recovery setelah login/kembali ke aplikasi dan ketika koneksi internet tervalidasi pulih selama aplikasi terlihat. Callback jaringan dilepas ketika Activity berhenti. WorkManager tetap menyimpan retry untuk pekerjaan latar belakang.
- Worker recovery menyelesaikan satu percobaan tanpa backoff sendiri; kegagalan dialihkan ke antrean retry persisten. Antrean retry memakai tail untuk menjaga pemicu baru yang datang saat worker hampir selesai.
- SosOutboxSynchronizer dipakai worker recovery dan retry dengan mutex bersama, sehingga keduanya tidak mengirim antrean yang sama secara bersamaan dalam satu proses.
- Jika token berubah ketika worker berjalan, worker mencoba sesi terbaru. Pemilik data tetap dipisahkan berdasarkan akun.
- Status layar membedakan PENDING, SYNCING, FAILED, SENT, dan REJECTED. Alasan kegagalan sementara disimpan pada kolom yang sudah ada; tidak ada migrasi/reset database.
- Konfirmasi SENT tetap mensyaratkan respons HTTP berhasil, success=true, dan data respons tersedia.

## Bukti pengujian

Uji regresi penjadwal dijalankan sebelum perbaikan dan gagal karena dua pemicu membuat dua pekerjaan berantai. Sesudah perbaikan uji yang sama lulus.

Perintah akhir:

```sh
TNKS_SOS_FIXTURE=/tmp/tnks-sos-local-fixture.json JAVA_HOME='/Applications/Android Studio.app/Contents/jbr/Contents/Home' ./gradlew :app:testDebugUnitTest :app:assembleDebug --console=plain
```

Hasil: BUILD SUCCESSFUL, exit code 0. Total 25 tes, 0 kegagalan/error, 0 dilewati:

- SosRecoveryTest: 4 tes (deduplikasi recovery, chain versi lama, retry worker, pemicu koneksi/login dan pelepasan callback).
- SosDeliveryStatusTest: 1 tes untuk seluruh variasi status.
- SosLocalBackendIntegrationTest: 1 tes integrasi riil MySQL/API lokal.
- SosTddTest: 6 tes regresi SOS.
- PelacakanJejakTddTest: 7 tes regresi.
- PeringatanDiniTddTest: 6 tes regresi.

Integrasi menggunakan backend Laravel lokal `/Users/macos/Documents/Coding/web-etiket-gunung-kerinci` dan database MySQL asli `tnks_local`. Harness `tools/sos-local-backend.php` menjalankan endpoint Laravel melalui loopback port 18024 dalam satu transaksi. Antrean perangkat memakai Room in-memory untuk isolasi perangkat, sedangkan penerimaan SOS memakai MySQL lokal yang diminta pengguna.

Skenario: simpan antrean -> koneksi ditolak -> FAILED beserta alasan di layar -> token dicabut -> HTTP 401 -> logout/token sesi baru untuk akun yang sama -> dua pengiriman serentak -> tepat satu catatan SOS diterima MySQL -> antrean tidak lagi pending dan status aktif server termuat. Antrean akun lain tidak ikut dikirim.

Bukti runner: `LOCAL_MYSQL_SOS_OK: offline -> FAILED -> 401 -> renewed session -> SENT; 1 server record`.

Setelah selesai, harness mengeluarkan `LOCAL_FIXTURE_ROLLBACK_OK`: jumlah SOS dan personal access token kembali ke jumlah sebelum tes. File token sementara dihapus dan listener pengujian dihentikan. Tidak ada schema reset atau perubahan profil/booking. Counter auto-increment MySQL dapat tetap maju akibat insert yang di-rollback. Broadcast SOS dimatikan khusus pada harness agar tes tidak mengirim alarm/layanan eksternal.

`git diff --check` lulus. APK: app/build/outputs/apk/debug/app-debug.apk.

## Batasan

- Tidak ada HP terhubung pada `adb devices`; instalasi, tampilan fisik, dan perilaku penghemat baterai perangkat belum diuji.
- Ini APK debug yang mengikuti BASE_URL lokal saat ini. Konfigurasi production tidak diubah dan APK ini bukan build production.
- Pengujian koneksi dan login dilakukan secara terkontrol: koneksi ditolak serta rotasi token Sanctum, bukan interaksi Wi-Fi/login pada HP.
- Tidak mengklaim penyebab spesifik kejadian teman pengguna sudah dibuktikan pada APK production. Perbaikan menutup masalah penjadwalan dan status yang terverifikasi pada kode lokal.
- Mutex melindungi pengiriman serentak dalam satu proses, bukan jaminan idempotensi server jika proses mati atau respons hilang setelah server menyimpan SOS.
- Perubahan lain yang sudah ada pada working tree tetap dipertahankan; APK mencakup keadaan working tree saat build.

Referensi perilaku WorkManager: https://developer.android.com/develop/background-work/background-tasks/persistent/how-to/manage-work
