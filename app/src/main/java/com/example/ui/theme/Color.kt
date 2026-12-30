package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Dark Theme (Default) — Gemini-inspired midnight navy & luminous blue
val DarkBackground = Color(0xFF0B1020)
val DarkSurface = Color(0xFF131A2E)
val DarkSurfaceVariant = Color(0xFF1C2540)
val DarkSurfaceElevated = Color(0xFF222D4C)
val DarkPrimary = Color(0xFF4C8DF6)
val DarkPrimaryContainer = Color(0xFF1A3466)
val DarkOnPrimary = Color(0xFF061633)
val DarkOnPrimaryContainer = Color(0xFFD6E5FF)
val DarkSecondary = Color(0xFF7AA7FF)
val DarkSecondaryContainer = Color(0xFF1E2D52)
val DarkTertiary = Color(0xFF38BDF8)
val DarkOnBackground = Color(0xFFF0F4FF)
val DarkOnSurface = Color(0xFFE6ECFA)
val DarkOnSurfaceVariant = Color(0xFF9AA8C7)
val DarkOutline = Color(0xFF2D3A5C)
val DarkOutlineVariant = Color(0xFF1F2A47)

// Light Theme (Toggle) — Gemini-inspired airy ice-blue & crisp white
val LightBackground = Color(0xFFF4F7FC)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFE8F0FE)
val LightSurfaceElevated = Color(0xFFEEF4FF)
val LightPrimary = Color(0xFF1A73E8)
val LightPrimaryContainer = Color(0xFFD3E3FD)
val LightOnPrimary = Color(0xFFFFFFFF)
val LightOnPrimaryContainer = Color(0xFF041E49)
val LightSecondary = Color(0xFF4285F4)
val LightSecondaryContainer = Color(0xFFE2ECFF)
val LightTertiary = Color(0xFF0284C7)
val LightOnBackground = Color(0xFF111B33)
val LightOnSurface = Color(0xFF162038)
val LightOnSurfaceVariant = Color(0xFF55637E)
val LightOutline = Color(0xFFC8D5EE)
val LightOutlineVariant = Color(0xFFE1E8F5)

// Status indicators
val StatusConnected = Color(0xFF22C55E)
val StatusConnectedBgDark = Color(0xFF0E2F1E)
val StatusConnectedBgLight = Color(0xFFDCFCE7)
val StatusDisconnected = Color(0xFFEF4444)
val StatusDisconnectedBgDark = Color(0xFF3A161A)
val StatusDisconnectedBgLight = Color(0xFFFEE2E2)
val StatusCooldown = Color(0xFFF59E0B)
val StatusCooldownBgDark = Color(0xFF38260B)
val StatusCooldownBgLight = Color(0xFFFEF3C7)

// AI Provider badge accent colors
fun providerAccentColor(accentKey: String): Color = when (accentKey) {
    "gemini_blue" -> Color(0xFF4C8DF6)
    "chatgpt_teal" -> Color(0xFF10A37F)
    "claude_amber" -> Color(0xFFD97757)
    "meta_muse_indigo" -> Color(0xFF6366F1)
    "deepseek_cyan" -> Color(0xFF38BDF8)
    "grok_slate" -> Color(0xFF94A3B8)
    "perplexity_sky" -> Color(0xFF20B2AA)
    "qwen_violet" -> Color(0xFF8B5CF6)
    "kimi_blue" -> Color(0xFF60A5FA)
    "mistral_orange" -> Color(0xFFF97316)
    "copilot_emerald" -> Color(0xFF0EA5E9)
    "meta_ai_azure" -> Color(0xFF3B82F6)
    else -> Color(0xFF7AA7FF)
}
