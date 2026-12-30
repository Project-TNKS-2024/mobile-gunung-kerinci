
package com.dicoding.gunungkerinci.model

data class NotifikasiListResponse(
    val success: Boolean,
    val message: String?,
    val data: List<NotifikasiData>?,
    val errors: Any?
)

data class NotifikasiSingleResponse(
    val success: Boolean,
    val message: String?,
    val data: NotifikasiData?,
    val errors: Any?
)

data class NotifikasiUnreadCountResponse(
    val success: Boolean,
    val message: String?,
    val data: UnreadCountData?,
    val errors: Any?
)

data class UnreadCountData(
    val unread_count: Int
)

data class NotifikasiData(
    val id: String,
    val type: String?,
    val notifiable_type: String?,
    val notifiable_id: Int?,
    val data: NotifikasiContent,
    val read_at: String?,
    val created_at: String?,
    val updated_at: String?
)

data class NotifikasiContent(
    val title: String?,
    val body: String?,
    val type: String?,
    val booking_id: String?,
    val reason: String?
)
