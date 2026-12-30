package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.WorkspaceMode
import com.example.ui.components.AddCustomAiDialog
import com.example.ui.viewmodel.RelayUiState
import com.example.webview.WebViewPoolManager

@Composable
fun WorkspaceScreen(
    uiState: RelayUiState,
    webViewPool: WebViewPoolManager,
    onBackToMenu: () -> Unit,
    onSetMode: (WorkspaceMode) -> Unit,
    onToggleTeamMode: () -> Unit,
    onSelectProject: (String) -> Unit,
    onSendPrompt: (String) -> Unit,
    onSelectModel: (String) -> Unit,
    onToggleDesktopSite: (String) -> Unit,
    onPeekProvider: (String) -> Unit,
    onTriggerLimitHandoff: (markCooldown: Boolean, retryPrompt: String?) -> Unit,
    onHandoffFromTab: (fromId: String, targetId: String, note: String) -> Unit,
    onAddCustomAi: (name: String, url: String) -> Unit
) {
    var showLimitDialog by remember { mutableStateOf(false) }
    var showProjectMenu by remember { mutableStateOf(false) }
    var showAddCustomDialog by remember { mutableStateOf(false) }

    BackHandler {
        val activeId = uiState.activeProvider?.id
        if (uiState.workspaceMode == WorkspaceMode.WEBVIEW && activeId != null && webViewPool.goBack(activeId)) {
            // Consumed by WebView back history
        } else {
            onBackToMenu()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Unified Workspace Top Bar (respects status bar notch safely)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onBackToMenu,
                        modifier = Modifier.testTag("workspace_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Main Menu")
                    }

                    // Active Project selector pill
                    Surface(
                        onClick = { showProjectMenu = true },
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("workspace_project_selector")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = uiState.activeProject?.title ?: "General Relay",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Team Relay toggle button
                    IconButton(
                        onClick = onToggleTeamMode,
                        modifier = Modifier.testTag("workspace_team_mode_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Groups,
                            contentDescription = "Toggle Team Relay Mode",
                            tint = if (uiState.teamModeEnabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Limit Hit -> Switch action button
                    FilledTonalButton(
                        onClick = { showLimitDialog = true },
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("limit_hit_switch_button")
                    ) {
                        Icon(Icons.Filled.SwapHoriz, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Switch", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                    }
                }

                // Segmented Mode Toggle: All-in-One | WebView
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ModeTogglePill(
                        label = "All-in-One Chat",
                        selected = uiState.workspaceMode == WorkspaceMode.ALL_IN_ONE,
                        onClick = { onSetMode(WorkspaceMode.ALL_IN_ONE) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_toggle_all_in_one")
                    )
                    ModeTogglePill(
                        label = "WebView Tabs",
                        selected = uiState.workspaceMode == WorkspaceMode.WEBVIEW,
                        onClick = { onSetMode(WorkspaceMode.WEBVIEW) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("mode_toggle_webview")
                    )
                }
            }
        }

        // Body Mode Switch
        when (uiState.workspaceMode) {
            WorkspaceMode.ALL_IN_ONE -> UnifiedChatPane(
                uiState = uiState,
                onSendPrompt = onSendPrompt,
                onSelectModel = onSelectModel,
                onPeekProvider = onPeekProvider,
                onRetryWithNextAi = { retryPrompt -> onTriggerLimitHandoff(false, retryPrompt) },
                onToggleTeamMode = onToggleTeamMode,
                onOpenAddCustomAi = { showAddCustomDialog = true },
                modifier = Modifier.weight(1f)
            )
            WorkspaceMode.WEBVIEW -> WebViewTabsPane(
                uiState = uiState,
                webViewPool = webViewPool,
                onSelectProvider = onSelectModel,
                onToggleDesktopSite = onToggleDesktopSite,
                onHandoff = onHandoffFromTab,
                modifier = Modifier.weight(1f)
            )
        }
    }

    if (showLimitDialog) {
        var markCooldown by remember { mutableStateOf(true) }
        val currentName = uiState.activeProvider?.name ?: "current AI"
        AlertDialog(
            onDismissRequest = { showLimitDialog = false },
            icon = { Icon(Icons.Filled.SwapHoriz, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Limit Hit → Switch AI") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Switch instantly to the next available AI in your Fallback Priority Chain and continue right inside this same thread.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = markCooldown, onCheckedChange = { markCooldown = it })
                        Text(
                            "Put $currentName on ${uiState.settings.cooldownHours}h cooldown",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showLimitDialog = false
                        onTriggerLimitHandoff(markCooldown, null)
                    },
                    modifier = Modifier.testTag("confirm_limit_handoff")
                ) {
                    Text("Switch & Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLimitDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showProjectMenu) {
        AlertDialog(
            onDismissRequest = { showProjectMenu = false },
            title = { Text("Switch Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.projects.forEach { proj ->
                        val active = proj.id == uiState.activeProject?.id
                        Surface(
                            onClick = {
                                onSelectProject(proj.id)
                                showProjectMenu = false
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (active) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = proj.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showProjectMenu = false }) { Text("Close") }
            }
        )
    }

    if (showAddCustomDialog) {
        AddCustomAiDialog(
            onDismiss = { showAddCustomDialog = false },
            onAdd = onAddCustomAi
        )
    }
}

@Composable
private fun ModeTogglePill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.primary
        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
