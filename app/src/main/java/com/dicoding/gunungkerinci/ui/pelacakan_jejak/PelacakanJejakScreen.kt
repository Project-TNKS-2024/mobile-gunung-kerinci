package com.dicoding.gunungkerinci.ui.pelacakan_jejak

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import com.dicoding.gunungkerinci.ui.components.ProcessIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dicoding.gunungkerinci.R
import com.dicoding.gunungkerinci.model.TrackingPost
import kotlinx.coroutines.delay

private enum class JejakScreenState { Ticket, Timeline, LocationDetail }

@Composable
private fun PostCoordinates(posts: List<TrackingPost>, postId: Int?) {
    val context = LocalContext.current
    val post = posts.firstOrNull { it.id == postId }
    val latitude = post?.latitude?.toDoubleOrNull()
    val longitude = post?.longitude?.toDoubleOrNull()
    if (latitude == null || longitude == null ||
        !latitude.isFinite() || !longitude.isFinite() ||
        latitude !in -90.0..90.0 || longitude !in -180.0..180.0
    ) {
        Text("Koordinat pos belum tersedia", color = JejakTextPrimary)
        return
    }
    val lat = String.format(java.util.Locale.US, "%.6f", latitude)
    val lon = String.format(java.util.Locale.US, "%.6f", longitude)
    var copiedLabel by remember(postId, latitude, longitude) { mutableStateOf<String?>(null) }
    var copySequence by remember(postId, latitude, longitude) { mutableStateOf(0) }
    LaunchedEffect(copySequence) {
        if (copySequence > 0) {
            delay(2_000)
            copiedLabel = null
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Text("Koordinat pos", color = JejakTextPrimary, fontWeight = FontWeight.Medium)
        listOf(
            Triple("Lat", lat, latitude.toString()),
            Triple("Lon", lon, longitude.toString())
        ).forEach { (label, displayedValue, copyValue) ->
            val copied = copiedLabel == label
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("$label  $displayedValue", modifier = Modifier.weight(1f), color = JejakTextPrimary)
                TextButton(modifier = Modifier.widthIn(min = 112.dp), onClick = {
                    val clipboard = context.getSystemService(ClipboardManager::class.java)
                    clipboard.setPrimaryClip(ClipData.newPlainText("$label pos", copyValue))
                    copiedLabel = label
                    copySequence++
                }) {
                    if (copied) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = "$label pos tersalin",
                            modifier = Modifier.size(18.dp),
                            tint = JejakBlue
                        )
                    } else {
                        Icon(
                            painterResource(R.drawable.ic_copy),
                            contentDescription = "Salin $label pos",
                            modifier = Modifier.size(18.dp),
                            tint = JejakBlue
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(if (copied) "Tersalin" else "Salin", color = JejakBlue)
                }
            }
        }
    }
}

