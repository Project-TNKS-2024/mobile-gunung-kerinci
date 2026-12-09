package com.dicoding.gunungkerinci.ui.panic_button

import com.dicoding.gunungkerinci.model.DisasterReportItem
import com.dicoding.gunungkerinci.model.SosActiveData
import com.dicoding.gunungkerinci.model.SosCallOption
import com.dicoding.gunungkerinci.model.SosChatMessage

/** State layar panic button / SOS. */
internal data class SosUiState(
    val isSending: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null,
    val cooldownSeconds: Int? = null,
    val queuedOffline: Boolean = false,
    val deliveryMessage: String? = null,
    val activeSos: SosActiveData? = null,
    val isLoadingActive: Boolean = false,
    val callOptions: List<SosCallOption> = emptyList(),
    val isLoadingCallOptions: Boolean = false,
    val callOptionsError: String? = null,
    val activeError: String? = null,
    val isPreparingLocation: Boolean = false
)

/** State layar chat SOS. */
internal data class SosChatUiState(
    val isPreparingImage: Boolean = false,
    val messages: List<SosChatMessage> = emptyList(),
    val queuedMessages: List<QueuedChatUi> = emptyList(),
    val queuedInfo: String? = null,
    val sessionInfo: String? = null,
    val isLoading: Boolean = false,
    val isSending: Boolean = false,
    /** Mengikuti status sesi yang diketahui; saat offline status cache perlu diperiksa ulang. */
    val isSosActive: Boolean = false,
    val errorMessage: String? = null
)

/** Pesan lokal yang menunggu atau ditolak, ditampilkan pada percakapan. */
internal data class QueuedChatUi(
    val id: String,
    val content: String?,
    val isImage: Boolean,
    val imagePath: String?,
    val timeLabel: String,
    val rejected: Boolean = false,
    val rejectionReason: String? = null
)

/** State layar laporan bencana. */
internal data class DisasterReportUiState(
    val isLocating: Boolean = false,
    val location: android.location.Location? = null,
    val locationError: String? = null,
    val savedReportId: String? = null,
    val localReports: List<com.dicoding.gunungkerinci.data.local.disaster.PendingDisasterReportEntity> = emptyList(),
    val isPreparingAttachment: Boolean = false,
    val isSending: Boolean = false,
    val successMessage: String? = null,
    val errorMessage: String? = null,
    val reports: List<DisasterReportItem> = emptyList(),
    val isLoadingReports: Boolean = false
)
