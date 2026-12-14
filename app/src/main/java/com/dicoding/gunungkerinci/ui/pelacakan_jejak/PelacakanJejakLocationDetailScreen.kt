package com.dicoding.gunungkerinci.ui.pelacakan_jejak

import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import com.dicoding.gunungkerinci.ui.components.ProcessIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dicoding.gunungkerinci.R

@Composable
internal fun PelacakanJejakLocationDetailScreen(
    detail: LocationDetailUi = LocationDetailUi.Default,
    members: List<JejakMemberUi> = emptyList(),
    myPendakiId: String? = null,
    /**
     * true kalau ketua tim DAN dirinya sudah terbukti berada di pos ini.
     * Kalau false, switch kehadiran anggota dinonaktifkan.
     */
    bisaUbahKehadiran: Boolean = false,
    readOnly: Boolean = false,
    historyMode: Boolean = false,
    /** Alasan switch dinonaktifkan, ditampilkan di bawah judul "Cek Anggota". */
    catatanKehadiran: String? = null,
    /** true selagi permintaan kehadiran anggota diproses — toggle dinonaktifkan. */
    isMarkingMember: Boolean = false,
    processingMemberId: String? = null,
    noteScopeKey: String = "",
    savingNoteKey: String? = null,
    noteErrorKey: String? = null,
    noteError: String? = null,
    /** Pesan berhasil penandaan kehadiran anggota. */
    memberMarkMessage: String? = null,
    /** Pesan galat penandaan kehadiran anggota (mis. ditolak server karena bukan ketua). */
    memberMarkErrorMessage: String? = null,
    onBack: () -> Unit,
    onContinueHike: () -> Unit,
    /**
     * Ketua tim mengubah status kehadiran anggota pada pos ini.
     * Dipanggil dengan (pendakiId, checked). Server memverifikasi hak akses,
     * jadi UI tidak perlu tahu siapa ketua.
     */
    onMemberToggle: (pendakiId: String, checked: Boolean) -> Unit = { _, _ -> },
    onMemberNoteSave: (pendakiId: String, note: String) -> Unit = { _, _ -> },
    onMemberNoteDiscard: (pendakiId: String) -> Unit = {}
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFFEAF6FF), JejakWhite, JejakWhite)
                )
            )
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        LocationTopBar(onBack)
        Spacer(Modifier.height(8.dp))
        WelcomeCheckpointCard(
            positionLabel = detail.positionLabel,
        )
        Spacer(Modifier.height(22.dp))
        SectionTitleLocal("Informasi Lokasi")
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CompactInfoCard(R.drawable.jejak_icon_distance, detail.distanceToNextLabel, detail.distanceToNextValue, Modifier.weight(1f))
            CompactInfoCard(R.drawable.jejak_icon_avg_time, "Estimasi rata-rata", detail.averageEstimateValue, Modifier.weight(1f))
        }
        Spacer(Modifier.height(14.dp))
        TrailMapImage(detail.mapImageUrl, detail.positionLabel)
        Spacer(Modifier.height(14.dp))
        LocationInfoGrid(
            altitudeText = detail.altitudeText,
            waterSourceStatus = detail.waterSourceStatus,
            campingStatus = detail.campingStatus,
            mountainStatus = detail.mountainStatus,
            temperatureText = detail.temperatureText,
            distanceToSummitText = detail.distanceToSummitText
        )
        Spacer(Modifier.height(24.dp))
        SectionTitleLocal(if (historyMode) "Riwayat Anggota" else "Cek Anggota")
        Spacer(Modifier.height(6.dp))
        Text(
            text = if (historyMode) "Kehadiran anggota pada pos dan fase yang dipilih." else "Cek kelengkapan anggota tim anda, yang\nsampai bersama pada titik ini.",
            color = JejakTextSecondary,
            fontSize = 14.sp,
            lineHeight = 20.sp
        )
        if (catatanKehadiran != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = catatanKehadiran,
                color = JejakTextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        }
        Spacer(Modifier.height(14.dp))
        if (members.isEmpty()) {
            Text(
                text = "Belum ada data anggota untuk pendakian ini.",
                color = JejakTextSecondary,
                fontSize = 13.sp,
                lineHeight = 18.sp
            )
        } else {
            members.forEachIndexed { index, member ->
                MemberCheckCard(
                    historyMode = historyMode,
                    checkedAt = member.checkedAt,
                    name = member.name + when (if (historyMode) null else member.trackingPhase) {
                        "naik" -> " · Naik"
                        "turun" -> " · Turun"
                        else -> ""
                    },
                    isLeader = member.isLeader,
                    initials = memberInitials(member.name),
                    avatarColor = avatarColorFor(member.name),
                    checked = member.checked,
                    pending = member.pending,
                    processing = isMarkingMember && processingMemberId == member.pendakiId,
                    enabled = !readOnly && !isMarkingMember && member.pendakiId != myPendakiId &&
                        (bisaUbahKehadiran || member.pending),
                    onToggle = { checked -> onMemberToggle(member.pendakiId, checked) },
                    noteKey = "$noteScopeKey:${member.pendakiId}",
                    note = member.note,
                    notePending = member.notePending,
                    noteSaving = savingNoteKey == "$noteScopeKey:${member.pendakiId}",
                    noteEditable = !readOnly && !isMarkingMember && (bisaUbahKehadiran || member.pendakiId == myPendakiId),
                    noteError = noteError.takeIf { noteErrorKey == "$noteScopeKey:${member.pendakiId}" }
                        ?: member.noteRejectedReason,
                    noteRejected = member.noteRejectedReason != null,
                    conflictServerNote = member.conflictServerNote,
                    onNoteSave = { onMemberNoteSave(member.pendakiId, it) },
                    onDiscardRejected = { onMemberNoteDiscard(member.pendakiId) },
                )
                if (index != members.lastIndex) {
                    Spacer(Modifier.height(10.dp))
                }
            }
            // Umpan balik penandaan kehadiran anggota (berhasil / ditolak server).
            memberMarkErrorMessage?.let { pesan ->
                Spacer(Modifier.height(10.dp))
                Text(pesan, color = Color(0xFFCF372B), fontSize = 13.sp, lineHeight = 18.sp)
            }
            memberMarkMessage?.let { pesan ->
                Spacer(Modifier.height(10.dp))
                Text(pesan, color = JejakGreen, fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = onContinueHike,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = JejakBlue, contentColor = JejakWhite)
        ) {
            Icon(painterResource(R.drawable.ic_jejak_arrow_right), contentDescription = null, tint = JejakWhite, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (historyMode) "Kembali ke Riwayat" else "Lanjutkan Pendakian", fontWeight = FontWeight.Bold, fontSize = 15.sp)
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun LocationTopBar(onBack: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp),
        contentAlignment = Alignment.Center
    ) {
        Text("Jejak", color = JejakBlue, fontWeight = FontWeight.Bold, fontSize = 22.sp)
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
    }
}

