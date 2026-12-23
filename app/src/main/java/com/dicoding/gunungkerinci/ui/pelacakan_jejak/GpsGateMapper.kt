package com.dicoding.gunungkerinci.ui.pelacakan_jejak

import com.dicoding.gunungkerinci.model.GpsNearestPost

internal object GpsGateMapper {
    // Stub tahap Red TDD (rekonstruksi siklus Red -> Green)
    fun toGateState(nearest: GpsNearestPost): GpsGateState =
        GpsGateState.LuarRadius(postId = 0, postName = "", distanceMeters = 0.0, radiusMeter = 0)
}
