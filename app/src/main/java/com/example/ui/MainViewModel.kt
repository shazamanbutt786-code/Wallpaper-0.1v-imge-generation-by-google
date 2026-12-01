package com.example.ui

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ads.AdController
import com.example.billing.BillingUiState
import com.example.billing.PlayBillingManager
import com.example.data.AiGenerationEngine
import com.example.data.AiWallpaperService
import com.example.data.CuratedCatalog
import com.example.data.GalleryWallpaper
import com.example.data.GuestLocalStore
import com.example.data.LuminaAppContainer
import com.example.data.LuminaRepository
import com.example.data.OfflineUpscaler
import com.example.data.PromptItem
import com.example.data.UpscaleFactor
import com.example.data.UpscaleResult
import com.example.data.UserProfile
import com.example.data.WallpaperSource
import com.example.data.WallpaperStorageManager
import com.example.data.WallpaperTarget
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private const val TAG = "MainViewModel"
private const val STOP_TIMEOUT_MS = 5000L

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface AiGenUiState {
    data object Idle : AiGenUiState
    data class Loading(val engine: AiGenerationEngine) : AiGenUiState
    data class Success(
        val id: String,
        val bitmap: Bitmap,
        val prompt: String,
        val aspectRatio: String,
        val engine: AiGenerationEngine,
        val isSaved: Boolean = false
    ) : AiGenUiState
    data class Error(
        val message: String,
        val canFallbackToPublicFree: Boolean = false
    ) : AiGenUiState
}

sealed interface UpscaleUiState {
    data object Idle : UpscaleUiState
    data class Processing(val progress: Float, val stage: String) : UpscaleUiState
    data class Ready(val result: UpscaleResult, val isSaved: Boolean = false) : UpscaleUiState
    data class Error(val message: String) : UpscaleUiState
}

