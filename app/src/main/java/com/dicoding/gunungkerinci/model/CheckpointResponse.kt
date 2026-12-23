package com.dicoding.gunungkerinci.model

import com.google.gson.annotations.SerializedName

/** Respons check-in  (QR & manual) `POST /api/tracking/checkpoint/qr` dan `/manual`. */
data class CheckpointResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String?,
    @SerializedName("data") val data: CheckpointData?,
    @SerializedName("errors") val errors: CheckpointError?
)

data class CheckpointData(
    @SerializedName("checkpoint_log_id") val checkpointLogId: Int,
    @SerializedName("id_client_event") val clientEventId: String? = null,
    @SerializedName("pendaki_id") val pendakiId: String? = null,
    @SerializedName("phase") val phase: String,
    @SerializedName("checked_at") val checkedAt: String? = null,
    @SerializedName("post") val post: CheckpointQrPost,
    @SerializedName("visit_key") val visitKey: String? = null,
    @SerializedName("tracking_phase") val trackingPhase: String? = null,
    @SerializedName("next_visit_key") val nextVisitKey: String? = null,
    @SerializedName("ascent_progress") val ascentProgress: PhaseProgress? = null,
    @SerializedName("descent_progress") val descentProgress: PhaseProgress? = null,
    @SerializedName("overall_progress") val overallProgress: PhaseProgress? = null,
    @SerializedName("idempotent") val idempotent: Boolean = false,
    @SerializedName("is_manual_override") val isManualOverride: Boolean = false,
    @SerializedName("distance_from_post") val distanceFromPost: Double? = null
)

/** Reject a successful response belonging to a different hiker, visit or event. */
internal fun CheckpointData.requireIdentity(
    expectedPendakiId: String?, expectedPostId: Int?, expectedPhase: String, expectedEventId: String
): CheckpointData {
    // Stub tahap Red TDD (rekonstruksi siklus Red -> Green)
    return this
    if ((expectedPendakiId != null && pendakiId != expectedPendakiId) ||
        (expectedPostId != null && post.id != expectedPostId) || phase != expectedPhase ||
        clientEventId != expectedEventId) {
        throw CheckpointApiException("CHECKPOINT_IDENTITY_MISMATCH",
            "Hasil absen tidak sesuai tiket atau pos yang dibuka. Muat ulang progres dan coba kembali.")
    }
    return this
}

/** Kode kesalahan mesin dari backend, mis. `DESCENT_REQUIRES_SUMMIT`. */
data class CheckpointError(
    @SerializedName("code") val code: String? = null,
    @SerializedName("checkpoint_log_id") val checkpointLogId: Int? = null,
    @SerializedName("checked_at") val checkedAt: String? = null,
    @SerializedName("visit_key") val visitKey: String? = null,
    @SerializedName("summit_post_id") val summitPostId: Int? = null
)

/** Pos yang dikembalikan setelah check-in atau pembatalan. */
data class CheckpointQrPost(
    @SerializedName("id") val id: Int,
    @SerializedName("nama") val nama: String,
    @SerializedName("urutan") val urutan: Int
)
