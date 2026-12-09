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
internal fun PelacakanJejakTicketContent(
    uiState: PelacakanJejakUiState = PelacakanJejakUiState(),
    onCheckPointClick: () -> Unit = {},
    onOpenTicket: (String) -> Unit = {},
    onOpenHistory: (String) -> Unit = {}
) {
    val activeTicket = uiState.activeTicket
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
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { JejakTopBar(onBack = {}) }
        if (uiState.isLoadingTickets && (activeTicket != null || uiState.finishedTickets.isNotEmpty())) {
            item { ProcessIndicator("Memperbarui...") }
        }
        item { SectionTitle("Tiket Aktif") }
        item {
            when {
                uiState.isLoadingTickets && activeTicket == null && uiState.finishedTickets.isEmpty() -> LoadingTicketCard()
                activeTicket != null -> ActiveTicketCard(
                    ticket = activeTicket,
                    onCheckPointClick = onCheckPointClick,
                    badgeText = activeTicket.status,
                    checkPointEnabled = activeTicket.statusBooking == 6
                )
                else -> EmptyTicketCard(
                    text = uiState.noActiveHikeMessage
                        ?: "Belum ada pendakian aktif. Check-in tiket dulu untuk memakai Pelacakan Jejak."
                )
            }
        }
        item { Spacer(Modifier.height(4.dp)) }
        item { SectionTitle("Tiket Selesai") }
        if (uiState.finishedTickets.isEmpty()) {
            item { EmptyTicketCard(text = "Belum ada tiket selesai.") }
        } else {
            items(uiState.finishedTickets) { ticket ->
                FinishedTicketCard(ticket = ticket, onClick = { ticket.rawBookingId?.let(onOpenHistory) })
            }
        }
    }
}

@Composable
private fun EmptyTicketCard(text: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = JejakWhite,
        border = BorderStroke(1.dp, JejakBorder)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(16.dp),
            fontSize = 13.sp,
            lineHeight = 18.sp,
            color = JejakTextSecondary
        )
    }
}

@Composable
private fun LoadingTicketCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = JejakWhite,
        border = BorderStroke(1.dp, JejakBorder)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 3.dp,
                color = JejakBlue
            )
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        fontSize = 18.sp,
        fontWeight = FontWeight.Bold,
        color = JejakTextPrimary
    )
}

@Composable
internal fun ActiveTicketCard(
    ticket: JejakTicketUi,
    onCheckPointClick: () -> Unit,
    badgeText: String = ticket.status,
    onBadgeClick: (() -> Unit)? = null,
    checkPointEnabled: Boolean = true
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = JejakWhite,
        border = BorderStroke(1.dp, JejakBorder)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                    color = JejakBlue
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = ticket.purchaseLabel,
                                    color = JejakWhite,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = ticket.purchaseDate,
                                    color = JejakWhite,
                                    fontSize = 14.sp
                                )
                            }
                            Surface(
                                modifier = Modifier.then(
                                    if (onBadgeClick != null) Modifier.clickable { onBadgeClick() } else Modifier
                                ),
                                shape = RoundedCornerShape(8.dp),
                                color = JejakYellow
                            ) {
                                Text(
                                    text = badgeText,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    color = JejakTextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        DashedDivider(color = JejakWhite.copy(alpha = 0.6f))
                        Spacer(Modifier.height(12.dp))

                        Row(modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.weight(1f)) {
                                TicketInfoLine("Masuk", ticket.masukDate, light = true)
                                Spacer(Modifier.height(10.dp))
                                TicketInfoLine("Pendaki", ticket.pendakiCount, light = true)
                            }
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                TicketInfoLine("Keluar", ticket.keluarDate, light = true)
                                Spacer(Modifier.height(10.dp))
                                TicketInfoLine("Total Pembayaran", ticket.totalPayment, light = true)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Button(
                    onClick = onCheckPointClick,
                    enabled = checkPointEnabled,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JejakBlue,
                        contentColor = JejakWhite
                    ),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 10.dp)
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_tabler_scan),
                        contentDescription = null,
                        tint = LocalContentColor.current,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = ticket.primaryAction,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun FinishedTicketCard(ticket: JejakTicketUi, onClick: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = JejakWhite,
        border = BorderStroke(1.dp, JejakBorder)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ticket.purchaseLabel,
                        color = JejakBlue,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = ticket.purchaseDate,
                        color = JejakTextPrimary,
                        fontSize = 13.sp
                    )
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = JejakYellow
                ) {
                    Text(
                        text = ticket.status,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        color = JejakTextPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(Modifier.height(12.dp))
            DashedDivider(color = JejakBorder)
            Spacer(Modifier.height(12.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    TicketInfoLine("Masuk", ticket.masukDate, light = false)
                    Spacer(Modifier.height(10.dp))
                    TicketInfoLine("Pendaki", ticket.pendakiCount, light = false)
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    TicketInfoLine("Keluar", ticket.keluarDate, light = false)
                    Spacer(Modifier.height(10.dp))
                    TicketInfoLine("Total Pembayaran", ticket.totalPayment, light = false)
                }
            }

            Spacer(Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(JejakBorder)
            )
            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Detail",
                    color = JejakBlue,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    painter = painterResource(R.drawable.ic_jejak_chevron_right),
                    contentDescription = null,
                    tint = JejakBlue,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
private fun TicketInfoLine(label: String, value: String, light: Boolean) {
    val labelColor = if (light) JejakWhite.copy(alpha = 0.85f) else JejakTextSecondary
    val valueColor = if (light) JejakWhite else JejakTextPrimary
    Column {
        Text(text = label, fontSize = 12.sp, color = labelColor)
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            color = valueColor
        )
    }
}

@Composable
private fun DashedDivider(color: Color) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
    ) {
        drawLine(
            color = color,
            start = Offset(0f, size.height / 2),
            end = Offset(size.width, size.height / 2),
            strokeWidth = 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
        )
    }
}

// ---------- Screen 2: Timeline ----------

