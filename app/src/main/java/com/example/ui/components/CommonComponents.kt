package com.example.ui.components

import android.annotation.SuppressLint
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Login
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.credentials.CredentialManager
import com.example.data.model.AiProviderEntity
import com.example.data.model.ConnectionStatus
import com.example.data.model.TeamRelayRole
import com.example.data.remote.onGoogleSignInClicked
import com.example.data.remote.signOutGoogle
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusConnectedBgDark
import com.example.ui.theme.StatusConnectedBgLight
import com.example.ui.theme.StatusCooldown
import com.example.ui.theme.StatusCooldownBgDark
import com.example.ui.theme.StatusCooldownBgLight
import com.example.ui.theme.StatusDisconnected
import com.example.ui.theme.StatusDisconnectedBgDark
import com.example.ui.theme.StatusDisconnectedBgLight
import com.example.ui.theme.providerAccentColor
import com.example.ui.viewmodel.CloudSyncStatus
import com.example.ui.viewmodel.SignedInUserInfo
import com.example.ui.viewmodel.WebViewModalMode
import com.example.webview.WebViewPoolManager

fun formatCooldownRemaining(cooldownUntilMs: Long, nowMs: Long): String {
    val diffMs = (cooldownUntilMs - nowMs).coerceAtLeast(0L)
    val totalMin = (diffMs / 60_000L).toInt()
    val hours = totalMin / 60
    val mins = totalMin % 60
    return when {
        hours > 0 -> "${hours}h ${mins}m"
        mins > 0 -> "${mins}m"
        else -> "<1m"
    }
}

@Composable
fun GeminiBlueGradientBrush(): Brush {
    val p = MaterialTheme.colorScheme.primary
    val t = MaterialTheme.colorScheme.tertiary
    return Brush.horizontalGradient(listOf(p, t))
}

