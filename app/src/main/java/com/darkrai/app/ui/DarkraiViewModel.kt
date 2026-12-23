package com.darkrai.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.darkrai.app.AppContainer
import com.darkrai.app.data.local.AppSettings
import com.darkrai.app.data.local.VideoJobEntity
import com.darkrai.app.data.model.AiEditPlan
import com.darkrai.app.data.model.AspectPreset
import com.darkrai.app.data.model.DriveFileItem
import com.darkrai.app.data.model.DriveFolderItem
import com.darkrai.app.data.model.EffectPreset
import com.darkrai.app.data.model.LogoDraft
import com.darkrai.app.data.model.LogoEmblem
import com.darkrai.app.data.model.LogoShape
import com.darkrai.app.data.model.QueueStatus
import com.darkrai.app.data.model.SeoPackage
import com.darkrai.app.data.model.SocialPlatform
import com.darkrai.app.data.model.StudioDraft
import com.darkrai.app.data.model.TranscriptResult
import com.darkrai.app.data.model.VideoSourceType
import com.darkrai.app.data.model.ViralAudit
import com.darkrai.app.data.model.WatermarkAnchor
import com.darkrai.app.network.HttpSupport
import com.darkrai.app.security.EncryptedVault
import com.darkrai.app.security.OAuthPkce
import com.darkrai.app.work.PipelineScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import java.io.File
import java.util.concurrent.TimeUnit

data class AiSuiteState(
    val selectedTab: Int = 0,
    val isChatLoading: Boolean = false,
    val isEditAgentLoading: Boolean = false,
    val editInstruction: String = "",
    val lastEditPlan: AiEditPlan? = null,
    val isSeoLoading: Boolean = false,
    val seoTopic: String = "",
    val lastSeoPackage: SeoPackage? = null,
    val isAuditLoading: Boolean = false,
    val isTranscribing: Boolean = false,
    val transcriptResult: TranscriptResult? = null,
    val lastViralAudit: ViralAudit? = null
)

