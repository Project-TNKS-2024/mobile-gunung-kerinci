package com.dicoding.gunungkerinci.ui.panic_button

import android.location.Location
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dicoding.gunungkerinci.data.repository.DisasterReportRepository
import com.dicoding.gunungkerinci.util.LokasiProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

internal class DisasterReportViewModel(private val repository: DisasterReportRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(DisasterReportUiState())
    val uiState: StateFlow<DisasterReportUiState> = _uiState.asStateFlow()
    private var locationJob: Job? = null
    private var reportsJob: Job? = null
    private var observedToken: String? = null

    fun observeReports(token: String) {
        if (observedToken == token && reportsJob?.isActive == true) return
        reportsJob?.cancel()
        if (observedToken != null && observedToken != token) {
            locationJob?.cancel()
            _uiState.value = DisasterReportUiState()
        }
        observedToken = token
        _uiState.update { it.copy(localReports = emptyList()) }
        reportsJob = viewModelScope.launch {
            val owners = repository.owners(token)
            if (owners.isEmpty()) return@launch
            repository.scheduleSync()
            repository.observeLocal(owners).collect { reports ->
                if (repository.isCurrent(token)) _uiState.update { it.copy(localReports = reports) }
                else _uiState.update { it.copy(localReports = emptyList()) }
            }
        }
    }

    fun findLocation(find: suspend () -> Location?) {
        if (_uiState.value.isSending || _uiState.value.savedReportId != null) return
        locationJob?.cancel()
        _uiState.update { it.copy(isLocating = true, location = null, locationError = null) }
        locationJob = viewModelScope.launch {
            try {
                val location = find()
                _uiState.update { it.copy(isLocating = false, location = location,
                    locationError = if (location == null) "Lokasi belum ditemukan. Coba di area terbuka, lalu tekan Ambil lokasi." else null) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                locationUnavailable("Lokasi belum dapat diambil. Periksa izin lokasi dan GPS, lalu coba lagi.")
            }
        }
    }

    fun locationUnavailable(message: String) {
        locationJob?.cancel()
        _uiState.update { it.copy(isLocating = false, location = null, locationError = message) }
    }

    fun submit(token: String, potensi: String, deskripsi: String, lokasi: String, attachmentUri: Uri?, attachmentMime: String?) {
        val state = _uiState.value
        if (state.isSending || state.isLocating || state.savedReportId != null) return
        val validation = DisasterReportValidator.error(potensi, deskripsi, lokasi, attachmentMime)
        if (validation != null) {
            _uiState.update { it.copy(errorMessage = validation) }
            return
        }
        val location = state.location
        val ageMs = location?.let { (SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos) / 1_000_000 }
        if (location == null || ageMs == null || ageMs !in 0..LokasiProvider.UMUR_MAKS_MS || !LokasiProvider.layak(location.time)) {
            locationUnavailable("Lokasi belum tersedia atau sudah terlalu lama. Tekan Ambil lokasi sebelum menyimpan laporan.")
            return
        }
        _uiState.update { it.copy(isSending = true, isPreparingAttachment = attachmentUri != null, errorMessage = null, successMessage = null) }
        viewModelScope.launch {
            try {
                val id = repository.save(token, potensi, deskripsi, lokasi, location, attachmentUri, attachmentMime)
                _uiState.update { it.copy(savedReportId = id, successMessage = "Laporan tersimpan di HP dan menunggu pengiriman. Anda boleh menutup popup ini.") }
                try {
                    repository.scheduleSync()
                } catch (_: IllegalStateException) {
                    _uiState.update { it.copy(successMessage = "Laporan tersimpan di HP. Buka kembali aplikasi untuk melanjutkan pengiriman.") }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val message = if (error is java.io.IOException)
                    "Laporan belum tersimpan. Periksa ruang penyimpanan dan pilih kembali foto."
                else error.message ?: "Laporan belum tersimpan. Coba lagi."
                _uiState.update { it.copy(errorMessage = message) }
            } finally {
                _uiState.update { it.copy(isSending = false, isPreparingAttachment = false) }
            }
        }
    }

    fun loadReports(token: String) {
        observeReports(token)
        if (_uiState.value.isLoadingReports) return
        _uiState.update { it.copy(isLoadingReports = true) }
        viewModelScope.launch {
            try {
                repository.getMyReports(token).onSuccess { reports ->
                    if (repository.isCurrent(token)) _uiState.update { it.copy(reports = reports) }
                }.onFailure { error ->
                    if (error is CancellationException) throw error
                    _uiState.update { it.copy(errorMessage = pesanJaringan(error, "Gagal memuat laporan")) }
                }
            } finally {
                _uiState.update { it.copy(isLoadingReports = false) }
            }
        }
    }

    fun clearMessages() {
        locationJob?.cancel()
        _uiState.update { it.copy(isLocating = false, location = null, locationError = null,
            savedReportId = null, successMessage = null, errorMessage = null) }
    }
}

internal class DisasterReportViewModelFactory(private val disasterReportRepository: DisasterReportRepository) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(DisasterReportViewModel::class.java)) return DisasterReportViewModel(disasterReportRepository) as T
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
