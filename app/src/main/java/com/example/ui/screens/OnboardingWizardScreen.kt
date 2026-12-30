package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.AiProviderEntity
import com.example.ui.components.AddCustomAiDialog
import com.example.ui.theme.providerAccentColor
import com.example.ui.viewmodel.RelayUiState
import com.example.webview.WebViewPoolManager
import kotlinx.coroutines.launch

private data class IntroSlide(
    val title: String,
    val subtitle: String,
    val imageRes: Int,
    val badge: String
)

@Composable
fun OnboardingWizardScreen(
    uiState: RelayUiState,
    webViewPool: WebViewPoolManager,
    onToggleProvider: (String) -> Unit,
    onAddCustomProvider: (name: String, url: String) -> Unit,
    onMarkProviderConnected: (String) -> Unit,
    onFinishOnboarding: () -> Unit
) {
    // 0 = Intro Carousel, 1 = Select Active AIs, 2 = Guided Login Wizard
    var step by remember { mutableIntStateOf(0) }
    var wizardIndex by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }

    val selectedProviders = remember(uiState.providers) {
        uiState.providers.filter { it.enabled }.sortedBy { it.priorityOrder }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .align(Alignment.Center)
        ) {
            AnimatedContent(
                targetState = step,
                label = "onboarding_step",
                modifier = Modifier.fillMaxSize()
            ) { currentStep ->
                when (currentStep) {
                    0 -> IntroCarouselStep(
                        onNext = { step = 1 },
                        onSkipToHub = onFinishOnboarding
                    )
                    1 -> SelectAisStep(
                        providers = uiState.providers,
                        onToggleProvider = onToggleProvider,
                        onOpenAddCustom = { showAddDialog = true },
                        onBack = { step = 0 },
                        onStartWizard = {
                            if (selectedProviders.isNotEmpty()) {
                                wizardIndex = 0
                                step = 2
                            } else {
                                onFinishOnboarding()
                            }
                        },
                        onSkipLogin = onFinishOnboarding
                    )
                    else -> GuidedLoginWizardStep(
                        providers = selectedProviders,
                        currentIndex = wizardIndex.coerceIn(0, (selectedProviders.size - 1).coerceAtLeast(0)),
                        progress = uiState.webViewProgress,
                        webViewPool = webViewPool,
                        onSignedInNext = { prov ->
                            onMarkProviderConnected(prov.id)
                            if (wizardIndex + 1 < selectedProviders.size) {
                                wizardIndex++
                            } else {
                                onFinishOnboarding()
                            }
                        },
                        onSkipForNow = {
                            if (wizardIndex + 1 < selectedProviders.size) {
                                wizardIndex++
                            } else {
                                onFinishOnboarding()
                            }
                        },
                        onFinishEarly = onFinishOnboarding
                    )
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
}

@Composable
private fun IntroCarouselStep(
    onNext: () -> Unit,
    onSkipToHub: () -> Unit
) {
    val slides = remember {
        listOf(
            IntroSlide(
                badge = "STEP 1 OF 3",
                title = "All AIs in One Chat",
                subtitle = "Switch between Gemini, ChatGPT, Claude, DeepSeek and more inside the exact same thread without losing your conversation context.",
                imageRes = R.drawable.img_intro_unified_1798617348888
            ),
            IntroSlide(
                badge = "STEP 2 OF 3",
                title = "Team Relay Mode",
                subtitle = "Send one prompt through four AI roles in order — Researcher, Planner, Builder, and Reviewer — posting every contribution inside one clean thread.",
                imageRes = R.drawable.img_intro_team_1798617349489
            ),
            IntroSlide(
                badge = "STEP 3 OF 3",
                title = "Seamless Limit Handoff",
                subtitle = "When any AI hits its message limit, hand the work off in one tap to the next AI in your priority chain so your flow never stops.",
                imageRes = R.drawable.img_intro_handoff_1798617352655
            )
        )
    }

    val pagerState = rememberPagerState(pageCount = { slides.size })
    val scope = rememberCoroutineScope()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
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
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Text(
                    text = "AI Relay Hub",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            TextButton(
                onClick = onSkipToHub,
                modifier = Modifier.testTag("intro_skip_button")
            ) {
                Text("Skip")
            }
        }

        Spacer(Modifier.height(16.dp))

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) { page ->
            val slide = slides[page]
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                val previewPainter = if (LocalInspectionMode.current) {
                    painterResource(slide.imageRes)
                } else null

                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF0B1020),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                ) {
                    AsyncImage(
                        model = slide.imageRes,
                        contentDescription = slide.title,
                        placeholder = previewPainter,
                        error = previewPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(Modifier.height(28.dp))

                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = slide.badge,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    )
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = slide.title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = slide.subtitle,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )
            }
        }

        // Pager dots
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(vertical = 20.dp)
        ) {
            repeat(slides.size) { index ->
                val active = pagerState.currentPage == index
                Box(
                    modifier = Modifier
                        .height(8.dp)
                        .width(if (active) 28.dp else 8.dp)
                        .clip(CircleShape)
                        .background(
                            if (active) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outline
                        )
                )
            }
        }

        Button(
            onClick = {
                if (pagerState.currentPage < slides.lastIndex) {
                    scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                } else {
                    onNext()
                }
            },
            shape = RoundedCornerShape(50),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 54.dp)
                .testTag("intro_continue_button")
        ) {
            Text(
                text = if (pagerState.currentPage < slides.lastIndex) "Next" else "Choose Active AIs",
                style = MaterialTheme.typography.labelLarge
            )
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SelectAisStep(
    providers: List<AiProviderEntity>,
    onToggleProvider: (String) -> Unit,
    onOpenAddCustom: () -> Unit,
    onBack: () -> Unit,
    onStartWizard: () -> Unit,
    onSkipLogin: () -> Unit
) {
    val enabledCount = providers.count { it.enabled }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp, vertical = 16.dp)
    ) {
        Text(
            text = "Select Active AIs",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Top 4 AIs are pre-selected for a quick start. Toggle any others or add custom chatbots anytime.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(14.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            items(providers.sortedBy { !it.enabled }.thenByOrder(), key = { it.id }) { prov ->
                val accent = providerAccentColor(prov.accentKey)
                Surface(
                    onClick = { onToggleProvider(prov.id) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (prov.enabled) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
                    else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (prov.enabled) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(accent)
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = prov.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = prov.url,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Checkbox(
                            checked = prov.enabled,
                            onCheckedChange = { onToggleProvider(prov.id) }
                        )
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = onOpenAddCustom,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("wizard_add_custom_ai")
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add Custom AI")
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onStartWizard,
                shape = RoundedCornerShape(50),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("start_login_wizard_button")
            ) {
                Text("Sign In to $enabledCount Selected AIs")
                Spacer(Modifier.width(6.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                TextButton(onClick = onBack) { Text("Back") }
                TextButton(onClick = onSkipLogin, modifier = Modifier.testTag("skip_wizard_to_hub")) {
                    Text("Skip for now")
                }
            }
        }
    }
}

private fun List<AiProviderEntity>.thenByOrder(): List<AiProviderEntity> =
    sortedWith(compareByDescending<AiProviderEntity> { it.enabled }.thenBy { it.priorityOrder })

@Composable
private fun GuidedLoginWizardStep(
    providers: List<AiProviderEntity>,
    currentIndex: Int,
    progress: Int,
    webViewPool: WebViewPoolManager,
    onSignedInNext: (AiProviderEntity) -> Unit,
    onSkipForNow: () -> Unit,
    onFinishEarly: () -> Unit
) {
    val provider = providers.getOrNull(currentIndex) ?: return

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Account ${currentIndex + 1} of ${providers.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Sign in to ${provider.name}",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = { webViewPool.reload(provider.id) }) {
                Icon(Icons.Outlined.Refresh, contentDescription = "Reload login page")
            }
            TextButton(onClick = onFinishEarly) {
                Text("Done")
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
            androidx.compose.runtime.key(provider.id) {
                AndroidView(
                    factory = {
                        webViewPool.getOrCreate(provider).also { wv ->
                            webViewPool.detachFromParent(wv)
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Log in above using your normal account — cookies stay saved locally on your device. No API keys required.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onSkipForNow,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("wizard_skip_account_button")
                    ) {
                        Text("Skip for now")
                    }
                    Button(
                        onClick = { onSignedInNext(provider) },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("wizard_signed_in_next_button")
                    ) {
                        Icon(Icons.Filled.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (currentIndex + 1 < providers.size) "I'm Signed In → Next"
                            else "Finish Setup"
                        )
                    }
                }
            }
        }
    }
}