@Composable
fun ProviderStatusPill(
    provider: AiProviderEntity,
    nowMs: Long,
    isDark: Boolean,
    onClick: () -> Unit,
    routeBadge: String? = null,
    modifier: Modifier = Modifier
) {
    val status = provider.effectiveStatus(nowMs)
    val (dotColor, bgColor, labelSuffix) = when (status) {
        ConnectionStatus.CONNECTED -> Triple(
            StatusConnected,
            if (isDark) StatusConnectedBgDark else StatusConnectedBgLight,
            "Ready"
        )
        ConnectionStatus.NOT_SIGNED_IN -> Triple(
            StatusDisconnected,
            if (isDark) StatusDisconnectedBgDark else StatusDisconnectedBgLight,
            "Sign in"
        )
        ConnectionStatus.COOLDOWN -> Triple(
            StatusCooldown,
            if (isDark) StatusCooldownBgDark else StatusCooldownBgLight,
            formatCooldownRemaining(provider.cooldownUntilEpochMs, nowMs)
        )
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bgColor,
        border = BorderStroke(1.dp, dotColor.copy(alpha = 0.45f)),
        modifier = modifier
            .heightIn(min = 48.dp)
            .testTag("status_pill_${provider.id}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Column {
                Text(
                    text = provider.name,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = labelSuffix,
                        style = MaterialTheme.typography.labelSmall,
                        color = dotColor,
                        maxLines = 1
                    )
                    if (!routeBadge.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = routeBadge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ModelBadgeChip(
    providerName: String,
    accentKey: String,
    relayRole: TeamRelayRole? = null,
    modifier: Modifier = Modifier
) {
    val accent = providerAccentColor(accentKey)
    Surface(
        shape = RoundedCornerShape(50),
        color = accent.copy(alpha = 0.16f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accent)
            )
            Text(
                text = if (relayRole != null) "$providerName • ${relayRole.displayName}" else providerName,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Prominent Gemini-blue Firebase Google Sign-In button using Jetpack Credential Manager.
 * When signed in, transforms into an informative account chip with sync status and quick actions.
 */
@Composable
fun GoogleSignInSectionButton(
    authUser: SignedInUserInfo?,
    syncStatus: CloudSyncStatus,
    onAuthError: (String) -> Unit,
    onAuthSuccess: () -> Unit,
    onSyncNow: () -> Unit,
    onSignedOut: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    var isLoading by remember { mutableStateOf(false) }
    var showAccountDialog by remember { mutableStateOf(false) }

    if (authUser == null) {
        Button(
            onClick = {
                isLoading = true
                onGoogleSignInClicked(
                    context = context,
                    credentialManager = credentialManager,
                    onAuthSuccess = {
                        isLoading = false
                        onAuthSuccess()
                    },
                    onAuthError = { msg ->
                        isLoading = false
                        onAuthError(msg)
                    },
                    scope = scope,
                    onAuthCancelled = {
                        isLoading = false
                    }
                )
            },
            enabled = !isLoading,
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ),
            contentPadding = if (compact) PaddingValues(horizontal = 14.dp, vertical = 10.dp)
            else PaddingValues(horizontal = 20.dp, vertical = 14.dp),
            modifier = modifier
                .heightIn(min = 48.dp)
                .testTag("google_sign_in_button")
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = MaterialTheme.colorScheme.onPrimary,
                    strokeWidth = 2.dp
                )
                Spacer(Modifier.width(8.dp))
                Text("Signing in...", style = MaterialTheme.typography.labelLarge)
            } else {
                Icon(
                    imageVector = Icons.Filled.Login,
                    contentDescription = "Sign in with Google",
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (compact) "Google Sync" else "Sign in with Google",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
        }
    } else {
        val (statusIcon, statusTint, statusLabel) = when (syncStatus) {
            CloudSyncStatus.SYNCED -> Triple(Icons.Filled.CloudDone, StatusConnected, "Synced")
            CloudSyncStatus.SYNCING -> Triple(Icons.Filled.CloudSync, MaterialTheme.colorScheme.primary, "Syncing")
            CloudSyncStatus.ERROR -> Triple(Icons.Filled.CloudOff, StatusCooldown, "Sync issue")
            CloudSyncStatus.LOCAL_ONLY -> Triple(Icons.Filled.CloudOff, MaterialTheme.colorScheme.onSurfaceVariant, "Local")
        }
        Surface(
            onClick = { showAccountDialog = true },
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)),
            modifier = modifier
                .heightIn(min = 48.dp)
                .testTag("google_account_chip")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = statusIcon,
                    contentDescription = statusLabel,
                    tint = statusTint,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (compact) statusLabel else authUser.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    if (showAccountDialog && authUser != null) {
        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            icon = {
                Icon(
                    Icons.Filled.CloudDone,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Cloud Sync Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(authUser.displayName, style = MaterialTheme.typography.titleMedium)
                    if (authUser.email.isNotBlank()) {
                        Text(
                            authUser.email,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Projects, unified chat threads, and AI roster sync automatically with Firebase. Local API keys never leave your device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showAccountDialog = false
                        onSyncNow()
                    },
                    modifier = Modifier.testTag("sync_now_button")
                ) {
                    Text("Sync Now")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAccountDialog = false
                        signOutGoogle(credentialManager, scope, onSignedOut)
                    },
                    modifier = Modifier.testTag("google_sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sign Out")
                }
            }
        )
    }
}

@Composable
fun AddCustomAiDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, url: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
        title = { Text("Add Custom AI") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Connect any web AI chatbot using a persistent WebView session.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("AI Name") },
                    placeholder = { Text("e.g., Poe, You.com") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_ai_name_input")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("Website URL") },
                    placeholder = { Text("https://poe.com/") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_ai_url_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && url.isNotBlank()) {
                        onAdd(name, url)
                        onDismiss()
                    }
                },
                enabled = name.isNotBlank() && url.length > 8,
                modifier = Modifier.testTag("confirm_add_custom_ai")
            ) {
                Text("Add AI")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun CreateProjectDialog(
    initialTitle: String = "",
    initialGoal: String = "",
    dialogTitle: String = "New Project",
    onDismiss: () -> Unit,
    onSave: (title: String, goal: String) -> Unit
) {
    var title by remember { mutableStateOf(initialTitle) }
    var goal by remember { mutableStateOf(initialGoal) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Project Name") },
                    placeholder = { Text("e.g., Travel Planner, Kotlin App") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_title_input")
                )
                OutlinedTextField(
                    value = goal,
                    onValueChange = { goal = it },
                    label = { Text("Project Goal (carried across AI switches)") },
                    placeholder = { Text("What should every AI remember in this thread?") },
                    minLines = 3,
                    maxLines = 4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_goal_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onSave(title, goal)
                        onDismiss()
                    }
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("confirm_save_project")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PersistentWebViewModalSheet(
    provider: AiProviderEntity,
    mode: WebViewModalMode,
    progress: Int,
    webViewPool: WebViewPoolManager,
    onDismiss: () -> Unit,
    onMarkConnected: () -> Unit,
    onCaptureReply: () -> Unit,
    onPasteManualReply: (String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showPasteDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f).padding(start = 4.dp)) {
                    Text(
                        text = if (mode == WebViewModalMode.LOGIN) "Sign in to ${provider.name}"
                        else "Live WebView • ${provider.name}",
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = provider.url,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { webViewPool.reload(provider.id) }) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Reload page")
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close sheet")
                }
            }

            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                AndroidView(
                    factory = {
                        webViewPool.getOrCreate(provider).also { wv ->
                            webViewPool.detachFromParent(wv)
                        }
                    },
                    update = { wv ->
                        if (wv.parent is ViewGroup && wv.parent != null) {
                            // Attached properly by AndroidView
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (mode == WebViewModalMode.LOGIN) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Close")
                    }
                    Button(
                        onClick = {
                            onMarkConnected()
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 48.dp)
                            .testTag("modal_mark_connected_button")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("I'm Signed In")
                    }
                } else {
                    FilledTonalButton(
                        onClick = { showPasteDialog = true },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("manual_paste_reply_button")
                    ) {
                        Icon(Icons.Outlined.ContentPaste, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Paste")
                    }
                    Button(
                        onClick = onCaptureReply,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("capture_reply_button")
                    ) {
                        Text("Capture Reply into Chat")
                    }
                }
            }
        }
    }

    if (showPasteDialog) {
        var pasted by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteDialog = false },
            title = { Text("Paste Reply from ${provider.name}") },
            text = {
                OutlinedTextField(
                    value = pasted,
                    onValueChange = { pasted = it },
                    label = { Text("Reply Text") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onPasteManualReply(pasted)
                        showPasteDialog = false
                        onDismiss()
                    },
                    enabled = pasted.isNotBlank()
                ) {
                    Text("Insert into Chat")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteDialog = false }) { Text("Cancel") }
            }
        )
    }
}
