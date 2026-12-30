package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.RelaySettings
import com.example.data.model.AiProviderEntity
import com.example.data.model.AppDestination
import com.example.data.model.ChatMessageEntity
import com.example.data.model.ConnectionStatus
import com.example.data.model.DirectEndpointConfig
import com.example.data.model.MessageRole
import com.example.data.model.MessageStatus
import com.example.data.model.OpenRouterConfig
import com.example.data.model.OpenRouterModelItem
import com.example.data.model.OpenRouterPresets
import com.example.data.model.OpenRouterTier
import com.example.data.model.ProjectEntity
import com.example.data.model.TeamRelayRole
import com.example.data.model.WorkspaceMode
import com.example.data.remote.DirectOpenAiClient
import com.example.data.repository.RelayRepository
import com.example.webview.WebViewPoolManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class CloudSyncStatus {
    LOCAL_ONLY,
    SYNCING,
    SYNCED,
    ERROR
}

data class SignedInUserInfo(
    val uid: String,
    val displayName: String,
    val email: String,
    val photoUrl: String?
)

data class RelayUiState(
    val isReady: Boolean = false,
    val destination: AppDestination = AppDestination.MAIN_MENU,
    val workspaceMode: WorkspaceMode = WorkspaceMode.ALL_IN_ONE,
    val settings: RelaySettings = RelaySettings(),
    val providers: List<AiProviderEntity> = emptyList(),
    val projects: List<ProjectEntity> = emptyList(),
    val messages: List<ChatMessageEntity> = emptyList(),
    val messageCounts: Map<String, Int> = emptyMap(),
    val directEndpoints: Map<String, DirectEndpointConfig> = emptyMap(),
    val authUser: SignedInUserInfo? = null,
    val syncStatus: CloudSyncStatus = CloudSyncStatus.LOCAL_ONLY,
    val teamModeEnabled: Boolean = false,
    val activeTeamStepLabel: String? = null,
    val isGenerating: Boolean = false,
    val generatingMessageId: String? = null,
    val generatingProviderId: String? = null,
    val showPeekHint: Boolean = false,
    val webViewModalProviderId: String? = null,
    val webViewModalMode: WebViewModalMode = WebViewModalMode.LOGIN,
    val settingsFocusSection: String? = null,
    val currentTimeMs: Long = System.currentTimeMillis(),
    val snackbarMessage: String? = null,
    val webViewProgress: Int = 100,
    val isTestingOpenRouterKey: Boolean = false,
    val isLoadingOpenRouterModels: Boolean = false,
    val openRouterModels: List<OpenRouterModelItem> = emptyList(),
    val openRouterCatalogError: String? = null,
    val showOpenRouterBrowser: Boolean = false,
    val openRouterBrowserTargetSlot: String? = null
) {
    val activeProject: ProjectEntity?
        get() = projects.firstOrNull { it.id == settings.activeProjectId } ?: projects.firstOrNull()

    val enabledProviders: List<AiProviderEntity>
        get() = providers.filter { it.enabled }.sortedBy { it.priorityOrder }

    val activeProvider: AiProviderEntity?
        get() {
            val wantedId = activeProject?.activeProviderId
            return enabledProviders.firstOrNull { it.id == wantedId }
                ?: providers.firstOrNull { it.id == wantedId }
                ?: enabledProviders.firstOrNull()
                ?: providers.firstOrNull()
        }
}

enum class WebViewModalMode {
    LOGIN,
    PEEK
}

