package com.dicoding.gunungkerinci.ui.pelacakan_jejak

import com.dicoding.gunungkerinci.model.TrackingPost

internal data class LocationDetailUi(
    val positionLabel: String,
    val postLabel: String,
    val placeName: String,
    val altitudeText: String,
    val distanceToNextLabel: String,
    val distanceToNextValue: String,
    val averageEstimateValue: String,
    val statusText: String,
    val checkpointDescription: String,
    val mountainStatus: String,
    val waterSourceStatus: String,
    val campingStatus: String,
    val temperatureText: String = "—",
    val distanceToSummitText: String = "—",
    val mapImageUrl: String? = null
) {
    companion object {
        val Default = LocationDetailUi(
            positionLabel = "Lokasi belum tersedia",
            postLabel = "",
            placeName = "Lokasi belum tersedia",
            altitudeText = "- Mdpl",
            distanceToNextLabel = "Jarak menuju pos selanjutnya",
            distanceToNextValue = "-",
            averageEstimateValue = "-",
            statusText = "Belum check-in",
            checkpointDescription = "Checkpoint belum tersedia",
            mountainStatus = "Belum tersedia",
            waterSourceStatus = "Belum diketahui",
            campingStatus = "Belum diketahui"
        )
    }
}

internal object LocationDetailUiMapper {
    fun fromCheckpoint(
        checkpoint: JejakCheckpointUi?,
        allPosts: List<TrackingPost> = emptyList()
    ): LocationDetailUi {
        if (checkpoint == null) return LocationDetailUi.Default

        val nameParts = checkpoint.name.split(":", limit = 2)
        val postLabel = if (nameParts.size == 2) {
            "${nameParts[0].trim()} :"
        } else {
            checkpoint.name
        }
        val placeName = if (nameParts.size == 2) {
            nameParts[1].trim()
        } else {
            checkpoint.name
        }

        // Jarak dan durasi antarpos berasal dari backend, termasuk saat memakai cache offline.
        val sortedPosts = allPosts.sortedBy { it.urutan }
        val currentIndex = if (checkpoint.postId != null) {
            sortedPosts.indexOfFirst { it.id == checkpoint.postId }
        } else {
            sortedPosts.indexOfFirst { it.urutan == checkpoint.order }
        }
        val nextPost = if (currentIndex in 0 until sortedPosts.lastIndex) sortedPosts[currentIndex + 1] else null
        val currentPost = if (currentIndex >= 0) sortedPosts[currentIndex] else null

        // Segmen keluar sudah dinormalisasi arah itinerary (turun memakai segmen mundur).
        val hasVisit = checkpoint.visitKey != null
        val distanceMeters = if (hasVisit) {
            checkpoint.distanceToNextM?.takeIf { it >= 0 }
        } else {
            currentPost?.distanceToNextM?.takeIf { it >= 0 && nextPost != null }
        }
        val estimateMinutes = if (hasVisit) {
            checkpoint.estimatedTimeToNextMinutes?.takeIf { it >= 0 }
        } else {
            currentPost?.estimatedTimeMinutes?.takeIf { it >= 0 && nextPost != null }
        }

        val isLastPost = currentIndex == sortedPosts.lastIndex && sortedPosts.isNotEmpty()
        val isRouteEnd = hasVisit && checkpoint.phase == "turun" && currentIndex == 0

        val distanceText = if (distanceMeters != null) {
            if (distanceMeters >= 1000) {
                String.format(java.util.Locale("id", "ID"), "%.1f km", distanceMeters / 1000.0)
            } else {
                "$distanceMeters m"
            }
        } else if (hasVisit && checkpoint.isSummit) {
            "Puncak"
        } else if (isRouteEnd) {
            "Titik Akhir"
        } else if (isLastPost) {
            "Puncak / Titik Akhir"
        } else {
            "-"
        }

        val estimateText = if (estimateMinutes != null) {
            if (estimateMinutes >= 60) {
                "${estimateMinutes / 60} jam ${estimateMinutes % 60} mnt"
            } else {
                "$estimateMinutes Menit"
            }
        } else if (hasVisit && checkpoint.isSummit) {
            "Puncak Tertinggi"
        } else if (isLastPost) {
            "Puncak Tertinggi"
        } else {
            "-"
        }

        val nextDirectedPost = when {
            !hasVisit -> nextPost
            checkpoint.phase == "turun" || checkpoint.isSummit -> sortedPosts.getOrNull(currentIndex - 1)
            else -> nextPost
        }
        val distanceLabel = when {
            nextDirectedPost != null -> "Jarak menuju ${nextDirectedPost.nama}"
            else -> "Jarak menuju pos selanjutnya"
        }

        val altitudeValue = currentPost?.altitude ?: checkpoint.altitude
        val altitudeFormatted = if (altitudeValue != null && altitudeValue >= 0) "$altitudeValue Mdpl" else "- Mdpl"

        return LocationDetailUi(
            mapImageUrl = if (checkpoint.phase == "turun") {
                currentPost?.mapImageUrlTurun ?: currentPost?.mapImageUrl?.let { url ->
                    // Cache lama menyimpan URL naik; pasangan aset baru memakai nama fase tetap.
                    if (url.contains("/images/trail-maps/kersik-tuo/") && url.endsWith("-naik.webp")) {
                        url.removeSuffix("-naik.webp") + "-turun.webp"
                    } else url
                }
            } else currentPost?.mapImageUrl,
            positionLabel = currentPost?.nama?.takeIf { it.isNotBlank() }
                ?: checkpoint.name.takeIf { it.isNotBlank() }
                ?: "Lokasi belum tersedia",
            postLabel = postLabel,
            placeName = placeName,
            altitudeText = altitudeFormatted,
            distanceToNextLabel = distanceLabel,
            distanceToNextValue = distanceText,
            averageEstimateValue = estimateText,
            statusText = when (checkpoint.state) {
                CheckpointState.Completed -> "Sudah check-in"
                CheckpointState.Skipped -> "Dilewati · tidak check-in"
                CheckpointState.Upcoming -> if (checkpoint.isNext) "Berikutnya · belum check-in" else "Belum check-in"
            },
            checkpointDescription = checkpoint.description,
            mountainStatus = currentPost?.mountainStatus?.takeIf { it.isNotBlank() } ?: "Belum tersedia",
            waterSourceStatus = currentPost?.waterSourceStatus?.takeIf { it.isNotBlank() } ?: "Belum diketahui",
            campingStatus = currentPost?.campingStatus?.takeIf { it.isNotBlank() } ?: "Belum diketahui",
            temperatureText = currentPost?.temperatureC?.takeIf { it.isFinite() }?.let {
                String.format(java.util.Locale.forLanguageTag("id-ID"), "%.1f °C", it)
            } ?: "—",
            distanceToSummitText = currentPost?.distanceToSummitM?.takeIf { it >= 0 }?.let {
                if (it >= 1000) {
                    String.format(java.util.Locale.forLanguageTag("id-ID"), "%.1f km", it / 1000.0)
                } else "$it m"
            } ?: "—"
        )
    }

}
