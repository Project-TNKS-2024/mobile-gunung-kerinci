
package com.dicoding.gunungkerinci.Ticket.SOP

import android.app.Dialog
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.dicoding.gunungkerinci.R
import com.dicoding.gunungkerinci.Ticket.TiketDataPendakiActivity
import com.dicoding.gunungkerinci.databinding.ActivityTiketSopBinding
import com.dicoding.gunungkerinci.model.SetujuiSNKRequest
import com.dicoding.gunungkerinci.network.ApiConfig
import kotlinx.coroutines.launch
import android.util.Log

class TiketSOPActivity : AppCompatActivity(),
    TiketSOPAdapter.SOPListener {

    private lateinit var binding: ActivityTiketSopBinding
    private lateinit var tiketSopAdapter: TiketSOPAdapter

    private val sopList = mutableListOf<TiketSOPItem>()

    private var isChecked = false
    private var bookingId = ""
    private var totalPendaki = 1

    private lateinit var downloadManager: DownloadManager
    private var currentDownloadId = -1L
    private var receiverRegistered = false

    private val downloadReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) {
                return
            }

            val completedId = intent.getLongExtra(
                DownloadManager.EXTRA_DOWNLOAD_ID,
                -1L
            )

            // Pastikan yang selesai adalah unduhan yang dimulai halaman ini.
            if (completedId == -1L || completedId != currentDownloadId) {
                return
            }

            val query = DownloadManager.Query().setFilterById(completedId)
            val cursor = downloadManager.query(query)

            cursor.use {
                if (it == null || !it.moveToFirst()) {
                    currentDownloadId = -1L
                    Toast.makeText(
                        this@TiketSOPActivity,
                        "Status unduhan SOP tidak dapat diperiksa",
                        Toast.LENGTH_SHORT
                    ).show()
                    return
                }

                val status = it.getInt(
                    it.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_STATUS
                    )
                )

                when (status) {
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        currentDownloadId = -1L
                        showPopupDownload()
                    }

                    DownloadManager.STATUS_FAILED -> {
                        val reason = it.getInt(
                            it.getColumnIndexOrThrow(
                                DownloadManager.COLUMN_REASON
                            )
                        )

                        currentDownloadId = -1L

                        Toast.makeText(
                            this@TiketSOPActivity,
                            "Unduhan SOP gagal. Kode: $reason",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        }
    }

    private val downloadHandler = Handler(Looper.getMainLooper())

    private val checkDownloadRunnable = object : Runnable {
        override fun run() {
            if (currentDownloadId == -1L) return

            val query = DownloadManager.Query()
                .setFilterById(currentDownloadId)

            downloadManager.query(query).use { cursor ->
                if (cursor == null || !cursor.moveToFirst()) {
                    Log.d("SOP_DOWNLOAD", "Data unduhan belum ditemukan")
                    downloadHandler.postDelayed(this, 1000)
                    return
                }

                val status = cursor.getInt(
                    cursor.getColumnIndexOrThrow(
                        DownloadManager.COLUMN_STATUS
                    )
                )

                Log.d(
                    "SOP_DOWNLOAD",
                    "ID=$currentDownloadId, status=$status"
                )

                when (status) {
                    DownloadManager.STATUS_PENDING,
                    DownloadManager.STATUS_RUNNING,
                    DownloadManager.STATUS_PAUSED -> {
                        downloadHandler.postDelayed(this, 1000)
                    }

                    DownloadManager.STATUS_SUCCESSFUL -> {
                        currentDownloadId = -1L
                        Log.d("SOP_DOWNLOAD", "Download berhasil")
                        showPopupDownload()
                    }

                    DownloadManager.STATUS_FAILED -> {
                        val reason = cursor.getInt(
                            cursor.getColumnIndexOrThrow(
                                DownloadManager.COLUMN_REASON
                            )
                        )

                        currentDownloadId = -1L

                        Log.e(
                            "SOP_DOWNLOAD",
                            "Download gagal, reason=$reason"
                        )

                        Toast.makeText(
                            this@TiketSOPActivity,
                            "Download gagal. Kode: $reason",
                            Toast.LENGTH_LONG
                        ).show()
                    }

                    else -> {
                        Log.d(
                            "SOP_DOWNLOAD",
                            "Status download belum dikenali: $status"
                        )
                        downloadHandler.postDelayed(this, 1000)
                    }
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityTiketSopBinding.inflate(layoutInflater)
        setContentView(binding.root)

        downloadManager = getSystemService(
            Context.DOWNLOAD_SERVICE
        ) as DownloadManager

        registerDownloadReceiver()

        binding.rvSop.layoutManager = LinearLayoutManager(this)

        tiketSopAdapter = TiketSOPAdapter(sopList, this)
        binding.rvSop.adapter = tiketSopAdapter

        bookingId = intent.getStringExtra("booking_id") ?: ""
        totalPendaki = intent.getIntExtra("total_pendaki", 1)

        loadSOP()
    }

    private fun registerDownloadReceiver() {
        val filter = IntentFilter(
            DownloadManager.ACTION_DOWNLOAD_COMPLETE
        )

        ContextCompat.registerReceiver(
            this,
            downloadReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        receiverRegistered = true
    }

    private fun loadSOP() {
        lifecycleScope.launch {
            try {
                val response = ApiConfig
                    .getApiService(this@TiketSOPActivity)
                    .getBookingDetail(bookingId)

                if (!response.isSuccessful) {
                    Toast.makeText(
                        this@TiketSOPActivity,
                        "Gagal mengambil SOP",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }

                val body = response.body()

                if (body?.success != true) {
                    Toast.makeText(
                        this@TiketSOPActivity,
                        body?.message ?: "Data tidak ditemukan",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }

                val sopHtml = body.data.destinasi.sop

                sopList.clear()
                sopList.add(TiketSOPItem.Header)
                sopList.add(TiketSOPItem.Html(sopHtml))
                sopList.add(TiketSOPItem.Footer)

                tiketSopAdapter.notifyDataSetChanged()

            } catch (e: Exception) {
                Toast.makeText(
                    this@TiketSOPActivity,
                    e.message ?: "Terjadi kesalahan saat mengambil SOP",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    // Download dokumen SOP
    override fun onDownloadClicked() {
        if (currentDownloadId != -1L) {
            Toast.makeText(
                this,
                "Dokumen SOP sedang diunduh",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        // URL unduhan langsung Google Drive
        val fileId = "1s6_jzg3U8VIGEBy5rI9qIVihTBDGBhMh"
        val urlPdf =
            "https://drive.google.com/uc?export=download&id=$fileId"

        try {
            val request = DownloadManager.Request(
                Uri.parse(urlPdf)
            ).apply {
                setTitle("SOP Gunung Kerinci")
                setDescription("Mengunduh dokumen SOP pendakian")
                setMimeType("application/pdf")

                setNotificationVisibility(
                    DownloadManager.Request
                        .VISIBILITY_VISIBLE_NOTIFY_COMPLETED
                )

                setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    "SOPGunungKerinci2024.pdf"
                )

                setAllowedOverMetered(true)
                setAllowedOverRoaming(true)
            }

            currentDownloadId = downloadManager.enqueue(request)

            Log.d(
                "SOP_DOWNLOAD",
                "Download dimulai, ID=$currentDownloadId"
            )

            downloadHandler.removeCallbacks(checkDownloadRunnable)
            downloadHandler.post(checkDownloadRunnable)

            Toast.makeText(
                this,
                "Unduhan SOP dimulai",
                Toast.LENGTH_SHORT
            ).show()

        } catch (e: Exception) {
            currentDownloadId = -1L

            Toast.makeText(
                this,
                "Gagal memulai unduhan SOP",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    // Popup muncul setelah DownloadManager melaporkan unduhan berhasil

    private fun showPopupDownload() {
        if (isFinishing || isDestroyed) return

        val dialog = Dialog(this)
        dialog.setContentView(R.layout.popup_dokunduh)

        dialog.window?.setBackgroundDrawable(
            ColorDrawable(Color.TRANSPARENT)
        )

        // Popup dapat ditutup dengan mengetuk area di luar popup
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)

        dialog.show()
    }

    override fun onCheckStateChanged(checked: Boolean) {
        isChecked = checked
    }

    override fun onBackClicked() {
        onBackPressedDispatcher.onBackPressed()
    }

    override fun onNextClicked() {
        if (!isChecked) {
            Toast.makeText(
                this,
                "Harap centang persetujuan terlebih dahulu",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        setujuiSNK()
    }

    private fun setujuiSNK() {
        lifecycleScope.launch {
            try {
                val request = SetujuiSNKRequest(
                    id = bookingId,
                    snk = true
                )

                val response = ApiConfig
                    .getApiService(this@TiketSOPActivity)
                    .setujuiSNK(request)

                if (!response.isSuccessful) {
                    Toast.makeText(
                        this@TiketSOPActivity,
                        "Gagal menyimpan persetujuan",
                        Toast.LENGTH_SHORT
                    ).show()
                    return@launch
                }

                val body = response.body()

                if (body?.success == true) {
                    Toast.makeText(
                        this@TiketSOPActivity,
                        body.message,
                        Toast.LENGTH_SHORT
                    ).show()

                    val intent = Intent(
                        this@TiketSOPActivity,
                        TiketDataPendakiActivity::class.java
                    )

                    intent.putExtra("booking_id", bookingId)
                    intent.putExtra("total_pendaki", totalPendaki)

                    startActivity(intent)
                    //finish()
                } else {
                    Toast.makeText(
                        this@TiketSOPActivity,
                        body?.message ?: "Persetujuan gagal",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (e: Exception) {
                Toast.makeText(
                    this@TiketSOPActivity,
                    e.message ?: "Terjadi kesalahan",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            unregisterReceiver(downloadReceiver)
            receiverRegistered = false
        }

        downloadHandler.removeCallbacks(checkDownloadRunnable)
        super.onDestroy()
    }
}
