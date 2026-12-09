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

@Composable
internal fun PelacakanJejakTimelineContent(
    uiState: PelacakanJejakUiState,
    onBack: () -> Unit = {},
    onCheckpointClick: (JejakCheckpointUi) -> Unit = {},
    onRetryLoadPosts: () -> Unit = {},
    onDaySelected: (Int) -> Unit = {}
) {
    val visibleCheckpoints = JejakTimelineMapper.forDay(uiState.postCheckpoints, uiState.days, uiState.today)
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = 0.dp,
            bottom = 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item { JejakTopBar(onBack = onBack, title = if (uiState.isHistory) "Riwayat Perjalanan" else "Jejak") }
        if (!uiState.isHistory || uiState.activeTicket != null) {
            item { HikingSummaryCard(uiState) }
        }
        if (uiState.isHistory && uiState.activeTicket != null) {
            item { TimelineInfoCard(text = "${uiState.activeTicket.bookingId.orEmpty()}. Hijau: tercatat. Merah: dilewati tanpa absen, dengan rekaman di pos sesudahnya. Abu-abu: belum ada bukti perjalanan. Waktu tiap anggota tersedia di detail pos.") }
        }
        if (uiState.isLoadingProgress || (uiState.isLoadingPosts && uiState.postCheckpoints.isNotEmpty())) {
            item { ProcessIndicator(if (uiState.postCheckpoints.isEmpty()) "Memuat progres..." else "Memperbarui...") }
        }
        uiState.progressErrorMessage?.let { message ->
            item { TimelineInfoCard(text = message, actionText = "Coba Lagi", onActionClick = onRetryLoadPosts) }
        }
        if (uiState.postCheckpoints.isNotEmpty()) {
            uiState.postErrorMessage?.let { message ->
                item { TimelineInfoCard(text = message, actionText = "Coba Lagi", onActionClick = onRetryLoadPosts) }
            }
        }
        val periode = uiState.days.firstOrNull { it.selected }?.isoDate
            ?.takeIf { it.isNotBlank() }?.let(TicketUiMapper::formatTanggal) ?: uiState.periodeLabel
        if (!periode.isNullOrBlank()) {
            item {
                Text(
                    text = periode,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = JejakTextPrimary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        if (uiState.days.isNotEmpty()) {
            item { DaySelector(uiState.days, onDaySelected, uiState.today) }
            val selected = uiState.days.firstOrNull { it.selected }
            if (!uiState.isHistory && selected != null && !selected.isAll && selected.isoDate != uiState.today) {
                item {
                    TimelineInfoCard(text = if (selected.isoDate < uiState.today)
                        "Riwayat check-in pada hari ini. Untuk check-in baru, buka Hari Ini atau Semua."
                    else "Estimasi perjalanan. Waktu tiba dapat berubah mengikuti perjalanan aktual.")
                }
            }
        }

        when {
            uiState.noActiveHikeMessage != null -> {
                item { TimelineInfoCard(text = uiState.noActiveHikeMessage) }
            }
            uiState.isLoadingPosts && uiState.postCheckpoints.isEmpty() -> {
                item { ProcessIndicator("Memuat daftar pos...") }
            }
            uiState.postErrorMessage != null && uiState.postCheckpoints.isEmpty() -> {
                item {
                    TimelineInfoCard(
                        text = uiState.postErrorMessage,
                        actionText = "Coba Lagi",
                        onActionClick = onRetryLoadPosts
                    )
                }
            }
            uiState.postCheckpoints.isEmpty() -> {
                item { TimelineInfoCard(text = "Data post belum tersedia") }
            }
            visibleCheckpoints.isEmpty() -> {
                item { TimelineInfoCard(text = if (uiState.isHistory) "Tidak ada rekaman pada tanggal ini. Pilih Semua untuk melihat seluruh pos." else "Belum ada riwayat atau estimasi pada tanggal ini. Lihat Semua untuk seluruh rute.") }
            }
            else -> {
                val rows = buildTimelineRows(visibleCheckpoints)
                items(rows, key = { row ->
                    when (row) {
                        is TimelineRow.Header -> "header-${row.title}"
                        is TimelineRow.Checkpoint -> row.ui.visitKey ?: "${row.ui.postId}:${row.ui.phase}"
                    }
                }) { row ->
                    when (row) {
                        is TimelineRow.Header -> TimelineSectionHeader(row.title)
                        is TimelineRow.Checkpoint -> TimelineRow(
                            item = row.ui,
                            onClick = { onCheckpointClick(row.ui) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TimelineInfoCard(
    text: String,
    actionText: String? = null,
    onActionClick: (() -> Unit)? = null
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = JejakBackground,
        border = BorderStroke(1.dp, JejakBorder)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = text,
                color = JejakTextSecondary,
                fontSize = 13.sp,
                textAlign = TextAlign.Center
            )
            if (actionText != null && onActionClick != null) {
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onActionClick,
                    colors = ButtonDefaults.buttonColors(containerColor = JejakBlue),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Text(text = actionText, color = JejakWhite, fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun HikingSummaryCard(uiState: PelacakanJejakUiState) {
    val next = uiState.postCheckpoints.firstOrNull { it.isNext }
    val minutes = next?.travelMinutesFromPrevious?.takeIf { it >= 0 }
    val day = if (uiState.isHistory) "Riwayat Tim" else uiState.days.firstOrNull { !it.isAll && it.isoDate == uiState.today }?.title ?: "Pendakian"
    val phase = if (uiState.isHistory) "Selesai" else if (uiState.trackingPhase == "turun") "Turun" else "Mendaki"
    val accent = Color(0xFFFBC433)
    val jakarta = FontFamily(Font(R.font.plus_jakarta_sans_medium, FontWeight.Medium), Font(R.font.plus_jakarta_sans_bold, FontWeight.Bold))
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        color = Color(0xFF0267C3)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.jejak_hiker_figma),
                contentDescription = null,
                modifier = Modifier.width(100.dp).height(88.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(day, color = accent, fontSize = 16.sp, lineHeight = 20.sp, fontFamily = jakarta, fontWeight = FontWeight.Bold)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Image(painter = painterResource(R.drawable.jejak_hiking_status_figma), contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(phase, color = accent, fontSize = 12.sp, lineHeight = 20.sp, fontFamily = jakarta)
                    }
                }
                Text(
                    text = buildAnnotatedString {
                        if (uiState.isHistory) {
                            append("${uiState.activeTicket?.masukDate.orEmpty()} – ${uiState.activeTicket?.keluarDate.orEmpty()}\n")
                            append("${uiState.postCheckpoints.count { it.state == CheckpointState.Completed }} kunjungan pos memiliki rekaman tim. Hanya riwayat, tanpa pencatatan baru.")
                        } else if (minutes != null) {
                            append("Estimasi ")
                            withStyle(SpanStyle(color = accent)) { append("$minutes Menit") }
                            append(" menuju pemberhentian berikutnya.")
                        } else if (uiState.postCheckpoints.isNotEmpty() && uiState.postCheckpoints.all { it.state == CheckpointState.Completed }) {
                            append("Seluruh pos telah dikunjungi. Konfirmasi turun dilakukan oleh petugas.")
                        } else {
                            append("Estimasi menuju pemberhentian berikutnya belum tersedia.")
                        }
                    },
                    color = JejakWhite, fontSize = 12.sp, lineHeight = 18.sp, fontFamily = jakarta
                )
            }
        }
    }
}

/** Nama gate tidak disimpan di JejakTicketUi \u2014 pakai label masuk sebagai pengganti. */
private fun gateNameFrom(ticket: JejakTicketUi): String = ticket.masukDate

@Composable
private fun DaySelector(
    days: List<JejakDayUi>,
    onDaySelected: (Int) -> Unit = {},
    today: String = JejakTimelineMapper.today()
) {
    if (days.isEmpty()) return
    val listState = rememberLazyListState()
    val selectedIndex = days.indexOfFirst { it.selected }.coerceAtLeast(0)
    LaunchedEffect(selectedIndex, days.size) { listState.scrollToItem(selectedIndex) }
    LazyRow(
        state = listState,
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        itemsIndexed(days, key = { _, day -> day.isoDate.ifBlank { day.title } }) { index, day ->
            Column(
                modifier = Modifier.width(96.dp)
                    .selectable(selected = day.selected, role = Role.Tab, onClick = { onDaySelected(index) }),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    color = if (day.selected) JejakWhite else JejakBackground
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(day.title, color = if (day.selected) JejakBlue else JejakTextSubtle,
                            fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text(day.date, color = if (day.selected) JejakBlue else JejakTextSecondary,
                            fontSize = 14.sp)
                        if (!day.isAll && day.isoDate == today) {
                            Text("Hari ini", color = JejakBlue, fontSize = 12.sp)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
                    .background(if (day.selected) JejakBlue else Color.Transparent))
            }
        }
    }
}

/** Baris timeline: header bagian Naik/Turun atau kartu kunjungan. */
private sealed interface TimelineRow {
    data class Header(val title: String) : TimelineRow
    data class Checkpoint(val ui: JejakCheckpointUi) : TimelineRow
}

private fun buildTimelineRows(checkpoints: List<JejakCheckpointUi>): List<TimelineRow> {
    val rows = mutableListOf<TimelineRow>()
    var lastPhase: String? = null
    for (c in checkpoints) {
        val phase = c.phase ?: continue
        if (phase != lastPhase) {
            rows += TimelineRow.Header(if (phase == "naik") "Naik" else "Turun")
            lastPhase = phase
        }
        rows += TimelineRow.Checkpoint(c)
    }
    return rows
}

@Composable
private fun TimelineSectionHeader(title: String) {
    Text(
        text = title,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = JejakTextPrimary,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp)
    )
}

@Composable
private fun TimelineRow(
    item: JejakCheckpointUi,
    onClick: () -> Unit = {}
) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Column(
            modifier = Modifier.width(64.dp).padding(top = 14.dp),
            horizontalAlignment = Alignment.Start
        ) {
            Text(
                text = item.times.firstOrNull() ?: "\u2014",
                fontSize = 16.sp,
                color = JejakBlue,
                fontWeight = FontWeight.Medium
            )
            item.checkedDateLabel?.let { tanggal ->
                Text(
                    text = tanggal,
                    fontSize = 10.sp,
                    lineHeight = 12.sp,
                    color = JejakTextSecondary
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        CheckpointCard(item = item, modifier = Modifier.weight(1f), onClick = onClick)
    }
}

@Composable
private fun CheckpointCard(
    item: JejakCheckpointUi,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val borderColor = when (item.state) {
        CheckpointState.Completed -> JejakGreen
        CheckpointState.Skipped -> JejakDanger
        CheckpointState.Upcoming -> JejakBorder
    }
    val bg = JejakWhite
    val titleColor = when (item.state) {
        CheckpointState.Upcoming -> JejakGreyMid
        CheckpointState.Skipped -> JejakDanger
        CheckpointState.Completed -> JejakTextSubtle
    }
    val descColor = when (item.state) {
        CheckpointState.Skipped -> JejakDanger
        CheckpointState.Completed -> JejakTextSecondary
        else -> JejakGreyMid
    }
    // Label "Berikutnya" terpisah dari warna kartu: warna tetap mengikuti status.
    val statusDescription = when {
        item.checkedAtLabel != null -> item.checkedAtLabel
        item.state == CheckpointState.Skipped -> "Dilewati · tidak check-in"
        item.state == CheckpointState.Upcoming -> "Belum check-in"
        else -> item.description
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .let {
                if (onClick != null) {
                    it.clickable(onClick = onClick)
                } else it
            },
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            StatusDot(state = item.state)
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = item.name,
                        color = titleColor,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (item.isNext) {
                        Spacer(Modifier.width(8.dp))
                        Surface(shape = RoundedCornerShape(6.dp), color = JejakBlue.copy(alpha = 0.12f)) {
                            Text(
                                text = "Berikutnya",
                                color = JejakBlue,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = statusDescription,
                    color = descColor,
                    fontSize = 14.sp
                )
                if (item.memberNames.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    MemberAvatarStack(item.memberNames)
                }
            }
        }
    }
}

@Composable
private fun StatusDot(state: CheckpointState) {
    val (bg, glyph) = when (state) {
        CheckpointState.Completed -> JejakGreen to "\u2713"
        CheckpointState.Skipped -> JejakDanger to "!"
        CheckpointState.Upcoming -> JejakGreyMid to ""
    }
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        if (glyph.isNotEmpty()) {
            Text(
                text = glyph,
                color = JejakWhite,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

/** Warna avatar bergiliran (seperti Figma: merahâ€“oranyeâ€“biru). */
private val MemberAvatarColors = listOf(
    Color(0xFFE57373),
    Color(0xFFFFB74D),
    Color(0xFF64B5F6)
)

/**
 * Avatar anggota bertumpuk ala shadcn/ui: lingkaran 24.dp, saling menimpa 8.dp,
 * diberi cincin putih, isi inisial nama. Maksimal 3 tampil + penanda "+N".
 */
@Composable
private fun MemberAvatarStack(names: List<String>) {
    if (names.isEmpty()) return
    val tampil = names.take(3)
    val sisa = names.size - tampil.size
    Row(
        horizontalArrangement = Arrangement.spacedBy((-8).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        tampil.forEachIndexed { i, nama ->
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(MemberAvatarColors[i % MemberAvatarColors.size])
                    .border(2.dp, JejakWhite, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = memberInitials(nama),
                    color = JejakWhite,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
        if (sisa > 0) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .clip(CircleShape)
                    .background(JejakGreyMid)
                    .border(2.dp, JejakWhite, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+$sisa",
                    color = JejakTextPrimary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

