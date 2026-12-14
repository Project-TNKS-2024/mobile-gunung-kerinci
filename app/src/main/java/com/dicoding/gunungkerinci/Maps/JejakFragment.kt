package com.dicoding.gunungkerinci.Maps

import android.Manifest
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.os.BatteryManager
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import com.dicoding.gunungkerinci.data.repository.ActiveHikeRepository 
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import com.dicoding.gunungkerinci.ui.pelacakan_jejak.JejakTimelineMapper
import kotlinx.coroutines.launch
import com.dicoding.gunungkerinci.data.repository.CheckpointQrRepository
import com.dicoding.gunungkerinci.data.repository.GpsCheckInRepository
import com.dicoding.gunungkerinci.data.repository.ManualCheckInRepository
import com.dicoding.gunungkerinci.data.repository.TrackingProgressRepository
import com.dicoding.gunungkerinci.data.repository.TrackingRepository
import com.dicoding.gunungkerinci.data.repository.CheckpointSessionStore
import com.dicoding.gunungkerinci.data.local.TnksDatabase
import com.dicoding.gunungkerinci.data.sync.SyncScheduler
import com.dicoding.gunungkerinci.network.ApiConfig
import com.dicoding.gunungkerinci.util.LokasiProvider
import com.dicoding.gunungkerinci.pref.UserPreference
import com.dicoding.gunungkerinci.ui.pelacakan_jejak.PelacakanJejakScreen
import com.dicoding.gunungkerinci.ui.pelacakan_jejak.PelacakanJejakViewModel
import com.dicoding.gunungkerinci.ui.pelacakan_jejak.PelacakanJejakViewModelFactory
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

class JejakFragment : Fragment() {

    private lateinit var viewModel: PelacakanJejakViewModel
    private var locationRequestId = 0
    private var locating = false

    // QR scanner launcher
    private val qrScanLauncher = registerForActivityResult(ScanContract()) { result ->
        val raw = result.contents ?: return@registerForActivityResult
        cariLokasiJejak { loc ->
            viewModel.onQrScanned(
                rawValue = raw,
                latitude = loc.latitude,
                longitude = loc.longitude,
                altitude = if (loc.hasAltitude()) loc.altitude else null,
                accuracy = if (loc.hasAccuracy()) loc.accuracy.toDouble() else null,
                batteryLevel = bateraiPersen(),
                locationRecordedAt = loc.time
            )
        }
    }

