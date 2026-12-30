package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.outlined.Cookie
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AiProviderEntity
import com.example.data.model.ConnectionStatus
import com.example.data.model.DirectEndpointConfig
import com.example.data.model.OpenRouterPresets
import com.example.data.model.OpenRouterTier
import com.example.data.model.TeamRelayRole
import com.example.ui.components.AddCustomAiDialog
import com.example.ui.components.GoogleSignInSectionButton
import com.example.ui.components.OpenRouterSettingsCard
import com.example.ui.components.formatCooldownRemaining
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusCooldown
import com.example.ui.theme.StatusDisconnected
import com.example.ui.theme.providerAccentColor
import com.example.ui.viewmodel.RelayUiState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    uiState: RelayUiState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleProviderEnabled: (String) -> Unit,
    onAddCustomProvider: (name: String, url: String) -> Unit,
    onDeleteCustomProvider: (String) -> Unit,
    onOpenLoginModal: (String) -> Unit,
    onClearCookies: (String) -> Unit,
    onClearCooldown: (String) -> Unit,
    onToggleDesktopSite: (String) -> Unit,
    onSaveDirectEndpoint: (id: String, baseUrl: String, apiKey: String, model: String) -> Unit,
    onMovePriority: (id: String, moveUp: Boolean) -> Unit,
    onSetCooldownHours: (Int) -> Unit,
    onSetMaxWebViews: (Int) -> Unit,
    onSetTeamRole: (TeamRelayRole, String) -> Unit,
    onReplayIntro: () -> Unit,
    onSyncNow: () -> Unit,
    onAuthMessage: (String) -> Unit,
    onSaveOpenRouterKey: (String) -> Unit,
    onClearOpenRouterKey: () -> Unit,
    onTestOpenRouterKey: (String) -> Unit,
    onSetOpenRouterTier: (OpenRouterTier) -> Unit,
    onResetOpenRouterOverrides: () -> Unit,
    onAddAllFeaturedModels: () -> Unit,
    onOpenOpenRouterBrowser: (String?) -> Unit
) {
    BackHandler(onBack = onBack)

    var showAddDialog by remember { mutableStateOf(false) }
    var expandedProviderId by remember { mutableStateOf<String?>(null) }
    var pickingRole by remember { mutableStateOf<TeamRelayRole?>(null) }

    val orderedProviders = remember(uiState.providers) {
        uiState.providers.sortedBy { it.priorityOrder }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.TopCenter)
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("settings_back_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                }
                Text(
                    text = "Settings & AI Roster",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f)
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Appearance & Firebase Google Sync
                item {
                    SettingsSectionCard(title = "Account & Appearance") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Firebase Cloud Sync", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = if (uiState.authUser == null) "Optional — keep data backed up across devices"
                                    else "Signed in as ${uiState.authUser.displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        GoogleSignInSectionButton(
                            authUser = uiState.authUser,
                            syncStatus = uiState.syncStatus,
                            onAuthSuccess = { onAuthMessage("Signed in! Cloud sync enabled.") },
                            onAuthError = { msg -> onAuthMessage(msg) },
                            onSyncNow = onSyncNow,
                            onSignedOut = { onAuthMessage("Signed out of Google Cloud Sync.") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    if (uiState.settings.darkTheme) Icons.Outlined.DarkMode else Icons.Outlined.LightMode,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column {
                                    Text("Dark Gemini-Blue Theme", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        if (uiState.settings.darkTheme) "Midnight blue active" else "Light blue active",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = uiState.settings.darkTheme,
                                onCheckedChange = { onToggleTheme() },
                                modifier = Modifier.testTag("settings_theme_switch")
                            )
                        }
                    }
                }

                // OpenRouter Top 6 Hub & Live Model Catalog
                item {
                    OpenRouterSettingsCard(
                        config = uiState.settings.openRouter,
                        isTestingKey = uiState.isTestingOpenRouterKey,
                        providerAccentLookup = { id ->
                            uiState.providers.firstOrNull { it.id == id }?.accentKey ?: "gemini_blue"
                        },
                        onSaveKey = onSaveOpenRouterKey,
                        onClearKey = onClearOpenRouterKey,
                        onTestKey = onTestOpenRouterKey,
                        onSetTier = onSetOpenRouterTier,
                        onResetOverrides = onResetOpenRouterOverrides,
                        onAddAllFeaturedModels = onAddAllFeaturedModels,
                        onOpenLiveBrowser = onOpenOpenRouterBrowser
                    )
                }

                // Account Logins & AI Roster Header
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text(
                                text = "Account Logins & AI Roster",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Tap an AI for login, cookies, desktop mode, or direct API",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(
                            onClick = { showAddDialog = true },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("settings_add_custom_ai")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Custom")
                        }
                    }
                }

                items(orderedProviders, key = { "roster_${it.id}" }) { prov ->
                    val expanded = expandedProviderId == prov.id
                    ProviderConfigCard(
                        provider = prov,
                        endpointConfig = uiState.directEndpoints[prov.id] ?: DirectEndpointConfig(),
                        openRouterModelId = if (uiState.settings.openRouter.isConnected) {
                            uiState.settings.openRouter.resolvedModelForProvider(prov)
                        } else {
                            prov.url.takeIf { it.startsWith(OpenRouterPresets.VIRTUAL_URL_PREFIX) }
                                ?.removePrefix(OpenRouterPresets.VIRTUAL_URL_PREFIX)
                        },
                        nowMs = uiState.currentTimeMs,
                        expanded = expanded,
                        onToggleExpand = {
                            expandedProviderId = if (expanded) null else prov.id
                        },
                        onToggleEnabled = { onToggleProviderEnabled(prov.id) },
                        onLogin = { onOpenLoginModal(prov.id) },
                        onClearCookies = { onClearCookies(prov.id) },
                        onClearCooldown = { onClearCooldown(prov.id) },
                        onToggleDesktop = { onToggleDesktopSite(prov.id) },
                        onDeleteCustom = { onDeleteCustomProvider(prov.id) },
                        onSaveEndpoint = { url, key, model ->
                            onSaveDirectEndpoint(prov.id, url, key, model)
                        }
                    )
                }

                // Team Relay Role Assignments (4 roles)
                item {
                    SettingsSectionCard(title = "Team Relay Roles (4-Step Pipeline)") {
                        Text(
                            "Choose which AI handles each role when Team Pipeline is enabled.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TeamRelayRole.entries.forEach { role ->
                            val assignedId = uiState.settings.teamAssignments[role]
                            val assignedName = uiState.providers.firstOrNull { it.id == assignedId }?.name ?: "Gemini"
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(role.displayName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        role.instruction,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                FilledTonalButton(
                                    onClick = { pickingRole = role },
                                    shape = RoundedCornerShape(50),
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text(assignedName, maxLines = 1)
                                }
                            }
                        }
                    }
                }

                // Failover & Performance
                item {
                    SettingsSectionCard(title = "Failover & Performance") {
                        Text(
                            "Cooldown Timer Duration",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(1, 3, 5).forEach { hrs ->
                                val selected = uiState.settings.cooldownHours == hrs
                                Surface(
                                    onClick = { onSetCooldownHours(hrs) },
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            "${hrs}h",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Max Active WebViews in Memory", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${uiState.settings.maxActiveWebViews}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = uiState.settings.maxActiveWebViews.toFloat(),
                            onValueChange = { onSetMaxWebViews(it.roundToInt()) },
                            valueRange = 3f..8f,
                            steps = 4
                        )

                        Spacer(Modifier.height(4.dp))
                        Text("Fallback Priority Chain", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Limit handoff automatically chooses the next enabled non-cooldown AI from top to bottom.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                itemsIndexed(orderedProviders, key = { _, p -> "prio_${p.id}" }) { index, prov ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.width(28.dp)
                            )
                            Text(
                                text = prov.name,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (prov.enabled) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = { onMovePriority(prov.id, true) },
                                enabled = index > 0
                            ) {
                                Icon(Icons.Filled.ArrowUpward, contentDescription = "Move up")
                            }
                            IconButton(
                                onClick = { onMovePriority(prov.id, false) },
                                enabled = index < orderedProviders.lastIndex
                            ) {
                                Icon(Icons.Filled.ArrowDownward, contentDescription = "Move down")
                            }
                        }
                    }
                }

                // Reset option
                item {
                    SettingsSectionCard(title = "Onboarding & Reset") {
                        OutlinedButton(
                            onClick = onReplayIntro,
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("settings_replay_intro_button")
                        ) {
                            Icon(Icons.Outlined.Replay, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Replay Intro & Re-run Login Wizard")
                        }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }
    }

    if (showAddDialog) {
        AddCustomAiDialog(
            onDismiss = { showAddDialog = false },
            onAdd = onAddCustomProvider
        )
    }

    pickingRole?.let { role ->
        AlertDialog(
            onDismissRequest = { pickingRole = null },
            title = { Text("Assign AI for ${role.displayName}") },
            text = {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(orderedProviders, key = { it.id }) { prov ->
                        Surface(
                            onClick = {
                                onSetTeamRole(role, prov.id)
                                pickingRole = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = prov.name,
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { pickingRole = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary
            )
            content()
        }
    }
}

@Composable
private fun ProviderConfigCard(
    provider: AiProviderEntity,
    endpointConfig: DirectEndpointConfig,
    openRouterModelId: String?,
    nowMs: Long,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onToggleEnabled: () -> Unit,
    onLogin: () -> Unit,
    onClearCookies: () -> Unit,
    onClearCooldown: () -> Unit,
    onToggleDesktop: () -> Unit,
    onDeleteCustom: () -> Unit,
    onSaveEndpoint: (url: String, key: String, model: String) -> Unit
) {
    val isVirtualOpenRouter = provider.url.startsWith(OpenRouterPresets.VIRTUAL_URL_PREFIX)
    val status = provider.effectiveStatus(nowMs)
    val (statusColor, statusLabel) = when (status) {
        ConnectionStatus.CONNECTED -> StatusConnected to "Connected"
        ConnectionStatus.NOT_SIGNED_IN -> StatusDisconnected to "Not Signed In"
        ConnectionStatus.COOLDOWN -> StatusCooldown to "Cooldown ${formatCooldownRemaining(provider.cooldownUntilEpochMs, nowMs)}"
    }
    val accent = providerAccentColor(provider.accentKey)

    var baseUrl by remember(provider.id, endpointConfig.baseUrl) { mutableStateOf(endpointConfig.baseUrl) }
    var apiKey by remember(provider.id, endpointConfig.apiKey) { mutableStateOf(endpointConfig.apiKey) }
    var modelName by remember(provider.id, endpointConfig.modelName) { mutableStateOf(endpointConfig.modelName) }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accent)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(provider.name, style = MaterialTheme.typography.titleSmall)
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isVirtualOpenRouter) "OpenRouter API" else statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isVirtualOpenRouter) MaterialTheme.colorScheme.primary else statusColor
                        )
                        if (endpointConfig.isConfigured) {
                            Text(
                                "• Direct API",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else if (!openRouterModelId.isNullOrBlank() && !isVirtualOpenRouter) {
                            Text(
                                "• OpenRouter",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                Switch(
                    checked = provider.enabled,
                    onCheckedChange = { onToggleEnabled() }
                )
                IconButton(onClick = onToggleExpand) {
                    Icon(
                        if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (expanded) "Collapse" else "Expand"
                    )
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier.padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    if (isVirtualOpenRouter) {
                        Text(
                            text = "OpenRouter Model ID: ${openRouterModelId ?: provider.url.removePrefix(OpenRouterPresets.VIRTUAL_URL_PREFIX)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Runs directly via your OpenRouter API key inside All-in-One Chat (no WebView login needed).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = onLogin,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Filled.Login, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Log In / Reconnect", maxLines = 1)
                            }
                            OutlinedButton(
                                onClick = onClearCookies,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Outlined.Cookie, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sign Out", maxLines = 1)
                            }
                        }

                        if (status == ConnectionStatus.COOLDOWN) {
                            FilledTonalButton(
                                onClick = onClearCooldown,
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Clear Cooldown Now")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Filled.DesktopWindows, contentDescription = null, modifier = Modifier.size(18.dp))
                                Text("Desktop Site Mode", style = MaterialTheme.typography.bodyMedium)
                            }
                            Switch(checked = provider.desktopSite, onCheckedChange = { onToggleDesktop() })
                        }
                    }

                    // Optional Direct OpenAI-Compatible Endpoint (local-only, never synced)
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    Icons.Filled.Key,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    "Optional Direct OpenAI-Compatible Endpoint",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            Text(
                                "Stored locally on this device only — never synced to Firebase.",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedTextField(
                                value = baseUrl,
                                onValueChange = { baseUrl = it },
                                label = { Text("Base URL") },
                                placeholder = { Text("https://api.openai.com/v1") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = apiKey,
                                onValueChange = { apiKey = it },
                                label = { Text("API Key") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = modelName,
                                onValueChange = { modelName = it },
                                label = { Text("Model ID") },
                                placeholder = { Text("gpt-4o-mini") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            FilledTonalButton(
                                onClick = { onSaveEndpoint(baseUrl, apiKey, modelName) },
                                shape = RoundedCornerShape(50),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Save Direct Endpoint")
                            }
                        }
                    }

                    if (!provider.builtIn) {
                        TextButton(
                            onClick = onDeleteCustom,
                            modifier = Modifier.align(Alignment.End)
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, tint = StatusDisconnected, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Remove Custom AI", color = StatusDisconnected)
                        }
                    }
                }
            }
        }
    }
}
