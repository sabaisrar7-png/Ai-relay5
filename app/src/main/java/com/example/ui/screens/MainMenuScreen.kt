package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AiProviderEntity
import com.example.data.model.ConnectionStatus
import com.example.data.model.OpenRouterPresets
import com.example.data.model.ProjectEntity
import com.example.ui.components.CreateProjectDialog
import com.example.ui.components.GoogleSignInSectionButton
import com.example.ui.components.ProviderStatusPill
import com.example.ui.components.formatCooldownRemaining
import com.example.ui.theme.StatusCooldown
import com.example.ui.viewmodel.RelayUiState

@Composable
fun MainMenuScreen(
    uiState: RelayUiState,
    onToggleTheme: () -> Unit,
    onStartApp: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRoster: () -> Unit,
    onOpenLoginModal: (String) -> Unit,
    onClearCooldown: (String) -> Unit,
    onSelectProject: (String) -> Unit,
    onCreateProject: (title: String, goal: String) -> Unit,
    onUpdateProject: (id: String, title: String, goal: String) -> Unit,
    onReplayIntro: () -> Unit,
    onSyncNow: () -> Unit,
    onAuthMessage: (String) -> Unit
) {
    val isDark = uiState.settings.darkTheme
    var showNewProjectDialog by remember { mutableStateOf(false) }
    var editingProject by remember { mutableStateOf<ProjectEntity?>(null) }
    var showProjectSwitcher by remember { mutableStateOf(false) }
    var cooldownProvider by remember { mutableStateOf<AiProviderEntity?>(null) }

    val activeProject = uiState.activeProject
    val displayProviders = remember(uiState.providers) {
        uiState.providers.sortedWith(
            compareByDescending<AiProviderEntity> { it.enabled }.thenBy { it.priorityOrder }
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.primary.copy(alpha = if (isDark) 0.16f else 0.10f),
                        MaterialTheme.colorScheme.background
                    ),
                    radius = 950f
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Top bar: App title + Theme Toggle + Firebase Google Sign-In button
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primary,
                                        MaterialTheme.colorScheme.tertiary
                                    )
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AutoAwesome,
                            contentDescription = "AI Relay Hub",
                            tint = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "AI Relay Hub",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${uiState.enabledProviders.size} AIs active",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = onToggleTheme,
                    modifier = Modifier.testTag("theme_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isDark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode,
                        contentDescription = if (isDark) "Switch to light mode" else "Switch to dark mode",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Friendly Firebase Google Sign-In / Cloud Sync Banner Card (blue Gemini style)
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.42f else 0.65f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f).padding(end = 10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CloudUpload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Column {
                            Text(
                                text = if (uiState.authUser == null) "Optional Cloud Sync"
                                else "Cloud Sync Active",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = if (uiState.authUser == null) "Back up projects & chats with Google"
                                else uiState.authUser.email.ifBlank { "Signed in with Firebase" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    GoogleSignInSectionButton(
                        authUser = uiState.authUser,
                        syncStatus = uiState.syncStatus,
                        compact = true,
                        onAuthSuccess = { onAuthMessage("Signed in with Google! Cloud sync is enabled.") },
                        onAuthError = { msg -> onAuthMessage(msg) },
                        onSyncNow = onSyncNow,
                        onSignedOut = { onAuthMessage("Signed out. Local data remains on your device.") }
                    )
                }
            }

            // Live AI Status Pills Row
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "AI Connections",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Tap red pill to sign in",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(displayProviders, key = { it.id }) { prov ->
                        val isVirtualOr = prov.url.startsWith(OpenRouterPresets.VIRTUAL_URL_PREFIX)
                        val orCfg = uiState.settings.openRouter
                        val resolvedOrModel = if (orCfg.isConnected) orCfg.resolvedModelForProvider(prov) else null
                        val routeBadge = when {
                            resolvedOrModel != null -> {
                                val isFree = resolvedOrModel.endsWith(":free") || resolvedOrModel == "openrouter/free"
                                if (isFree) "OR Free" else "OR"
                            }
                            isVirtualOr -> "OR Key"
                            else -> null
                        }
                        ProviderStatusPill(
                            provider = prov,
                            nowMs = uiState.currentTimeMs,
                            isDark = isDark,
                            routeBadge = routeBadge,
                            onClick = {
                                if (isVirtualOr) {
                                    onOpenSettings()
                                } else {
                                    when (prov.effectiveStatus(uiState.currentTimeMs)) {
                                        ConnectionStatus.NOT_SIGNED_IN -> onOpenLoginModal(prov.id)
                                        ConnectionStatus.COOLDOWN -> cooldownProvider = prov
                                        ConnectionStatus.CONNECTED -> onOpenLoginModal(prov.id)
                                    }
                                }
                            }
                        )
                    }
                }
            }

            // Active Project Card
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "ACTIVE PROJECT",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        val msgCount = activeProject?.let { uiState.messageCounts[it.id] ?: 0 } ?: 0
                        Text(
                            text = "$msgCount messages",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = activeProject?.title ?: "General Relay",
                                style = MaterialTheme.typography.headlineMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = activeProject?.goal?.ifBlank { "No project goal set yet." }
                                    ?: "Start chatting across multiple AI models in one thread.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (activeProject != null) {
                            IconButton(
                                onClick = { editingProject = activeProject },
                                modifier = Modifier.testTag("edit_project_button")
                            ) {
                                Icon(
                                    Icons.Outlined.Edit,
                                    contentDescription = "Edit project goal",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = { showProjectSwitcher = true },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("switch_project_button")
                        ) {
                            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Switch (${uiState.projects.size})", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showNewProjectDialog = true },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("new_project_button")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("New Project", maxLines = 1)
                        }
                    }
                }
            }

            // Bold Centered Primary Actions
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = onStartApp,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 58.dp)
                        .testTag("start_app_button")
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "START APP",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }

                FilledTonalButton(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("main_menu_settings_button")
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("SETTINGS", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = onOpenRoster,
                    shape = RoundedCornerShape(50),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("main_menu_roster_button")
                ) {
                    Icon(Icons.Filled.Groups, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("ACCOUNT LOGINS & AI ROSTER", style = MaterialTheme.typography.labelLarge)
                }
            }

            // Footer link: Replay App Intro
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                TextButton(
                    onClick = onReplayIntro,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("replay_intro_link")
                ) {
                    Icon(Icons.Outlined.Replay, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Replay App Intro", textAlign = TextAlign.Center)
                }
            }
        }
    }

    if (showNewProjectDialog) {
        CreateProjectDialog(
            onDismiss = { showNewProjectDialog = false },
            onSave = onCreateProject
        )
    }

    editingProject?.let { proj ->
        CreateProjectDialog(
            initialTitle = proj.title,
            initialGoal = proj.goal,
            dialogTitle = "Edit Project",
            onDismiss = { editingProject = null },
            onSave = { t, g -> onUpdateProject(proj.id, t, g) }
        )
    }

    if (showProjectSwitcher) {
        AlertDialog(
            onDismissRequest = { showProjectSwitcher = false },
            title = { Text("Switch Project") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.projects.forEach { proj ->
                        val isSelected = proj.id == activeProject?.id
                        Surface(
                            onClick = {
                                onSelectProject(proj.id)
                                showProjectSwitcher = false
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        proj.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        "${uiState.messageCounts[proj.id] ?: 0} messages",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (isSelected) {
                                    Icon(
                                        Icons.Filled.Check,
                                        contentDescription = "Active",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showProjectSwitcher = false
                    showNewProjectDialog = true
                }) { Text("+ New Project") }
            },
            dismissButton = {
                TextButton(onClick = { showProjectSwitcher = false }) { Text("Close") }
            }
        )
    }

    cooldownProvider?.let { prov ->
        AlertDialog(
            onDismissRequest = { cooldownProvider = null },
            title = { Text("${prov.name} on Cooldown") },
            text = {
                Text(
                    "Limit handoff paused ${prov.name} for ${formatCooldownRemaining(prov.cooldownUntilEpochMs, uiState.currentTimeMs)}. You can clear this cooldown early if your limit has reset.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(onClick = {
                    onClearCooldown(prov.id)
                    cooldownProvider = null
                }) {
                    Text("Clear Cooldown")
                }
            },
            dismissButton = {
                TextButton(onClick = { cooldownProvider = null }) { Text("Keep Waiting") }
            }
        )
    }
}