class RelayViewModel @JvmOverloads constructor(
    application: Application
) : AndroidViewModel(application) {

    private val repository = RelayRepository(application.applicationContext)
    private val directClient = DirectOpenAiClient()
    val webViewPool = WebViewPoolManager(application.applicationContext)

    private val _uiState = MutableStateFlow(RelayUiState())
    val uiState: StateFlow<RelayUiState> = _uiState.asStateFlow()

    private var activeGenerationJob: Job? = null
    private var cloudSyncJobs: MutableList<Job> = mutableListOf()
    private var cloudMessagesJob: Job? = null
    private var messagesJob: Job? = null
    private var endpointsJob: Job? = null
    private var authListener: FirebaseAuth.AuthStateListener? = null
    private val pendingBackStack = ArrayDeque<AppDestination>()

    init {
        webViewPool.onPageTitleOrProgress = { _, progress, _ ->
            _uiState.update { it.copy(webViewProgress = progress) }
        }
        setupAuthListener()
        initializeData()
        startCooldownTicker()
    }

    private fun setupAuthListener() {
        val current = Firebase.auth.currentUser
        if (current != null) {
            onUserSignedIn(current.uid, current.displayName, current.email, current.photoUrl?.toString())
        }
        val listener = FirebaseAuth.AuthStateListener { auth ->
            val user = auth.currentUser
            if (user != null) {
                onUserSignedIn(user.uid, user.displayName, user.email, user.photoUrl?.toString())
            } else {
                stopCloudSync()
                _uiState.update {
                    it.copy(authUser = null, syncStatus = CloudSyncStatus.LOCAL_ONLY)
                }
            }
        }
        authListener = listener
        Firebase.auth.addAuthStateListener(listener)
    }

    private fun onUserSignedIn(uid: String, name: String?, email: String?, photoUrl: String?) {
        val prevUid = _uiState.value.authUser?.uid
        val info = SignedInUserInfo(
            uid = uid,
            displayName = name?.ifBlank { email ?: "Google User" } ?: (email ?: "Google User"),
            email = email.orEmpty(),
            photoUrl = photoUrl
        )
        _uiState.update { it.copy(authUser = info) }
        if (prevUid != uid) {
            startCloudSync(uid)
        }
    }

    private fun startCloudSync(uid: String) {
        stopCloudSync()
        _uiState.update { it.copy(syncStatus = CloudSyncStatus.SYNCING) }

        cloudSyncJobs += viewModelScope.launch {
            repository.observeCloudProviders(uid)
                .catch { e ->
                    if (e is CancellationException && e.cause == null) throw e
                    _uiState.update { it.copy(syncStatus = CloudSyncStatus.ERROR) }
                }
                .collectLatest { remote ->
                    repository.mergeCloudProviders(remote)
                    _uiState.update { it.copy(syncStatus = CloudSyncStatus.SYNCED) }
                }
        }

        cloudSyncJobs += viewModelScope.launch {
            repository.observeCloudProjects(uid)
                .catch { e ->
                    if (e is CancellationException && e.cause == null) throw e
                    _uiState.update { it.copy(syncStatus = CloudSyncStatus.ERROR) }
                }
                .collectLatest { remote ->
                    repository.mergeCloudProjects(remote)
                    _uiState.update { it.copy(syncStatus = CloudSyncStatus.SYNCED) }
                }
        }

        val activeProjId = _uiState.value.activeProject?.id
        if (!activeProjId.isNullOrBlank()) {
            observeCloudMessagesForProject(uid, activeProjId)
        }

        // Push local records on initial sign-in so offline work backs up immediately
        viewModelScope.launch {
            val pushResult = repository.pushAllLocalToCloud(uid)
            _uiState.update {
                it.copy(
                    syncStatus = if (pushResult.isSuccess) CloudSyncStatus.SYNCED else CloudSyncStatus.ERROR
                )
            }
        }
    }

    private fun observeCloudMessagesForProject(uid: String, projectId: String) {
        cloudMessagesJob?.cancel()
        cloudMessagesJob = viewModelScope.launch {
            repository.observeCloudMessages(uid, projectId)
                .catch { e ->
                    if (e is CancellationException && e.cause == null) throw e
                }
                .collectLatest { remote ->
                    repository.mergeCloudMessages(remote)
                }
        }
    }

    fun stopCloudSync() {
        cloudSyncJobs.forEach { it.cancel() }
        cloudSyncJobs.clear()
        cloudMessagesJob?.cancel()
        cloudMessagesJob = null
    }

    fun triggerManualCloudSync() {
        val uid = _uiState.value.authUser?.uid ?: run {
            showMessage("Sign in with Google to enable cloud sync.")
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(syncStatus = CloudSyncStatus.SYNCING) }
            val result = repository.pushAllLocalToCloud(uid)
            if (result.isSuccess) {
                _uiState.update { it.copy(syncStatus = CloudSyncStatus.SYNCED) }
                showMessage("Synced projects, chats & AI roster to the cloud.")
            } else {
                _uiState.update { it.copy(syncStatus = CloudSyncStatus.ERROR) }
                showMessage("Cloud sync failed. Local data is safe.")
            }
        }
    }

    private fun initializeData() {
        viewModelScope.launch {
            repository.ensureSeeded()

            launch {
                repository.settingsFlow.collectLatest { settings ->
                    webViewPool.updateMaxPoolSize(settings.maxActiveWebViews)
                    _uiState.update { state ->
                        val nextDest = if (!state.isReady) {
                            if (settings.onboardingCompleted) AppDestination.MAIN_MENU else AppDestination.ONBOARDING
                        } else state.destination
                        state.copy(isReady = true, settings = settings, destination = nextDest)
                    }
                    if (settings.activeProjectId.isNotBlank()) {
                        observeMessages(settings.activeProjectId)
                        _uiState.value.authUser?.uid?.let { uid ->
                            observeCloudMessagesForProject(uid, settings.activeProjectId)
                        }
                    }
                }
            }

            launch {
                repository.providersFlow.collectLatest { providers ->
                    _uiState.update { it.copy(providers = providers) }
                    observeEndpoints(providers.map { it.id })
                }
            }

            launch {
                repository.projectsFlow
                    .distinctUntilChanged()
                    .collectLatest { projects ->
                        _uiState.update { it.copy(projects = projects) }
                        projects.forEach { proj ->
                            launch {
                                repository.observeMessageCount(proj.id).collectLatest { count ->
                                    _uiState.update { st ->
                                        st.copy(messageCounts = st.messageCounts + (proj.id to count))
                                    }
                                }
                            }
                        }
                    }
            }
        }
    }

    private fun observeMessages(projectId: String) {
        messagesJob?.cancel()
        messagesJob = viewModelScope.launch {
            repository.observeMessages(projectId).collectLatest { msgs ->
                _uiState.update { it.copy(messages = msgs) }
            }
        }
    }

    private fun observeEndpoints(providerIds: List<String>) {
        endpointsJob?.cancel()
        endpointsJob = viewModelScope.launch {
            repository.observeDirectEndpoints(providerIds).collectLatest { map ->
                _uiState.update { it.copy(directEndpoints = map) }
            }
        }
    }

    private fun startCooldownTicker() {
        viewModelScope.launch {
            while (true) {
                delay(15_000L)
                _uiState.update { it.copy(currentTimeMs = System.currentTimeMillis()) }
            }
        }
    }

    fun registerFileChooserCallback(
        callback: (ValueCallback<Array<Uri>>?, WebChromeClient.FileChooserParams?) -> Boolean
    ) {
        webViewPool.onFileChooserRequested = callback
    }

    fun showMessage(text: String) {
        _uiState.update { it.copy(snackbarMessage = text) }
    }

    fun clearMessage() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    // --- Navigation ---

    fun navigateTo(destination: AppDestination, focusSection: String? = null) {
        val current = _uiState.value.destination
        if (current != destination) {
            pendingBackStack.addLast(current)
        }
        _uiState.update {
            it.copy(destination = destination, settingsFocusSection = focusSection)
        }
    }

    fun navigateBack(): Boolean {
        val prev = pendingBackStack.removeLastOrNull() ?: return false
        _uiState.update { it.copy(destination = prev, settingsFocusSection = null) }
        return true
    }

    fun returnToMainMenu() {
        pendingBackStack.clear()
        _uiState.update { it.copy(destination = AppDestination.MAIN_MENU, settingsFocusSection = null) }
    }

    fun setWorkspaceMode(mode: WorkspaceMode) {
        _uiState.update { it.copy(workspaceMode = mode) }
    }

    fun toggleTeamMode() {
        _uiState.update { it.copy(teamModeEnabled = !it.teamModeEnabled) }
    }

    // --- Onboarding & Theme ---

    fun completeOnboarding() {
        viewModelScope.launch {
            repository.prefs.setOnboardingCompleted(true)
            pendingBackStack.clear()
            _uiState.update { it.copy(destination = AppDestination.MAIN_MENU) }
        }
    }

    fun replayOnboarding() {
        viewModelScope.launch {
            repository.prefs.setOnboardingCompleted(false)
            pendingBackStack.clear()
            _uiState.update { it.copy(destination = AppDestination.ONBOARDING) }
        }
    }

    fun toggleDarkTheme() {
        viewModelScope.launch {
            repository.prefs.setDarkTheme(!_uiState.value.settings.darkTheme)
        }
    }

    // --- Projects ---

    fun selectProject(projectId: String) {
        viewModelScope.launch {
            repository.prefs.setActiveProjectId(projectId)
            observeMessages(projectId)
            _uiState.value.authUser?.uid?.let { observeCloudMessagesForProject(it, projectId) }
        }
    }

    fun createProject(title: String, goal: String) {
        viewModelScope.launch {
            val activeProv = _uiState.value.activeProvider?.id ?: "gemini"
            val created = repository.createProject(
                title = title,
                goal = goal,
                activeProviderId = activeProv,
                syncUid = _uiState.value.authUser?.uid
            )
            observeMessages(created.id)
            showMessage("Created project \"${created.title}\"")
        }
    }

    fun updateProjectGoal(projectId: String, title: String, goal: String) {
        viewModelScope.launch {
            val proj = _uiState.value.projects.firstOrNull { it.id == projectId } ?: return@launch
            repository.updateProject(
                proj.copy(title = title.trim().ifBlank { proj.title }, goal = goal.trim()),
                _uiState.value.authUser?.uid
            )
            showMessage("Project updated.")
        }
    }

    fun deleteProject(projectId: String) {
        viewModelScope.launch {
            repository.deleteProject(projectId, _uiState.value.authUser?.uid)
            showMessage("Project removed.")
        }
    }

    // --- Providers / Roster ---

    fun toggleProviderEnabled(providerId: String) {
        viewModelScope.launch {
            val prov = _uiState.value.providers.firstOrNull { it.id == providerId } ?: return@launch
            repository.upsertProvider(prov.copy(enabled = !prov.enabled), _uiState.value.authUser?.uid)
        }
    }

    fun addCustomProvider(name: String, url: String) {
        if (name.isBlank() || url.isBlank()) {
            showMessage("Enter both a name and valid URL.")
            return
        }
        viewModelScope.launch {
            val added = repository.addCustomProvider(name, url, _uiState.value.authUser?.uid)
            showMessage("Added ${added.name} to your AI roster.")
        }
    }

    fun deleteCustomProvider(providerId: String) {
        viewModelScope.launch {
            repository.deleteCustomProvider(providerId, _uiState.value.authUser?.uid)
            showMessage("Removed custom AI.")
        }
    }

    fun toggleDesktopSite(providerId: String) {
        viewModelScope.launch {
            val prov = _uiState.value.providers.firstOrNull { it.id == providerId } ?: return@launch
            val updated = prov.copy(desktopSite = !prov.desktopSite)
            repository.upsertProvider(updated, _uiState.value.authUser?.uid)
            showMessage("${updated.name}: ${if (updated.desktopSite) "Desktop" else "Mobile"} site mode")
        }
    }

    fun markProviderConnected(providerId: String) {
        webViewPool.flushCookies()
        viewModelScope.launch {
            val prov = _uiState.value.providers.firstOrNull { it.id == providerId } ?: return@launch
            repository.upsertProvider(
                prov.copy(
                    connectionStatus = ConnectionStatus.CONNECTED.name,
                    cooldownUntilEpochMs = 0L
                ),
                _uiState.value.authUser?.uid
            )
            showMessage("${prov.name} marked as connected (cookies saved).")
        }
    }

    fun clearProviderCookies(providerId: String) {
        viewModelScope.launch {
            val prov = _uiState.value.providers.firstOrNull { it.id == providerId } ?: return@launch
            webViewPool.clearCookiesForProvider(prov)
            repository.upsertProvider(
                prov.copy(
                    connectionStatus = ConnectionStatus.NOT_SIGNED_IN.name,
                    cooldownUntilEpochMs = 0L
                ),
                _uiState.value.authUser?.uid
            )
            showMessage("Cleared cookies for ${prov.name}.")
        }
    }

    fun setProviderCooldown(providerId: String, hours: Int = _uiState.value.settings.cooldownHours) {
        viewModelScope.launch {
            val prov = _uiState.value.providers.firstOrNull { it.id == providerId } ?: return@launch
            val until = System.currentTimeMillis() + hours * 3_600_000L
            repository.upsertProvider(
                prov.copy(
                    connectionStatus = ConnectionStatus.COOLDOWN.name,
                    cooldownUntilEpochMs = until
                ),
                _uiState.value.authUser?.uid
            )
            showMessage("${prov.name} placed on ${hours}h cooldown.")
        }
    }

    fun clearProviderCooldown(providerId: String) {
        viewModelScope.launch {
            val prov = _uiState.value.providers.firstOrNull { it.id == providerId } ?: return@launch
            repository.upsertProvider(
                prov.copy(
                    connectionStatus = ConnectionStatus.CONNECTED.name,
                    cooldownUntilEpochMs = 0L
                ),
                _uiState.value.authUser?.uid
            )
            showMessage("Cleared cooldown for ${prov.name}.")
        }
    }

    fun moveProviderPriority(providerId: String, moveUp: Boolean) {
        viewModelScope.launch {
            val ordered = _uiState.value.providers.sortedBy { it.priorityOrder }.toMutableList()
            val idx = ordered.indexOfFirst { it.id == providerId }
            if (idx == -1) return@launch
            val targetIdx = if (moveUp) idx - 1 else idx + 1
            if (targetIdx !in ordered.indices) return@launch
            val item = ordered.removeAt(idx)
            ordered.add(targetIdx, item)
            ordered.forEachIndexed { index, prov ->
                if (prov.priorityOrder != index) {
                    repository.upsertProvider(prov.copy(priorityOrder = index), _uiState.value.authUser?.uid)
                }
            }
        }
    }

    fun setCooldownHours(hours: Int) {
        viewModelScope.launch { repository.prefs.setCooldownHours(hours) }
    }

    fun setMaxActiveWebViews(max: Int) {
        viewModelScope.launch { repository.prefs.setMaxActiveWebViews(max) }
    }

    fun setTeamRoleAssignment(role: TeamRelayRole, providerId: String) {
        viewModelScope.launch { repository.prefs.setTeamRoleAssignment(role, providerId) }
    }

    fun saveDirectEndpoint(providerId: String, baseUrl: String, apiKey: String, modelName: String) {
        viewModelScope.launch {
            repository.saveDirectEndpoint(
                providerId,
                DirectEndpointConfig(baseUrl = baseUrl, apiKey = apiKey, modelName = modelName)
            )
            showMessage(
                if (baseUrl.isBlank() && apiKey.isBlank()) "Cleared direct endpoint."
                else "Saved local-only direct endpoint (never synced)."
            )
        }
    }

    // --- OpenRouter Top 6 Hub & Live Model Catalog ---

    fun saveOpenRouterKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            clearOpenRouterKey()
            return
        }
        viewModelScope.launch {
            repository.prefs.saveOpenRouterApiKey(trimmed)
            val uid = _uiState.value.authUser?.uid
            val current = repository.getProviders()
            OpenRouterPresets.topSixProviderIds.forEach { pid ->
                val prov = current.firstOrNull { it.id == pid } ?: return@forEach
                repository.upsertProvider(
                    prov.copy(
                        enabled = true,
                        connectionStatus = ConnectionStatus.CONNECTED.name,
                        cooldownUntilEpochMs = 0L
                    ),
                    uid
                )
            }
            showMessage("OpenRouter connected! Top 6 AIs are enabled and ready.")
        }
    }

    fun clearOpenRouterKey() {
        viewModelScope.launch {
            repository.prefs.saveOpenRouterApiKey("")
            showMessage("Cleared OpenRouter API key. Using WebViews by default.")
        }
    }

    fun testOpenRouterKey(apiKey: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isTestingOpenRouterKey = true) }
            val result = directClient.testOpenRouterKey(apiKey)
            _uiState.update { it.copy(isTestingOpenRouterKey = false) }
            result.onSuccess { msg -> showMessage(msg) }
                .onFailure { err -> showMessage(err.localizedMessage ?: "OpenRouter key check failed.") }
        }
    }

    fun setOpenRouterTier(tier: OpenRouterTier) {
        viewModelScope.launch {
            repository.prefs.setOpenRouterTier(tier, clearOverrides = true)
            showMessage("Switched OpenRouter Top 6 to ${tier.label} presets.")
        }
    }

    fun setOpenRouterSlotOverride(providerId: String, modelId: String) {
        viewModelScope.launch {
            repository.prefs.setOpenRouterSlotOverride(providerId, modelId)
            val name = OpenRouterPresets.topSixSlots.firstOrNull { it.providerId == providerId }?.displayName ?: providerId
            showMessage("Mapped $name → $modelId")
        }
    }

    fun resetOpenRouterOverrides() {
        viewModelScope.launch {
            repository.prefs.clearAllOpenRouterOverrides()
            showMessage("Reset OpenRouter slots to defaults.")
        }
    }

    fun openOpenRouterBrowser(targetSlotProviderId: String? = null) {
        _uiState.update {
            it.copy(
                showOpenRouterBrowser = true,
                openRouterBrowserTargetSlot = targetSlotProviderId
            )
        }
        if (_uiState.value.openRouterModels.isEmpty() && !_uiState.value.isLoadingOpenRouterModels) {
            refreshOpenRouterCatalog()
        }
    }

    fun closeOpenRouterBrowser() {
        _uiState.update {
            it.copy(showOpenRouterBrowser = false, openRouterBrowserTargetSlot = null)
        }
    }

    fun refreshOpenRouterCatalog() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingOpenRouterModels = true, openRouterCatalogError = null) }
            val key = _uiState.value.settings.openRouter.apiKey.ifBlank { null }
            val result = directClient.fetchOpenRouterModels(key)
            result.onSuccess { list ->
                _uiState.update {
                    it.copy(
                        isLoadingOpenRouterModels = false,
                        openRouterModels = list,
                        openRouterCatalogError = null
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isLoadingOpenRouterModels = false,
                        openRouterCatalogError = err.localizedMessage ?: "Network error"
                    )
                }
            }
        }
    }

    fun addOpenRouterModelAsProvider(item: OpenRouterModelItem) {
        viewModelScope.launch {
            val existing = _uiState.value.providers.firstOrNull {
                it.url == "${OpenRouterPresets.VIRTUAL_URL_PREFIX}${item.id}"
            }
            if (existing != null) {
                repository.upsertProvider(
                    existing.copy(enabled = true, connectionStatus = ConnectionStatus.CONNECTED.name),
                    _uiState.value.authUser?.uid
                )
                showMessage("${item.name} is already in your roster.")
                return@launch
            }
            val added = repository.addCustomProvider(
                name = item.name,
                url = "${OpenRouterPresets.VIRTUAL_URL_PREFIX}${item.id}",
                syncUid = _uiState.value.authUser?.uid
            )
            if (_uiState.value.settings.openRouter.isConnected) {
                repository.upsertProvider(
                    added.copy(connectionStatus = ConnectionStatus.CONNECTED.name),
                    _uiState.value.authUser?.uid
                )
            }
        }
    }

    fun addAllOpenRouterModels(items: List<OpenRouterModelItem>) {
        viewModelScope.launch {
            val uid = _uiState.value.authUser?.uid
            val existingUrls = repository.getProviders().map { it.url }.toMutableSet()
            var addedCount = 0
            val connected = _uiState.value.settings.openRouter.isConnected
            for (item in items) {
                val virtualUrl = "${OpenRouterPresets.VIRTUAL_URL_PREFIX}${item.id}"
                if (virtualUrl in existingUrls) continue
                val created = repository.addCustomProvider(
                    name = item.name,
                    url = virtualUrl,
                    syncUid = uid
                )
                if (connected) {
                    repository.upsertProvider(
                        created.copy(connectionStatus = ConnectionStatus.CONNECTED.name),
                        uid
                    )
                }
                existingUrls.add(virtualUrl)
                addedCount++
            }
            showMessage(
                if (addedCount > 0) "Added $addedCount OpenRouter models to your chat roster."
                else "All selected OpenRouter models are already in your roster."
            )
        }
    }

    // --- Modals ---

    fun openLoginModal(providerId: String) {
        _uiState.update {
            it.copy(webViewModalProviderId = providerId, webViewModalMode = WebViewModalMode.LOGIN)
        }
    }

    fun openPeekModal(providerId: String) {
        _uiState.update {
            it.copy(webViewModalProviderId = providerId, webViewModalMode = WebViewModalMode.PEEK)
        }
    }

    fun closeWebViewModal() {
        webViewPool.flushCookies()
        _uiState.update { it.copy(webViewModalProviderId = null) }
    }

    // --- Switching Active Model in Unified Chat ---

    fun switchActiveModel(providerId: String) {
        viewModelScope.launch {
            val proj = _uiState.value.activeProject ?: return@launch
            if (proj.activeProviderId == providerId) return@launch
            repository.updateProject(proj.copy(activeProviderId = providerId), _uiState.value.authUser?.uid)
        }
    }

    // --- Unified Chat Engine (Hybrid WebView + Optional Direct OpenAI SSE + Context Carry-Over) ---

    private fun buildContextCarryOverPrompt(
        project: ProjectEntity,
        messages: List<ChatMessageEntity>,
        targetProviderName: String,
        latestUserPrompt: String,
        didSwitchModel: Boolean,
        relayRole: TeamRelayRole? = null
    ): String {
        val sb = StringBuilder()
        if (didSwitchModel || relayRole != null) {
            sb.appendLine("[AI Relay Hub — Unified Thread Context]")
            if (project.goal.isNotBlank()) {
                sb.appendLine("Project Goal: ${project.goal}")
            }
            val recent = messages
                .filter { it.messageRole() != MessageRole.SYSTEM_DIVIDER && it.content.isNotBlank() }
                .takeLast(8)
            if (recent.isNotEmpty()) {
                sb.appendLine("Recent conversation:")
                recent.forEach { m ->
                    val who = when (m.messageRole()) {
                        MessageRole.USER -> "User"
                        MessageRole.ASSISTANT -> {
                            val r = m.teamRoleOrNull()?.displayName?.let { " ($it)" } ?: ""
                            "${m.providerName}$r"
                        }
                        MessageRole.SYSTEM_DIVIDER -> "System"
                    }
                    sb.appendLine("- $who: ${m.content.take(700)}")
                }
            }
            if (relayRole != null) {
                sb.appendLine()
                sb.appendLine("Your Role: ${relayRole.displayName} — ${relayRole.instruction}")
            } else {
                sb.appendLine()
                sb.appendLine("You are now $targetProviderName picking up seamlessly in the exact same thread.")
            }
            sb.appendLine()
            sb.append("User request: ")
            sb.append(latestUserPrompt)
        } else {
            sb.append(latestUserPrompt)
        }
        return sb.toString()
    }

    fun sendPrompt(rawText: String) {
        val prompt = rawText.trim()
        if (prompt.isEmpty() || _uiState.value.isGenerating) return

        if (_uiState.value.teamModeEnabled) {
            sendTeamRelayPrompt(prompt)
            return
        }

        val proj = _uiState.value.activeProject ?: return
        val provider = _uiState.value.activeProvider ?: return
        val uid = _uiState.value.authUser?.uid

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            val historyBefore = repository.getMessages(proj.id)
            val lastAssistant = historyBefore.lastOrNull { it.messageRole() == MessageRole.ASSISTANT }
            val didSwitch = lastAssistant != null && lastAssistant.providerId != provider.id

            if (didSwitch) {
                repository.appendMessage(
                    projectId = proj.id,
                    role = MessageRole.SYSTEM_DIVIDER,
                    providerId = provider.id,
                    providerName = provider.name,
                    content = "Switched from ${lastAssistant!!.providerName} to ${provider.name} • Context carried over",
                    status = MessageStatus.DONE,
                    syncUid = uid
                )
            }

            repository.appendMessage(
                projectId = proj.id,
                role = MessageRole.USER,
                providerId = provider.id,
                providerName = provider.name,
                content = prompt,
                status = MessageStatus.DONE,
                syncUid = uid
            )

            val promptToSend = buildContextCarryOverPrompt(
                project = proj,
                messages = historyBefore,
                targetProviderName = provider.name,
                latestUserPrompt = prompt,
                didSwitchModel = didSwitch
            )

            executeSingleProviderReply(
                projectId = proj.id,
                provider = provider,
                promptToSend = promptToSend,
                relayRole = null,
                uid = uid
            )
        }
    }

    private suspend fun executeSingleProviderReply(
        projectId: String,
        provider: AiProviderEntity,
        promptToSend: String,
        relayRole: TeamRelayRole?,
        uid: String?
    ) {
        val placeholder = repository.appendMessage(
            projectId = projectId,
            role = MessageRole.ASSISTANT,
            providerId = provider.id,
            providerName = provider.name,
            content = "",
            status = MessageStatus.SENDING,
            relayRole = relayRole,
            syncUid = uid
        )

        _uiState.update {
            it.copy(
                isGenerating = true,
                generatingMessageId = placeholder.id,
                generatingProviderId = provider.id,
                showPeekHint = true
            )
        }

        val endpoint = repository.getDirectEndpoint(provider.id)
        val openRouterCfg = _uiState.value.settings.openRouter
        val openRouterModel = openRouterCfg.resolvedModelForProvider(provider)
        val isVirtualOpenRouter = provider.url.startsWith(OpenRouterPresets.VIRTUAL_URL_PREFIX)

        if (endpoint.isConfigured) {
            val outcome = directClient.streamChatCompletion(endpoint, promptToSend) { partial ->
                viewModelScope.launch {
                    repository.updateMessageContentAndStatus(
                        messageId = placeholder.id,
                        projectId = projectId,
                        content = partial,
                        status = MessageStatus.STREAMING,
                        syncUid = null
                    )
                }
            }
            when (outcome) {
                is DirectOpenAiClient.StreamOutcome.Success -> {
                    repository.updateMessageContentAndStatus(
                        placeholder.id, projectId, outcome.fullText, MessageStatus.DONE, uid
                    )
                }
                is DirectOpenAiClient.StreamOutcome.RateLimited -> {
                    repository.updateMessageContentAndStatus(
                        placeholder.id, projectId, outcome.message, MessageStatus.RATE_LIMITED, uid
                    )
                }
                is DirectOpenAiClient.StreamOutcome.Failure -> {
                    repository.updateMessageContentAndStatus(
                        placeholder.id, projectId, outcome.message, MessageStatus.ERROR, uid
                    )
                }
            }
        } else if (openRouterCfg.isConnected && !openRouterModel.isNullOrBlank()) {
            val orConfig = DirectEndpointConfig(
                baseUrl = OpenRouterPresets.BASE_URL,
                apiKey = openRouterCfg.apiKey,
                modelName = openRouterModel
            )
            val orHeaders = mapOf(
                "HTTP-Referer" to OpenRouterPresets.APP_REFERER,
                "X-Title" to OpenRouterPresets.APP_TITLE
            )
            val outcome = directClient.streamChatCompletion(
                config = orConfig,
                prompt = promptToSend,
                extraHeaders = orHeaders
            ) { partial ->
                viewModelScope.launch {
                    repository.updateMessageContentAndStatus(
                        messageId = placeholder.id,
                        projectId = projectId,
                        content = partial,
                        status = MessageStatus.STREAMING,
                        syncUid = null
                    )
                }
            }
            when (outcome) {
                is DirectOpenAiClient.StreamOutcome.Success -> {
                    repository.updateMessageContentAndStatus(
                        placeholder.id, projectId, outcome.fullText, MessageStatus.DONE, uid
                    )
                }
                is DirectOpenAiClient.StreamOutcome.RateLimited,
                is DirectOpenAiClient.StreamOutcome.Failure -> {
                    val errMsg = when (outcome) {
                        is DirectOpenAiClient.StreamOutcome.RateLimited -> outcome.message
                        is DirectOpenAiClient.StreamOutcome.Failure -> outcome.message
                        else -> "OpenRouter error"
                    }
                    if (!isVirtualOpenRouter) {
                        repository.updateMessageContentAndStatus(
                            placeholder.id,
                            projectId,
                            "*OpenRouter ($openRouterModel) paused: $errMsg — falling back to ${provider.name} WebView...*",
                            MessageStatus.STREAMING,
                            null
                        )
                        executeWebViewBridge(placeholder.id, projectId, provider, promptToSend, uid)
                    } else {
                        val finalStatus = if (outcome is DirectOpenAiClient.StreamOutcome.RateLimited)
                            MessageStatus.RATE_LIMITED else MessageStatus.ERROR
                        repository.updateMessageContentAndStatus(
                            placeholder.id,
                            projectId,
                            "OpenRouter ($openRouterModel) error: $errMsg",
                            finalStatus,
                            uid
                        )
                    }
                }
            }
        } else if (isVirtualOpenRouter) {
            repository.updateMessageContentAndStatus(
                placeholder.id,
                projectId,
                "Add your OpenRouter API key in **Settings → OpenRouter Top 6 Hub** to chat with **${provider.name}** (`$openRouterModel`).",
                MessageStatus.ERROR,
                uid
            )
        } else {
            executeWebViewBridge(placeholder.id, projectId, provider, promptToSend, uid)
        }

        _uiState.update {
            if (it.generatingMessageId == placeholder.id) {
                it.copy(isGenerating = false, generatingMessageId = null, generatingProviderId = null, showPeekHint = false)
            } else it
        }
    }

    private suspend fun executeWebViewBridge(
        messageId: String,
        projectId: String,
        provider: AiProviderEntity,
        promptToSend: String,
        uid: String?
    ) {
        val baseline = webViewPool.extractLatestReply(provider)
        val sent = webViewPool.injectPromptAndSend(provider, promptToSend)
        if (!sent) {
            repository.updateMessageContentAndStatus(
                messageId,
                projectId,
                "Tap \"Peek Live WebView\" to sign in, solve any CAPTCHA, or paste the reply from ${provider.name} right into this thread.",
                MessageStatus.ERROR,
                uid
            )
        } else {
            var lastSeen = baseline
            var stableTicks = 0
            var capturedAny = false
            for (tick in 0 until 32) {
                delay(1200L)
                if (_uiState.value.generatingMessageId != messageId) break
                val current = webViewPool.extractLatestReply(provider)
                if (current.isNotBlank() && current != baseline) {
                    capturedAny = true
                    if (webViewPool.looksRateLimited(current) && current.length < 280) {
                        repository.updateMessageContentAndStatus(
                            messageId, projectId, current, MessageStatus.RATE_LIMITED, uid
                        )
                        break
                    }
                    if (current == lastSeen) {
                        stableTicks++
                        repository.updateMessageContentAndStatus(
                            messageId,
                            projectId,
                            current,
                            if (stableTicks >= 2) MessageStatus.DONE else MessageStatus.STREAMING,
                            if (stableTicks >= 2) uid else null
                        )
                        if (stableTicks >= 2) break
                    } else {
                        lastSeen = current
                        stableTicks = 0
                        repository.updateMessageContentAndStatus(
                            messageId, projectId, current, MessageStatus.STREAMING, null
                        )
                    }
                }
            }
            if (!capturedAny && _uiState.value.generatingMessageId == messageId) {
                repository.updateMessageContentAndStatus(
                    messageId,
                    projectId,
                    "Still waiting on ${provider.name}'s web page. Tap \"Peek Live WebView\" to finish sign-in/CAPTCHA or capture the reply directly.",
                    MessageStatus.ERROR,
                    uid
                )
            }
        }
    }

    fun sendTeamRelayPrompt(prompt: String) {
        val proj = _uiState.value.activeProject ?: return
        val uid = _uiState.value.authUser?.uid
        val allProviders = _uiState.value.providers
        val assignments = _uiState.value.settings.teamAssignments

        activeGenerationJob?.cancel()
        activeGenerationJob = viewModelScope.launch {
            repository.appendMessage(
                projectId = proj.id,
                role = MessageRole.USER,
                providerId = "team_relay",
                providerName = "Team Relay",
                content = prompt,
                status = MessageStatus.DONE,
                syncUid = uid
            )

            repository.appendMessage(
                projectId = proj.id,
                role = MessageRole.SYSTEM_DIVIDER,
                providerId = "team_relay",
                providerName = "Team Relay",
                content = "Team Pipeline started: Researcher → Planner → Builder → Reviewer",
                status = MessageStatus.DONE,
                syncUid = uid
            )

            for (role in TeamRelayRole.entries) {
                val targetId = assignments[role]
                val provider = allProviders.firstOrNull { it.id == targetId && it.effectiveStatus() != ConnectionStatus.COOLDOWN }
                    ?: _uiState.value.enabledProviders.firstOrNull { it.effectiveStatus() != ConnectionStatus.COOLDOWN }
                    ?: allProviders.firstOrNull()
                    ?: break

                _uiState.update { it.copy(activeTeamStepLabel = "${role.displayName} • ${provider.name}") }

                val latestHistory = repository.getMessages(proj.id)
                val packagedPrompt = buildContextCarryOverPrompt(
                    project = proj,
                    messages = latestHistory,
                    targetProviderName = provider.name,
                    latestUserPrompt = prompt,
                    didSwitchModel = true,
                    relayRole = role
                )

                executeSingleProviderReply(
                    projectId = proj.id,
                    provider = provider,
                    promptToSend = packagedPrompt,
                    relayRole = role,
                    uid = uid
                )
            }

            _uiState.update { it.copy(activeTeamStepLabel = null) }
        }
    }

    fun captureReplyIntoChat(providerId: String) {
        viewModelScope.launch {
            val prov = _uiState.value.providers.firstOrNull { it.id == providerId } ?: return@launch
            val text = webViewPool.extractLatestReply(prov)
            if (text.isBlank()) {
                showMessage("No reply detected yet. You can paste it manually below.")
                return@launch
            }
            submitCapturedReply(prov, text)
            closeWebViewModal()
        }
    }

    fun submitCapturedReply(provider: AiProviderEntity, rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty()) return
        viewModelScope.launch {
            val proj = _uiState.value.activeProject ?: return@launch
            val uid = _uiState.value.authUser?.uid
            val activeMsgId = _uiState.value.generatingMessageId
            if (activeMsgId != null) {
                repository.updateMessageContentAndStatus(
                    activeMsgId, proj.id, text, MessageStatus.DONE, uid
                )
                _uiState.update {
                    it.copy(isGenerating = false, generatingMessageId = null, generatingProviderId = null, showPeekHint = false)
                }
            } else {
                repository.appendMessage(
                    projectId = proj.id,
                    role = MessageRole.ASSISTANT,
                    providerId = provider.id,
                    providerName = provider.name,
                    content = text,
                    status = MessageStatus.DONE,
                    syncUid = uid
                )
            }
            showMessage("Captured ${provider.name} reply into chat.")
        }
    }

    fun triggerLimitHandoff(markCooldown: Boolean, retryPromptOverride: String? = null) {
        val proj = _uiState.value.activeProject ?: return
        val current = _uiState.value.activeProvider ?: return
        val now = System.currentTimeMillis()
        val uid = _uiState.value.authUser?.uid

        val candidates = _uiState.value.providers
            .filter { it.enabled && it.id != current.id && it.effectiveStatus(now) != ConnectionStatus.COOLDOWN }
            .sortedBy { it.priorityOrder }

        val nextProvider = candidates.firstOrNull()
            ?: _uiState.value.providers.firstOrNull { it.id != current.id && it.effectiveStatus(now) != ConnectionStatus.COOLDOWN }

        if (nextProvider == null) {
            showMessage("All other AIs are currently on cooldown. Clear one in Hub or Settings.")
            return
        }

        activeGenerationJob?.cancel()
        viewModelScope.launch {
            if (markCooldown) {
                setProviderCooldown(current.id, _uiState.value.settings.cooldownHours)
            }
            repository.updateProject(proj.copy(activeProviderId = nextProvider.id), uid)

            repository.appendMessage(
                projectId = proj.id,
                role = MessageRole.SYSTEM_DIVIDER,
                providerId = nextProvider.id,
                providerName = nextProvider.name,
                content = "Limit handoff: ${current.name} → ${nextProvider.name}",
                status = MessageStatus.DONE,
                syncUid = uid
            )

            val history = repository.getMessages(proj.id)
            val lastUserText = retryPromptOverride
                ?: history.lastOrNull { it.messageRole() == MessageRole.USER }?.content
                ?: "Continue our previous conversation seamlessly."

            val handoffPrompt = buildContextCarryOverPrompt(
                project = proj,
                messages = history,
                targetProviderName = nextProvider.name,
                latestUserPrompt = lastUserText,
                didSwitchModel = true
            )

            executeSingleProviderReply(
                projectId = proj.id,
                provider = nextProvider,
                promptToSend = handoffPrompt,
                relayRole = null,
                uid = uid
            )
        }
    }

    fun handoffFromWebViewTab(fromProviderId: String, targetProviderId: String, note: String) {
        viewModelScope.launch {
            val from = _uiState.value.providers.firstOrNull { it.id == fromProviderId } ?: return@launch
            val target = _uiState.value.providers.firstOrNull { it.id == targetProviderId } ?: return@launch
            val proj = _uiState.value.activeProject ?: return@launch
            val uid = _uiState.value.authUser?.uid

            val extracted = note.ifBlank { webViewPool.extractLatestReply(from) }
                .ifBlank { "Continuing work started inside ${from.name}." }

            repository.updateProject(proj.copy(activeProviderId = target.id), uid)
            repository.appendMessage(
                projectId = proj.id,
                role = MessageRole.ASSISTANT,
                providerId = from.id,
                providerName = from.name,
                content = extracted,
                status = MessageStatus.DONE,
                syncUid = uid
            )
            repository.appendMessage(
                projectId = proj.id,
                role = MessageRole.SYSTEM_DIVIDER,
                providerId = target.id,
                providerName = target.name,
                content = "Handed off from ${from.name} tab to ${target.name}",
                status = MessageStatus.DONE,
                syncUid = uid
            )
            setWorkspaceMode(WorkspaceMode.ALL_IN_ONE)
            showMessage("Handed off context to ${target.name} in Unified Chat.")
        }
    }

    override fun onCleared() {
        super.onCleared()
        authListener?.let { Firebase.auth.removeAuthStateListener(it) }
        stopCloudSync()
        webViewPool.destroyAll()
    }
}
