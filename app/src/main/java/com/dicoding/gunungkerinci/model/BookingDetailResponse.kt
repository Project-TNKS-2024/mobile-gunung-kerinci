package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

data class BookingDetailResponse(
    val success: Boolean,
    val message: String,
    val data: BookingDetailData,
    val errors: Any?
)

data class BookingDetailData(
    val id: String,
    @SerializedName("id_user") val userId: Int,
    @SerializedName("id_tiket") val tiketId: Int,
    @SerializedName("tanggal_masuk") val tanggalMasuk: String,
    @SerializedName("tanggal_keluar") val tanggalKeluar: String,
    @SerializedName("total_hari") val totalHari: Int,
    @SerializedName("gate_masuk") val gateMasuk: BookingDetailGate,
    @SerializedName("gate_keluar") val gateKeluar: BookingDetailGate,
    @SerializedName("status_booking") val statusBooking: Int,
    @SerializedName("total_pembayaran") val totalPembayaran: Int,
    @SerializedName("status_pembayaran") val statusPembayaran: Int,
    @SerializedName("data_struk") val dataStruk: String?,
    val gktiket: BookingDetailJenisTiket?,
    val pendakis: List<BookingDetailPendaki>,
    @SerializedName("ketua_pendaki_id") val ketuaPendakiId: String? = null,
    @SerializedName("ketua_user_id") val ketuaUserId: Int? = null,
    val destinasi: BookingDestination,
    val pembayaran: List<PembayaranData>?

)

data class BookingDetailPendaki(
    val id: String,
    @SerializedName("booking_id") val bookingId: String,
    @SerializedName("id_bio") val bioId: String,
    val usia: Int,
    val biodata: BookingDetailBiodata,
    val tagihan: Int? = null
)

data class BookingDetailBiodata(
    val id: String,
    val nik: String?,
    @SerializedName("first_name") val firstName: String?,
    @SerializedName("last_name") val lastName: String?,
    @SerializedName("no_hp") val noHp: String?,
    @SerializedName("no_hp_darurat") val noHpDarurat: String?,
    @SerializedName("jenis_kelamin") val jenisKelamin: String?,
    @SerializedName("tanggal_lahir") val tanggalLahir: String?,
    val dataNegara: BookingDetailNegara?,
    val dataProvinsi: BookingDetailWilayah?,
    val dataKabupaten: BookingDetailWilayah?,
    val dataKecamatan: BookingDetailWilayah?,
    val dataDesa: BookingDetailWilayah?
)

data class BookingDetailNegara(
    val name: String?,
    val flag: String?,
    val code: String?,
    @SerializedName("dial_code") val dialCode: String?
)

data class BookingDetailWilayah(
    val id: Int?,
    val name: String?
)

data class BookingDetailJenisTiket(
    val id: Int,
    @SerializedName("id_destinasi") val destinasiId: Int?,
    val nama: String?,
    @SerializedName("min_pendaki") val minPendaki: Int?,
    val penugasan: String?,
    val keterangan: String?,
    @SerializedName("tiket_pendaki") val tiketPendaki: List<BookingDetailTiketPendaki>?
)

data class BookingDetailTiketPendaki(
    val id: Int,
    @SerializedName("id_paket_tiket") val paketTiketId: Int?,
    @SerializedName("kategori_pendaki") val kategoriPendaki: String?,
    @SerializedName("harga_masuk_wk") val hargaMasukWk: Int?,
    @SerializedName("harga_masuk_wd") val hargaMasukWd: Int?,
    @SerializedName("harga_kemah") val hargaKemah: Int?,
    @SerializedName("harga_traking") val hargaTraking: Int?,
    @SerializedName("harga_ansuransi") val hargaAnsuransi: Int?,
    @SerializedName("masa_ansuransi") val masaAnsuransi: Int?
)

data class BookingDetailGate(
    val id: Int,
    val nama: String,
    val status: Int?,
    @SerializedName("id_destinasi") val destinasiId: Int?,
    @SerializedName("max_pendaki_hari") val maxPendakiHari: Int?,
    @SerializedName("min_pendaki_booking") val minPendakiBooking: Int?,
    val lokasi: String?,
    @SerializedName("lokasi_maps") val lokasiMaps: String?,
    val detail: String?
)

data class BookingDestination(
    val id: Int,
    val nama: String,
    val sop: String
)

data class PembayaranData(
    val id: String,
    @SerializedName("id_booking") val bookingId: String,
    val amount: String?,
    val status: String?,
    @SerializedName("payment_method") val paymentMethod: String?,
    @SerializedName("bukti_pembayaran") val buktiPembayaran: String?,
    val deadline: String?,
    val keterangan: String?
)