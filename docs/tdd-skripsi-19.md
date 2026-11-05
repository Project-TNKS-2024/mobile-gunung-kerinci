# Unit testing mobile sesuai rancangan skripsi

Diperbarui 5 November 2026. Acuan: lembar-persetujuan/LEMBAR PERSETUJUAN UNIT TESTING.docx.

Setiap skenario memiliki satu metode @Test: 7 Pelacakan Jejak, 6 Peringatan Dini, dan 6 SOS. Variasi input hanya digunakan untuk memeriksa perilaku dan hasil dalam skenario yang sama. Penyimpanan tiruan dan Robolectric tetap dipakai jika diperlukan untuk menjalankan skenario tanpa server atau perangkat fisik.

| ID | Skenario rancangan |
|---|---|
| TDD-A01 | Menguji pembacaan format QR Code pos yang valid, salah, dan kosong. |
| TDD-A02 | Menguji validasi rentang koordinat pada check-in QR. |
| TDD-A03 | Menguji pemetaan hasil pemeriksaan radius pos. |
| TDD-A04 | Menguji penyusunan urutan dan progres kunjungan naik–turun. |
| TDD-A05 | Menguji pengenalan kunjungan tercatat dan hasil sinkronisasi ulang. |
| TDD-A06 | Menguji pemetaan kehadiran anggota dari data server dan catatan lokal. |
| TDD-A07 | Menguji perubahan catatan lokal setelah pembatalan kehadiran diizinkan. |
| TDD-B01 | Menguji keadaan peringatan ketika daftar aktif kosong atau menjadi kosong. |
| TDD-B02 | Menguji pemilihan prioritas peringatan aktif. |
| TDD-B03 | Menguji penutupan dan pembukaan kembali popup peringatan. |
| TDD-B04 | Menguji penggunaan data tersimpan ketika pembaruan peringatan gagal sementara. |
| TDD-B05 | Menguji perubahan status peringatan dan pemantauan ketika permintaan pemantauan menerima respons 401 atau 403. |
| TDD-B06 | Menguji keputusan mengaktifkan dan menghentikan alarm berdasarkan perubahan status peringatan. |
| TDD-C01 | Menguji validasi koordinat dan tingkat bahaya pada pemicu SOS. |
| TDD-C02 | Menguji penyiapan nomor tujuan panggilan darurat berdasarkan kontak petugas. |
| TDD-C03 | Menguji validasi isian dan lampiran laporan potensi bencana. |
| TDD-C04 | Menguji keputusan menyimpan SOS ke antrean ketika pengiriman mengalami gangguan jaringan. |
| TDD-C05 | Menguji keputusan pengiriman ulang SOS berdasarkan jenis kegagalan. |
| TDD-C06 | Menguji penyimpanan dan penghapusan pesan teks pada antrean percakapan lokal menggunakan penyimpanan tiruan. |

Pemeriksaan tambahan pergantian hari, penyaringan riwayat harian, cadangan gambar peta, respons tampilan terlambat, format waktu, dan batas panjang pesan SOS dihapus dari suite ini. Fungsi pembantu yang tidak dipakai turut dihapus. Kode fitur aplikasi dan dokumen rancangan tidak diubah.

## Verifikasi

Pencocokan ID dengan DOCX: 19 ID unik, satu metode per ID. Seluruh unit test debug dijalankan ulang: **19/19 lulus**, failures=0, errors=0, skipped=0.

Perintah: `./gradlew :app:testDebugUnitTest --offline --console=plain`.

Bukti XML: `app/build/test-results/testDebugUnitTest/`. Ringkasan terbaru: bagian `simplification_2026_11_05` dalam `docs/tdd-skripsi-19-results.json`; bagian lain pada JSON merupakan hasil historis.

Hasil ini tidak mencakup tes contoh perangkat pada app/src/androidTest, APK pada HP fisik, atau backend nyata.