    // Permission launcher â€” dipakai saat user klik tombol GPS check-in
    private var pendingGpsAction: (() -> Unit)? = null
    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            pendingGpsAction?.invoke()
        } else {
            Toast.makeText(
                requireContext(),
                "Izin lokasi diperlukan untuk GPS check-in",
                Toast.LENGTH_LONG
            ).show()
        }
        pendingGpsAction = null
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val api = ApiConfig.getApiService(requireContext())
        val database = TnksDatabase.getInstance(requireContext())
        val sessionStore = CheckpointSessionStore(requireContext())
        val activeHikeRepository = ActiveHikeRepository(api, sessionStore)
        viewModel = ViewModelProvider(
            this,
            PelacakanJejakViewModelFactory(
                activeHikeRepository = activeHikeRepository,
                trackingRepository = TrackingRepository(
                    api = api,
                    trackingPostDao = database.trackingPostDao(),
                    checkpointLogDao = database.checkpointLogDao()
                ),
                checkpointQrRepository = CheckpointQrRepository(api),
                trackingProgressRepository = TrackingProgressRepository(
                    api = api,
                    sessionStore = sessionStore,
                    pendingNoteDao = database.pendingCheckpointMemberNoteDao()
                ),
                gpsCheckInRepository = GpsCheckInRepository(api),
                manualCheckInRepository = ManualCheckInRepository(api),
                syncScheduler = SyncScheduler(requireContext())
            )
        )[PelacakanJejakViewModel::class.java]

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val uiState by viewModel.uiState.collectAsState()

                // LaunchedEffect â€” satu kali per perubahan key, bukan setiap recompose.
                LaunchedEffect(uiState.qrScanMessage) {
                    val msg = uiState.qrScanMessage ?: return@LaunchedEffect
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    viewModel.clearQrMessage()
                }
                LaunchedEffect(uiState.qrScanErrorMessage) {
                    val err = uiState.qrScanErrorMessage ?: return@LaunchedEffect
                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                    viewModel.clearQrMessage()
                }
                LaunchedEffect(uiState.manualCheckInMessage) {
                    val msg = uiState.manualCheckInMessage ?: return@LaunchedEffect
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    viewModel.clearGpsAndManualMessages()
                }
                LaunchedEffect(uiState.manualCheckInErrorMessage) {
                    val err = uiState.manualCheckInErrorMessage ?: return@LaunchedEffect
                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                    viewModel.clearGpsAndManualMessages()
                }
                LaunchedEffect(uiState.gpsCheckErrorMessage) {
                    val err = uiState.gpsCheckErrorMessage ?: return@LaunchedEffect
                    Toast.makeText(context, err, Toast.LENGTH_LONG).show()
                    viewModel.clearGpsAndManualMessages()
                }

                PelacakanJejakScreen(
                    onOpenHistory = { bookingId ->
                        startActivity(Intent(requireContext(), com.dicoding.gunungkerinci.ui.pelacakan_jejak.JejakHistoryActivity::class.java).putExtra("booking_id", bookingId))
                    },
                    onOpenTicket = { bookingId ->
                        startActivity(Intent(requireContext(), com.dicoding.gunungkerinci.Ticket.Barcode.BarcodeTiketActivity::class.java).putExtra("booking_id", bookingId))
                    },
                    uiState = uiState,
                    onRetryLoadPosts = { loadActiveHike() },
                    onDaySelected = viewModel::selectDay,
                    onScanQrClick = { launchQrScanner() },
                    onGpsCheckInClick = { launchGpsCheckIn() },
                    onManualCheckInConfirm = { postId ->
                        cariLokasiJejak { loc ->
                            viewModel.checkInManual(
                                postId = postId,
                                latitude = loc.latitude,
                                longitude = loc.longitude,
                                altitude = if (loc.hasAltitude()) loc.altitude else null,
                                accuracy = if (loc.hasAccuracy()) loc.accuracy.toDouble() else null,
                                batteryLevel = bateraiPersen(),
                                locationRecordedAt = loc.time
                            )
                        }
                    },
                    // Tutup dialog konfirmasi GPS tanpa check-in.
                    onDismissGpsDialog = { viewModel.clearGpsAndManualMessages() },
                    onPrepareCheckIn = viewModel::prepareCheckpointCheckIn,
                    onCheckInResultHandled = viewModel::clearCheckInNavigation,
                    // Ketua tim menandai kehadiran anggota pada pos + fase yang sedang dibuka (US-05).
                    onMemberNoteSave = viewModel::saveMemberNote,
                    onMemberNoteDiscard = viewModel::discardRejectedMemberNote,
                    onMemberToggle = { pendakiId, checked, postId, phase ->
                        viewModel.tandaiKehadiranAnggota(pendakiId, checked, postId, phase)
                    }
                )
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        loadActiveHike()
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (isActive) {
                    viewModel.refreshCalendar()
                    delay(JejakTimelineMapper.millisUntilNextDay())
                }
            }
        }
    }

    /**
     * Titik masuk layar Jejak: minta ViewModel mengambil daftar booking (GET /mytiket),
     * lalu pakai untuk kartu tiket + pendakian aktif. Bukan prefs/hardcode.
     */
    private fun loadActiveHike() {
        val token = UserPreference(requireContext()).getToken().orEmpty()
        viewModel.start(token)
    }

    private fun launchQrScanner() {
        val options = ScanOptions()
            .setDesiredBarcodeFormats(ScanOptions.QR_CODE)
            .setPrompt("Scan QR checkpoint pendakian")
            .setBeepEnabled(true)
            .setBarcodeImageEnabled(false)
            .setOrientationLocked(true)
            .setCaptureActivity(PortraitCaptureActivity::class.java)
        qrScanLauncher.launch(options)
    }

    /**
     * Minta permission lokasi jika belum ada, lalu cek GPS radius pos terdekat.
     *
     * @param silent true untuk auto-deteksi saat layar pos dibuka â€” status gate
     *   tetap diperbarui, tapi alasan gagal tidak muncul sebagai toast berulang.
     */
    private fun launchGpsCheckIn(silent: Boolean = false) {
        cariLokasiJejak(silent) { loc ->
            viewModel.checkNearbyPostGps(
                latitude = loc.latitude,
                longitude = loc.longitude,
                accuracy = if (loc.hasAccuracy()) loc.accuracy.toDouble() else null,
                silent = silent
            )
        }
    }

    private fun cariLokasiJejak(silent: Boolean = false, selesai: (Location) -> Unit) {
        if (locating) return
        val ctx = context ?: return
        val hasFine = ContextCompat.checkSelfPermission(
            requireContext(), Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(
            requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED

        val action: () -> Unit = {
            if (!LokasiProvider.gpsAktif(ctx)) {
                viewModel.onLocationUnavailable(silent = silent)
            } else {
                locating = true
                val requestId = ++locationRequestId
                val visitKey = viewModel.uiState.value.expectedVisitKey
                val bookingId = viewModel.uiState.value.activeTicket?.rawBookingId
                if (!silent) Toast.makeText(ctx, "Mencari lokasi terbaru…", Toast.LENGTH_SHORT).show()
                LokasiProvider.cariSekarang(ctx, umurMaksMs = 60_000L) { loc ->
                    if (requestId == locationRequestId) {
                        locating = false
                        if (view != null && viewLifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED) &&
                            visitKey == viewModel.uiState.value.expectedVisitKey &&
                            bookingId == viewModel.uiState.value.activeTicket?.rawBookingId) {
                            if (loc == null) viewModel.onLocationUnavailable(
                                "Lokasi terbaru belum tersedia. Tunggu sinyal GPS lalu coba lagi.", silent
                            ) else selesai(loc)
                        }
                    }
                }
            }
        }

        if (hasFine || hasCoarse) {
            action()
        } else if (silent) {
            // Auto-deteksi tidak boleh memaksa dialog izin; cukup kunci tombol.
            viewModel.onLocationUnavailable(silent = true)
        } else {
            pendingGpsAction = action
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    override fun onDestroyView() {
        locationRequestId++
        locating = false
        pendingGpsAction = null
        super.onDestroyView()
    }

    /**
     * Persen baterai saat ini (0..100) â€” dikirim bersama titik posisi ke gk_tracking
     * supaya dashboard petugas bisa menampilkan sisa daya pendaki.
     *
     * Membaca sticky broadcast ACTION_BATTERY_CHANGED: tanpa permission, tanpa polling,
     * tidak menambah pemakaian baterai. Gagal baca â†’ null; posisi & check-in tetap jalan.
     */
    private fun bateraiPersen(): Int? {
        val intent = requireContext()
            .registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        return if (level < 0 || scale <= 0) null else level * 100 / scale
    }
}