@Composable
internal fun PelacakanJejakScreen(
    uiState: PelacakanJejakUiState = PelacakanJejakUiState(),
    onOpenTicket: (String) -> Unit = {},
    onOpenHistory: (String) -> Unit = {},
    onLeaveHistory: () -> Unit = {},
    onRetryLoadPosts: () -> Unit = {},
    onDaySelected: (Int) -> Unit = {},
    onScanQrClick: () -> Unit = {},
    onGpsCheckInClick: () -> Unit = {},
    onManualCheckInConfirm: (postId: Int) -> Unit = {},
    onDismissGpsDialog: () -> Unit = {},
    onPrepareCheckIn: (visitKey: String, phase: String, postId: Int) -> Unit = { _, _, _ -> },
    onCheckInResultHandled: () -> Unit = {},
    /** Ketua tim menandai/membatalkan kehadiran anggota pada pos + fase yang sedang dibuka. */
    onMemberToggle: (pendakiId: String, checked: Boolean, postId: Int?, phase: String?) -> Unit = { _, _, _, _ -> },
    onMemberNoteSave: (String, String, Int?, String?) -> Unit = { _, _, _, _ -> },
    onMemberNoteDiscard: (String, Int?, String?) -> Unit = { _, _, _ -> }
) {
    var screenState by rememberSaveable { mutableStateOf(if (uiState.isHistory) JejakScreenState.Timeline else JejakScreenState.Ticket) }
    var selectedVisitKey by rememberSaveable { mutableStateOf<String?>(null) }
    val selectedCheckpoint = uiState.postCheckpoints.firstOrNull { it.visitKey == selectedVisitKey }
    var showCheckInMethods by rememberSaveable { mutableStateOf(false) }
    var checkingWithRadius by rememberSaveable { mutableStateOf(false) }
    val canCheckIn = !uiState.isHistory && JejakTimelineMapper.canCheckIn(uiState.days, uiState.today)

    LaunchedEffect(uiState.today, uiState.days.firstOrNull { it.selected }) {
        showCheckInMethods = false
        checkingWithRadius = false
        onDismissGpsDialog()
        if (screenState == JejakScreenState.LocationDetail) screenState = JejakScreenState.Timeline
    }

    // Tombol back HP mengikuti alur layar Jejak (detail pos â†’ timeline â†’ tiket), bukan
    // langsung melompat ke Beranda lewat navigasi tab bawah.
    BackHandler(enabled = screenState != JejakScreenState.Ticket) {
        checkingWithRadius = false
        showCheckInMethods = false
        onDismissGpsDialog()
        if (uiState.isHistory && screenState == JejakScreenState.Timeline) onLeaveHistory()
        else screenState = when (screenState) {
            JejakScreenState.LocationDetail -> JejakScreenState.Timeline
            else -> JejakScreenState.Ticket
        }
    }

    LaunchedEffect(uiState.checkedInVisitKey) {
        val checkedVisitKey = uiState.checkedInVisitKey ?: return@LaunchedEffect
        if (checkedVisitKey == selectedVisitKey) {
            checkingWithRadius = false
            showCheckInMethods = false
            screenState = JejakScreenState.LocationDetail
        }
        onCheckInResultHandled()
    }

    if (showCheckInMethods && selectedCheckpoint != null && canCheckIn) {
        AlertDialog(
            onDismissRequest = { showCheckInMethods = false },
            containerColor = JejakWhite,
            titleContentColor = JejakTextPrimary,
            textContentColor = JejakTextBody,
            title = { Text(selectedCheckpoint.name) },
            text = {
                Column {
                    PostCoordinates(uiState.loadedPosts, selectedCheckpoint.postId)
                    Spacer(Modifier.height(8.dp))
                    Text("Pilih metode check-in untuk pos ini.")
                }
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = {
                            showCheckInMethods = false
                            checkingWithRadius = true
                            onGpsCheckInClick()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = JejakBlue)
                    ) { Text("Radius", color = JejakWhite) }
                    Button(
                        onClick = {
                            showCheckInMethods = false
                            onScanQrClick()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = JejakBlue)
                    ) { Text("Scan QR", color = JejakWhite) }
                }
            }
        )
    }

    if ((checkingWithRadius && uiState.isCheckingGps) || uiState.isCheckingIn) {
        AlertDialog(
            onDismissRequest = {
                checkingWithRadius = false
                onDismissGpsDialog()
            },
            containerColor = JejakWhite,
            title = { Text(if (uiState.isCheckingIn) "Mencatat Check-in" else "Memeriksa Radius", color = JejakTextPrimary) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), color = JejakBlue)
                    Spacer(Modifier.width(12.dp))
                    Text(if (uiState.isCheckingIn) "Mencatat kehadiran di ${selectedCheckpoint?.name.orEmpty()}."
                        else "Memeriksa lokasi untuk ${selectedCheckpoint?.name.orEmpty()}.")
                }
            },
            confirmButton = {}
        )
    }

    // Dialog konfirmasi GPS check-in \u2014 HANYA muncul saat backend mendeteksi
    // within_radius = true. Di luar radius, dialog ini tidak pernah tampil,
    // sehingga tidak ada jalan untuk check-in dari luar radius.
    val nearbyPost = uiState.nearbyPost
    if (checkingWithRadius && nearbyPost != null && canCheckIn) {
        // GPS bisa mendeteksi pos lain daripada pos yang sedang dibuka (mis. pendaki masih
        // di Shelter 1 tetapi membuka layar Pos 2). Check-in ke pos lain itu tidak ditawarkan.
        val posDibuka = selectedCheckpoint
        val posSesuai = posDibuka?.postId == nearbyPost.id
        // Warna dialog disetel eksplisit: layar ini tidak dibungkus MaterialTheme, jadi
        // tanpa itu wadahnya ikut tema bawaan (abu-abu), bukan putih.
        if (posSesuai) {
            AlertDialog(
                onDismissRequest = { checkingWithRadius = false; onDismissGpsDialog() },
                containerColor = JejakWhite,
                titleContentColor = JejakTextPrimary,
                textContentColor = JejakTextBody,
                title = { Text("Check-in GPS") },
                text = {
                    Column {
                        PostCoordinates(uiState.loadedPosts, nearbyPost.id)
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Kamu berada dalam radius pos \"${nearbyPost.nama}\" " +
                                "(${nearbyPost.distanceMeters.toInt()} m dari ${nearbyPost.radiusMeter} m radius).\n" +
                                "Konfirmasi check-in sekarang?"
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onManualCheckInConfirm(nearbyPost.id) },
                        enabled = !uiState.isManualCheckingIn,
                        modifier = Modifier.width(160.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = JejakBlue)
                    ) {
                        if (uiState.isManualCheckingIn) ProcessIndicator("Mencatat...") else Text("Check-in", color = JejakWhite)
                    }
                },
                dismissButton = {
                    Button(
                        onClick = { checkingWithRadius = false; onDismissGpsDialog() },
                        colors = ButtonDefaults.buttonColors(containerColor = JejakBorder)
                    ) {
                        Text("Batal", color = JejakTextPrimary)
                    }
                }
            )
        } else {
            AlertDialog(
                onDismissRequest = { checkingWithRadius = false; onDismissGpsDialog() },
                containerColor = JejakWhite,
                titleContentColor = JejakTextPrimary,
                textContentColor = JejakTextBody,
                title = { Text("Bukan Pos Ini") },
                text = {
                    Text(
                        "GPS mendeteksi kamu di pos \"${nearbyPost.nama}\" " +
                            "(${nearbyPost.distanceMeters.toInt()} m), bukan di " +
                            "\"${posDibuka?.name ?: "pos yang sedang dibuka"}\".\n" +
                            "Check-in hanya bisa di pos tempat kamu berada sekarang."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = { checkingWithRadius = false; onDismissGpsDialog() },
                        colors = ButtonDefaults.buttonColors(containerColor = JejakBlue)
                    ) {
                        Text("Mengerti", color = JejakWhite)
                    }
                }
            )
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(JejakWhite)
    ) {
        when (screenState) {
            JejakScreenState.Ticket -> PelacakanJejakTicketContent(
                uiState = uiState,
                onOpenTicket = onOpenTicket,
                onOpenHistory = onOpenHistory,
                onCheckPointClick = { screenState = JejakScreenState.Timeline }
            )

            JejakScreenState.Timeline -> PelacakanJejakTimelineContent(
                uiState = uiState,
                onBack = { if (uiState.isHistory) onLeaveHistory() else screenState = JejakScreenState.Ticket },
                onCheckpointClick = { checkpoint ->
                    checkpoint.visitKey?.takeIf {
                        !uiState.isCheckingIn && !uiState.isManualCheckingIn && !uiState.isCheckingGps
                    }?.let { visitKey ->
                        val postId = checkpoint.postId
                        val phase = checkpoint.phase
                        if (postId != null && phase != null) {
                            selectedVisitKey = visitKey
                            checkingWithRadius = false
                            if (!uiState.isHistory) onPrepareCheckIn(visitKey, phase, postId)
                            if (!canCheckIn || checkpoint.state == CheckpointState.Completed ||
                                phase != uiState.trackingPhase) {
                                showCheckInMethods = false
                                screenState = JejakScreenState.LocationDetail
                            } else {
                                showCheckInMethods = true
                            }
                        }
                    }
                },
                onRetryLoadPosts = onRetryLoadPosts,
                onDaySelected = onDaySelected
            )

            JejakScreenState.LocationDetail -> {
                // Server only unlocks posts where the leader has checked in (fase yang sama).
                val posDiBuka = selectedCheckpoint?.postId
                val faseDiBuka = selectedCheckpoint?.phase
                val bisaUbahKehadiran = canCheckIn && uiState.isKetua == true && posDiBuka != null && faseDiBuka != null &&
                    TrackingProgressUiMapper.ketuaAdaDiPosIni(
                        posDiBuka, faseDiBuka, uiState.myPendakiId,
                        uiState.progressHikers, uiState.gpsGateState
                    )
                // Ada catatan yang belum terkirim di pos + fase ini? Itu masih boleh dibatalkan.
                val adaCatatanBelumTerkirim = uiState.localMemberMarks.any {
                    it.postId == posDiBuka && it.phase == faseDiBuka && it.pending
                }
                PelacakanJejakLocationDetailScreen(
                    detail = LocationDetailUiMapper.fromCheckpoint(
                        selectedCheckpoint,
                        uiState.loadedPosts
                    ).let { detail ->
                        if (!uiState.isHistory) detail else detail.copy(
                            statusText = (if (selectedCheckpoint?.phase == "turun") "Turun · " else "Naik · ") +
                                when (selectedCheckpoint?.state) {
                                    CheckpointState.Completed -> "Kehadiran tercatat"
                                    CheckpointState.Skipped -> "Dilewati · Tidak tercatat"
                                    else -> "Tidak tercatat"
                                }
                        )
                    },
                    members = TrackingProgressUiMapper.toMembers(
                        uiState.progressHikers,
                        posDiBuka,
                        faseDiBuka,
                        uiState.localMemberMarks,
                        uiState.memberNotes,
                        uiState.localMemberNotes
                    ),
                    myPendakiId = uiState.myPendakiId,
                    bisaUbahKehadiran = bisaUbahKehadiran,
                    readOnly = !canCheckIn,
                    historyMode = uiState.isHistory,
                    catatanKehadiran = when {
                        uiState.isHistory -> "Riwayat perjalanan hanya dapat dibaca. Informasi peta dan kondisi pos mengikuti data yang tersedia saat ini."
                        !canCheckIn ->
                            "Riwayat dan estimasi hanya dapat dilihat. Buka Hari Ini atau Semua untuk mengubah kehadiran."
                        uiState.isKetua == false ->
                            "Hanya ketua tim yang dapat mengubah kehadiran anggota."
                        !bisaUbahKehadiran && adaCatatanBelumTerkirim ->
                            "Catatan yang belum terkirim masih bisa dibatalkan. Untuk menandai kehadiran baru, check-in dulu di pos ini."
                        else -> null
                    },
                    noteScopeKey = selectedVisitKey.orEmpty(),
                    savingNoteKey = uiState.savingMemberNoteKey,
                    noteErrorKey = uiState.memberNoteErrorKey,
                    noteError = uiState.memberNoteError,
                    isMarkingMember = uiState.isMarkingMember || uiState.savingMemberNoteKey != null,
                    processingMemberId = uiState.processingMemberId,
                    memberMarkMessage = uiState.memberMarkMessage,
                    memberMarkErrorMessage = uiState.memberMarkErrorMessage,
                    onBack = { screenState = JejakScreenState.Timeline },
                    onContinueHike = { screenState = JejakScreenState.Timeline },
                    onMemberToggle = { pendakiId, checked ->
                        onMemberToggle(pendakiId, checked, posDiBuka, faseDiBuka)
                    },
                    onMemberNoteSave = { pendakiId, note -> onMemberNoteSave(pendakiId, note, posDiBuka, faseDiBuka) },
                    onMemberNoteDiscard = { pendakiId -> onMemberNoteDiscard(pendakiId, posDiBuka, faseDiBuka) }
                )
            }
        }
    }
}

// ---------- Shared header ----------

@Composable
internal fun JejakTopBar(onBack: () -> Unit, title: String = "Jejak") {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .size(32.dp)
                .clickable(onClick = onBack),
            shape = CircleShape,
            color = JejakWhite,
            border = BorderStroke(1.dp, JejakBorder)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painterResource(R.drawable.ic_jejak_back),
                    contentDescription = "Kembali",
                    tint = JejakBlue,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
        Text(
            text = title,
            color = JejakBlue,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

// ---------- Screen 1: Ticket ----------

@Preview(showBackground = true, widthDp = 412, heightDp = 917)
@Composable
private fun PreviewJejakTicketScreen() {
    Box(modifier = Modifier
        .fillMaxSize()
        .background(JejakWhite)) {
        PelacakanJejakTicketContent(
            uiState = PelacakanJejakUiState(),
            onCheckPointClick = {}
        )
    }
}

@Preview(showBackground = true, widthDp = 412, heightDp = 917)
@Composable
private fun PreviewJejakTimelineScreen() {
    Box(modifier = Modifier
        .fillMaxSize()
        .background(JejakWhite)) {
        PelacakanJejakTimelineContent(
            uiState = PelacakanJejakUiState()
        )
    }
}