class MainViewModel(
    private val repository: LuminaRepository,
    private val guestStore: GuestLocalStore,
    private val storageManager: WallpaperStorageManager,
    private val aiService: AiWallpaperService,
    val billingManager: PlayBillingManager,
    val adController: AdController,
    private val currentUserId: String?
) : ViewModel() {

    val isGuest: Boolean = currentUserId.isNullOrBlank()
    val isAdmin: Boolean = !isGuest && repository.isCurrentUserAdmin()

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 12)
    val events: SharedFlow<String> = _events.asSharedFlow()

    val billingState: StateFlow<BillingUiState> = billingManager.state
    val isRewardedAdReady: StateFlow<Boolean> = adController.isRewardedReady

    // Engine & Favorites persisted locally
    val selectedEngine: StateFlow<AiGenerationEngine> = guestStore.selectedEngine
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), AiGenerationEngine.GEMINI_FLASH_LITE)

    val favoriteWallpaperIds: StateFlow<Set<String>> = guestStore.favoriteWallpaperIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())

    val favoritePromptIds: StateFlow<Set<String>> = guestStore.favoritePromptIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())

    // Studio state
    private val _studioPrompt = MutableStateFlow("")
    val studioPrompt: StateFlow<String> = _studioPrompt.asStateFlow()

    private val _studioTitle = MutableStateFlow("")
    val studioTitle: StateFlow<String> = _studioTitle.asStateFlow()

    private val _studioAspectRatio = MutableStateFlow("9:16")
    val studioAspectRatio: StateFlow<String> = _studioAspectRatio.asStateFlow()

    private val _isEnhancingPrompt = MutableStateFlow(false)
    val isEnhancingPrompt: StateFlow<Boolean> = _isEnhancingPrompt.asStateFlow()

    private val _aiGenState = MutableStateFlow<AiGenUiState>(AiGenUiState.Idle)
    val aiGenState: StateFlow<AiGenUiState> = _aiGenState.asStateFlow()

    private val _sessionGenerations = MutableStateFlow<List<AiGenUiState.Success>>(emptyList())
    val sessionGenerations: StateFlow<List<AiGenUiState.Success>> = _sessionGenerations.asStateFlow()

    private var activeGenerationJob: Job? = null

    // Offline Upscaler state
    private val _upscaleSourceBitmap = MutableStateFlow<Bitmap?>(null)
    val upscaleSourceBitmap: StateFlow<Bitmap?> = _upscaleSourceBitmap.asStateFlow()

    private val _upscaleSourceLabel = MutableStateFlow("Select a wallpaper or device photo")
    val upscaleSourceLabel: StateFlow<String> = _upscaleSourceLabel.asStateFlow()

    private val _upscaleFactor = MutableStateFlow(UpscaleFactor.X2)
    val upscaleFactor: StateFlow<UpscaleFactor> = _upscaleFactor.asStateFlow()

    private val _upscaleSharpness = MutableStateFlow(0.65f)
    val upscaleSharpness: StateFlow<Float> = _upscaleSharpness.asStateFlow()

    private val _upscaleUiState = MutableStateFlow<UpscaleUiState>(UpscaleUiState.Idle)
    val upscaleUiState: StateFlow<UpscaleUiState> = _upscaleUiState.asStateFlow()

    private var activeUpscaleJob: Job? = null

    // Profile stream: Firestore when authenticated, DataStore when Guest
    val userProfile: StateFlow<UiState<UserProfile?>> = if (currentUserId.isNullOrBlank()) {
        guestStore.guestProfileFlow
            .map<UserProfile, UiState<UserProfile?>> { UiState.Success(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
    } else {
        repository.observeUserProfile(currentUserId)
            .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error((firestoreError ?: error).localizedMessage ?: "Failed to load profile"))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)
    }

    val galleryWallpapers: StateFlow<List<GalleryWallpaper>> = if (currentUserId.isNullOrBlank()) {
        guestStore.guestWallpapersFlow
            .map { records ->
                val guestItems = records.map { rec ->
                    GalleryWallpaper(
                        id = rec.id,
                        title = rec.title,
                        category = rec.category,
                        prompt = rec.prompt,
                        resolutionLabel = "${rec.width} × ${rec.height}",
                        isUpscaled = rec.upscaled,
                        isCurated = false,
                        source = WallpaperSource.LocalFile(storageManager.getLocalFile(rec.localFileName))
                    )
                }
                guestItems + CuratedCatalog.curatedWallpapers
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CuratedCatalog.curatedWallpapers)
    } else {
        repository.observeUserWallpapers(currentUserId)
            .map { records ->
                val userItems = records.map { rec ->
                    GalleryWallpaper(
                        id = rec.id,
                        title = rec.title,
                        category = rec.category,
                        prompt = rec.prompt,
                        resolutionLabel = "${rec.width} × ${rec.height}",
                        isUpscaled = rec.upscaled,
                        isCurated = false,
                        source = WallpaperSource.LocalFile(storageManager.getLocalFile(rec.localFileName))
                    )
                }
                userItems + CuratedCatalog.curatedWallpapers
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(CuratedCatalog.curatedWallpapers)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CuratedCatalog.curatedWallpapers)
    }

    val publishedPrompts: StateFlow<List<PromptItem>> = if (currentUserId.isNullOrBlank()) {
        MutableStateFlow(CuratedCatalog.prebuiltAdminPrompts)
    } else {
        repository.observePublishedPrompts()
            .map { remote ->
                remote + CuratedCatalog.prebuiltAdminPrompts.filter { pre ->
                    remote.none { it.title == pre.title }
                }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(CuratedCatalog.prebuiltAdminPrompts)
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CuratedCatalog.prebuiltAdminPrompts)
    }

    val myPrompts: StateFlow<List<PromptItem>> = if (currentUserId.isNullOrBlank()) {
        guestStore.guestPromptsFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())
    } else {
        repository.observeMyPrompts(currentUserId)
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())
    }

    val pendingAdminPrompts: StateFlow<List<PromptItem>> = if (isAdmin) {
        repository.observePendingPromptsForAdmin()
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(emptyList())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())
    } else {
        MutableStateFlow(emptyList())
    }

    val isProActive: StateFlow<Boolean> = combine(userProfile, billingState) { profileState, billing ->
        val profilePro = (profileState as? UiState.Success)?.data?.proActive == true
        profilePro || billing.hasActivePro
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), false)

    val availableCredits: StateFlow<Long> = userProfile.map { state ->
        (state as? UiState.Success)?.data?.aiCredits ?: 5L
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 5L)

    init {
        if (!currentUserId.isNullOrBlank()) {
            viewModelScope.launch {
                repository.ensureUserProfile()
            }
        }
        billingManager.startConnection()
        adController.initialize()
    }

    fun selectAiEngine(engine: AiGenerationEngine) {
        viewModelScope.launch {
            guestStore.setSelectedEngine(engine)
        }
    }

    fun toggleFavoriteWallpaper(wallpaperId: String) {
        viewModelScope.launch {
            guestStore.toggleFavoriteWallpaper(wallpaperId)
        }
    }

    fun toggleFavoritePrompt(promptId: String) {
        viewModelScope.launch {
            guestStore.toggleFavoritePrompt(promptId)
        }
    }

    fun updateStudioPrompt(value: String) {
        _studioPrompt.value = value
    }

    fun updateStudioTitle(value: String) {
        _studioTitle.value = value
    }

    fun updateStudioAspectRatio(ratio: String) {
        _studioAspectRatio.value = ratio
    }

    fun applyPromptFromLibrary(item: PromptItem) {
        _studioPrompt.value = item.promptText
        _studioTitle.value = item.title
        _studioAspectRatio.value = item.aspectRatio
        if (!isGuest) {
            viewModelScope.launch {
                repository.incrementPromptUsage(item.id)
            }
        }
    }

    fun prefillStudioAndRemix(title: String, promptText: String) {
        _studioTitle.value = title
        _studioPrompt.value = promptText
    }

    fun selectSessionGeneration(item: AiGenUiState.Success) {
        _aiGenState.value = item
        _studioPrompt.value = item.prompt
        _studioAspectRatio.value = item.aspectRatio
    }

    fun enhanceCurrentPrompt() {
        val raw = _studioPrompt.value.trim()
        if (raw.length < 3) {
            _events.tryEmit("Enter a short idea first so Gemini can enhance it.")
            return
        }
        viewModelScope.launch {
            _isEnhancingPrompt.value = true
            aiService.enhancePrompt(raw).fold(
                onSuccess = { enhanced ->
                    _studioPrompt.value = enhanced
                    _events.tryEmit("Prompt enhanced with Gemini 3.8 Flash")
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: "Failed to enhance prompt.")
                }
            )
            _isEnhancingPrompt.value = false
        }
    }

    suspend fun enhancePromptText(rawIdea: String): Result<String> {
        val trimmed = rawIdea.trim()
        if (trimmed.length < 3) {
            return Result.failure(IllegalArgumentException("Enter at least 3 characters first."))
        }
        return aiService.enhancePrompt(trimmed)
    }

    fun cancelAiGeneration() {
        activeGenerationJob?.cancel()
        activeGenerationJob = null
        _aiGenState.value = AiGenUiState.Idle
        _events.tryEmit("Generation cancelled")
    }

    fun switchToFreePublicAndRetry() {
        viewModelScope.launch {
            guestStore.setSelectedEngine(AiGenerationEngine.GEMINI_FLASH_LITE)
            generateAiWallpaper(overrideEngine = AiGenerationEngine.GEMINI_FLASH_LITE)
        }
    }

    fun generateAiWallpaper(overrideEngine: AiGenerationEngine? = null) {
        val prompt = _studioPrompt.value.trim()
        if (prompt.length < 5) {
            _aiGenState.value = AiGenUiState.Error("Please enter a more descriptive wallpaper prompt (at least 5 characters).")
            return
        }

        val engine = overrideEngine ?: selectedEngine.value
        val pro = isProActive.value
        val credits = availableCredits.value

        if (engine.usesCredits && !pro && credits <= 0L) {
            _aiGenState.value = AiGenUiState.Error(
                message = "Out of Pro Studio credits. Switch to Nano Banana Lite (free, no credits needed), watch a Rewarded Ad, or upgrade to Pro.",
                canFallbackToPublicFree = true
            )
            return
        }

        val ratio = _studioAspectRatio.value
        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            _aiGenState.value = AiGenUiState.Loading(engine)
            val result = aiService.generateWallpaper(prompt, ratio, engine)
            result.fold(
                onSuccess = { bitmap ->
                    if (engine.usesCredits && !pro) {
                        if (isGuest) {
                            guestStore.updateCreditsAndPro(deltaCredits = -1L)
                        } else {
                            repository.updateCreditsAndPro(deltaCredits = -1L)
                        }
                    }
                    val successState = AiGenUiState.Success(
                        id = "gen_${System.currentTimeMillis()}",
                        bitmap = bitmap,
                        prompt = prompt,
                        aspectRatio = ratio,
                        engine = engine,
                        isSaved = false
                    )
                    _aiGenState.value = successState
                    _sessionGenerations.value = (listOf(successState) + _sessionGenerations.value).take(6)
                },
                onFailure = { error ->
                    val canFallback = engine != AiGenerationEngine.GEMINI_FLASH_LITE
                    _aiGenState.value = AiGenUiState.Error(
                        message = error.localizedMessage ?: "AI image generation failed.",
                        canFallbackToPublicFree = canFallback
                    )
                }
            )
        }
    }

    fun saveGeneratedWallpaperToLibrary() {
        val current = _aiGenState.value as? AiGenUiState.Success ?: return
        if (current.isSaved) {
            _events.tryEmit("Already saved to your gallery.")
            return
        }
        viewModelScope.launch {
            try {
                val fileName = "ai_${System.currentTimeMillis()}.jpg"
                storageManager.saveBitmapLocally(current.bitmap, fileName)
                val title = _studioTitle.value.trim().ifBlank {
                    current.prompt.split(" ").take(3).joinToString(" ").ifBlank { "AI Creation" }
                }
                if (isGuest) {
                    guestStore.saveWallpaper(
                        title = title,
                        prompt = current.prompt,
                        category = "AI Studio",
                        localFileName = fileName,
                        width = current.bitmap.width,
                        height = current.bitmap.height,
                        upscaled = false
                    )
                    val updated = current.copy(isSaved = true)
                    _aiGenState.value = updated
                    _sessionGenerations.value = _sessionGenerations.value.map { if (it.id == updated.id) updated else it }
                    _events.tryEmit("Saved locally to My Wallpapers")
                } else {
                    repository.saveWallpaperRecord(
                        title = title,
                        prompt = current.prompt,
                        category = "AI Studio",
                        localFileName = fileName,
                        width = current.bitmap.width,
                        height = current.bitmap.height,
                        upscaled = false
                    ).fold(
                        onSuccess = {
                            val updated = current.copy(isSaved = true)
                            _aiGenState.value = updated
                            _sessionGenerations.value = _sessionGenerations.value.map { if (it.id == updated.id) updated else it }
                            _events.tryEmit("Saved to My Wallpapers")
                        },
                        onFailure = { err ->
                            _events.tryEmit(err.localizedMessage ?: "Failed to save wallpaper metadata.")
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Save generated wallpaper failed", e)
                _events.tryEmit(e.localizedMessage ?: "Failed to save wallpaper locally.")
            }
        }
    }

    fun applyWallpaperFromGallery(wallpaper: GalleryWallpaper, target: WallpaperTarget) {
        viewModelScope.launch {
            val bitmap = storageManager.loadBitmapFromSource(wallpaper.source)
            if (bitmap == null) {
                _events.tryEmit("Unable to load wallpaper image.")
                return@launch
            }
            storageManager.applyWallpaper(bitmap, target).fold(
                onSuccess = { _events.tryEmit("Wallpaper applied to ${target.name.lowercase()} screen!") },
                onFailure = { err -> _events.tryEmit(err.localizedMessage ?: "Failed to apply wallpaper.") }
            )
        }
    }

    fun applyBitmapAsWallpaper(bitmap: Bitmap, target: WallpaperTarget) {
        viewModelScope.launch {
            storageManager.applyWallpaper(bitmap, target).fold(
                onSuccess = { _events.tryEmit("Wallpaper applied!") },
                onFailure = { err -> _events.tryEmit(err.localizedMessage ?: "Failed to apply wallpaper.") }
            )
        }
    }

    fun exportGalleryWallpaper(wallpaper: GalleryWallpaper) {
        viewModelScope.launch {
            val bitmap = storageManager.loadBitmapFromSource(wallpaper.source)
            if (bitmap == null) {
                _events.tryEmit("Unable to load wallpaper for export.")
                return@launch
            }
            storageManager.exportToDeviceGallery(bitmap, wallpaper.title).fold(
                onSuccess = { msg -> _events.tryEmit(msg) },
                onFailure = { err -> _events.tryEmit(err.localizedMessage ?: "Export failed.") }
            )
        }
    }

    fun exportBitmapToPhotos(bitmap: Bitmap, title: String) {
        viewModelScope.launch {
            storageManager.exportToDeviceGallery(bitmap, title).fold(
                onSuccess = { msg -> _events.tryEmit(msg) },
                onFailure = { err -> _events.tryEmit(err.localizedMessage ?: "Export failed.") }
            )
        }
    }

    fun deleteUserWallpaper(wallpaper: GalleryWallpaper) {
        if (wallpaper.isCurated) return
        viewModelScope.launch {
            if (wallpaper.source is WallpaperSource.LocalFile) {
                storageManager.deleteLocalFile(wallpaper.source.file.name)
            }
            if (isGuest) {
                guestStore.deleteWallpaper(wallpaper.id)
                _events.tryEmit("Wallpaper removed")
            } else {
                repository.deleteWallpaperRecord(wallpaper.id).fold(
                    onSuccess = { _events.tryEmit("Wallpaper removed") },
                    onFailure = { err -> _events.tryEmit(err.localizedMessage ?: "Delete failed") }
                )
            }
        }
    }

    // Offline Upscaler methods
    fun loadImageForUpscaler(uri: Uri) {
        viewModelScope.launch {
            val bitmap = storageManager.loadBitmapFromUri(uri)
            if (bitmap != null) {
                _upscaleSourceBitmap.value = bitmap
                _upscaleSourceLabel.value = "Device Photo (${bitmap.width}×${bitmap.height})"
                _upscaleUiState.value = UpscaleUiState.Idle
            } else {
                _events.tryEmit("Could not decode the selected photo.")
            }
        }
    }

    fun loadGalleryWallpaperForUpscaler(wallpaper: GalleryWallpaper) {
        viewModelScope.launch {
            val bitmap = storageManager.loadBitmapFromSource(wallpaper.source)
            if (bitmap != null) {
                _upscaleSourceBitmap.value = bitmap
                _upscaleSourceLabel.value = "${wallpaper.title} (${bitmap.width}×${bitmap.height})"
                _upscaleUiState.value = UpscaleUiState.Idle
            } else {
                _events.tryEmit("Could not load wallpaper image.")
            }
        }
    }

    fun loadSampleForUpscaler() {
        val firstCurated = CuratedCatalog.curatedWallpapers.firstOrNull() ?: return
        loadGalleryWallpaperForUpscaler(firstCurated)
    }

    fun loadBitmapForUpscaler(bitmap: Bitmap, label: String) {
        _upscaleSourceBitmap.value = bitmap
        _upscaleSourceLabel.value = "$label (${bitmap.width}×${bitmap.height})"
        _upscaleUiState.value = UpscaleUiState.Idle
    }

    fun setUpscaleFactor(factor: UpscaleFactor) {
        _upscaleFactor.value = factor
    }

    fun setUpscaleSharpness(value: Float) {
        _upscaleSharpness.value = value
    }

    fun runOfflineUpscale() {
        val source = _upscaleSourceBitmap.value
        if (source == null) {
            _events.tryEmit("Choose a wallpaper or pick a photo first.")
            return
        }
        val factor = _upscaleFactor.value
        val sharpness = _upscaleSharpness.value

        activeUpscaleJob?.cancel()
        activeUpscaleJob = viewModelScope.launch {
            _upscaleUiState.value = UpscaleUiState.Processing(0.05f, "Starting offline engine…")
            try {
                val result = OfflineUpscaler.upscaleOffline(
                    source = source,
                    factor = factor,
                    sharpnessAmount = sharpness,
                    onProgress = { progress, stage ->
                        _upscaleUiState.value = UpscaleUiState.Processing(progress, stage)
                    }
                )
                _upscaleUiState.value = UpscaleUiState.Ready(result, isSaved = false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Offline upscale failed", e)
                _upscaleUiState.value = UpscaleUiState.Error(e.localizedMessage ?: "Upscaling failed.")
            }
        }
    }

    fun saveUpscaledWallpaper() {
        val state = _upscaleUiState.value as? UpscaleUiState.Ready ?: return
        if (state.isSaved) {
            _events.tryEmit("Already saved to your gallery.")
            return
        }
        viewModelScope.launch {
            try {
                val fileName = "upscaled_${System.currentTimeMillis()}.jpg"
                storageManager.saveBitmapLocally(state.result.upscaledBitmap, fileName)
                if (isGuest) {
                    guestStore.saveWallpaper(
                        title = "Upscaled ${state.result.factor.label}",
                        prompt = "Offline ${state.result.factor.label} enhanced wallpaper",
                        category = "Upscaled",
                        localFileName = fileName,
                        width = state.result.targetWidth,
                        height = state.result.targetHeight,
                        upscaled = true
                    )
                    _upscaleUiState.value = state.copy(isSaved = true)
                    _events.tryEmit("Saved upscaled wallpaper locally!")
                } else {
                    repository.saveWallpaperRecord(
                        title = "Upscaled ${state.result.factor.label}",
                        prompt = "Offline ${state.result.factor.label} enhanced wallpaper",
                        category = "Upscaled",
                        localFileName = fileName,
                        width = state.result.targetWidth,
                        height = state.result.targetHeight,
                        upscaled = true
                    ).fold(
                        onSuccess = {
                            _upscaleUiState.value = state.copy(isSaved = true)
                            _events.tryEmit("Saved upscaled wallpaper to gallery!")
                        },
                        onFailure = { err ->
                            _events.tryEmit(err.localizedMessage ?: "Failed to save metadata.")
                        }
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _events.tryEmit(e.localizedMessage ?: "Failed to save upscaled file.")
            }
        }
    }

    // Prompt Library & Admin moderation methods
    fun createPrompt(
        title: String,
        promptText: String,
        category: String,
        aspectRatio: String,
        submitToPublicAdmin: Boolean
    ) {
        if (isGuest) {
            viewModelScope.launch {
                guestStore.saveGuestPrompt(title, promptText, category, aspectRatio)
                _events.tryEmit(
                    if (submitToPublicAdmin) {
                        "Saved locally! Sign in with Google anytime to submit prompts to Admin."
                    } else {
                        "Prompt saved locally to My Prompts."
                    }
                )
            }
            return
        }
        viewModelScope.launch {
            repository.createPrompt(title, promptText, category, aspectRatio, submitToPublicAdmin).fold(
                onSuccess = {
                    val msg = when {
                        isAdmin && submitToPublicAdmin -> "Published directly to Public Prompt Library!"
                        submitToPublicAdmin -> "Prompt submitted to Admin for public review!"
                        else -> "Prompt saved privately to My Prompts."
                    }
                    _events.tryEmit(msg)
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: "Could not save prompt.")
                }
            )
        }
    }

    fun deleteGuestPrompt(promptId: String) {
        if (!isGuest) return
        viewModelScope.launch {
            guestStore.deleteGuestPrompt(promptId)
            _events.tryEmit("Local prompt removed")
        }
    }

    fun submitPromptToAdmin(promptId: String) {
        if (isGuest) {
            _events.tryEmit("Sign in with Google to submit prompts to Admin.")
            return
        }
        viewModelScope.launch {
            repository.submitPrivatePromptToAdmin(promptId).fold(
                onSuccess = { _events.tryEmit("Submitted to Admin for public review!") },
                onFailure = { err -> _events.tryEmit(err.localizedMessage ?: "Submission failed.") }
            )
        }
    }

    fun moderatePrompt(promptId: String, approve: Boolean) {
        if (isGuest) return
        viewModelScope.launch {
            repository.moderatePrompt(promptId, approve).fold(
                onSuccess = {
                    _events.tryEmit(if (approve) "Prompt approved & published!" else "Prompt rejected.")
                },
                onFailure = { err ->
                    _events.tryEmit(err.localizedMessage ?: "Moderation failed.")
                }
            )
        }
    }

    fun watchRewardedAdForCredits(activity: Activity) {
        adController.showRewardedAd(
            activity = activity,
            onRewardEarned = { bonus ->
                viewModelScope.launch {
                    if (isGuest) {
                        guestStore.updateCreditsAndPro(deltaCredits = bonus.toLong())
                        _events.tryEmit("+$bonus AI credits earned!")
                    } else {
                        repository.updateCreditsAndPro(deltaCredits = bonus.toLong()).fold(
                            onSuccess = { _events.tryEmit("+$bonus AI credits earned!") },
                            onFailure = { _events.tryEmit("Reward earned, syncing credits...") }
                        )
                    }
                }
            },
            onUnavailable = { msg ->
                _events.tryEmit(msg)
            }
        )
    }

    fun launchPlayBillingPurchase(activity: Activity, productId: String) {
        billingManager.launchPurchase(activity, productId)
    }

    override fun onCleared() {
        super.onCleared()
        activeGenerationJob?.cancel()
        activeUpscaleJob?.cancel()
        billingManager.destroy()
    }

    companion object {
        fun provideFactory(appContext: Context, currentUserId: String?): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    val ctx = appContext.applicationContext
                    val container = LuminaAppContainer.get(ctx)

                    lateinit var vmRef: MainViewModel
                    val billing = PlayBillingManager(
                        context = ctx,
                        onProEntitlementChanged = { active ->
                            vmRef.viewModelScope.launch {
                                if (currentUserId.isNullOrBlank()) {
                                    container.guestStore.updateCreditsAndPro(deltaCredits = 0L, proActive = active)
                                } else {
                                    container.repository.updateCreditsAndPro(deltaCredits = 0L, proActive = active)
                                }
                            }
                        },
                        onCreditsPurchased = { added ->
                            vmRef.viewModelScope.launch {
                                if (currentUserId.isNullOrBlank()) {
                                    container.guestStore.updateCreditsAndPro(deltaCredits = added)
                                } else {
                                    container.repository.updateCreditsAndPro(deltaCredits = added)
                                }
                            }
                        }
                    )
                    vmRef = MainViewModel(
                        repository = container.repository,
                        guestStore = container.guestStore,
                        storageManager = container.storageManager,
                        aiService = container.aiService,
                        billingManager = billing,
                        adController = container.adController,
                        currentUserId = currentUserId
                    )
                    vmRef
                }
            }
    }
}
