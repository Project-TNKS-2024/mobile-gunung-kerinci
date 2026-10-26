package com.dicoding.gunungkerinci.ui.panic_button

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import com.dicoding.gunungkerinci.ui.components.ProcessIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val PrimaryBlue = Color(0xFF0169BF)
private val ErrorRed = Color(0xFFF84233)

/** Form laporan bencana di dalam bottom sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DisasterReportSheet(
    uiState: DisasterReportUiState,
    onDismiss: () -> Unit,
    onRequestLocation: () -> Unit,
    onSubmit: (potensi: String, deskripsi: String, lokasi: String, lampiran: Uri?, mime: String?) -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var potensi by remember { mutableStateOf("") }
    var deskripsi by remember { mutableStateOf("") }
    var lokasi by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    var lampiranUri by remember { mutableStateOf<Uri?>(null) }
    var lampiranName by remember { mutableStateOf("") }
    var lampiranMime by remember { mutableStateOf<String?>(null) }
    var lampiranSize by remember { mutableStateOf(0L) }
    val saved = uiState.savedReportId != null
    val editable = !uiState.isSending && !saved
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(uiState.location) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
    }
    LaunchedEffect(Unit) { onRequestLocation() }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        lampiranUri = uri
        lampiranName = uri?.let { context.getFileName(it) }.orEmpty()
        lampiranMime = uri?.let { context.contentResolver.getType(it) }
        lampiranSize = uri?.let { context.getFileSize(it) } ?: 0L
        error = null
    }

    ModalBottomSheet(
        onDismissRequest = { if (!uiState.isSending) onDismiss() },
        sheetState = sheetState,
        containerColor = Color.White
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp)
        ) {
            Text("Laporkan Potensi Bencana", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = PrimaryBlue)
            Spacer(Modifier.height(16.dp))

            FormField("Potensi Bencana", "Contoh: Tanah Longsor", potensi, enabled = editable) { potensi = it }
            Spacer(Modifier.height(8.dp))
            FormField("Deskripsi Lengkap", "Jelaskan apa yang terjadi", deskripsi, minLines = 3, enabled = editable) { deskripsi = it }
            Spacer(Modifier.height(8.dp))
            FormField("Lokasi", "Deskripsikan lokasi dengan rinci", lokasi, minLines = 3, enabled = editable) { lokasi = it }
            Spacer(Modifier.height(8.dp))

            Text("Koordinat lokasi Anda", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Text("GPS dapat bekerja tanpa internet. Pastikan Anda berada di lokasi kejadian.", fontSize = 13.sp)
            val location = uiState.location
            when {
                uiState.isLocating -> ProcessIndicator("Mencari lokasi GPS…")
                location != null -> {
                    Text(String.format(Locale.US, "Lat: %.6f\nLon: %.6f", location.latitude, location.longitude), fontSize = 14.sp)
                    val seconds = ((now - location.time) / 1000).coerceAtLeast(0)
                    Text("Diambil $seconds detik lalu" + if (location.hasAccuracy()) " · Akurasi ±${location.accuracy.toInt()} m" else " · Akurasi tidak tersedia", fontSize = 12.sp)
                    if (!saved && seconds > 300) Text("Lokasi sudah terlalu lama. Ambil lokasi kembali.", color = ErrorRed, fontSize = 13.sp)
                }
                else -> Text(uiState.locationError ?: "Lokasi belum tersedia.", color = ErrorRed, fontSize = 13.sp)
            }
            TextButton(onClick = onRequestLocation, enabled = editable && !uiState.isLocating) {
                Text("Ambil lokasi")
            }
            Spacer(Modifier.height(8.dp))
            LampiranField(name = lampiranName, onPick = { if (editable) picker.launch("image/*") })

            val tampilError = error ?: uiState.errorMessage
            val savedReport = uiState.localReports.firstOrNull { it.id == uiState.savedReportId }
            val tampilSukses = when (savedReport?.syncStatus) {
                "SENT" -> "Laporan bencana sudah terkirim."
                "REJECTED" -> null
                "SYNCING" -> "Laporan tersimpan di HP dan sedang dikirim."
                else -> uiState.successMessage
            }
            if (tampilError != null) {
                Spacer(Modifier.height(12.dp))
                Text(tampilError, fontSize = 13.sp, color = ErrorRed)
            }
            if (tampilSukses != null) {
                Spacer(Modifier.height(12.dp))
                Text(tampilSukses, fontSize = 13.sp, color = Color(0xFF1B8765))
            }

            Spacer(Modifier.height(24.dp))

            Button(
                onClick = {
                    val validasi = DisasterReportValidator.error(potensi, deskripsi, lokasi, lampiranMime, lampiranSize)
                    if (validasi != null) {
                        error = validasi
                        return@Button
                    }
                    error = null
                    onSubmit(potensi, deskripsi, lokasi, lampiranUri, lampiranMime)
                },
                enabled = editable && !uiState.isLocating && uiState.location != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(8.dp),
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
            ) {
                if (uiState.isSending) ProcessIndicator("Menyimpan laporan…") else Text(if (saved) "Laporan tersimpan" else "Simpan dan kirim", fontSize = 16.sp, color = Color.White)
            }
            Text("Laporan disimpan di HP terlebih dahulu, lalu dikirim otomatis saat internet tersedia.", fontSize = 12.sp)
            if (uiState.localReports.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Text("Status laporan dari HP ini", fontWeight = FontWeight.SemiBold)
                uiState.localReports.forEach { report ->
                    val status = when (report.syncStatus) {
                        "SENT" -> "Sudah terkirim"
                        "SYNCING" -> "Sedang dikirim"
                        "REJECTED" -> report.rejectionReason ?: "Ditolak server"
                        else -> "Tersimpan di HP · Menunggu pengiriman"
                    }
                    Spacer(Modifier.height(8.dp))
                    val time = SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("id-ID")).format(Date(report.createdAt))
                    Text("${report.potensiBencana} · $time", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(status, fontSize = 12.sp, color = if (report.syncStatus == "REJECTED") ErrorRed else PrimaryBlue)
                }
            }
        }
    }
}

@Composable
private fun FormField(
    label: String,
    placeholder: String,
    value: String,
    minLines: Int = 1,
    enabled: Boolean = true,
    onValueChange: (String) -> Unit
) {
    Column {
        Row {
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(Modifier.width(4.dp))
            Text("*", fontSize = 16.sp, color = ErrorRed)
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = value,
            enabled = enabled,
            onValueChange = onValueChange,
            minLines = minLines,
            placeholder = { Text(placeholder, color = Color(0xFFCCCCCC)) },
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = Color.Transparent,
                focusedBorderColor = Color.Transparent,
                focusedPlaceholderColor = Color(0xFFCCCCCC),
                unfocusedPlaceholderColor = Color(0xFFCCCCCC)
            ),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFFE0E0E0), RoundedCornerShape(8.dp))
        )
    }
}

@Composable
private fun LampiranField(name: String, onPick: () -> Unit) {
    Column {
        Row {
            Text("Lampiran", fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            Spacer(Modifier.width(4.dp))
            Text("*", fontSize = 16.sp, color = ErrorRed)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, Color(0xFFE0E0E0), RoundedCornerShape(8.dp))
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Text(
                "Pilih File",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryBlue,
                modifier = Modifier.clickable { onPick() }
            )
            Spacer(Modifier.width(16.dp))
            Text(
                text = name.ifBlank { "Pilih Foto" },
                fontSize = 14.sp,
                color = if (name.isBlank()) Color(0xFFCCCCCC) else Color(0xFF1E1E1E)
            )
        }
    }
}

private fun android.content.Context.getFileName(uri: Uri): String {
    contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (idx >= 0 && cursor.moveToFirst()) return cursor.getString(idx)
    }
    return uri.lastPathSegment ?: "lampiran_bencana.jpg"
}

private fun android.content.Context.getFileSize(uri: Uri): Long {
    contentResolver.query(uri, null, null, null, null)?.use { cursor ->
        val idx = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (idx >= 0 && cursor.moveToFirst()) return cursor.getLong(idx)
    }
    return 0L
}
