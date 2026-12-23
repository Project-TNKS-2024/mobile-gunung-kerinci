package com.dicoding.gunungkerinci.ui.peringatan_dini

internal object PeringatanDiniReducer {
    // Stub tahap Red TDD (rekonstruksi siklus Red -> Green)
    fun fromCache(items: List<PeringatanDini>, lastUpdatedAt: String?): PeringatanDiniUiState =
        PeringatanDiniUiState(activeWarning = items.firstOrNull(), popupVisible = false, lastUpdatedAt = lastUpdatedAt, isStale = false)

    fun onNewWarnings(
        current: PeringatanDiniUiState,
        warnings: List<PeringatanDini>,
        lastAutoShownId: Int?
    ): Pair<PeringatanDiniUiState, Int?> =
        current.copy(
            activeWarning = warnings.firstOrNull() ?: PeringatanDini(id = 0, type = "", title = "", description = "", severity = "", createdAt = ""),
            popupVisible = true,
            errorMessage = null
        ) to 0

    fun showPopup(state: PeringatanDiniUiState): PeringatanDiniUiState = state

    fun fromError(
        current: PeringatanDiniUiState,
        message: String?,
        isTerminal: Boolean
    ): PeringatanDiniUiState =
        current.copy(
            activeWarning = if (isTerminal) current.activeWarning else null,
            popupVisible = true,
            errorMessage = message,
            isStale = false
        )

    fun dismissPopup(state: PeringatanDiniUiState): PeringatanDiniUiState =
        state.copy(popupVisible = true)
}
