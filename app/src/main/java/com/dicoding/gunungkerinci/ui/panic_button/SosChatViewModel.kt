package com.dicoding.gunungkerinci.ui.panic_button

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.dicoding.gunungkerinci.data.local.sos.PendingChatEntity
import com.dicoding.gunungkerinci.data.repository.SosChatRepository
import com.dicoding.gunungkerinci.data.repository.SosRepository
import com.dicoding.gunungkerinci.data.sync.SosQueueRule
import com.dicoding.gunungkerinci.data.sync.SyncScheduler
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** Sesi dan antrean dipulihkan hanya untuk akun yang sedang login. */
internal class SosChatViewModel(
    private val sosChatRepository: SosChatRepository,
    private val sosRepository: SosRepository,
    private val syncScheduler: SyncScheduler? = null
) : ViewModel() {
    private val _uiState = MutableStateFlow(SosChatUiState())
    val uiState: StateFlow<SosChatUiState> = _uiState.asStateFlow()
    private var sosId: Int? = null
    private var ownerKey: String? = null
    private var ikutiJob: Job? = null
    private var isRefreshing = false
    private val messagesMutex = Mutex()

    // Periksa sesi dan pesan berkala selama coroutine layar aktif.
    suspend fun pollMessages(token: String) {
        start(token)
        while (currentCoroutineContext().isActive) {
            delay(3_000L)
            if (!isRefreshing && !_uiState.value.isSending) start(token, silent = true)
        }
    }

    // Pulihkan sesi akun dari cache lalu periksa status SOS ke server.
    fun start(token: String, silent: Boolean = false) {
        if (isRefreshing) return
        isRefreshing = true
        if (!silent) _uiState.update { it.copy(isLoading = true) }
        viewModelScope.launch {
            try {
                val owner = sosRepository.resolveOwner(token)
                if (owner == null || !sosRepository.isCurrentSession(token)) {
                    sosId = null
                    ownerKey = null
                    ikutiJob?.cancel()
                    _uiState.value = SosChatUiState(errorMessage = "Identitas akun belum tersedia. Hubungkan internet untuk memuat sesi SOS.")
                    return@launch
                }
                if (ownerKey != owner) {
                    ikutiJob?.cancel()
                    sosId = null
                    ownerKey = owner
                    _uiState.value = SosChatUiState(isLoading = !silent)
                }
                val cached = sosRepository.cachedActive(token)
                if (sosId == null && cached != null) {
                    bindSession(token, owner, cached.id)
                    _uiState.update { it.copy(isSosActive = cached.status in ACTIVE_STATUSES, sessionInfo = "Sesi tersimpan di HP; sedang memeriksa status server.") }
                }
                sosRepository.getActive(token)
                    .onSuccess { active ->
                        if (!sosRepository.isCurrentSession(token)) return@onSuccess
                        if (active == null) {
                            // Riwayat/penolakan yang sudah tampil tetap bisa dibaca, tetapi tidak dikirim lagi.
                            _uiState.update { it.copy(isSosActive = false, sessionInfo = null, errorMessage = "Tidak ada SOS aktif.") }
                        } else {
                            bindSession(token, owner, active.id)
                            _uiState.update { it.copy(isSosActive = true, sessionInfo = null, errorMessage = null) }
                            loadMessages(token, owner, active.id)
                        }
                    }
                    .onFailure { error ->
                        if (error is CancellationException) throw error
                        if (!sosRepository.isCurrentSession(token)) return@onFailure
                        if (error is IOException && cached != null) {
                            bindSession(token, owner, cached.id)
                            _uiState.update { it.copy(isSosActive = cached.status in ACTIVE_STATUSES, errorMessage = null,
                                sessionInfo = if (cached.status in ACTIVE_STATUSES) "Offline: sesi terakhir dipulihkan. Pesan disimpan di HP; status sesi diperiksa saat tersambung."
                                else "Offline: sesi terakhir sudah ditutup. Riwayat dan pesan tertolak tetap tersimpan.") }
                        } else {
                            _uiState.update { it.copy(isSosActive = false, sessionInfo = null,
                                errorMessage = pesanJaringan(error, "Gagal memuat status SOS")) }
                        }
                    }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (sosRepository.isCurrentSession(token)) _uiState.update { it.copy(isSosActive = false, errorMessage = error.message ?: "Proses gagal.") }
            } finally {
                isRefreshing = false
                if (!silent) _uiState.update { it.copy(isLoading = false) }
            }
        }
    }

    // Hubungkan sesi dengan riwayat dan antrean pesan milik akun yang sesuai.
    private fun bindSession(token: String, owner: String, id: Int) {
        if (sosId == id && ownerKey == owner && ikutiJob?.isActive == true) return
        ikutiJob?.cancel()
        sosId = id
        ownerKey = owner
        _uiState.update { it.copy(messages = sosChatRepository.cachedMessages(token, id), queuedMessages = emptyList()) }
        syncScheduler?.scheduleChatSync()
        ikutiJob = viewModelScope.launch {
            var previousCount = 0
            sosChatRepository.observePendingChats(owner, id).collect { queue ->
                if (!matches(token, owner, id)) return@collect
                _uiState.update { it.copy(queuedMessages = queue.map { it.toQueuedUi() }) }
                if (queue.size < previousCount) {
                    _uiState.update { it.copy(queuedInfo = null) }
                    loadMessages(token, owner, id)
                }
                previousCount = queue.size
            }
        }
    }

    fun refresh(token: String) = start(token)

    // Kirim teks pada sesi yang cocok; kegagalan jaringan dapat masuk antrean.
    fun sendText(token: String, text: String) {
        if (_uiState.value.isSending || text.isBlank()) return
        val id = sosId
        val owner = ownerKey
        if (id == null || owner == null || !_uiState.value.isSosActive || !matches(token, owner, id)) {
            _uiState.update { it.copy(errorMessage = "Pesan belum terkirim. Buka sesi SOS aktif untuk akun ini.") }
            return
        }
        _uiState.update { it.copy(isSending = true, errorMessage = null, queuedInfo = null) }
        viewModelScope.launch {
            try {
                sosChatRepository.sendText(token, id, text)
                    .onSuccess { loadMessages(token, owner, id) }
                    .onFailure { error -> antreJikaOffline(token, owner, error, id, "text", text, null) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (matches(token, owner, id)) _uiState.update { it.copy(errorMessage = error.message ?: "Pesan belum terkirim.") }
            } finally {
                if (matches(token, owner, id)) _uiState.update { it.copy(isSending = false) }
            }
        }
    }

    // Siapkan dan kirim gambar untuk sesi yang sesuai.
    fun sendImage(token: String, imageFile: File? = null, caption: String? = null, prepareImage: (suspend () -> File)? = null) {
        if (_uiState.value.isSending) return
        val id = sosId
        val owner = ownerKey
        if (id == null || owner == null || !_uiState.value.isSosActive || !matches(token, owner, id)) {
            _uiState.update { it.copy(errorMessage = "Foto belum terkirim. Buka sesi SOS aktif untuk akun ini.") }
            return
        }
        _uiState.update { it.copy(isSending = true, isPreparingImage = prepareImage != null, errorMessage = null, queuedInfo = null) }
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) { prepareImage?.invoke() ?: imageFile }
                    ?: error("Foto tidak tersedia.")
                if (!matches(token, owner, id)) return@launch
                _uiState.update { it.copy(isPreparingImage = false) }
                sosChatRepository.sendImageFile(token, id, file, caption)
                    .onSuccess { loadMessages(token, owner, id) }
                    .onFailure { error -> antreJikaOffline(token, owner, error, id, "image", caption, file.absolutePath) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                if (matches(token, owner, id)) _uiState.update { it.copy(errorMessage = error.message ?: "Foto belum terkirim.") }
            } finally {
                if (matches(token, owner, id)) _uiState.update { it.copy(isSending = false, isPreparingImage = false) }
            }
        }
    }

    private suspend fun loadMessages(token: String, owner: String, id: Int) = messagesMutex.withLock {
        if (!matches(token, owner, id)) return@withLock
        sosChatRepository.getMessages(token, id)
            .onSuccess { data ->
                if (matches(token, owner, id)) _uiState.update { it.copy(messages = data.messages.orEmpty(), errorMessage = null) }
            }
            .onFailure { error ->
                if (error is CancellationException) throw error
                if (matches(token, owner, id)) _uiState.update { it.copy(errorMessage = pesanJaringan(error, "Gagal memuat pesan")) }
            }
    }

    // Hanya kegagalan jaringan yang dicoba disimpan untuk dikirim ulang.
    private suspend fun antreJikaOffline(token: String, owner: String, error: Throwable, id: Int,
        type: String, content: String?, imagePath: String?) {
        if (error is CancellationException) throw error
        if (!matches(token, owner, id)) return
        if (!SosQueueRule.simpanOffline(error)) {
            _uiState.update { it.copy(errorMessage = pesanJaringan(error, "Pesan belum terkirim")) }
            return
        }
        val saved = sosChatRepository.savePendingChat(owner, id, type, content, imagePath)
        if (saved) syncScheduler?.scheduleChatSync()
        if (matches(token, owner, id)) _uiState.update { it.copy(
            queuedInfo = if (saved) "Pesan disimpan di HP, menunggu koneksi." else null,
            errorMessage = if (saved) null else "Pesan belum tersimpan. Coba lagi."
        ) }
    }

    private fun matches(token: String, owner: String, id: Int) =
        ownerKey == owner && sosId == id && sosRepository.cachedOwner(token) == owner && sosRepository.isCurrentSession(token)

    private fun PendingChatEntity.toQueuedUi() = QueuedChatUi(
        id = id, content = content, isImage = type == "image", imagePath = imagePath,
        timeLabel = com.dicoding.gunungkerinci.util.DateTimeFormat.epochToWibHm(createdAt).orEmpty(),
        rejected = syncStatus == "REJECTED", rejectionReason = rejectionReason
    )

    private companion object {
        val ACTIVE_STATUSES = setOf("active", "acknowledged", "dispatched")
    }
}

internal class SosChatViewModelFactory(
    private val sosChatRepository: SosChatRepository,
    private val sosRepository: SosRepository,
    private val syncScheduler: SyncScheduler? = null
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(SosChatViewModel::class.java)) {
            return SosChatViewModel(sosChatRepository, sosRepository, syncScheduler) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
