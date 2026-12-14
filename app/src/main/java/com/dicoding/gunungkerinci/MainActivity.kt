package com.dicoding.gunungkerinci

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Build
import android.provider.Settings
import com.dicoding.gunungkerinci.ui.peringatan_dini.WarningMonitoring
import com.dicoding.gunungkerinci.ui.peringatan_dini.WarningNotifications
import com.dicoding.gunungkerinci.Ticket.Barcode.BarcodeTiketActivity
import com.dicoding.gunungkerinci.notif.TicketNotifications
import com.dicoding.gunungkerinci.notif.TicketReminderScheduler
import android.util.Log
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.findNavController
import com.dicoding.gunungkerinci.data.local.TnksDatabase
import com.dicoding.gunungkerinci.data.repository.DisasterReportRepository
import com.dicoding.gunungkerinci.data.repository.SosCallRepository
import com.dicoding.gunungkerinci.data.repository.SosRepository
import com.dicoding.gunungkerinci.data.sync.SyncScheduler
import com.dicoding.gunungkerinci.databinding.ActivityMainBinding
import com.dicoding.gunungkerinci.network.ApiConfig
import com.dicoding.gunungkerinci.pref.UserPreference
import com.dicoding.gunungkerinci.util.LokasiProvider
import com.dicoding.gunungkerinci.ui.common.CustomBottomBar
import com.dicoding.gunungkerinci.ui.common.NavTab
import com.dicoding.gunungkerinci.ui.panic_button.DisasterReportSheet
import com.dicoding.gunungkerinci.ui.panic_button.DisasterReportViewModel
import com.dicoding.gunungkerinci.ui.panic_button.DisasterReportViewModelFactory
import com.dicoding.gunungkerinci.ui.panic_button.PanicButtonViewModel
import com.dicoding.gunungkerinci.ui.panic_button.PanicButtonViewModelFactory
import com.dicoding.gunungkerinci.ui.panic_button.SosBottomSheet
import com.dicoding.gunungkerinci.ui.panic_button.SosConfirmDialog

class MainActivity : AppCompatActivity() {

    private val sosRecovery by lazy { com.dicoding.gunungkerinci.data.sync.SosSyncRecoveryMonitor(applicationContext) }