@Composable
private fun WelcomeCheckpointCard(
    positionLabel: String
) {
    // Card sambutan: ilustrasi man_with_map + latar biru langit #559BD4, radius 8.
    // Teks 16.sp semua — "Selamat Datang!" #CCCCCC, "Saat ini anda berada di" #232323,
    // Nama pos dari data lokasi #0169BF.
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(JejakBlueSky)
            .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(R.drawable.man_with_map),
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(width = 100.dp, height = 88.dp)
        )
        Spacer(Modifier.width(14.dp))
        Column(
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Selamat Datang!",
                color = JejakGreyMid,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "Saat ini anda berada di",
                color = JejakTextBody,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = positionLabel,
                color = JejakBlue,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun CompactInfoCard(iconRes: Int, label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.heightIn(min = 76.dp).fillMaxHeight(), shape = RoundedCornerShape(16.dp), color = JejakWhite, border = BorderStroke(1.dp, JejakBorder)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(30.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(label, color = JejakTextSecondary, fontSize = 10.sp, lineHeight = 13.sp)
                Text(value, color = JejakTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LocationInfoGrid(
    altitudeText: String,
    waterSourceStatus: String,
    campingStatus: String,
    mountainStatus: String,
    temperatureText: String,
    distanceToSummitText: String
) {
    val items = listOf(
        Triple("Status Gunung", mountainStatus, R.drawable.ic_mount_fuji),
        Triple("Ketinggian", altitudeText, R.drawable.ic_mountain_location_top),
        Triple("Suhu", temperatureText, R.drawable.ic_temperature_16_filled),
        Triple("Sumber Mata Air", waterSourceStatus, R.drawable.ic_water),
        Triple("Jarak ke Puncak", distanceToSummitText, R.drawable.ic_sort_amount_up_alt),
        Triple("Berkemah", campingStatus, R.drawable.ic_camping),
    )

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items.chunked(3).forEach { baris ->
            Row(
                modifier = Modifier.height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                baris.forEach { (label, value, icon) ->
                    InfoGridItem(label, value, icon, Modifier.weight(1f))
                }
                if (baris.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun InfoGridItem(label: String, value: String, iconRes: Int, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.heightIn(min = 74.dp).fillMaxHeight(),
        shape = RoundedCornerShape(14.dp),
        color = JejakWhite,
        border = BorderStroke(1.dp, JejakBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = null,
                tint = JejakBlue,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(8.dp))
            Text(label, color = JejakTextSecondary, fontSize = 10.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                color = JejakTextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun MemberCheckCard(
    historyMode: Boolean = false,
    checkedAt: String? = null,
    name: String,
    isLeader: Boolean,
    initials: String,
    avatarColor: Color,
    checked: Boolean,
    pending: Boolean,
    processing: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
    noteKey: String,
    note: String,
    notePending: Boolean = false,
    noteSaving: Boolean,
    noteEditable: Boolean,
    noteError: String?,
    noteRejected: Boolean = false,
    conflictServerNote: String? = null,
    onNoteSave: (String) -> Unit,
    onDiscardRejected: () -> Unit = {}
) {
    var noteDraft by rememberSaveable(noteKey, note) { mutableStateOf(note) }
    // `checked` tetap dibaca dari parameter (sumber = server), bukan disalin ke state lokal.
    // Sebelumnya nilai disalin sekali lewat remember → perubahan dari server tidak pernah
    // terlihat. Sekarang switch selalu mencerminkan data server; kalau backend menolak,
    // nilai akan kembali sendiri setelah progress dimuat ulang.
    Surface(shape = RoundedCornerShape(8.dp), color = JejakWhite, border = BorderStroke(1.dp, JejakBorder), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(avatarColor), contentAlignment = Alignment.Center) {
                    Text(initials, color = JejakWhite, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(name, color = JejakTextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    if (isLeader) {
                        Spacer(Modifier.height(3.dp))
                        Text("Ketua Pendaki", color = JejakBlue, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                }
                if (!historyMode) MemberToggle(checked = checked, enabled = enabled, onCheckedChange = onToggle)
            }
            if (historyMode) {
                Spacer(Modifier.height(8.dp))
                Text(
                    if (checked) "Tercatat · ${com.dicoding.gunungkerinci.util.DateTimeFormat.apiWibLongDateTime(checkedAt) ?: "Waktu tidak tersedia"}"
                    else "Tidak tercatat",
                    color = JejakTextSecondary, fontSize = 13.sp
                )
                if (note.isNotBlank()) Text("Catatan: $note", color = JejakTextPrimary, fontSize = 13.sp)
            } else if (!checked) {
                Spacer(Modifier.height(12.dp))
                BasicTextField(
                    value = noteDraft,
                    onValueChange = { noteDraft = it.take(500) },
                    enabled = noteEditable && !noteSaving,
                    textStyle = TextStyle(color = JejakTextPrimary, fontSize = 14.sp, lineHeight = 20.sp),
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp)
                        .border(1.dp, Color(0xFFE0E0E0), RoundedCornerShape(8.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    decorationBox = { field ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Image(painter = painterResource(R.drawable.checkpoint_note_plus_figma), contentDescription = null, modifier = Modifier.size(24.dp))
                            Box(Modifier.weight(1f)) {
                                if (noteDraft.isEmpty()) Text("Tambahkan Catatan", fontSize = 14.sp, color = Color(0xFFB3B3B3))
                                field()
                            }
                        }
                    }
                )
                val showSave = noteDraft.trim() != note || noteSaving || noteRejected
                if (showSave) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (noteRejected && conflictServerNote != null && !noteSaving) {
                            TextButton(onClick = onDiscardRejected, enabled = noteEditable) {
                                Text("Gunakan versi server", color = JejakTextSecondary, fontSize = 12.sp)
                            }
                        }
                        TextButton(onClick = { onNoteSave(noteDraft) }, enabled = noteEditable && !noteSaving) {
                            if (noteSaving) ProcessIndicator("Menyimpan...")
                            else Text(if (noteRejected && noteDraft.trim() == note) "Simpan Ulang" else "Simpan")
                        }
                    }
                }
                if (notePending) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "◷ Catatan menunggu sinkronisasi",
                        color = Color(0xFFB26A00),
                        fontSize = 12.sp
                    )
                }
                noteError?.let { Text(it, color = Color(0xFFCF372B), fontSize = 12.sp) }
                if (noteRejected && conflictServerNote != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Versi server terbaru: \"${conflictServerNote.ifBlank { "(kosong)" }}\"",
                        color = JejakTextSecondary,
                        fontSize = 12.sp
                    )
                }
            }
            if (processing) {
                ProcessIndicator(if (checked) "Membatalkan…" else "Mencatat…")
            }
            if (pending) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "◷ Menunggu sinkronisasi",
                    color = Color(0xFFB26A00),
                    fontSize = 12.sp
                )
            }
        }
    }
}

@Composable
private fun MemberToggle(
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Switch(
        checked = checked,
        enabled = enabled,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = JejakWhite,
            checkedTrackColor = JejakGreen,
            uncheckedThumbColor = JejakWhite,
            uncheckedTrackColor = Color(0xFFE14949),
            uncheckedBorderColor = Color.Transparent,
            checkedBorderColor = Color.Transparent
        )
    )
}

@Composable
private fun SectionTitleLocal(text: String) {
    Text(text, color = JejakTextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
}

/** Warna avatar ditentukan dari nama (deterministik) — bukan nilai hard-code per orang. */
private val AvatarPalette = listOf(
    Color(0xFFE85D74), Color(0xFF2F3A46), Color(0xFFB56B4D),
    Color(0xFF4A7A96), Color(0xFF7A5C9E), Color(0xFF3E7D5A)
)

private fun avatarColorFor(name: String): Color =
    AvatarPalette[((name.hashCode() % AvatarPalette.size) + AvatarPalette.size) % AvatarPalette.size]

@Preview(showBackground = true, widthDp = 412, heightDp = 917)
@Composable
private fun PreviewLocationDetail() {
    PelacakanJejakLocationDetailScreen(
        onBack = {},
        onContinueHike = {}
    )
}
