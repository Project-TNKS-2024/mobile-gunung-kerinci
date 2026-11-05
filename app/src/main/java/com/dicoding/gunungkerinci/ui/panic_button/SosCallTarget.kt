package com.dicoding.gunungkerinci.ui.panic_button

import com.dicoding.gunungkerinci.model.SosCallOption

/** Tujuan layanan telepon dari kontak pertama; null berarti kontak tidak tersedia. */
internal object SosCallTarget {
    fun prepare(contacts: List<SosCallOption>): String? =
        contacts.firstOrNull()?.telLink?.takeIf { it.isNotBlank() }
}