    private lateinit var binding: ActivityMainBinding
    private var selectedTab by mutableStateOf(NavTab.BERANDA)
    private var pendingSosSeverity: String? = null
    private val reportPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { grants ->
        if (grants[Manifest.permission.ACCESS_FINE_LOCATION] == true) findReportLocation()
        else disasterReportViewModel.locationUnavailable("Izin lokasi diperlukan untuk menyimpan laporan. Aktifkan melalui pengaturan izin aplikasi, lalu coba simpan kembali.")
    }
    private val warningPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) startWarningMonitoring() else Toast.makeText(
            this, "Notifikasi bahaya belum aktif. Aktifkan melalui pengaturan notifikasi aplikasi.", Toast.LENGTH_LONG
        ).show()
    }

    private fun startWarningMonitoring() {
        if (!WarningMonitoring.start(this) && WarningMonitoring.enabled(this) &&
            WarningNotifications.allowed(this) && !UserPreference(this).getToken().isNullOrBlank()) {
            Toast.makeText(this, "Pemantauan belum bisa dimulai. Coba buka ulang aplikasi.", Toast.LENGTH_LONG).show()
        }
    }

    private fun requestWarningPermission(automatic: Boolean = false) {
        if (UserPreference(this).getToken().isNullOrBlank() || !WarningMonitoring.enabled(this)) return
        WarningNotifications.createChannels(this)
        val preferences = getSharedPreferences("warning_permission", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            val requested = preferences.getBoolean("requested", false)
            if (automatic && requested) return
            if (requested && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
                openWarningNotificationSettings()
            } else {
                preferences.edit().putBoolean("requested", true).apply()
                warningPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else if (WarningNotifications.allowed(this)) startWarningMonitoring()
        else if (!automatic) openWarningNotificationSettings()
    }

    private fun openWarningNotificationSettings() {
        val settings = if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
        startActivity(settings)
    }

    fun toggleWarningMonitoring() {
        if (WarningMonitoring.running.value && WarningNotifications.allowed(this)) {
            WarningMonitoring.disable(this)
        } else {
            WarningMonitoring.enable(this)
            requestWarningPermission()
        }
    }

    override fun onStart() {
        super.onStart()
        sosRecovery.start()
        if (!WarningMonitoring.running.value) startWarningMonitoring()
        if (!UserPreference(this).getToken().isNullOrBlank()) {
            TicketReminderScheduler.schedule(this)
            SyncScheduler(applicationContext).scheduleCheckpointSync()
            SyncScheduler(applicationContext).scheduleDisasterReportSync()
            disasterReportViewModel.observeReports(UserPreference(this).getToken().orEmpty())
        }
    }

    override fun onStop() {
        sosRecovery.stop()
        super.onStop()
    }

    private fun handleWarningIntent(intent: Intent) {
        if (!intent.getBooleanExtra(WarningNotifications.OPEN_WARNING, false)) return
        val nav = findNavController(R.id.nav_host_fragment)
        if (nav.currentDestination?.id != R.id.navigation_beranda) nav.navigateToTab(R.id.navigation_beranda)
        nav.getBackStackEntry(R.id.navigation_beranda).savedStateHandle[WarningNotifications.OPEN_WARNING] = true
        intent.removeExtra(WarningNotifications.OPEN_WARNING)
    }

    /**
     * Ketukan notifikasi tiket membuka detail tiket booking yang sama. Server
     * tetap memeriksa izin tiket; bila belum login, abaikan.
     */
    private fun handleTicketNotifIntent(intent: Intent) {
        val bookingId = intent.getStringExtra(TicketNotifications.EXTRA_BOOKING_ID) ?: return
        intent.removeExtra(TicketNotifications.EXTRA_BOOKING_ID)
        if (UserPreference(this).getToken().isNullOrBlank()) return
        startActivity(
            Intent(this, BarcodeTiketActivity::class.java).putExtra("booking_id", bookingId)
        )
    }

    // Hubungkan ViewModel SOS dengan API, antrean lokal, sesi, dan penjadwal sinkronisasi.
    private val panicButtonViewModel: PanicButtonViewModel by viewModels {
        val api = ApiConfig.getApiService(applicationContext)
        PanicButtonViewModelFactory(
            sosRepository = SosRepository(
                api = api,
                pendingSosDao = TnksDatabase.getInstance(applicationContext).pendingSosDao(),
                sessions = com.dicoding.gunungkerinci.data.repository.SosSessionStore(applicationContext)
            ),
            syncScheduler = SyncScheduler(applicationContext),
            sosCallRepository = SosCallRepository(api)
        )
    }

    private val disasterReportViewModel: DisasterReportViewModel by viewModels {
        DisasterReportViewModelFactory(
            DisasterReportRepository(ApiConfig.getApiService(applicationContext), applicationContext)
        )
    }

    // Lanjutkan persiapan SOS jika izin lokasi diberikan; jika ditolak, tampilkan pesan.
    private val sosPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        val granted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val severity = pendingSosSeverity
        pendingSosSeverity = null
        if (granted && severity != null) {
            doSendSos(severity)
        } else if (!granted) {
            Toast.makeText(this, "Izin lokasi diperlukan untuk mengirim SOS", Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val navController = findNavController(R.id.nav_host_fragment)

        binding.composeBottomNav.apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val panicState by panicButtonViewModel.uiState.collectAsState()
                val reportState by disasterReportViewModel.uiState.collectAsState()

                var showSosSheet by remember { mutableStateOf(false) }
                var showReportSheet by remember { mutableStateOf(false) }
                var showSosDialog by remember { mutableStateOf(false) }

                LaunchedEffect(panicState.successMessage) {
                    panicState.successMessage?.let {
                        showSosDialog = false
                        Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show()
                        panicButtonViewModel.clearMessages()
                    }
                }
                LaunchedEffect(panicState.errorMessage) {
                    panicState.errorMessage?.let {
                        Toast.makeText(this@MainActivity, it, Toast.LENGTH_LONG).show()
                        panicButtonViewModel.clearMessages()
                    }
                }

                CustomBottomBar(
                    selectedTab = selectedTab,
                    onTabSelected = { tab ->
                        selectedTab = tab
                        when (tab) {
                            NavTab.BERANDA -> navController.navigateToTab(R.id.navigation_beranda)
                            NavTab.TIKET -> navController.navigateToTab(R.id.navigation_tiket)
                            NavTab.CHECK_POINT -> navController.navigateToTab(R.id.navigation_jejak)
                            NavTab.AKUN -> navController.navigateToTab(R.id.navigation_profile)
                            // SOS tidak bernavigasi — dibuka lewat bottom sheet (onSosClick).
                            NavTab.SOS -> Unit
                        }
                    },
                    // Buka menu SOS sambil memuat status aktif dan pilihan kontak.
                    onSosClick = {
                        showSosSheet = true
                        panicButtonViewModel.clearMessages()
                        panicButtonViewModel.loadActive(UserPreference(this@MainActivity).getToken().orEmpty())
                        panicButtonViewModel.loadCallOptions(
                            UserPreference(this@MainActivity).getToken().orEmpty()
                        )
                    }
                )

                // Pilihan sheet membuka chat, laporan, konfirmasi SOS, atau tautan kontak.
                if (showSosSheet) {
                    SosBottomSheet(
                        uiState = panicState,
                        onDismiss = { showSosSheet = false },
                        onKirimPesan = {
                            showSosSheet = false
                            navController.navigate(R.id.navigation_pesan_darurat)
                        },
                        onLaporan = {
                            showSosSheet = false
                            disasterReportViewModel.clearMessages()
                            showReportSheet = true
                        },
                        onSosTrigger = {
                            showSosSheet = false
                            showSosDialog = true
                        },
                        onOpenLink = ::openLink
                    )
                }

                // Setelah pengguna memilih tingkat dan mengonfirmasi, periksa izin lokasi.
                if (showSosDialog) {
                    SosConfirmDialog(
                        isSending = panicState.isSending || panicState.isPreparingLocation,
                        isPreparingLocation = panicState.isPreparingLocation,
                        onDismiss = { showSosDialog = false },
                        onConfirm = { severity ->
                            kirimSos(severity)
                        }
                    )
                }

                if (showReportSheet) {
                    DisasterReportSheet(
                        uiState = reportState,
                        onDismiss = {
                            showReportSheet = false
                            disasterReportViewModel.clearMessages()
                        },
                        onRequestLocation = ::requestReportLocation,
                        onSubmit = { potensi, deskripsi, lokasi, lampiran, mime ->
                            disasterReportViewModel.submit(
                                token = UserPreference(this@MainActivity).getToken().orEmpty(),
                                potensi = potensi,
                                deskripsi = deskripsi,
                                lokasi = lokasi,
                                attachmentUri = lampiran,
                                attachmentMime = mime
                            )
                        }
                    )
                }
            }
        }

        // Jaga tab terpilih tetap sinkron saat fragment berubah (mis. dari deep link).
        navController.addOnDestinationChangedListener { _, destination, _ ->
            binding.composeBottomNav.visibility =
                if (destination.id == R.id.navigation_pesan_darurat) View.GONE else View.VISIBLE

            selectedTab = when (destination.id) {
                R.id.navigation_beranda -> NavTab.BERANDA
                R.id.navigation_tiket -> NavTab.TIKET
                R.id.navigation_jejak -> NavTab.CHECK_POINT
                R.id.navigation_profile -> NavTab.AKUN
                else -> selectedTab
            }
        }

        handleOAuthDeepLink(intent)

        // CEK JIKA KEMBALI DARI PROFILE DATA → BUKA PROFILE FRAGMENT
        if (intent.getBooleanExtra("from_biodata", false)) {
            val bundle = Bundle().apply {
                putBoolean("from_biodata", true)
                putString("nama_user", intent.getStringExtra("nama_user") ?: "")
            }
            selectedTab = NavTab.AKUN
            navController.navigateToTab(R.id.navigation_profile, bundle)
        }

        when (intent.getStringExtra("open_fragment")) {
            "profile" -> {
                selectedTab = NavTab.AKUN
                navController.navigateToTab(R.id.navigation_profile)
            }
        }
        handleWarningIntent(intent)
        handleTicketNotifIntent(intent)
        requestWarningPermission(automatic = true)
    }

    // ================= navigasi tab =================

    /**
     * Navigasi pola bottom-nav:
     * - launchSingleTop: pakai instance yang sudah ada, jangan buat Fragment baru;
     * - popUpTo(start): rapikan back stack (tidak menumpuk);
     * - saveState/restoreState: simpan & pulihkan state tiap tab (Fragment + ViewModel),
     *   supaya state seperti peringatan dini tidak hilang saat berpindah tab.
     *   Beranda tetap berada di dasar stack; jangan restore stack layar lain
     *   yang tersimpan dengan ID start destination saat kembali ke Beranda.
     */
    private fun NavController.navigateToTab(destinationId: Int, args: Bundle? = null) {
        navigate(
            destinationId,
            args,
            NavOptions.Builder()
                .setLaunchSingleTop(true)
                .setPopUpTo(graph.startDestinationId, inclusive = false, saveState = true)
                .setRestoreState(destinationId != graph.startDestinationId)
                .build()
        )
    }

    // ================= SOS panic button =================

    private fun requestReportLocation() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED) {
            findReportLocation()
        } else reportPermissionLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun findReportLocation() {
        if (!LokasiProvider.gpsAktif(this)) {
            disasterReportViewModel.locationUnavailable("GPS belum aktif. Nyalakan GPS, lalu coba simpan laporan kembali.")
            return
        }
        disasterReportViewModel.findLocation {
            com.dicoding.gunungkerinci.util.ReportLocationProvider.find(applicationContext)
        }
    }

    // Cegah proses ganda dan minta izin lokasi jika belum ada.
    private fun kirimSos(severity: String) {
        if (panicButtonViewModel.uiState.value.isSending || panicButtonViewModel.uiState.value.isPreparingLocation || pendingSosSeverity != null) return
        val fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED

        if (fine || coarse) {
            doSendSos(severity)
        } else {
            pendingSosSeverity = severity
            sosPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }

    // SOS: cari lokasi BARU dulu (batas 8 detik). Kalau GPS mati atau sinyal tak dapat,
    // cariSekarang() sendiri memakai catatan lokasi terakhir yang masih segar.
    // Teruskan hasil pencarian lokasi ke ViewModel untuk melanjutkan proses SOS.
    private fun doSendSos(severity: String) {
        panicButtonViewModel.prepareAndSendSos(UserPreference(this).getToken().orEmpty(), severity) {
            kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
                LokasiProvider.cariSekarang(this, timeoutMs = 8_000L) { lokasi ->
                    if (continuation.isActive) continuation.resumeWith(Result.success(lokasi?.let { it.latitude to it.longitude }))
                }
            }
        }
    }

    // Buka tautan kontak dengan aplikasi yang tersedia di perangkat.
    private fun openLink(link: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(link))) }
            .onFailure { Toast.makeText(this, "Tidak bisa membuka tautan", Toast.LENGTH_SHORT).show() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleOAuthDeepLink(intent)
        handleWarningIntent(intent)
        handleTicketNotifIntent(intent)
        requestWarningPermission(automatic = true)
    }

    @SuppressLint("UseCompatLoadingForDrawables")
    private fun handleOAuthDeepLink(intent: Intent) {
        val data = intent.data ?: return

        Log.d("OAUTH_DEBUG", "Deep link diterima: $data")

        if (data.scheme == "gunungkerinci" && data.host == "oauth") {

            val token = data.getQueryParameter("token")
            val isNewUser = data.getQueryParameter("is_new_user")

            if (!token.isNullOrEmpty()) {
                val pref = getSharedPreferences("auth", MODE_PRIVATE)
                pref.edit().putString("token", token).apply()
                UserPreference(this).saveToken(token)

                val navController = findNavController(R.id.nav_host_fragment)

                if (isNewUser == "true") {
                    selectedTab = NavTab.AKUN
                    navController.navigateToTab(R.id.navigation_profile)
                } else {
                    selectedTab = NavTab.BERANDA
                    navController.navigateToTab(R.id.navigation_beranda)
                }
            }
        }
    }
}
