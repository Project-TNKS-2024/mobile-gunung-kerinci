package com.dicoding.gunungkerinci.ui.peringatan_dini

import com.dicoding.gunungkerinci.util.DateTimeFormat

internal object PeringatanDiniSelector {

    private val SEVERITY_RANK = mapOf(
        "critical" to 4,
        "high" to 3,
        "medium" to 2,
        "low" to 1
    )

    private val PRIORITY_COMPARATOR = compareBy<PeringatanDini>(::severityRank)
        .thenBy(::createdEpochMillis)

    // Ambil satu peringatan paling berat; kalau sama, ambil yang paling baru.
    fun select(warnings: List<PeringatanDini>): PeringatanDini? =
        warnings.maxWithOrNull(PRIORITY_COMPARATOR)

    private fun severityRank(warning: PeringatanDini): Int =
        SEVERITY_RANK[warning.severity.lowercase()] ?: 0

    private fun createdEpochMillis(warning: PeringatanDini): Long =
        DateTimeFormat.isoToEpochMillis(warning.createdAt) ?: Long.MIN_VALUE
}
