package com.example

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.ValueCallback
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.model.AppDestination
import com.example.data.model.OpenRouterPresets
import com.example.ui.components.OpenRouterLiveBrowserSheet
import com.example.ui.components.PersistentWebViewModalSheet
import com.example.ui.screens.MainMenuScreen
import com.example.ui.screens.OnboardingWizardScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.WorkspaceScreen
import com.example.ui.theme.AiRelayHubTheme
import com.example.ui.viewmodel.RelayViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AiRelayHubRoot()
        }
    }
}

@Composable
private fun AiRelayHubRoot(
    viewModel: RelayViewModel = viewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Wire WebView file uploads via ActivityResultLauncher
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val fileChooserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val uris: Array<Uri>? = if (result.resultCode == Activity.RESULT_OK) {
            val data = result.data
            when {
                data?.clipData != null -> Array(data.clipData!!.itemCount) { i ->
                    data.clipData!!.getItemAt(i).uri
                }
                data?.data != null -> arrayOf(data.data!!)
                else -> null
            }
        } else null
        pendingFileCallback?.onReceiveValue(uris)
        pendingFileCallback = null
    }

    LaunchedEffect(viewModel) {
        viewModel.registerFileChooserCallback { callback, params ->
            pendingFileCallback?.onReceiveValue(null)
            pendingFileCallback = callback
            val intent = params?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            try {
                fileChooserLauncher.launch(intent)
                true
            } catch (_: Exception) {
                pendingFileCallback?.onReceiveValue(null)
                pendingFileCallback = null
                false
            }
        }
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (msg != null) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearMessage()
        }
    }

    AiRelayHubTheme(darkTheme = uiState.settings.darkTheme) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            if (!uiState.isReady) {
                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            } else {
                when (uiState.destination) {
                    AppDestination.ONBOARDING -> OnboardingWizardScreen(
                        uiState = uiState,
                        webViewPool = viewModel.webViewPool,
                        onToggleProvider = viewModel::toggleProviderEnabled,
                        onAddCustomProvider = viewModel::addCustomProvider,
                        onMarkProviderConnected = viewModel::markProviderConnected,
                        onFinishOnboarding = viewModel::completeOnboarding
                    )

                    AppDestination.MAIN_MENU -> MainMenuScreen(
                        uiState = uiState,
                        onToggleTheme = viewModel::toggleDarkTheme,
                        onStartApp = { viewModel.navigateTo(AppDestination.WORKSPACE) },
                        onOpenSettings = { viewModel.navigateTo(AppDestination.SETTINGS) },
                        onOpenRoster = { viewModel.navigateTo(AppDestination.SETTINGS, focusSection = "roster") },
                        onOpenLoginModal = viewModel::openLoginModal,
                        onClearCooldown = viewModel::clearProviderCooldown,
                        onSelectProject = viewModel::selectProject,
                        onCreateProject = viewModel::createProject,
                        onUpdateProject = viewModel::updateProjectGoal,
                        onReplayIntro = viewModel::replayOnboarding,
                        onSyncNow = viewModel::triggerManualCloudSync,
                        onAuthMessage = viewModel::showMessage
                    )

                    AppDestination.WORKSPACE -> WorkspaceScreen(
                        uiState = uiState,
                        webViewPool = viewModel.webViewPool,
                        onBackToMenu = viewModel::returnToMainMenu,
                        onSetMode = viewModel::setWorkspaceMode,
                        onToggleTeamMode = viewModel::toggleTeamMode,
                        onSelectProject = viewModel::selectProject,
                        onSendPrompt = viewModel::sendPrompt,
                        onSelectModel = viewModel::switchActiveModel,
                        onToggleDesktopSite = viewModel::toggleDesktopSite,
                        onPeekProvider = viewModel::openPeekModal,
                        onTriggerLimitHandoff = viewModel::triggerLimitHandoff,
                        onHandoffFromTab = viewModel::handoffFromWebViewTab,
                        onAddCustomAi = viewModel::addCustomProvider
                    )

                    AppDestination.SETTINGS -> SettingsScreen(
                        uiState = uiState,
                        onBack = {
                            if (!viewModel.navigateBack()) viewModel.returnToMainMenu()
                        },
                        onToggleTheme = viewModel::toggleDarkTheme,
                        onToggleProviderEnabled = viewModel::toggleProviderEnabled,
                        onAddCustomProvider = viewModel::addCustomProvider,
                        onDeleteCustomProvider = viewModel::deleteCustomProvider,
                        onOpenLoginModal = viewModel::openLoginModal,
                        onClearCookies = viewModel::clearProviderCookies,
                        onClearCooldown = viewModel::clearProviderCooldown,
                        onToggleDesktopSite = viewModel::toggleDesktopSite,
                        onSaveDirectEndpoint = viewModel::saveDirectEndpoint,
                        onMovePriority = viewModel::moveProviderPriority,
                        onSetCooldownHours = viewModel::setCooldownHours,
                        onSetMaxWebViews = viewModel::setMaxActiveWebViews,
                        onSetTeamRole = viewModel::setTeamRoleAssignment,
                        onReplayIntro = viewModel::replayOnboarding,
                        onSyncNow = viewModel::triggerManualCloudSync,
                        onAuthMessage = viewModel::showMessage,
                        onSaveOpenRouterKey = viewModel::saveOpenRouterKey,
                        onClearOpenRouterKey = viewModel::clearOpenRouterKey,
                        onTestOpenRouterKey = viewModel::testOpenRouterKey,
                        onSetOpenRouterTier = viewModel::setOpenRouterTier,
                        onResetOpenRouterOverrides = viewModel::resetOpenRouterOverrides,
                        onAddAllFeaturedModels = {
                            viewModel.addAllOpenRouterModels(OpenRouterPresets.featuredCatalog)
                        },
                        onOpenOpenRouterBrowser = viewModel::openOpenRouterBrowser
                    )
                }
            }

            // Shared Persistent WebView Login / Peek Live Sheet
            val modalProvId = uiState.webViewModalProviderId
            val modalProv = modalProvId?.let { id -> uiState.providers.firstOrNull { it.id == id } }
            if (modalProv != null) {
                PersistentWebViewModalSheet(
                    provider = modalProv,
                    mode = uiState.webViewModalMode,
                    progress = uiState.webViewProgress,
                    webViewPool = viewModel.webViewPool,
                    onDismiss = viewModel::closeWebViewModal,
                    onMarkConnected = { viewModel.markProviderConnected(modalProv.id) },
                    onCaptureReply = { viewModel.captureReplyIntoChat(modalProv.id) },
                    onPasteManualReply = { text -> viewModel.submitCapturedReply(modalProv, text) }
                )
            }

            if (uiState.showOpenRouterBrowser) {
                OpenRouterLiveBrowserSheet(
                    models = uiState.openRouterModels,
                    isLoading = uiState.isLoadingOpenRouterModels,
                    errorMessage = uiState.openRouterCatalogError,
                    preselectedProviderId = uiState.openRouterBrowserTargetSlot,
                    onRefresh = viewModel::refreshOpenRouterCatalog,
                    onAssignModel = viewModel::setOpenRouterSlotOverride,
                    onAddModelAsProvider = viewModel::addOpenRouterModelAsProvider,
                    onAddAllVisible = viewModel::addAllOpenRouterModels,
                    onDismiss = viewModel::closeOpenRouterBrowser
                )
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
            )
        }
    }
}