class DarkraiViewModel(
    application: Application,
    private val container: AppContainer
) : AndroidViewModel(application) {

    private val dao = container.db.dao()
    val vault = container.vault

    val jobs = dao.observeAllJobs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val accounts = dao.observeAccounts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val logoPresets = dao.observeLogoPresets().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val analytics = dao.observeAnalytics().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val chatMessages = dao.observeChatMessages().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val settings = container.settingsStore.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        AppSettings()
    )
    val vaultSnapshot = vault.snapshot

    private val _isLocked = MutableStateFlow(vault.isLockEnabled())
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    private val _pinError = MutableStateFlow<String?>(null)
    val pinError: StateFlow<String?> = _pinError.asStateFlow()

    private val _studioDraft = MutableStateFlow(StudioDraft())
    val studioDraft: StateFlow<StudioDraft> = _studioDraft.asStateFlow()

    private val _logoDraft = MutableStateFlow(LogoDraft())
    val logoDraft: StateFlow<LogoDraft> = _logoDraft.asStateFlow()

    private val _aiState = MutableStateFlow(AiSuiteState())
    val aiState: StateFlow<AiSuiteState> = _aiState.asStateFlow()

    private val _driveFolders = MutableStateFlow<List<DriveFolderItem>>(emptyList())
    val driveFolders: StateFlow<List<DriveFolderItem>> = _driveFolders.asStateFlow()

    private val _driveVideos = MutableStateFlow<List<DriveFileItem>>(emptyList())
    val driveVideos: StateFlow<List<DriveFileItem>> = _driveVideos.asStateFlow()

    private val _isDriveLoading = MutableStateFlow(false)
    val isDriveLoading: StateFlow<Boolean> = _isDriveLoading.asStateFlow()

    private val _isAnalyticsSyncing = MutableStateFlow(false)
    val isAnalyticsSyncing: StateFlow<Boolean> = _isAnalyticsSyncing.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    init {
        viewModelScope.launch {
            container.repository.ensureDefaultLogoPreset()
            val savedSettings = container.settingsStore.settingsFlow.first()
            val presets = dao.getLogoPresets()
            val activeLogo = presets.firstOrNull { it.id == savedSettings.activeLogoPresetId } ?: presets.firstOrNull()
            val enabledIds = dao.getAccounts().filter { it.enabled }.map { it.id }.toSet()
            _studioDraft.update {
                it.copy(
                    targetHeight = savedSettings.defaultTargetHeight,
                    watermarkPresetId = activeLogo?.id,
                    watermarkAnchor = runCatching {
                        WatermarkAnchor.valueOf(activeLogo?.anchor ?: "BOTTOM_RIGHT")
                    }.getOrDefault(WatermarkAnchor.BOTTOM_RIGHT),
                    watermarkScale = activeLogo?.scale ?: 0.28f,
                    watermarkAlpha = activeLogo?.opacity ?: 0.90f,
                    selectedAccountIds = enabledIds
                )
            }
            activeLogo?.let { applyLogoEntityToDraft(it) }
        }
    }

    fun clearMessage() { _statusMessage.value = null }
    fun postMessage(msg: String) { _statusMessage.value = msg }

    // --- Lock & Security ---
    fun submitPin(pin: String) {
        if (vault.verifyPin(pin)) {
            _pinError.value = null
            _isLocked.value = false
        } else {
            _pinError.value = "Incorrect PIN. Try again."
        }
    }

    fun unlockWithBiometric() {
        _pinError.value = null
        _isLocked.value = false
    }

    fun lockNow() {
        if (vault.isLockEnabled()) {
            _isLocked.value = true
        } else {
            postMessage("Set a 4–6 digit PIN in Vault to enable app lock.")
        }
    }

    // --- Studio Draft ---
    fun setLocalVideoSource(uri: Uri, title: String) {
        _studioDraft.update {
            it.copy(
                sourceType = VideoSourceType.LOCAL,
                sourceUri = uri.toString(),
                sourceTitle = title.ifBlank { "Phone Clip" },
                driveFileId = null,
                driveFileName = null,
                trimStartMs = 0L,
                trimEndMs = 0L
            )
        }
        viewModelScope.launch {
            val dur = container.videoEngine.probeDurationMs(uri)
            _studioDraft.update { it.copy(durationMs = dur, trimEndMs = dur) }
        }
    }

    fun setDriveVideoSource(file: DriveFileItem) {
        _studioDraft.update {
            it.copy(
                sourceType = VideoSourceType.DRIVE,
                sourceUri = "",
                sourceTitle = file.name.substringBeforeLast("."),
                driveFileId = file.id,
                driveFileName = file.name,
                durationMs = 0L,
                trimStartMs = 0L,
                trimEndMs = 0L
            )
        }
        postMessage("Selected Drive clip: ${file.name}")
    }

    fun updateStudio(transform: (StudioDraft) -> StudioDraft) {
        _studioDraft.update(transform)
    }

    fun toggleStudioAccount(accountId: String) {
        _studioDraft.update { draft ->
            val next = draft.selectedAccountIds.toMutableSet()
            if (accountId in next) next.remove(accountId) else next.add(accountId)
            draft.copy(selectedAccountIds = next)
        }
    }

    fun applyLogoPresetToStudio(presetId: String) {
        val preset = logoPresets.value.firstOrNull { it.id == presetId } ?: return
        viewModelScope.launch {
            container.settingsStore.setActiveLogoPresetId(presetId)
            _studioDraft.update {
                it.copy(
                    watermarkEnabled = true,
                    watermarkPresetId = preset.id,
                    watermarkAnchor = runCatching { WatermarkAnchor.valueOf(preset.anchor) }.getOrDefault(WatermarkAnchor.BOTTOM_RIGHT),
                    watermarkScale = preset.scale,
                    watermarkAlpha = preset.opacity
                )
            }
        }
    }

    fun submitStudioDraft(startImmediately: Boolean) {
        val draft = _studioDraft.value
        val hasSource = if (draft.sourceType == VideoSourceType.DRIVE) !draft.driveFileId.isNullOrBlank()
        else draft.sourceUri.isNotBlank()
        if (!hasSource) {
            postMessage("Pick a phone video or Google Drive clip first.")
            return
        }
        viewModelScope.launch {
            container.repository.createJobFromDraft(draft, startImmediately)
            postMessage(if (startImmediately) "Queued for sequential rendering." else "Added to Batch queue.")
        }
    }

    // --- Logo Customiser ---
    fun updateLogoDraft(transform: (LogoDraft) -> LogoDraft) {
        _logoDraft.update(transform)
    }

    fun loadLogoPresetIntoDraft(id: String) {
        val p = logoPresets.value.firstOrNull { it.id == id } ?: return
        applyLogoEntityToDraft(p)
    }

    private fun applyLogoEntityToDraft(p: com.darkrai.app.data.local.LogoPresetEntity) {
        _logoDraft.value = LogoDraft(
            editingId = p.id,
            name = p.name,
            handleText = p.handleText,
            subtitle = p.subtitle,
            shape = runCatching { LogoShape.valueOf(p.shape) }.getOrDefault(LogoShape.PILL),
            emblem = runCatching { LogoEmblem.valueOf(p.emblem) }.getOrDefault(LogoEmblem.BOLT),
            customImagePath = p.customImagePath,
            bgColorHex = p.bgColorHex,
            accentColorHex = p.accentColorHex,
            textColorHex = p.textColorHex,
            opacity = p.opacity,
            scale = p.scale,
            anchor = runCatching { WatermarkAnchor.valueOf(p.anchor) }.getOrDefault(WatermarkAnchor.BOTTOM_RIGHT)
        )
    }

    fun startNewLogoDraft() {
        _logoDraft.value = LogoDraft(editingId = null, name = "New Watermark")
    }

    fun importLogoGalleryImage(uri: Uri) {
        viewModelScope.launch {
            val savedPath = container.logoRenderer.copyGalleryImageToPrivate(uri, System.currentTimeMillis().toString())
            if (savedPath != null) {
                _logoDraft.update { it.copy(customImagePath = savedPath) }
                postMessage("PNG logo imported.")
            } else {
                postMessage("Could not decode image. Pick a valid PNG/JPG.")
            }
        }
    }

    fun saveLogoPresetAndActivate() {
        viewModelScope.launch {
            val saved = container.repository.saveLogoPreset(_logoDraft.value)
            _logoDraft.update { it.copy(editingId = saved.id) }
            _studioDraft.update {
                it.copy(
                    watermarkEnabled = true,
                    watermarkPresetId = saved.id,
                    watermarkAnchor = runCatching { WatermarkAnchor.valueOf(saved.anchor) }.getOrDefault(WatermarkAnchor.BOTTOM_RIGHT),
                    watermarkScale = saved.scale,
                    watermarkAlpha = saved.opacity
                )
            }
            postMessage("Saved & activated watermark '${saved.name}'.")
        }
    }

    fun deleteLogoPreset(id: String) {
        viewModelScope.launch {
            dao.deleteLogoPreset(id)
            postMessage("Watermark preset removed.")
        }
    }

    // --- AI Suite ---
    fun setAiTab(index: Int) { _aiState.update { it.copy(selectedTab = index) } }
    fun setAiEditInstruction(text: String) { _aiState.update { it.copy(editInstruction = text) } }
    fun setAiSeoTopic(text: String) { _aiState.update { it.copy(seoTopic = text) } }

    fun sendChatMessage(prompt: String) {
        val clean = prompt.trim()
        if (clean.isBlank()) return
        viewModelScope.launch {
            _aiState.update { it.copy(isChatLoading = true) }
            dao.insertChatMessage(com.darkrai.app.data.local.ChatMessageEntity(role = "user", content = clean))
            val topHooks = dao.getTopPerformingSnapshots(5).map { it.hookText }.filter { it.isNotBlank() }
            val reply = container.geminiClient.chat(clean, settings.value.creatorNiche, topHooks)
            dao.insertChatMessage(com.darkrai.app.data.local.ChatMessageEntity(role = "assistant", content = reply))
            _aiState.update { it.copy(isChatLoading = false) }
        }
    }

    fun clearChat() {
        viewModelScope.launch { dao.clearChatMessages() }
    }

    fun runEditingAgent() {
        val instruction = _aiState.value.editInstruction.trim()
        if (instruction.isBlank()) {
            postMessage("Describe the edit you want first.")
            return
        }
        viewModelScope.launch {
            _aiState.update { it.copy(isEditAgentLoading = true) }
            val plan = container.geminiClient.generateEditPlan(instruction, _studioDraft.value.durationMs)
            _aiState.update { it.copy(isEditAgentLoading = false, lastEditPlan = plan) }
        }
    }

    fun applyEditPlanToStudio(plan: AiEditPlan, alsoQueue: Boolean = false) {
        _studioDraft.update { d ->
            val trimEnd = if (plan.trimEndMs > plan.trimStartMs && (d.durationMs == 0L || plan.trimEndMs <= d.durationMs)) {
                plan.trimEndMs
            } else d.trimEndMs
            d.copy(
                aspectPreset = plan.resolveAspect(),
                effectPreset = plan.resolveEffect(),
                speed = plan.clampedSpeed(),
                trimStartMs = plan.trimStartMs.coerceAtLeast(0L).let { s -> if (d.durationMs > 0L) s.coerceAtMost((d.durationMs - 500L).coerceAtLeast(0L)) else s },
                trimEndMs = trimEnd,
                muteAudio = plan.mute,
                targetHeight = plan.clampedHeight()
            )
        }
        if (alsoQueue) {
            submitStudioDraft(startImmediately = true)
        } else {
            postMessage("Edit plan applied to Studio.")
        }
    }

    fun runSeoAgent() {
        val topic = _aiState.value.seoTopic.ifBlank { _studioDraft.value.sourceTitle.ifBlank { settings.value.creatorNiche } }
        viewModelScope.launch {
            _aiState.update { it.copy(isSeoLoading = true) }
            val transcript = _aiState.value.transcriptResult?.fullText.orEmpty()
            val seo = container.geminiClient.generateSeoPackage(topic, settings.value.creatorNiche, transcript)
            _aiState.update { it.copy(isSeoLoading = false, lastSeoPackage = seo) }
        }
    }

    fun applySeoToStudio(seo: SeoPackage, chosenHook: String = seo.hooks.firstOrNull().orEmpty()) {
        _studioDraft.update {
            it.copy(
                hookText = chosenHook,
                ytTitle = seo.ytTitle,
                ytDescription = seo.ytDescription,
                igCaption = seo.igCaption,
                fbCaption = seo.fbCaption,
                hashtags = seo.hashtags.joinToString(" "),
                seoKeywords = seo.keywords.joinToString(", "),
                seoScore = seo.seoScore
            )
        }
        postMessage("Hook, captions & SEO applied to Studio draft.")
    }

    fun transcribeCurrentClipAndAudit() {
        val draft = _studioDraft.value
        val uriStr = draft.sourceUri
        if (uriStr.isBlank()) {
            postMessage("Pick a phone video in Studio first to extract audio.")
            return
        }
        viewModelScope.launch {
            _aiState.update { it.copy(isTranscribing = true) }
            val tempAudio = File(getApplication<Application>().cacheDir, "whisper_temp/clip.m4a")
            val extracted = container.audioExtractor.extractToM4a(Uri.parse(uriStr), tempAudio)
            if (extracted == null) {
                _aiState.update { it.copy(isTranscribing = false) }
                postMessage("No AAC audio track found; running audit without transcript.")
                runViralCaretakerAudit()
                return@launch
            }
            val result = container.groqClient.transcribe(extracted)
            if (extracted.exists()) extracted.delete()
            result.fold(
                onSuccess = { tr ->
                    _aiState.update { it.copy(isTranscribing = false, transcriptResult = tr) }
                    postMessage("Transcribed ${tr.segments.size} segments with Groq Whisper.")
                    runViralCaretakerAudit()
                },
                onFailure = { err ->
                    _aiState.update { it.copy(isTranscribing = false) }
                    postMessage(err.message ?: "Whisper transcription failed.")
                    runViralCaretakerAudit()
                }
            )
        }
    }

    fun runViralCaretakerAudit() {
        val draft = _studioDraft.value
        val transcript = _aiState.value.transcriptResult?.fullText.orEmpty()
        viewModelScope.launch {
            _aiState.update { it.copy(isAuditLoading = true) }
            val topHooks = dao.getTopPerformingSnapshots(5).map { it.hookText }.filter { it.isNotBlank() }
            val audit = container.geminiClient.auditAndCritique(
                hookText = draft.hookText.ifBlank { draft.sourceTitle },
                transcript = transcript,
                hashtags = draft.hashtags,
                durationMs = draft.durationMs,
                seoScore = draft.seoScore,
                niche = settings.value.creatorNiche,
                topHooks = topHooks
            )
            _aiState.update { it.copy(isAuditLoading = false, lastViralAudit = audit) }
        }
    }

    // --- Queue Actions ---
    fun startBatch() {
        viewModelScope.launch {
            val count = container.repository.startBatchProcessing()
            postMessage(if (count > 0) "Started sequential batch ($count clips)." else "Batch queue is empty.")
        }
    }

    fun updateJobMetadata(
        job: VideoJobEntity,
        hook: String,
        ytTitle: String,
        igCaption: String,
        fbCaption: String,
        hashtags: String,
        targetIds: Set<String>
    ) {
        viewModelScope.launch {
            dao.upsertJob(
                job.copy(
                    hookText = hook.trim(),
                    ytTitle = ytTitle.trim(),
                    igCaption = igCaption.trim(),
                    fbCaption = fbCaption.trim(),
                    hashtags = hashtags.trim(),
                    targetAccountIdsJson = HttpSupport.json.encodeToString(targetIds.toList()),
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            postMessage("Updated post metadata.")
        }
    }

    fun approveAndPostNow(job: VideoJobEntity) {
        viewModelScope.launch {
            PipelineScheduler.cancelScheduled(getApplication(), job.id)
            dao.updateJobStatus(job.id, QueueStatus.UPLOADING.name, 5, null)
            PipelineScheduler.enqueuePublishNow(getApplication(), job.id)
            postMessage("Uploading '${job.title}' to selected accounts.")
        }
    }

    fun scheduleJobPlusHours(job: VideoJobEntity, hours: Int = 2) {
        viewModelScope.launch {
            val delayMin = (hours.coerceAtLeast(1) * 60).toLong()
            val targetTime = System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(delayMin)
            dao.upsertJob(
                job.copy(
                    status = QueueStatus.SCHEDULED.name,
                    scheduledAtMs = targetTime,
                    errorMessage = null,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
            PipelineScheduler.schedulePublish(getApplication(), job.id, delayMin)
            postMessage("Scheduled '${job.title}' in +${hours}h.")
        }
    }

    fun retryJob(job: VideoJobEntity) {
        viewModelScope.launch {
            val hasRendered = job.renderedPath?.let { File(it).exists() } == true
            if (hasRendered) {
                approveAndPostNow(job)
            } else {
                dao.updateJobStatus(job.id, QueueStatus.RENDERING.name, 0, null)
                PipelineScheduler.enqueueRender(getApplication(), job.id)
                postMessage("Retrying render for '${job.title}'.")
            }
        }
    }

    fun deleteJob(job: VideoJobEntity) {
        viewModelScope.launch {
            PipelineScheduler.cancelScheduled(getApplication(), job.id)
            job.renderedPath?.let { path -> runCatching { File(path).delete() } }
            dao.deleteJobById(job.id)
            postMessage("Removed '${job.title}'.")
        }
    }

    // --- Analytics ---
    fun syncAnalyticsNow() {
        viewModelScope.launch {
            _isAnalyticsSyncing.value = true
            container.repository.syncAnalytics().fold(
                onSuccess = { n -> postMessage(if (n > 0) "Synced $n post metrics." else "No new metrics found (check linked tokens).") },
                onFailure = { e -> postMessage(e.message ?: "Analytics sync failed.") }
            )
            _isAnalyticsSyncing.value = false
        }
    }

    // --- Drive & OAuth & Vault ---
    fun loadDriveFolders() {
        viewModelScope.launch {
            _isDriveLoading.value = true
            container.googleDriveApi.listFolders().fold(
                onSuccess = { _driveFolders.value = it },
                onFailure = { postMessage(it.message ?: "Could not load Drive folders.") }
            )
            _isDriveLoading.value = false
        }
    }

    fun loadDriveVideos(folderId: String? = vault.snapshot.value.driveFolderId.ifBlank { null }) {
        viewModelScope.launch {
            _isDriveLoading.value = true
            container.googleDriveApi.listVideos(folderId).fold(
                onSuccess = { _driveVideos.value = it },
                onFailure = { postMessage(it.message ?: "Could not list Drive videos.") }
            )
            _isDriveLoading.value = false
        }
    }

    fun selectDriveFolder(folder: DriveFolderItem) {
        vault.putSecrets(
            mapOf(
                EncryptedVault.KEY_DRIVE_FOLDER_ID to folder.id,
                EncryptedVault.KEY_DRIVE_FOLDER_NAME to folder.name
            )
        )
        postMessage("Linked Drive folder: ${folder.name}")
        loadDriveVideos(folder.id)
    }

    fun handleOAuthCallback(rawUri: String) {
        val params = OAuthPkce.parseCallback(rawUri)
        if (!params.error.isNullOrBlank()) {
            postMessage("OAuth cancelled: ${params.error}")
            return
        }
        val expectedState = vault.getOAuthState()
        if (expectedState.isNotBlank() && params.state != expectedState) {
            postMessage("OAuth state mismatch ignored.")
            return
        }
        if (!params.code.isNullOrBlank()) {
            val verifier = vault.getOAuthPkceVerifier()
            val clientId = vault.snapshot.value.googleClientId
            viewModelScope.launch {
                container.googleDriveApi.exchangeAuthCode(params.code, verifier, clientId).fold(
                    onSuccess = {
                        vault.clearOAuthPkce()
                        postMessage("Google Drive & YouTube OAuth connected.")
                        loadDriveFolders()
                    },
                    onFailure = { postMessage(it.message ?: "Google token exchange failed.") }
                )
            }
        } else if (!params.accessToken.isNullOrBlank()) {
            vault.putSecret(EncryptedVault.KEY_META_USER_TOKEN, params.accessToken)
            vault.clearOAuthPkce()
            postMessage("Meta OAuth token saved securely in Vault.")
        }
    }

    fun saveApiKeys(
        geminiKey: String,
        geminiModel: String,
        groqKey: String,
        googleClientId: String,
        metaAppId: String,
        cloudinaryCloud: String,
        cloudinaryPreset: String
    ) {
        vault.putSecrets(
            mapOf(
                EncryptedVault.KEY_GEMINI_API_KEY to geminiKey,
                EncryptedVault.KEY_GEMINI_MODEL to geminiModel.ifBlank { "gemini-2.5-flash" },
                EncryptedVault.KEY_GROQ_API_KEY to groqKey,
                EncryptedVault.KEY_GOOGLE_CLIENT_ID to googleClientId,
                EncryptedVault.KEY_META_APP_ID to metaAppId,
                EncryptedVault.KEY_CLOUDINARY_CLOUD to cloudinaryCloud,
                EncryptedVault.KEY_CLOUDINARY_PRESET to cloudinaryPreset
            )
        )
        postMessage("API keys encrypted with AES-256-GCM.")
    }

    fun saveAutomationRules(
        niche: String,
        defaultHeight: Int,
        autoApproveEnabled: Boolean,
        autoApproveThreshold: Int,
        scheduleHours: Int
    ) {
        vault.putSecret(EncryptedVault.KEY_CREATOR_NICHE, niche)
        viewModelScope.launch {
            container.settingsStore.setCreatorNiche(niche)
            container.settingsStore.setDefaultTargetHeight(defaultHeight)
            container.settingsStore.setAutoApprove(autoApproveEnabled, autoApproveThreshold)
            container.settingsStore.setDefaultScheduleHours(scheduleHours)
            _studioDraft.update { it.copy(targetHeight = defaultHeight) }
            postMessage("Automation rules saved.")
        }
    }

    fun addManualAccount(
        platform: SocialPlatform,
        handle: String,
        displayName: String,
        externalId: String,
        token: String
    ) {
        viewModelScope.launch {
            container.repository.addManualAccount(platform, handle, displayName, externalId, token).fold(
                onSuccess = { acc ->
                    _studioDraft.update { it.copy(selectedAccountIds = it.selectedAccountIds + acc.id) }
                    postMessage("Added ${acc.handle} (${platform.shortLabel}).")
                },
                onFailure = { postMessage(it.message ?: "Could not add account.") }
            )
        }
    }

    fun toggleAccountEnabled(accountId: String, enabled: Boolean) {
        viewModelScope.launch {
            dao.setAccountEnabled(accountId, enabled)
        }
    }

    fun deleteAccount(account: com.darkrai.app.data.local.SocialAccountEntity) {
        viewModelScope.launch {
            vault.removeSecret(account.vaultTokenKey)
            dao.deleteAccount(account)
            _studioDraft.update { it.copy(selectedAccountIds = it.selectedAccountIds - account.id) }
            postMessage("Removed ${account.handle}.")
        }
    }

    fun setPin(newPin: String) {
        if (vault.setPin(newPin)) {
            postMessage("Vault PIN enabled.")
        } else {
            postMessage("PIN must be 4–6 digits.")
        }
    }

    fun removePin() {
        vault.clearPin()
        _isLocked.value = false
        postMessage("Vault PIN lock disabled.")
    }

    fun setBiometricEnabled(enabled: Boolean) {
        if (enabled && !vault.isPinConfigured()) {
            postMessage("Set a 4–6 digit PIN first.")
            return
        }
        vault.setBiometricEnabled(enabled)
        postMessage(if (enabled) "Biometric unlock enabled." else "Biometric unlock disabled.")
    }

    fun disconnectGoogle() {
        vault.putSecrets(
            mapOf(
                EncryptedVault.KEY_GOOGLE_ACCESS_TOKEN to "",
                EncryptedVault.KEY_GOOGLE_REFRESH_TOKEN to "",
                EncryptedVault.KEY_GOOGLE_TOKEN_EXPIRY to ""
            )
        )
        postMessage("Google disconnected.")
    }
}
