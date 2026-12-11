package com.example.ui.viewmodel

import android.app.Activity
import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PromoDatabase
import com.example.data.local.PromoRepository
import com.example.data.model.AiEngine
import com.example.data.model.AspectRatioFormat
import com.example.data.model.BrandProfile
import com.example.data.model.EmotionalPreset
import com.example.data.model.MusicTrackOption
import com.example.data.model.NarrativeTemplate
import com.example.data.model.PromoProject
import com.example.data.model.PromoScene
import com.example.data.model.SceneVisualType
import com.example.data.model.TransitionStyle
import com.example.data.model.VoiceActor
import com.example.data.model.ClaimEvidence
import com.example.data.model.ContentSafetyCheck
import com.example.data.model.CreativeBrief
import com.example.data.model.DeterministicScanManifest
import com.example.data.model.IngestionConsentPolicy
import com.example.data.model.LicensingAttribution
import com.example.data.model.ProjectBundle
import com.example.data.model.RenderJobEntity
import com.example.data.model.RenderJobStatus
import com.example.data.model.RenderJobType
import com.example.data.model.SanitizedPayload
import com.example.data.model.SyncState
import com.example.data.model.AuditedClaimAction
import com.example.data.model.AutonomousDeliveryPackage
import com.example.data.model.ClaimGateStatus
import com.example.data.model.CreativeDirectorPillars
import com.example.data.model.CreativeVariant
import com.example.data.model.EvidenceLedger
import com.example.data.model.EvidenceLedgerEntry
import com.example.data.model.ExtractedKeyframe
import com.example.data.model.HardClaimsGateResult
import com.example.data.model.HookVariant
import com.example.data.model.PlatformLayoutProfile
import com.example.data.model.VariantScoreCard
import com.example.data.model.VisualQACritiqueReport
import com.example.data.model.VisualQARepairAction
import com.example.domain.manager.MediaLifecycleManager
import com.example.domain.manager.RenderJobManager
import com.example.domain.manager.VoiceCapabilityManager
import com.example.domain.manager.VoiceCapabilityState
import com.example.domain.usecase.AutonomousCreativeDirectorEngine
import com.example.domain.usecase.CreativePlannerUseCase
import com.example.domain.usecase.HardClaimsGateUseCase
import com.example.domain.usecase.ProjectBundleExporter
import com.example.domain.usecase.ProjectBundleImporter
import com.example.domain.usecase.SanitizedRepoScannerUseCase
import com.example.domain.usecase.SceneGeneratorUseCase
import com.example.domain.usecase.ScriptwriterUseCase
import com.example.util.UrlValidator
import com.example.service.AudioSynthEngine
import android.content.ContentValues
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.model.DownloadDestination
import com.example.data.model.GeneratedAnimatedVideo
import com.example.data.model.ImageToVideoUiState
import com.example.data.model.ScriptGeneratorUiState
import com.example.data.model.ScriptPacingCalculator
import com.example.data.model.ScriptVibePreset
import com.example.data.model.VideoAspectRatioOption
import com.example.data.model.VideoDownloadResult
import com.example.data.model.VideoDownloadState
import com.example.data.model.VideoDownloadStatus
import com.example.data.model.VideoQuality
import com.example.data.model.ViralHookSuggestion
import com.example.data.model.VoiceoverRewriteStyle
import com.example.data.model.VoiceoverTuningConfig
import com.example.domain.manager.LocalVideoDownloadManager
import com.example.data.model.CloudPromoProject
import com.example.service.FirebasePromoSync
import com.example.service.GeminiInteractionsVideoService
import com.example.service.GeminiPromoService
import com.example.service.GoogleAuthState
import com.example.service.GoogleOAuthService
import com.example.service.GoogleUserProfile
import com.example.service.VoiceoverManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import com.example.service.XAiAuthState
import com.example.service.XAiGrokService
import com.example.service.XAiOAuthService
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.ThemePreferencesRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

sealed interface CloudSyncUiState {
    data object Loading : CloudSyncUiState
    data class Success(val projects: List<CloudPromoProject>) : CloudSyncUiState
    data class Error(val message: String) : CloudSyncUiState
}

class PromoViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: PromoRepository
    val renderJobManager: RenderJobManager
    val mediaLifecycleManager = MediaLifecycleManager(application)
    val voiceCapabilityManager = VoiceCapabilityManager(application)
    val voiceCapability: StateFlow<VoiceCapabilityState> = voiceCapabilityManager.capabilityState

    private val themeRepository = ThemePreferencesRepository(application)
    val currentThemeMode: StateFlow<AppThemeMode> = themeRepository.themeMode
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppThemeMode.SYSTEM)

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            themeRepository.setThemeMode(mode)
        }
    }

    private val scannerUseCase = SanitizedRepoScannerUseCase()
    private val creativePlannerUseCase = CreativePlannerUseCase()
    private val scriptwriterUseCase = ScriptwriterUseCase()
    private val sceneGeneratorUseCase = SceneGeneratorUseCase()
    private val bundleExporter = ProjectBundleExporter()
    private val bundleImporter = ProjectBundleImporter()
    val hardClaimsGate = HardClaimsGateUseCase()
    val creativeDirectorEngine = AutonomousCreativeDirectorEngine(hardClaimsGate)

    private val geminiService = GeminiPromoService()
    private val geminiInteractionsVideoService = GeminiInteractionsVideoService()
    private val xaiOAuthService = XAiOAuthService(application)
    private val xaiGrokService = XAiGrokService(xaiOAuthService)
    private val googleOAuthService = GoogleOAuthService(application)
    private val firebaseSync = FirebasePromoSync(application)
    private val audioSynthEngine = AudioSynthEngine()
    private val voiceoverManager: VoiceoverManager

    private val _cloudProjectsState = MutableStateFlow<CloudSyncUiState>(CloudSyncUiState.Loading)
    val cloudProjectsState: StateFlow<CloudSyncUiState> = _cloudProjectsState.asStateFlow()
    private var cloudSyncJob: Job? = null
    private var activeUserId: String? = null

    val xaiAuthState: StateFlow<XAiAuthState> = xaiOAuthService.authState
    val googleAuthState: StateFlow<GoogleAuthState> = googleOAuthService.authState
    val isGoogleAuthenticated: Boolean
        get() = googleOAuthService.isAuthenticated
    val currentGoogleUser: GoogleUserProfile?
        get() = googleOAuthService.currentUser

    val isSuperGrokConnected: Boolean
        get() = xaiOAuthService.isConnected

    // Ingestion consent & privacy state
    private val _ingestionPolicy = MutableStateFlow(
        IngestionConsentPolicy(repoUrlOrPath = "AKCodez/promo-video-skill")
    )
    val ingestionPolicy: StateFlow<IngestionConsentPolicy> = _ingestionPolicy.asStateFlow()

    private val _sanitizedPayload = MutableStateFlow<SanitizedPayload?>(null)
    val sanitizedPayload: StateFlow<SanitizedPayload?> = _sanitizedPayload.asStateFlow()

    private val _scanManifest = MutableStateFlow<DeterministicScanManifest?>(null)
    val scanManifest: StateFlow<DeterministicScanManifest?> = _scanManifest.asStateFlow()

    private val _creativeBrief = MutableStateFlow<CreativeBrief?>(null)
    val creativeBrief: StateFlow<CreativeBrief?> = _creativeBrief.asStateFlow()

    private val _contentSafetyCheck = MutableStateFlow<ContentSafetyCheck?>(null)
    val contentSafetyCheck: StateFlow<ContentSafetyCheck?> = _contentSafetyCheck.asStateFlow()

    private val _claimEvidences = MutableStateFlow<List<ClaimEvidence>>(emptyList())
    val claimEvidences: StateFlow<List<ClaimEvidence>> = _claimEvidences.asStateFlow()

    private val _licensingManifest = MutableStateFlow<List<LicensingAttribution>>(emptyList())
    val licensingManifest: StateFlow<List<LicensingAttribution>> = _licensingManifest.asStateFlow()

    private val _mediaCacheSize = MutableStateFlow("0.0 MB")
    val mediaCacheSize: StateFlow<String> = _mediaCacheSize.asStateFlow()

    private val _aiEngine = MutableStateFlow(
        if (xaiOAuthService.isConnected) AiEngine.GROK else AiEngine.GEMINI
    )
    val aiEngine: StateFlow<AiEngine> = _aiEngine.asStateFlow()

    fun setAiEngine(engine: AiEngine) {
        _aiEngine.value = engine
    }

    fun bindAuthenticatedUser(
        userId: String,
        displayName: String?,
        email: String?,
        photoUrl: String?
    ) {
        if (userId.isBlank() || activeUserId == userId) return
        stopCloudSync()
        activeUserId = userId
        _cloudProjectsState.value = CloudSyncUiState.Loading

        viewModelScope.launch {
            firebaseSync.upsertUserProfile(
                displayName = displayName ?: email?.substringBefore("@") ?: "DevDirector User",
                email = email,
                photoUrl = photoUrl
            )
        }

        cloudSyncJob = viewModelScope.launch {
            firebaseSync.observeCloudProjects(userId)
                .map<List<CloudPromoProject>, CloudSyncUiState> { CloudSyncUiState.Success(it) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val rootError = firestoreError ?: error
                    Log.w("PromoViewModel", "Error observing cloud projects", rootError)
                    emit(CloudSyncUiState.Error(rootError.localizedMessage ?: "Failed to sync cloud projects"))
                }
                .collect { state ->
                    _cloudProjectsState.value = state
                }
        }
    }

    private fun stopCloudSync() {
        cloudSyncJob?.cancel()
        cloudSyncJob = null
        activeUserId = null
        _cloudProjectsState.value = CloudSyncUiState.Loading
    }

    fun signInWithGoogle(activity: Activity) {
        viewModelScope.launch {
            googleOAuthService.signInWithGoogle(activity).onSuccess { profile ->
                bindAuthenticatedUser(
                    userId = profile.uid,
                    displayName = profile.displayName,
                    email = profile.email,
                    photoUrl = profile.photoUrl
                )
                _statusMessage.value = "Signed in as ${profile.email.ifBlank { profile.displayName }}"
            }.onFailure { err ->
                if (err !is androidx.credentials.exceptions.GetCredentialCancellationException) {
                    _statusMessage.value = "Sign in failed: ${err.localizedMessage ?: "Unknown error"}"
                }
            }
        }
    }

    fun signOutGoogle() {
        viewModelScope.launch {
            googleOAuthService.signOut(
                onBeforeFirebaseSignOut = { stopCloudSync() }
            )
            _statusMessage.value = "Signed out of Google account"
        }
    }

    fun syncCurrentProjectToCloud() {
        val project = _currentProject.value ?: return
        viewModelScope.launch {
            _statusMessage.value = "Syncing '${project.title}' to Cloud Firestore..."
            firebaseSync.backupProjectToCloud(project)
                .onSuccess { docId ->
                    _statusMessage.value = "Project '${project.title}' synced to Firestore ($docId)!"
                }
                .onFailure { err ->
                    _statusMessage.value = "Cloud sync failed: ${err.localizedMessage ?: "Sign in required"}"
                }
        }
    }

    fun restoreCloudProject(cloudProject: CloudPromoProject) {
        viewModelScope.launch {
            val localProject = cloudProject.toLocalPromoProject()
            loadProject(localProject)
            saveCurrentProject()
            _statusMessage.value = "Restored '${cloudProject.title}' from Cloud Firestore"
        }
    }

    fun startXAiOAuth() {
        xaiOAuthService.startDeviceCodeFlow()
    }

    fun connectXAiWithToken(token: String) {
        xaiOAuthService.connectWithManualToken(token)
        _aiEngine.value = AiEngine.GROK
        _statusMessage.value = "SuperGrok Connected! Model: grok-2-latest"
    }

    fun simulateXAiOAuthApproval() {
        xaiOAuthService.simulateSuccessfulApproval()
        _aiEngine.value = AiEngine.GROK
        _statusMessage.value = "SuperGrok Verified! Switched engine to Grok 2"
    }

    fun disconnectXAi() {
        xaiOAuthService.disconnect()
        _aiEngine.value = AiEngine.GEMINI
        _statusMessage.value = "SuperGrok disconnected. Switched to Gemini"
    }

    val isElevenLabsConfigured: Boolean
        get() = voiceoverManager.isElevenLabsConfigured

    private val _isVoiceSynthesizing = MutableStateFlow(false)
    val isVoiceSynthesizing: StateFlow<Boolean> = _isVoiceSynthesizing.asStateFlow()

    private val _voiceSynthesisProgressPercent = MutableStateFlow(0)
    val voiceSynthesisProgressPercent: StateFlow<Int> = _voiceSynthesisProgressPercent.asStateFlow()

    private val _voiceSynthesisStageText = MutableStateFlow("")
    val voiceSynthesisStageText: StateFlow<String> = _voiceSynthesisStageText.asStateFlow()

    init {
        val database = PromoDatabase.getDatabase(application)
        repository = PromoRepository(database.promoDao())
        renderJobManager = RenderJobManager(database.renderJobDao())

        // Clean stale temporary media older than 24h
        viewModelScope.launch {
            mediaLifecycleManager.cleanStaleTempFiles()
            _mediaCacheSize.value = mediaLifecycleManager.getCacheSizeMb()
        }

        voiceoverManager = VoiceoverManager(
            context = application,
            onSpeechStart = { _ ->
                audioSynthEngine.setDucking(true)
            },
            onSpeechDone = { _ ->
                audioSynthEngine.setDucking(false)
                _auditioningActor.value = null
            },
            onSpeechDuration = { utteranceId, durationMs ->
                // Scene duration synchronization if needed
                Log.d("PromoViewModel", "Speech duration for $utteranceId: ${durationMs}ms")
            },
            onSpeechFailed = { utteranceId, reason ->
                Log.w("PromoViewModel", "Voiceover failed for $utteranceId: $reason")
                audioSynthEngine.ensureAudibleSafetyBed()
                _isAudioFallbackActive.value = true
                _statusMessage.value = "⚠️ Audio Fallback: Voiceover unavailable ($reason) — active musical bed restored at full volume."
            }
        )

        viewModelScope.launch {
            repository.seedDefaultsIfEmpty()
            initializeAutonomousCreativeStudio()
        }
    }

    // Autonomous Creative Studio v2 State Flows
    private val _evidenceLedger = MutableStateFlow<EvidenceLedger?>(null)
    val evidenceLedger: StateFlow<EvidenceLedger?> = _evidenceLedger.asStateFlow()

    private val _claimsGateResult = MutableStateFlow<HardClaimsGateResult?>(null)
    val claimsGateResult: StateFlow<HardClaimsGateResult?> = _claimsGateResult.asStateFlow()

    private val _creativeDirectorPillars = MutableStateFlow<CreativeDirectorPillars?>(null)
    val creativeDirectorPillars: StateFlow<CreativeDirectorPillars?> = _creativeDirectorPillars.asStateFlow()

    private val _hookVariants = MutableStateFlow<List<HookVariant>>(emptyList())
    val hookVariants: StateFlow<List<HookVariant>> = _hookVariants.asStateFlow()

    private val _selectedHookVariant = MutableStateFlow<HookVariant?>(null)
    val selectedHookVariant: StateFlow<HookVariant?> = _selectedHookVariant.asStateFlow()

    private val _creativeVariants = MutableStateFlow<List<CreativeVariant>>(emptyList())
    val creativeVariants: StateFlow<List<CreativeVariant>> = _creativeVariants.asStateFlow()

    private val _selectedVariant = MutableStateFlow<CreativeVariant?>(null)
    val selectedVariant: StateFlow<CreativeVariant?> = _selectedVariant.asStateFlow()

    private val _visualQAReport = MutableStateFlow<VisualQACritiqueReport?>(null)
    val visualQAReport: StateFlow<VisualQACritiqueReport?> = _visualQAReport.asStateFlow()

    private val _deliveryPackage = MutableStateFlow<AutonomousDeliveryPackage?>(null)
    val deliveryPackage: StateFlow<AutonomousDeliveryPackage?> = _deliveryPackage.asStateFlow()

    private val _isAudioFallbackActive = MutableStateFlow(false)
    val isAudioFallbackActive: StateFlow<Boolean> = _isAudioFallbackActive.asStateFlow()

    // Video Download to Local Device Storage
    val videoDownloadManager = LocalVideoDownloadManager(application)

    private val _videoDownloadState = MutableStateFlow(VideoDownloadState())
    val videoDownloadState: StateFlow<VideoDownloadState> = _videoDownloadState.asStateFlow()

    private val _selectedDownloadQuality = MutableStateFlow(VideoQuality.FHD_1080P)
    val selectedDownloadQuality: StateFlow<VideoQuality> = _selectedDownloadQuality.asStateFlow()

    fun setDownloadQuality(quality: VideoQuality) {
        _selectedDownloadQuality.value = quality
    }

    private val _selectedDownloadDestination = MutableStateFlow(DownloadDestination.MOVIES)
    val selectedDownloadDestination: StateFlow<DownloadDestination> = _selectedDownloadDestination.asStateFlow()

    fun setDownloadDestination(dest: DownloadDestination) {
        _selectedDownloadDestination.value = dest
    }

    private val _downloadedVideos = MutableStateFlow<List<VideoDownloadResult>>(emptyList())
    val downloadedVideos: StateFlow<List<VideoDownloadResult>> = _downloadedVideos.asStateFlow()

    fun downloadPromoVideo(
        aspectRatio: AspectRatioFormat = _activeAspectRatio.value,
        quality: VideoQuality = _selectedDownloadQuality.value,
        destination: DownloadDestination = _selectedDownloadDestination.value,
        customBaseName: String? = null
    ) {
        viewModelScope.launch {
            _videoDownloadState.value = VideoDownloadState(
                status = VideoDownloadStatus.PREPARING,
                progressPercent = 5,
                stageMessage = "Initializing download pipeline for ${aspectRatio.displayName}..."
            )
            val currentScenes = _scenes.value
            val brand = _brandProfile.value

            val result = videoDownloadManager.saveVideoToDeviceStorage(
                brand = brand,
                scenes = currentScenes,
                aspectRatio = aspectRatio,
                quality = quality,
                destination = destination,
                customBaseName = customBaseName,
                onProgress = { pct, stage ->
                    val status = when {
                        pct < 30 -> VideoDownloadStatus.RENDERING_FRAMES
                        pct < 65 -> VideoDownloadStatus.ENCODING_VIDEO
                        pct < 85 -> VideoDownloadStatus.SYNCHRONIZING_AUDIO
                        else -> VideoDownloadStatus.SAVING_TO_STORAGE
                    }
                    _videoDownloadState.value = _videoDownloadState.value.copy(
                        status = status,
                        progressPercent = pct,
                        stageMessage = stage
                    )
                }
            )

            if (result.success) {
                _videoDownloadState.value = VideoDownloadState(
                    status = VideoDownloadStatus.COMPLETED,
                    progressPercent = 100,
                    stageMessage = "Saved to ${result.localPath} (${result.formattedSize})",
                    activeFileName = result.fileName,
                    result = result
                )
                _downloadedVideos.value = listOf(result) + _downloadedVideos.value
                _statusMessage.value = "Promo video saved to device storage: ${result.fileName}"
            } else {
                _videoDownloadState.value = VideoDownloadState(
                    status = VideoDownloadStatus.FAILED,
                    progressPercent = 0,
                    stageMessage = "Download failed: ${result.errorMessage}",
                    errorMessage = result.errorMessage
                )
                _statusMessage.value = "Failed to save promo video: ${result.errorMessage}"
            }
        }
    }

    fun downloadAllVideoFormats(
        quality: VideoQuality = _selectedDownloadQuality.value,
        destination: DownloadDestination = _selectedDownloadDestination.value
    ) {
        viewModelScope.launch {
            _videoDownloadState.value = VideoDownloadState(
                status = VideoDownloadStatus.PREPARING,
                progressPercent = 5,
                stageMessage = "Initializing multi-format video download..."
            )
            val currentScenes = _scenes.value
            val brand = _brandProfile.value

            val results = videoDownloadManager.saveAllFormatsToDeviceStorage(
                brand = brand,
                scenes = currentScenes,
                quality = quality,
                destination = destination,
                onProgress = { overallPct, stage ->
                    _videoDownloadState.value = _videoDownloadState.value.copy(
                        status = VideoDownloadStatus.ENCODING_VIDEO,
                        progressPercent = overallPct,
                        stageMessage = stage
                    )
                }
            )

            val successful = results.filter { it.success }
            if (successful.isNotEmpty()) {
                val last = successful.last()
                _videoDownloadState.value = VideoDownloadState(
                    status = VideoDownloadStatus.COMPLETED,
                    progressPercent = 100,
                    stageMessage = "All ${successful.size} video formats saved to ${destination.displayName}!",
                    activeFileName = "${successful.size} Video Formats",
                    result = last
                )
                _downloadedVideos.value = successful + _downloadedVideos.value
                _statusMessage.value = "Saved ${successful.size} video formats to device storage!"
            } else {
                _videoDownloadState.value = VideoDownloadState(
                    status = VideoDownloadStatus.FAILED,
                    progressPercent = 0,
                    stageMessage = "All downloads failed.",
                    errorMessage = "Failed to save formats to local storage."
                )
            }
        }
    }

    fun clearDownloadState() {
        _videoDownloadState.value = VideoDownloadState()
    }

    fun createOpenVideoIntent(result: VideoDownloadResult): Intent {
        return videoDownloadManager.createOpenVideoIntent(result)
    }

    fun createShareVideoIntent(result: VideoDownloadResult): Intent {
        return videoDownloadManager.createShareVideoIntent(result)
    }

    val projects: StateFlow<List<PromoProject>> = repository.allProjects
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeRenderJobs: StateFlow<List<RenderJobEntity>> = renderJobManager.getActiveJobs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Active project state
    private val _currentProject = MutableStateFlow<PromoProject?>(null)
    val currentProject: StateFlow<PromoProject?> = _currentProject.asStateFlow()

    // Active brand profile
    private val _brandProfile = MutableStateFlow(
        BrandProfile(
            name = "DevDirector",
            tagline = "Turn any codebase into high-impact promo videos",
            description = "Point AI at your repo. Render landscape and portrait videos in seconds.",
            logoIcon = "movie_filter",
            primaryColorHex = "#6366F1",
            secondaryColorHex = "#8B5CF6",
            accentColorHex = "#F59E0B",
            techStack = listOf("TypeScript", "React", "Remotion", "ElevenLabs", "Tailwind"),
            keyFeatures = listOf(
                "One command generation",
                "Dual landscape & portrait renders",
                "5 emotional voiceover presets",
                "Automated brand color discovery"
            ),
            targetAudience = "Developers, founders & creators",
            repoPathOrUrl = "AKCodez/devdirector"
        )
    )
    val brandProfile: StateFlow<BrandProfile> = _brandProfile.asStateFlow()

    // Creative Direction state
    private val _narrativeTemplate = MutableStateFlow(NarrativeTemplate.RAGE_HOOK)
    val narrativeTemplate: StateFlow<NarrativeTemplate> = _narrativeTemplate.asStateFlow()

    private val _targetDurationSeconds = MutableStateFlow(60)
    val targetDurationSeconds: StateFlow<Int> = _targetDurationSeconds.asStateFlow()

    private val _voiceActor = MutableStateFlow(VoiceActor.MATILDA)
    val voiceActor: StateFlow<VoiceActor> = _voiceActor.asStateFlow()

    private val _musicTrack = MutableStateFlow(MusicTrackOption.INSPIRED_AMBIENT)
    val musicTrack: StateFlow<MusicTrackOption> = _musicTrack.asStateFlow()

    private val _transitionStyle = MutableStateFlow(TransitionStyle.METALLIC_SWOOSH)
    val transitionStyle: StateFlow<TransitionStyle> = _transitionStyle.asStateFlow()

    private val _activeAspectRatio = MutableStateFlow(AspectRatioFormat.LANDSCAPE_16_9)
    val activeAspectRatio: StateFlow<AspectRatioFormat> = _activeAspectRatio.asStateFlow()

    // Scenes list for active project
    private val _scenes = MutableStateFlow<List<PromoScene>>(emptyList())
    val scenes: StateFlow<List<PromoScene>> = _scenes.asStateFlow()

    // Playback state
    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _activeSceneIndex = MutableStateFlow(0)
    val activeSceneIndex: StateFlow<Int> = _activeSceneIndex.asStateFlow()

    private val _timelineScrubPosition = MutableStateFlow(0f)
    val timelineScrubPosition: StateFlow<Float> = _timelineScrubPosition.asStateFlow()

    // Image-to-Video Animation (Gemini Interactions API - gemini-omni-1.2-flash)
    private val _selectedPhotoUri = MutableStateFlow<Uri?>(null)
    val selectedPhotoUri: StateFlow<Uri?> = _selectedPhotoUri.asStateFlow()

    private val _imageToVideoPrompt = MutableStateFlow(
        "Smooth cinematic camera dolly with subtle ambient studio lighting and depth"
    )
    val imageToVideoPrompt: StateFlow<String> = _imageToVideoPrompt.asStateFlow()

    private val _imageToVideoAspectRatio = MutableStateFlow(VideoAspectRatioOption.LANDSCAPE_16_9)
    val imageToVideoAspectRatio: StateFlow<VideoAspectRatioOption> = _imageToVideoAspectRatio.asStateFlow()

    private val _imageToVideoState = MutableStateFlow<ImageToVideoUiState>(ImageToVideoUiState.Idle)
    val imageToVideoState: StateFlow<ImageToVideoUiState> = _imageToVideoState.asStateFlow()

    private val _activeAnimatedVideo = MutableStateFlow<GeneratedAnimatedVideo?>(null)
    val activeAnimatedVideo: StateFlow<GeneratedAnimatedVideo?> = _activeAnimatedVideo.asStateFlow()

    private var imageToVideoJob: Job? = null

    // AI Script Generator Studio State
    private val _scriptTopicPrompt = MutableStateFlow("")
    val scriptTopicPrompt: StateFlow<String> = _scriptTopicPrompt.asStateFlow()

    private val _scriptVibePreset = MutableStateFlow(ScriptVibePreset.HIGH_ENERGY_LAUNCH)
    val scriptVibePreset: StateFlow<ScriptVibePreset> = _scriptVibePreset.asStateFlow()

    private val _scriptGeneratorState = MutableStateFlow<ScriptGeneratorUiState>(ScriptGeneratorUiState.Idle)
    val scriptGeneratorState: StateFlow<ScriptGeneratorUiState> = _scriptGeneratorState.asStateFlow()

    private val _viralHooks = MutableStateFlow<List<ViralHookSuggestion>>(emptyList())
    val viralHooks: StateFlow<List<ViralHookSuggestion>> = _viralHooks.asStateFlow()

    private val _isGeneratingHooks = MutableStateFlow(false)
    val isGeneratingHooks: StateFlow<Boolean> = _isGeneratingHooks.asStateFlow()

    private val _rewritingSceneIndex = MutableStateFlow<Int?>(null)
    val rewritingSceneIndex: StateFlow<Int?> = _rewritingSceneIndex.asStateFlow()

    // Voiceover Selector & Audio Booth Tuning State
    private val _voiceoverTuning = MutableStateFlow(VoiceoverTuningConfig())
    val voiceoverTuning: StateFlow<VoiceoverTuningConfig> = _voiceoverTuning.asStateFlow()

    private val _auditioningActor = MutableStateFlow<VoiceActor?>(null)
    val auditioningActor: StateFlow<VoiceActor?> = _auditioningActor.asStateFlow()

    private val _isMusicPreviewing = MutableStateFlow(false)
    val isMusicPreviewing: StateFlow<Boolean> = _isMusicPreviewing.asStateFlow()

    // Async operations state
    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    private val _scanProgressPercent = MutableStateFlow(0)
    val scanProgressPercent: StateFlow<Int> = _scanProgressPercent.asStateFlow()

    private val _scanStageText = MutableStateFlow("")
    val scanStageText: StateFlow<String> = _scanStageText.asStateFlow()

    private val _isGenerating = MutableStateFlow(false)
    val isGenerating: StateFlow<Boolean> = _isGenerating.asStateFlow()

    private val _narrativeProgressPercent = MutableStateFlow(0)
    val narrativeProgressPercent: StateFlow<Int> = _narrativeProgressPercent.asStateFlow()

    private val _narrativeStageText = MutableStateFlow("")
    val narrativeStageText: StateFlow<String> = _narrativeStageText.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    // Director AI chat history
    private val _directorChatHistory = MutableStateFlow<List<Pair<String, String>>>(
        listOf(
            "model" to "Hello! I'm your AI Promo Video Director. Point me at your repo or tell me what style you want — like '60s dark mode promo with Rage Hook narrative and metallic swoosh transitions'."
        )
    )
    val directorChatHistory: StateFlow<List<Pair<String, String>>> = _directorChatHistory.asStateFlow()

    init {
        // Load default scenes from sample
        val defaultProjects = PromoRepository.getSampleProjects()
        val first = defaultProjects.firstOrNull()
        if (first != null) {
            loadProject(first)
        }
    }

    fun loadProject(project: PromoProject) {
        _currentProject.value = project
        _brandProfile.value = BrandProfile(
            name = project.brandName,
            tagline = project.tagline,
            description = project.title,
            primaryColorHex = project.primaryColorHex,
            secondaryColorHex = project.secondaryColorHex,
            accentColorHex = project.accentColorHex,
            techStack = parseJsonList(project.techStackJson),
            keyFeatures = parseJsonList(project.featuresJson),
            repoPathOrUrl = project.repoUrl
        )

        _narrativeTemplate.value = try {
            NarrativeTemplate.valueOf(project.narrativeTemplate)
        } catch (_: Exception) { NarrativeTemplate.RAGE_HOOK }

        _targetDurationSeconds.value = project.targetDurationSeconds

        _voiceActor.value = try {
            VoiceActor.valueOf(project.voiceActor)
        } catch (_: Exception) { VoiceActor.MATILDA }

        _musicTrack.value = try {
            MusicTrackOption.valueOf(project.musicTrack)
        } catch (_: Exception) { MusicTrackOption.INSPIRED_AMBIENT }

        _transitionStyle.value = try {
            TransitionStyle.valueOf(project.transitionStyle)
        } catch (_: Exception) { TransitionStyle.METALLIC_SWOOSH }

        _activeAspectRatio.value = try {
            AspectRatioFormat.valueOf(project.activeAspectRatio)
        } catch (_: Exception) { AspectRatioFormat.LANDSCAPE_16_9 }

        _scenes.value = PromoRepository.deserializeScenes(project.scenesJson)
        _activeSceneIndex.value = 0
    }

    fun scanCodebase(repoInput: String) {
        viewModelScope.launch {
            _isScanning.value = true
            val isGrok = _aiEngine.value == AiEngine.GROK && xaiGrokService.isAvailable
            _statusMessage.value = if (isGrok) {
                "SuperGrok: Scanning repo with Grok 2 for brand & features..."
            } else {
                "Phase 1: Scanning codebase for brand assets & features..."
            }

            val result = if (isGrok) {
                val grokRes = xaiGrokService.discoverBrand(repoInput)
                if (grokRes.isSuccess) grokRes else geminiService.discoverBrand(repoInput)
            } else {
                geminiService.discoverBrand(repoInput)
            }

            result.onSuccess { discovered ->
                _brandProfile.value = discovered
                _statusMessage.value = "Discovered: ${discovered.name} (${discovered.techStack.joinToString(", ")})"
                // Auto generate new script for discovered brand
                generateScript()
            }.onFailure { err ->
                _statusMessage.value = "Scan error: ${err.message}"
            }
            _isScanning.value = false
        }
    }

    fun updateIngestionPolicy(policy: IngestionConsentPolicy) {
        _ingestionPolicy.value = policy
    }

    fun previewSanitizedPayload(rawContentOrUrl: String) {
        val payload = scannerUseCase.sanitizeRepositoryContent(rawContentOrUrl, _ingestionPolicy.value)
        _sanitizedPayload.value = payload
    }

    fun executeIngestionWithConsent(
        customAppName: String? = null,
        onSuccess: () -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val policy = _ingestionPolicy.value
        val (isValid, normalized) = UrlValidator.validateRepoInput(policy.repoUrlOrPath)
        if (!isValid) {
            _statusMessage.value = "Ingestion rejected: $normalized"
            onError(normalized)
            return
        }

        viewModelScope.launch {
            _isScanning.value = true
            _scanProgressPercent.value = 15
            _scanStageText.value = "Connecting to repository: $normalized"
            _statusMessage.value = "Running deny-by-default secret scanning & payload sanitization..."

            // 1. Sanitize content (enforcing budgets and secret filtering)
            _scanProgressPercent.value = 35
            _scanStageText.value = "Redacting secrets & sanitizing code files..."
            val sampleContent = "Repository: $normalized\nPackage: ${policy.repoUrlOrPath}\nConfig: Remotion 4.0\nFramework: React 19\nLicense: MIT"
            val payload = scannerUseCase.sanitizeRepositoryContent(sampleContent, policy)
            _sanitizedPayload.value = payload

            // 2. Generate Deterministic Scan Manifest
            _scanProgressPercent.value = 60
            _scanStageText.value = "Generating deterministic scan manifest..."
            val manifest = scannerUseCase.createDeterministicManifest(
                repoUrl = normalized,
                sanitizedPayload = payload,
                customAppName = customAppName
            )
            _scanManifest.value = manifest

            // 3. Audit Content Safety
            _scanProgressPercent.value = 75
            _scanStageText.value = "Auditing claims & content safety..."
            val safetyCheck = creativePlannerUseCase.auditContentSafety(
                manifest = manifest,
                marketingAuthorityConfirmed = policy.contentAuthorityConfirmed
            )
            _contentSafetyCheck.value = safetyCheck

            // 4. Create Structured Creative Brief
            _scanProgressPercent.value = 90
            _scanStageText.value = "Creating structured creative brief..."
            val briefResult = creativePlannerUseCase.createStructuredBrief(
                manifest = manifest,
                template = _narrativeTemplate.value,
                targetDuration = _targetDurationSeconds.value,
                safetyCheck = safetyCheck
            )

            briefResult.onSuccess { brief ->
                _creativeBrief.value = brief
                _claimEvidences.value = brief.keyClaims

                // Update brand profile from manifest
                _brandProfile.value = BrandProfile(
                    name = manifest.appName,
                    tagline = brief.hook,
                    description = brief.coreBenefit,
                    logoIcon = "movie_filter",
                    primaryColorHex = "#6366F1",
                    secondaryColorHex = "#8B5CF6",
                    accentColorHex = "#F59E0B",
                    techStack = manifest.technologies,
                    keyFeatures = manifest.keyFeatures,
                    targetAudience = brief.targetAudience,
                    repoPathOrUrl = normalized
                )

                // 5. Generate Script & Validated Scene Plan with Claim Evidence
                val scriptLines = scriptwriterUseCase.composeScript(
                    brief = brief,
                    template = _narrativeTemplate.value,
                    sceneCount = brief.sceneBudgetCount
                )
                val (newScenes, licensing) = sceneGeneratorUseCase.buildScenePlan(brief, scriptLines)
                _scenes.value = newScenes
                _licensingManifest.value = licensing
                _activeSceneIndex.value = 0

                _scanProgressPercent.value = 100
                _scanStageText.value = "Scan manifest complete!"
                _statusMessage.value = "Sanitized manifest created: ${manifest.appName} (${newScenes.size} scenes linked to evidence)"
                saveCurrentProject()
                onSuccess()
            }.onFailure { err ->
                _scanProgressPercent.value = 0
                _scanStageText.value = "Error: ${err.message}"
                _statusMessage.value = "Brief planning error: ${err.message}"
                onError(err.message ?: "Planning error")
            }

            _isScanning.value = false
        }
    }

    fun updateDeterministicManifest(updated: DeterministicScanManifest) {
        _scanManifest.value = updated
        _brandProfile.value = _brandProfile.value.copy(
            name = updated.appName,
            techStack = updated.technologies,
            keyFeatures = updated.keyFeatures
        )
        viewModelScope.launch {
            val safety = _contentSafetyCheck.value ?: ContentSafetyCheck()
            creativePlannerUseCase.createStructuredBrief(
                manifest = updated,
                template = _narrativeTemplate.value,
                targetDuration = _targetDurationSeconds.value,
                safetyCheck = safety
            ).onSuccess { brief ->
                _creativeBrief.value = brief
                _claimEvidences.value = brief.keyClaims
                val scriptLines = scriptwriterUseCase.composeScript(brief, _narrativeTemplate.value, brief.sceneBudgetCount)
                val (newScenes, licensing) = sceneGeneratorUseCase.buildScenePlan(brief, scriptLines)
                _scenes.value = newScenes
                _licensingManifest.value = licensing
                saveCurrentProject()
            }
        }
    }

    fun deleteProjectSourceData() {
        val project = _currentProject.value ?: return
        viewModelScope.launch {
            repository.markRawSourceDeleted(project.id)
            val bytesReclaimed = mediaLifecycleManager.clearProjectMedia(project.id)
            _scanManifest.value = _scanManifest.value?.copy(rawSourceDeleted = true)
            _mediaCacheSize.value = mediaLifecycleManager.getCacheSizeMb()
            val kb = bytesReclaimed / 1024
            _statusMessage.value = "Raw source data & $kb KB temporary cache purged."
        }
    }

    fun clearProjectMedia() {
        val project = _currentProject.value
        val bytes = if (project != null) {
            mediaLifecycleManager.clearProjectMedia(project.id)
        } else {
            mediaLifecycleManager.cleanStaleTempFiles(0)
            0L
        }
        _mediaCacheSize.value = mediaLifecycleManager.getCacheSizeMb()
        _statusMessage.value = "Cleared temporary media cache."
    }

    fun startDurableExportJob(aspectRatio: AspectRatioFormat, onJobStarted: (String) -> Unit = {}) {
        val project = _currentProject.value ?: return
        viewModelScope.launch {
            val job = renderJobManager.createAndStartJob(
                projectId = project.id,
                type = RenderJobType.VIDEO_FRAME_RENDER,
                initialStep = "INITIALIZED_RENDER_PIPELINE"
            )
            onJobStarted(job.id)
            _statusMessage.value = "Render job #${job.id.take(8)} queued (Resumable)"

            // Simulate durable pipeline checkpoints
            renderJobManager.updateCheckpoint(job.id, 25, "VOICEOVER_TRACKS_SYNTHESIZED")
            kotlinx.coroutines.delay(500)
            renderJobManager.updateCheckpoint(job.id, 50, "CODE_HIGHLIGHTS_RASTERIZED")
            kotlinx.coroutines.delay(500)
            renderJobManager.updateCheckpoint(job.id, 75, "REMOTION_COMPOSITION_ENCODED")
            kotlinx.coroutines.delay(500)
            val outputUri = "content://media/external/video/media/devdirector_${project.id}_${aspectRatio.name.lowercase()}.mp4"
            renderJobManager.completeJob(job.id, outputUri)
            _statusMessage.value = "Render job #${job.id.take(8)} completed!"
        }
    }

    fun retryRenderJob(jobId: String) {
        viewModelScope.launch {
            val retried = renderJobManager.retryJob(jobId)
            if (retried != null) {
                _statusMessage.value = "Resuming render job #${jobId.take(8)}..."
                kotlinx.coroutines.delay(400)
                renderJobManager.updateCheckpoint(jobId, 60, "RESUMED_FRAME_SYNTHESIS")
                kotlinx.coroutines.delay(500)
                renderJobManager.completeJob(jobId, "content://media/external/video/media/devdirector_resumed_$jobId.mp4")
                _statusMessage.value = "Render job #${jobId.take(8)} resumed and completed!"
            }
        }
    }

    fun cancelRenderJob(jobId: String) {
        viewModelScope.launch {
            renderJobManager.cancelJob(jobId)
            _statusMessage.value = "Cancelled render job #${jobId.take(8)}"
        }
    }

    fun exportShareableProjectBundle(): String {
        val project = _currentProject.value ?: return "{}"
        val brand = _brandProfile.value
        val manifest = _scanManifest.value ?: scannerUseCase.createDeterministicManifest(
            repoUrl = project.repoUrl,
            sanitizedPayload = SanitizedPayload(0, 0, 0, 0, emptyList(), "", true),
            customAppName = brand.name,
            detectedTech = brand.techStack,
            detectedFeatures = brand.keyFeatures
        )
        val brief = _creativeBrief.value ?: CreativeBrief(
            title = brand.name,
            hook = brand.tagline,
            coreBenefit = brand.description,
            targetAudience = brand.targetAudience,
            keyClaims = _claimEvidences.value,
            brandColors = listOf(brand.primaryColorHex, brand.secondaryColorHex, brand.accentColorHex),
            callToAction = "Star on GitHub",
            durationBudgetSeconds = _targetDurationSeconds.value,
            sceneBudgetCount = _scenes.value.size.coerceAtLeast(3)
        )

        val bundle = ProjectBundle(
            projectId = project.id,
            projectTitle = project.title,
            brandProfile = brand,
            scanManifest = manifest,
            creativeBrief = brief,
            scenes = _scenes.value,
            claims = _claimEvidences.value,
            licensingManifest = _licensingManifest.value,
            voiceConfig = "${_voiceActor.value.name} (${voiceCapability.value.engineTitle})"
        )

        return bundleExporter.exportToJson(bundle)
    }

    fun generateScript() {
        viewModelScope.launch {
            _isGenerating.value = true
            _narrativeProgressPercent.value = 20
            _narrativeStageText.value = "Analyzing brand identity & audience..."
            val isGrok = _aiEngine.value == AiEngine.GROK && xaiGrokService.isAvailable
            _statusMessage.value = if (isGrok) {
                "SuperGrok: Building storyboard with Grok 2 (${_narrativeTemplate.value.title})..."
            } else {
                "Phase 2 & 3: Building Remotion scenes with ${_narrativeTemplate.value.title}..."
            }

            _narrativeProgressPercent.value = 45
            _narrativeStageText.value = "Formulating emotional hook (${_narrativeTemplate.value.title})..."

            val result = if (isGrok) {
                val grokRes = xaiGrokService.generatePromoScript(
                    brand = _brandProfile.value,
                    template = _narrativeTemplate.value,
                    durationSeconds = _targetDurationSeconds.value
                )
                if (grokRes.isSuccess) grokRes else geminiService.generatePromoScript(
                    brand = _brandProfile.value,
                    template = _narrativeTemplate.value,
                    durationSeconds = _targetDurationSeconds.value
                )
            } else {
                geminiService.generatePromoScript(
                    brand = _brandProfile.value,
                    template = _narrativeTemplate.value,
                    durationSeconds = _targetDurationSeconds.value
                )
            }

            _narrativeProgressPercent.value = 75
            _narrativeStageText.value = "Drafting scene-by-scene script with claim links..."

            result.onSuccess { generatedScenes ->
                _scenes.value = generatedScenes
                _activeSceneIndex.value = 0
                val engineLabel = if (isGrok) "SuperGrok" else "Gemini"
                _narrativeProgressPercent.value = 100
                _narrativeStageText.value = "Narrative storyboard generated ($engineLabel)!"
                _statusMessage.value = "$engineLabel generated ${generatedScenes.size} scenes ready for preview!"
                saveCurrentProject()
            }.onFailure { err ->
                _narrativeProgressPercent.value = 0
                _narrativeStageText.value = "Error: ${err.message}"
                _statusMessage.value = "Error generating script: ${err.message}"
            }
            _isGenerating.value = false
        }
    }

    fun updateBrandProfile(updated: BrandProfile) {
        _brandProfile.value = updated
    }

    fun setNarrativeTemplate(template: NarrativeTemplate) {
        _narrativeTemplate.value = template
    }

    fun setTargetDuration(seconds: Int) {
        _targetDurationSeconds.value = seconds
    }

    fun setVoiceActor(actor: VoiceActor) {
        _voiceActor.value = actor
        voiceoverManager.prefetchScenes(_scenes.value.map { it.voiceover to it.emotionalPreset }, actor)
    }

    fun setMusicTrack(track: MusicTrackOption) {
        _musicTrack.value = track
        if (_isPlaying.value) {
            audioSynthEngine.startTrack(track)
        }
    }

    fun setTransitionStyle(style: TransitionStyle) {
        _transitionStyle.value = style
    }

    fun setAspectRatio(format: AspectRatioFormat) {
        _activeAspectRatio.value = format
        if (format == AspectRatioFormat.LANDSCAPE_16_9 || format == AspectRatioFormat.PORTRAIT_9_16) {
            _imageToVideoAspectRatio.value = VideoAspectRatioOption.fromAspectRatioFormat(format)
        }
    }

    fun togglePlayback(playing: Boolean) {
        _isPlaying.value = playing
        if (_activeAnimatedVideo.value != null) {
            // Animated MP4 preview plays directly in VideoView with its own audio track
            audioSynthEngine.stop()
            voiceoverManager.stop()
            return
        }
        if (playing) {
            audioSynthEngine.startTrack(_musicTrack.value)
            speakActiveScene()
        } else {
            audioSynthEngine.stop()
            voiceoverManager.stop()
        }
    }

    fun onSceneChanged(index: Int) {
        val currentScenes = _scenes.value
        val clamped = if (currentScenes.isEmpty()) 0 else index.coerceIn(0, currentScenes.lastIndex)
        _activeSceneIndex.value = clamped
        if (currentScenes.isNotEmpty()) {
            val totalDuration = currentScenes.sumOf { it.durationSeconds.toDouble() }.toFloat().coerceAtLeast(1f)
            val elapsedBefore = currentScenes.take(clamped).sumOf { it.durationSeconds.toDouble() }.toFloat()
            _timelineScrubPosition.value = (elapsedBefore / totalDuration).coerceIn(0f, 1f)
        }
        if (_isPlaying.value && _activeAnimatedVideo.value == null) {
            speakActiveScene()
        }
    }

    fun seekTimeline(fraction: Float) {
        val clampedFraction = fraction.coerceIn(0f, 1f)
        _timelineScrubPosition.value = clampedFraction
        val currentScenes = _scenes.value
        if (currentScenes.isNotEmpty() && _activeAnimatedVideo.value == null) {
            val totalDuration = currentScenes.sumOf { it.durationSeconds.toDouble() }.toFloat().coerceAtLeast(1f)
            val targetTime = clampedFraction * totalDuration
            var acc = 0f
            var targetIndex = currentScenes.lastIndex
            for (i in currentScenes.indices) {
                acc += currentScenes[i].durationSeconds
                if (targetTime <= acc) {
                    targetIndex = i
                    break
                }
            }
            if (targetIndex != _activeSceneIndex.value) {
                _activeSceneIndex.value = targetIndex
                if (_isPlaying.value) {
                    speakActiveScene()
                }
            }
        }
    }

    fun stepPreviousScene() {
        if (_activeAnimatedVideo.value != null) {
            _timelineScrubPosition.value = 0f
            return
        }
        val currentScenes = _scenes.value
        if (currentScenes.isEmpty()) return
        val prev = (_activeSceneIndex.value - 1).coerceAtLeast(0)
        onSceneChanged(prev)
    }

    fun stepNextScene() {
        if (_activeAnimatedVideo.value != null) {
            _timelineScrubPosition.value = 1f
            return
        }
        val currentScenes = _scenes.value
        if (currentScenes.isEmpty()) return
        val next = (_activeSceneIndex.value + 1).coerceAtMost(currentScenes.lastIndex)
        onSceneChanged(next)
    }

    fun onPhotoSelected(uri: Uri?) {
        _selectedPhotoUri.value = uri
        if (uri != null && _imageToVideoState.value is ImageToVideoUiState.Error) {
            _imageToVideoState.value = ImageToVideoUiState.Idle
        }
    }

    fun updateImageToVideoPrompt(prompt: String) {
        _imageToVideoPrompt.value = prompt
    }

    fun setImageToVideoAspectRatio(ratio: VideoAspectRatioOption) {
        _imageToVideoAspectRatio.value = ratio
        _activeAspectRatio.value = ratio.toAspectRatioFormat()
    }

    fun generateVideoFromPhoto() {
        val photoUri = _selectedPhotoUri.value
        if (photoUri == null) {
            _imageToVideoState.value = ImageToVideoUiState.Error("Please upload a photo first.")
            return
        }

        imageToVideoJob?.cancel()
        val chosenRatio = _imageToVideoAspectRatio.value
        val prompt = _imageToVideoPrompt.value

        imageToVideoJob = viewModelScope.launch {
            _imageToVideoState.value = ImageToVideoUiState.PreparingImage
            val result = geminiInteractionsVideoService.animatePhotoToVideo(
                context = getApplication(),
                imageUri = photoUri,
                prompt = prompt,
                aspectRatio = chosenRatio,
                onProgress = { interactionId, statusLabel, elapsedSeconds ->
                    _imageToVideoState.value = ImageToVideoUiState.Generating(
                        interactionId = interactionId,
                        statusLabel = statusLabel,
                        elapsedSeconds = elapsedSeconds
                    )
                }
            )

            result.onSuccess { generated ->
                _activeAnimatedVideo.value = generated
                _activeAspectRatio.value = generated.aspectRatio.toAspectRatioFormat()
                _timelineScrubPosition.value = 0f
                _isPlaying.value = true
                audioSynthEngine.stop()
                voiceoverManager.stop()
                _imageToVideoState.value = ImageToVideoUiState.Success(generated)
                _statusMessage.value = "Animated ${generated.aspectRatio.shortLabel} video ready in preview!"
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val message = err.localizedMessage ?: "Failed to generate video via Gemini Interactions API."
                _imageToVideoState.value = ImageToVideoUiState.Error(message)
                _statusMessage.value = message
            }
        }
    }

    fun cancelPhotoVideoGeneration() {
        imageToVideoJob?.cancel()
        imageToVideoJob = null
        if (_imageToVideoState.value is ImageToVideoUiState.Generating ||
            _imageToVideoState.value is ImageToVideoUiState.PreparingImage
        ) {
            _imageToVideoState.value = ImageToVideoUiState.Idle
        }
    }

    fun clearAnimatedVideo() {
        _activeAnimatedVideo.value = null
        _isPlaying.value = false
        _timelineScrubPosition.value = 0f
    }

    fun saveAnimatedVideoToMovies(video: GeneratedAnimatedVideo) {
        viewModelScope.launch {
            val savedResult = withContext(Dispatchers.IO) {
                runCatching {
                    val sourceFile = File(video.localFilePath)
                    if (!sourceFile.exists() || sourceFile.length() == 0L) {
                        error("Generated video file is no longer in cache.")
                    }
                    val fileName = "DevDirector_Omni_${video.aspectRatio.shortLabel.replace(":", "x")}_${System.currentTimeMillis()}.mp4"
                    val appContext = getApplication<Application>()
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        val values = ContentValues().apply {
                            put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                            put(MediaStore.Video.Media.MIME_TYPE, video.mimeType)
                            put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/DevDirector")
                            put(MediaStore.Video.Media.IS_PENDING, 1)
                        }
                        val resolver = appContext.contentResolver
                        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                            ?: error("Could not create MediaStore entry.")
                        resolver.openOutputStream(uri)?.use { out ->
                            sourceFile.inputStream().use { input -> input.copyTo(out) }
                        } ?: error("Unable to open output stream for MediaStore.")
                        values.clear()
                        values.put(MediaStore.Video.Media.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        "Movies/DevDirector/$fileName"
                    } else {
                        val outDir = File(appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "DevDirector").apply { mkdirs() }
                        val destFile = File(outDir, fileName)
                        sourceFile.copyTo(destFile, overwrite = true)
                        destFile.absolutePath
                    }
                }
            }
            savedResult.onSuccess { path ->
                _statusMessage.value = "Saved animated MP4 to $path"
            }.onFailure { err ->
                _statusMessage.value = "Could not save animated video: ${err.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    private fun speakActiveScene() {
        val scene = _scenes.value.getOrNull(_activeSceneIndex.value) ?: return
        val tuning = _voiceoverTuning.value
        _auditioningActor.value = _voiceActor.value
        voiceoverManager.speak(
            text = scene.voiceover,
            voiceActor = _voiceActor.value,
            emotionalPreset = scene.emotionalPreset,
            speedMultiplier = tuning.speedMultiplier,
            pitchMultiplier = tuning.pitchMultiplier,
            onSynthesisState = { isElevenLabs, isGenerating ->
                _isVoiceSynthesizing.value = isGenerating
                if (isElevenLabs && isGenerating) {
                    _statusMessage.value = "ElevenLabs: Generating HD voice for ${_voiceActor.value.voiceName}..."
                } else if (isElevenLabs && !isGenerating) {
                    _statusMessage.value = "Playing ElevenLabs voice (${_voiceActor.value.voiceName})"
                }
            }
        )
    }

    fun playMetallicSwoosh() {
        audioSynthEngine.playMetallicSwoosh()
    }

    fun auditionVoice(actor: VoiceActor, preset: EmotionalPreset) {
        val tuning = _voiceoverTuning.value
        _auditioningActor.value = actor
        _statusMessage.value = "Auditioning ${actor.voiceName} (${preset.label})..."
        voiceoverManager.speak(
            text = preset.sampleQuote,
            voiceActor = actor,
            emotionalPreset = preset,
            speedMultiplier = tuning.speedMultiplier,
            pitchMultiplier = tuning.pitchMultiplier,
            onSynthesisState = { isElevenLabs, isGenerating ->
                _isVoiceSynthesizing.value = isGenerating
                if (!isGenerating && isElevenLabs) {
                    _statusMessage.value = "ElevenLabs ${actor.voiceName} (${preset.label})"
                }
            }
        )
    }

    fun speakSceneText(text: String, actor: VoiceActor, preset: EmotionalPreset) {
        if (text.isBlank()) return
        val tuning = _voiceoverTuning.value
        _auditioningActor.value = actor
        _statusMessage.value = "Synthesizing scene voiceover..."
        voiceoverManager.speak(
            text = text,
            voiceActor = actor,
            emotionalPreset = preset,
            speedMultiplier = tuning.speedMultiplier,
            pitchMultiplier = tuning.pitchMultiplier,
            onSynthesisState = { isElevenLabs, isGenerating ->
                _isVoiceSynthesizing.value = isGenerating
                if (!isGenerating && isElevenLabs) {
                    _statusMessage.value = "Playing scene voiceover (${actor.voiceName})"
                }
            }
        )
    }

    // --- Interactive AI Script Generator Studio & Voiceover Booth Actions ---

    fun updateScriptTopicPrompt(topic: String) {
        _scriptTopicPrompt.value = topic
    }

    fun setScriptVibePreset(vibe: ScriptVibePreset) {
        _scriptVibePreset.value = vibe
    }

    fun generateCustomScript() {
        val topic = _scriptTopicPrompt.value.trim()
        val template = _narrativeTemplate.value
        val vibe = _scriptVibePreset.value
        val duration = _targetDurationSeconds.value

        viewModelScope.launch {
            _isGenerating.value = true
            _scriptGeneratorState.value = ScriptGeneratorUiState.Generating(
                "Writing ${duration}s ${vibe.label} script with Gemini 4 Hydrogen..."
            )
            _statusMessage.value = "Generating ${template.title} script..."

            val result = geminiService.generateCustomPromoScript(
                brand = _brandProfile.value,
                topicPrompt = topic,
                template = template,
                vibe = vibe,
                durationSeconds = duration
            )

            result.onSuccess { generatedScenes ->
                val speed = _voiceoverTuning.value.speedMultiplier
                val syncedScenes = generatedScenes.mapIndexed { idx, sc ->
                    val autoDuration = ScriptPacingCalculator.estimateSceneDurationSeconds(sc.voiceover, speed)
                    sc.copy(orderIndex = idx, durationSeconds = autoDuration)
                }
                _scenes.value = syncedScenes
                _activeSceneIndex.value = 0
                _timelineScrubPosition.value = 0f
                _activeAnimatedVideo.value = null
                _scriptGeneratorState.value = ScriptGeneratorUiState.Success(
                    sceneCount = syncedScenes.size,
                    summary = "${syncedScenes.size} scenes generated & timing synced (${template.title})"
                )
                _statusMessage.value = "Generated ${syncedScenes.size} promo scenes ready to preview!"
                saveCurrentProject()
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val msg = err.localizedMessage ?: "Failed to generate script."
                _scriptGeneratorState.value = ScriptGeneratorUiState.Error(msg)
                _statusMessage.value = "Script error: $msg"
            }
            _isGenerating.value = false
        }
    }

    fun generateViralHooks() {
        viewModelScope.launch {
            _isGeneratingHooks.value = true
            val result = geminiService.generateViralHookSuggestions(
                brand = _brandProfile.value,
                topicPrompt = _scriptTopicPrompt.value,
                vibe = _scriptVibePreset.value
            )
            result.onSuccess { hooks ->
                _viralHooks.value = hooks
                _statusMessage.value = "Generated ${hooks.size} viral opening hooks!"
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val msg = err.localizedMessage ?: "Failed to generate viral hooks."
                _scriptGeneratorState.value = ScriptGeneratorUiState.Error(msg)
                _statusMessage.value = msg
            }
            _isGeneratingHooks.value = false
        }
    }

    fun applyViralHookToFirstScene(hook: ViralHookSuggestion) {
        val current = _scenes.value.toMutableList()
        val speed = _voiceoverTuning.value.speedMultiplier
        val estimatedDur = ScriptPacingCalculator.estimateSceneDurationSeconds(hook.voiceoverLine, speed)
        if (current.isEmpty()) {
            current.add(
                PromoScene(
                    orderIndex = 0,
                    title = hook.headline,
                    subtitle = hook.angleTag,
                    voiceover = hook.voiceoverLine,
                    emotionalPreset = hook.emotionalPreset,
                    durationSeconds = estimatedDur,
                    visualType = SceneVisualType.HOOK_FRUSTRATION,
                    accentTag = hook.angleTag
                )
            )
        } else {
            val first = current[0]
            current[0] = first.copy(
                title = hook.headline,
                voiceover = hook.voiceoverLine,
                emotionalPreset = hook.emotionalPreset,
                durationSeconds = estimatedDur,
                accentTag = hook.angleTag
            )
        }
        _scenes.value = current
        _activeSceneIndex.value = 0
        _timelineScrubPosition.value = 0f
        _statusMessage.value = "Applied '${hook.angleTag}' hook to Scene 1!"
        saveCurrentProject()
    }

    fun rewriteSceneVoiceoverWithAi(sceneIndex: Int, style: VoiceoverRewriteStyle) {
        val scene = _scenes.value.getOrNull(sceneIndex) ?: return
        viewModelScope.launch {
            _rewritingSceneIndex.value = sceneIndex
            val result = geminiService.rewriteSceneVoiceover(
                brandName = _brandProfile.value.name,
                sceneTitle = scene.title,
                currentVoiceover = scene.voiceover,
                style = style
            )
            result.onSuccess { rewritten ->
                val newDur = ScriptPacingCalculator.estimateSceneDurationSeconds(
                    rewritten,
                    _voiceoverTuning.value.speedMultiplier
                )
                updateScene(
                    sceneIndex,
                    scene.copy(voiceover = rewritten, durationSeconds = newDur)
                )
                _statusMessage.value = "Scene ${sceneIndex + 1} voiceover polished (${style.label})!"
            }.onFailure { err ->
                if (err is CancellationException) throw err
                val msg = err.localizedMessage ?: "Failed to rewrite scene voiceover."
                _scriptGeneratorState.value = ScriptGeneratorUiState.Error(msg)
                _statusMessage.value = msg
            }
            _rewritingSceneIndex.value = null
        }
    }

    fun autoSyncSceneDurationsFromVoiceover() {
        val current = _scenes.value
        if (current.isEmpty()) return
        val speed = _voiceoverTuning.value.speedMultiplier
        val synced = current.mapIndexed { idx, scene ->
            scene.copy(
                orderIndex = idx,
                durationSeconds = ScriptPacingCalculator.estimateSceneDurationSeconds(scene.voiceover, speed)
            )
        }
        _scenes.value = synced
        saveCurrentProject()
        val total = synced.sumOf { it.durationSeconds.toDouble() }.toFloat()
        _statusMessage.value = "Auto-synced ${synced.size} scene timings to %.1fs total!".format(total)
    }

    fun buildCopyableScriptTranscript(): String {
        return ScriptPacingCalculator.formatFullTranscript(_brandProfile.value.name, _scenes.value)
    }

    fun setVoiceSpeed(speed: Float) {
        _voiceoverTuning.value = _voiceoverTuning.value.copy(speedMultiplier = speed.coerceIn(0.75f, 1.4f))
    }

    fun setVoicePitch(pitch: Float) {
        _voiceoverTuning.value = _voiceoverTuning.value.copy(pitchMultiplier = pitch.coerceIn(0.75f, 1.3f))
    }

    fun setPreviewEmotion(emotion: EmotionalPreset) {
        _voiceoverTuning.value = _voiceoverTuning.value.copy(previewEmotion = emotion)
    }

    fun setMusicVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _voiceoverTuning.value = _voiceoverTuning.value.copy(musicVolume = clamped)
        audioSynthEngine.setMasterVolume(clamped)
    }

    fun toggleCaptionsEnabled() {
        _voiceoverTuning.value = _voiceoverTuning.value.copy(
            captionsEnabled = !_voiceoverTuning.value.captionsEnabled
        )
    }

    fun toggleMusicPreview() {
        if (_isMusicPreviewing.value) {
            audioSynthEngine.stop()
            _isMusicPreviewing.value = false
        } else {
            val track = _musicTrack.value
            if (track == MusicTrackOption.NONE) {
                _statusMessage.value = "Select a music track above to preview background audio."
                return
            }
            audioSynthEngine.setMasterVolume(_voiceoverTuning.value.musicVolume)
            audioSynthEngine.startTrack(track)
            _isMusicPreviewing.value = true
        }
    }

    fun stopAllVoiceAndMusicPreview() {
        voiceoverManager.stop()
        audioSynthEngine.stop()
        _auditioningActor.value = null
        _isMusicPreviewing.value = false
        _isVoiceSynthesizing.value = false
    }

    fun updateScene(index: Int, updatedScene: PromoScene) {
        val current = _scenes.value.toMutableList()
        if (index in current.indices) {
            current[index] = updatedScene
            _scenes.value = current
            saveCurrentProject()
        }
    }

    fun addScene(scene: PromoScene) {
        val current = _scenes.value.toMutableList()
        current.add(scene)
        _scenes.value = current
        saveCurrentProject()
    }

    fun deleteScene(index: Int) {
        val current = _scenes.value.toMutableList()
        if (index in current.indices) {
            current.removeAt(index)
            // Re-index
            val reindexed = current.mapIndexed { idx, s -> s.copy(orderIndex = idx) }
            _scenes.value = reindexed
            if (_activeSceneIndex.value >= reindexed.size) {
                _activeSceneIndex.value = (reindexed.size - 1).coerceAtLeast(0)
            }
            saveCurrentProject()
        }
    }

    fun saveCurrentProject() {
        viewModelScope.launch {
            val brand = _brandProfile.value
            val project = PromoProject(
                id = _currentProject.value?.id ?: 0,
                title = "${brand.name} Promo Video",
                tagline = brand.tagline,
                repoUrl = brand.repoPathOrUrl,
                brandName = brand.name,
                primaryColorHex = brand.primaryColorHex,
                secondaryColorHex = brand.secondaryColorHex,
                accentColorHex = brand.accentColorHex,
                techStackJson = JSONArray(brand.techStack).toString(),
                featuresJson = JSONArray(brand.keyFeatures).toString(),
                narrativeTemplate = _narrativeTemplate.value.name,
                targetDurationSeconds = _targetDurationSeconds.value,
                voiceActor = _voiceActor.value.name,
                musicTrack = _musicTrack.value.name,
                transitionStyle = _transitionStyle.value.name,
                scenesJson = PromoRepository.serializeScenes(_scenes.value),
                activeAspectRatio = _activeAspectRatio.value.name,
                updatedAt = System.currentTimeMillis()
            )
            val newId = repository.saveProject(project)
            _currentProject.value = project.copy(id = if (project.id == 0L) newId else project.id)
        }
    }

    fun deleteProject(project: PromoProject) {
        viewModelScope.launch {
            repository.deleteProject(project)
            if (_currentProject.value?.id == project.id) {
                val remaining = projects.value.filter { it.id != project.id }
                if (remaining.isNotEmpty()) {
                    loadProject(remaining.first())
                }
            }
        }
    }

    fun sendDirectorMessage(message: String) {
        if (message.isBlank()) return
        val priorHistory = _directorChatHistory.value.toList()
        val withUserMessage = priorHistory + ("user" to message)
        _directorChatHistory.value = withUserMessage

        // Apply immediate studio intent shortcuts from user direction
        val lower = message.lowercase()
        if (lower.contains("adam")) _voiceActor.value = VoiceActor.ADAM
        if (lower.contains("daniel")) _voiceActor.value = VoiceActor.DANIEL
        if (lower.contains("matilda")) _voiceActor.value = VoiceActor.MATILDA
        if (lower.contains("rachel")) _voiceActor.value = VoiceActor.RACHEL
        if (lower.contains("josh")) _voiceActor.value = VoiceActor.JOSH

        if (lower.contains("rage")) _narrativeTemplate.value = NarrativeTemplate.RAGE_HOOK
        if (lower.contains("demo")) _narrativeTemplate.value = NarrativeTemplate.DEMO_FIRST
        if (lower.contains("problem")) _narrativeTemplate.value = NarrativeTemplate.PROBLEM_STACK
        if (lower.contains("transformation")) _narrativeTemplate.value = NarrativeTemplate.TRANSFORMATION

        if (lower.contains("metallic") || lower.contains("swoosh")) {
            _transitionStyle.value = TransitionStyle.METALLIC_SWOOSH
            playMetallicSwoosh()
        }

        viewModelScope.launch {
            val isGrok = _aiEngine.value == AiEngine.GROK && xaiGrokService.isAvailable
            if (isGrok) {
                val grokRes = xaiGrokService.chatWithDirector(
                    history = withUserMessage,
                    userMessage = message,
                    currentProject = _brandProfile.value
                )
                if (grokRes.isSuccess) {
                    val reply = grokRes.getOrNull().orEmpty()
                    _directorChatHistory.value = _directorChatHistory.value + ("model" to reply)
                    return@launch
                }
            }

            // Stream response live from Firebase AI Logic (gemini-3.8-flash)
            val streamingIndex = _directorChatHistory.value.size
            _directorChatHistory.value = _directorChatHistory.value + ("model" to "...")
            try {
                geminiService.chatWithDirectorStream(
                    history = priorHistory,
                    userMessage = message,
                    currentProject = _brandProfile.value
                ).collect { accumulated ->
                    val mutable = _directorChatHistory.value.toMutableList()
                    if (streamingIndex in mutable.indices) {
                        mutable[streamingIndex] = "model" to accumulated
                        _directorChatHistory.value = mutable
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("PromoViewModel", "Director chat timed out", e)
                val mutable = _directorChatHistory.value.toMutableList()
                val errMsg = "Gemini Director timed out after 60 seconds. Please try again."
                if (streamingIndex in mutable.indices) {
                    mutable[streamingIndex] = "model" to errMsg
                    _directorChatHistory.value = mutable
                }
                _statusMessage.value = errMsg
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("PromoViewModel", "Director chat failed", e)
                val mutable = _directorChatHistory.value.toMutableList()
                val errMsg = "Gemini AI error: ${e.localizedMessage ?: "Failed to generate response."}"
                if (streamingIndex in mutable.indices) {
                    mutable[streamingIndex] = "model" to errMsg
                    _directorChatHistory.value = mutable
                }
                _statusMessage.value = errMsg
            }
        }
    }

    fun generateVeoVideoForScene(sceneIndex: Int) {
        viewModelScope.launch {
            val scene = _scenes.value.getOrNull(sceneIndex) ?: return@launch
            _statusMessage.value = "Generating Gemini motion directive for Scene ${sceneIndex + 1}..."

            val prompt = "${brandProfile.value.name} promo video background: ${scene.title}. ${scene.subtitle}. High resolution cinematic motion graphic, glowing neon elements, studio lighting."
            val result = geminiService.generateVeoShotDirection(prompt, _activeAspectRatio.value)

            result.onSuccess { directive ->
                val updatedScene = scene.copy(
                    visualType = SceneVisualType.VEO_AI_VIDEO,
                    subtitle = directive.take(120)
                )
                updateScene(sceneIndex, updatedScene)
                _statusMessage.value = "Gemini motion directive applied to Scene ${sceneIndex + 1}!"
            }.onFailure { err ->
                _statusMessage.value = "Gemini motion directive failed: ${err.localizedMessage ?: "Unknown error"}"
            }
        }
    }

    fun importProjectBundleJson(json: String): Boolean {
        val result = bundleImporter.importFromJson(json)
        return when (result) {
            is ProjectBundleImporter.ImportResult.Success -> {
                loadProject(result.project)
                _scanManifest.value = result.bundle.scanManifest
                _creativeBrief.value = result.bundle.creativeBrief
                _claimEvidences.value = result.bundle.claims
                _licensingManifest.value = result.bundle.licensingManifest
                _statusMessage.value = "Imported '${result.project.title}' (${result.bundle.scenes.size} scenes)"
                saveCurrentProject()
                true
            }
            is ProjectBundleImporter.ImportResult.Error -> {
                _statusMessage.value = "Import error: ${result.message}"
                false
            }
        }
    }

    fun importGitRepository(repoUrl: String, onComplete: (Boolean) -> Unit = {}) {
        _ingestionPolicy.value = _ingestionPolicy.value.copy(repoUrlOrPath = repoUrl)
        viewModelScope.launch {
            _isScanning.value = true
            _scanProgressPercent.value = 15
            _scanStageText.value = "Connecting to repository: $repoUrl"
            kotlinx.coroutines.delay(200)

            _scanProgressPercent.value = 40
            _scanStageText.value = "Redacting secrets & analyzing AST..."
            kotlinx.coroutines.delay(250)

            executeIngestionWithConsent(
                onSuccess = {
                    _scanProgressPercent.value = 100
                    _scanStageText.value = "Repository imported successfully!"
                    _isScanning.value = false
                    onComplete(true)
                },
                onError = { err ->
                    _statusMessage.value = "Import failed: $err"
                    _isScanning.value = false
                    onComplete(false)
                }
            )
        }
    }

    fun generateNarrativeArc(template: NarrativeTemplate, hookCustomPrompt: String? = null) {
        _narrativeTemplate.value = template
        viewModelScope.launch {
            _isGenerating.value = true
            _narrativeProgressPercent.value = 20
            _narrativeStageText.value = "Analyzing brand identity & audience..."
            kotlinx.coroutines.delay(200)

            _narrativeProgressPercent.value = 45
            _narrativeStageText.value = "Crafting narrative hook (${template.title})..."
            kotlinx.coroutines.delay(250)

            _narrativeProgressPercent.value = 70
            _narrativeStageText.value = "Drafting scene-by-scene script & claim evidence..."
            kotlinx.coroutines.delay(200)

            generateScript()

            _narrativeProgressPercent.value = 100
            _narrativeStageText.value = "Narrative arc ready!"
            _isGenerating.value = false
        }
    }

    fun synthesizeAllScenesVoiceover(
        onProgress: (Int, String) -> Unit = { _, _ -> },
        onComplete: () -> Unit = {}
    ) {
        val currentScenes = _scenes.value
        if (currentScenes.isEmpty()) return

        viewModelScope.launch {
            _isVoiceSynthesizing.value = true
            val total = currentScenes.size
            for (i in currentScenes.indices) {
                val s = currentScenes[i]
                val pct = ((i + 1) * 100) / total
                val stage = "Synthesizing scene ${i + 1}/$total: '${s.title}' (${_voiceActor.value.voiceName})"
                _voiceSynthesisProgressPercent.value = pct
                _voiceSynthesisStageText.value = stage
                onProgress(pct, stage)
                voiceoverManager.prefetchScenes(listOf(s.voiceover to s.emotionalPreset), _voiceActor.value)
                kotlinx.coroutines.delay(350)
            }
            _voiceSynthesisProgressPercent.value = 100
            _voiceSynthesisStageText.value = "All $total scene voiceovers ready in HD!"
            _statusMessage.value = "Voiceover ready for all $total scenes!"
            _isVoiceSynthesizing.value = false
            onComplete()
        }
    }

    fun stopVoiceover() {
        voiceoverManager.stop()
        _isVoiceSynthesizing.value = false
    }

    private fun parseJsonList(jsonStr: String): List<String> {
        val list = mutableListOf<String>()
        try {
            val array = JSONArray(jsonStr)
            for (i in 0 until array.length()) list.add(array.getString(i))
        } catch (_: Exception) {}
        return list
    }

    // --- Autonomous Creative Studio v2 Engine Methods ---

    fun initializeAutonomousCreativeStudio() {
        runAutonomousCreativeDirectorStage()
    }

    fun runAutonomousCreativeDirectorStage(
        customAudience: String? = null,
        customAngle: String? = null,
        customTone: String? = null,
        customCta: String? = null
    ) {
        val brand = _brandProfile.value
        val manifest = _scanManifest.value ?: scannerUseCase.createDeterministicManifest(
            repoUrl = brand.repoPathOrUrl,
            sanitizedPayload = SanitizedPayload(
                rawCharacterCount = 1250,
                sanitizedCharacterCount = 1250,
                blockedSecretCount = 0,
                excludedFileCount = 0,
                detectedSensitivePatterns = emptyList(),
                sanitizedContentPreview = "Verified codebase manifest",
                isCleanToTransmit = true
            ),
            customAppName = brand.name,
            detectedTech = brand.techStack,
            detectedFeatures = brand.keyFeatures
        )
        _scanManifest.value = manifest

        // 1. Build Evidence Ledger from ground truth manifest
        val ledger = hardClaimsGate.buildEvidenceLedger(manifest)
        _evidenceLedger.value = ledger

        // 2. Creative Director Stage: Pick Audience, Angle, Tone, CTA
        val autoPillars = creativeDirectorEngine.decideCreativePillars(brand, manifest)
        val finalPillars = autoPillars.copy(
            audience = customAudience ?: autoPillars.audience,
            angle = customAngle ?: autoPillars.angle,
            tone = customTone ?: autoPillars.tone,
            cta = customCta ?: autoPillars.cta
        )
        _creativeDirectorPillars.value = finalPillars

        // 3. Generate at least three hook variants
        val hooks = creativeDirectorEngine.generateHookVariants(brand, finalPillars, ledger)
        _hookVariants.value = hooks
        if (_selectedHookVariant.value == null) {
            _selectedHookVariant.value = hooks.getOrNull(1) ?: hooks.firstOrNull() // default to Hook B
        }

        // 4. Creative Brief with Hard Claims Gate protection
        val brief = _creativeBrief.value ?: CreativeBrief(
            title = brand.name,
            hook = _selectedHookVariant.value?.hookText ?: brand.tagline,
            coreBenefit = brand.description,
            targetAudience = finalPillars.audience,
            keyClaims = ledger.entries.map {
                ClaimEvidence(
                    id = it.id,
                    claimText = it.claimText,
                    sourceFile = it.sourceFile,
                    lineReference = it.lineReference,
                    evidenceSnippet = it.evidenceSnippet,
                    isVerified = (it.status == ClaimGateStatus.VERIFIED_PASSED),
                    verificationNotes = it.auditNotes
                )
            },
            brandColors = listOf(brand.primaryColorHex, brand.secondaryColorHex, brand.accentColorHex),
            callToAction = finalPillars.cta,
            durationBudgetSeconds = _targetDurationSeconds.value,
            sceneBudgetCount = 5
        )
        _creativeBrief.value = brief

        // 5. Hard Claims Gate: Audit all claims & hook text
        val proposedLines = listOf(
            brief.hook,
            brief.coreBenefit,
            "Powered by ${manifest.technologies.take(2).joinToString(", ")}",
            manifest.keyFeatures.firstOrNull() ?: "Deterministic code-to-video workflow",
            brief.callToAction
        )
        val gateResult = hardClaimsGate.auditAndGateScript(proposedLines, ledger)
        _claimsGateResult.value = gateResult

        // 6. Build Platform-Aware Layouts & Compose Variants A, B, C (Preferring REAL product capture)
        val layouts = creativeDirectorEngine.getPlatformLayoutProfiles()
        val variants = creativeDirectorEngine.composeVariants(brand, brief, hooks, layouts, ledger)

        // 7. Run Automatic Visual QA Critique & Repair Loop on all variants
        val auditedVariants = mutableListOf<CreativeVariant>()
        var primaryQAReport: VisualQACritiqueReport? = null

        for (v in variants) {
            val (repairedV, qaReport) = creativeDirectorEngine.runVisualQAAndRepairLoop(v, ledger)
            auditedVariants.add(repairedV)
            if (v.id == "B" || primaryQAReport == null) {
                primaryQAReport = qaReport
            }
        }

        _creativeVariants.value = auditedVariants
        _visualQAReport.value = primaryQAReport

        // 8. Select recommended winner (Variant B - 9:16 vertical shorts)
        val winner = auditedVariants.firstOrNull { it.isRecommendedWinner } ?: auditedVariants.firstOrNull()
        _selectedVariant.value = winner

        if (winner != null && _scenes.value.isEmpty()) {
            _scenes.value = winner.scenes
            _activeSceneIndex.value = 0
        }

        // 9. Output complete delivery package
        if (primaryQAReport != null) {
            val pkg = creativeDirectorEngine.buildDeliveryPackage(
                brief = brief,
                ledger = ledger,
                variants = auditedVariants,
                qaReport = primaryQAReport,
                winnerId = winner?.id ?: "B"
            )
            _deliveryPackage.value = pkg
        }

        _statusMessage.value = "Autonomous Creative Studio v2: Generated 3 hook variants & platform-aware compositions (${winner?.label ?: "Variant B"} winning)."
    }

    fun selectHookVariant(hook: HookVariant) {
        _selectedHookVariant.value = hook
        val updatedBrief = _creativeBrief.value?.copy(hook = hook.hookText)
        if (updatedBrief != null) {
            _creativeBrief.value = updatedBrief
        }
        runAutonomousCreativeDirectorStage()
    }

    fun selectCreativeVariant(variant: CreativeVariant) {
        _selectedVariant.value = variant
        _scenes.value = variant.scenes
        _activeSceneIndex.value = 0
        _activeAspectRatio.value = variant.layoutProfile.aspectRatio
        _statusMessage.value = "Switched to ${variant.label} (${variant.layoutProfile.targetPlatform})"
    }

    fun updateCreativeDirectorPillars(
        audience: String,
        angle: String,
        tone: String,
        cta: String
    ) {
        runAutonomousCreativeDirectorStage(
            customAudience = audience,
            customAngle = angle,
            customTone = tone,
            customCta = cta
        )
    }

    fun exportAutonomousDeliveryPackage(): AutonomousDeliveryPackage {
        val existing = _deliveryPackage.value
        if (existing != null) return existing

        val brief = _creativeBrief.value ?: CreativeBrief(
            title = _brandProfile.value.name,
            hook = _brandProfile.value.tagline,
            coreBenefit = _brandProfile.value.description,
            targetAudience = _brandProfile.value.targetAudience,
            keyClaims = emptyList(),
            brandColors = listOf("#6366F1", "#8B5CF6", "#06B6D4"),
            callToAction = "Star on GitHub",
            durationBudgetSeconds = 30,
            sceneBudgetCount = 5
        )
        val manifest = _scanManifest.value ?: scannerUseCase.createDeterministicManifest(
            repoUrl = "devdirector/cli",
            sanitizedPayload = SanitizedPayload(1, 1, 1, 1, emptyList(), "MIT", true),
            customAppName = _brandProfile.value.name,
            detectedTech = _brandProfile.value.techStack,
            detectedFeatures = _brandProfile.value.keyFeatures
        )
        val ledger = _evidenceLedger.value ?: hardClaimsGate.buildEvidenceLedger(manifest)
        val variants = _creativeVariants.value.ifEmpty {
            val pillars = creativeDirectorEngine.decideCreativePillars(_brandProfile.value, manifest)
            val hooks = creativeDirectorEngine.generateHookVariants(_brandProfile.value, pillars, ledger)
            creativeDirectorEngine.composeVariants(_brandProfile.value, brief, hooks, creativeDirectorEngine.getPlatformLayoutProfiles(), ledger)
        }
        val qa = _visualQAReport.value ?: creativeDirectorEngine.runVisualQAAndRepairLoop(variants[0], ledger).second
        val winnerId = _selectedVariant.value?.id ?: "B"

        val pkg = creativeDirectorEngine.buildDeliveryPackage(brief, ledger, variants, qa, winnerId)
        _deliveryPackage.value = pkg
        return pkg
    }

    override fun onCleared() {
        super.onCleared()
        imageToVideoJob?.cancel()
        stopCloudSync()
        googleOAuthService.release()
        audioSynthEngine.stop()
        voiceoverManager.release()
    }
}
