package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.DefaultRoster
import com.example.data.model.DirectEndpointConfig
import com.example.data.model.OpenRouterConfig
import com.example.data.model.OpenRouterPresets
import com.example.data.model.OpenRouterTier
import com.example.data.model.TeamRelayRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.relayDataStore: DataStore<Preferences> by preferencesDataStore(name = "ai_relay_prefs")

data class RelaySettings(
    val onboardingCompleted: Boolean = false,
    val darkTheme: Boolean = true,
    val cooldownHours: Int = 3,
    val maxActiveWebViews: Int = 5,
    val activeProjectId: String = "",
    val teamAssignments: Map<TeamRelayRole, String> = DefaultRoster.defaultTeamAssignments,
    val openRouter: OpenRouterConfig = OpenRouterConfig()
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val COOLDOWN_HOURS = intPreferencesKey("cooldown_hours")
        val MAX_ACTIVE_WEBVIEWS = intPreferencesKey("max_active_webviews")
        val ACTIVE_PROJECT_ID = stringPreferencesKey("active_project_id")
        val TEAM_RESEARCHER = stringPreferencesKey("team_researcher")
        val TEAM_PLANNER = stringPreferencesKey("team_planner")
        val TEAM_BUILDER = stringPreferencesKey("team_builder")
        val TEAM_REVIEWER = stringPreferencesKey("team_reviewer")
        // Local-only OpenRouter settings (API key is never uploaded to Firestore)
        val OPENROUTER_API_KEY = stringPreferencesKey("openrouter_api_key")
        val OPENROUTER_TIER = stringPreferencesKey("openrouter_tier")
    }

    private fun openRouterOverrideKey(providerId: String) = stringPreferencesKey("or_model_$providerId")
    private fun endpointUrlKey(providerId: String) = stringPreferencesKey("ep_url_$providerId")
    private fun endpointKeyKey(providerId: String) = stringPreferencesKey("ep_key_$providerId")
    private fun endpointModelKey(providerId: String) = stringPreferencesKey("ep_model_$providerId")

    val settingsFlow: Flow<RelaySettings> = context.relayDataStore.data.map { prefs ->
        val assignments = mapOf(
            TeamRelayRole.RESEARCHER to (prefs[Keys.TEAM_RESEARCHER] ?: DefaultRoster.defaultTeamAssignments[TeamRelayRole.RESEARCHER]!!),
            TeamRelayRole.PLANNER to (prefs[Keys.TEAM_PLANNER] ?: DefaultRoster.defaultTeamAssignments[TeamRelayRole.PLANNER]!!),
            TeamRelayRole.BUILDER to (prefs[Keys.TEAM_BUILDER] ?: DefaultRoster.defaultTeamAssignments[TeamRelayRole.BUILDER]!!),
            TeamRelayRole.REVIEWER to (prefs[Keys.TEAM_REVIEWER] ?: DefaultRoster.defaultTeamAssignments[TeamRelayRole.REVIEWER]!!)
        )
        val tierRaw = prefs[Keys.OPENROUTER_TIER]
        val tier = enumValues<OpenRouterTier>().firstOrNull { it.name == tierRaw } ?: OpenRouterTier.FLAGSHIP
        val overrides = buildMap {
            OpenRouterPresets.topSixProviderIds.forEach { pid ->
                val value = prefs[openRouterOverrideKey(pid)]
                if (!value.isNullOrBlank()) put(pid, value)
            }
        }
        RelaySettings(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            cooldownHours = (prefs[Keys.COOLDOWN_HOURS] ?: 3).coerceIn(1, 5),
            maxActiveWebViews = (prefs[Keys.MAX_ACTIVE_WEBVIEWS] ?: 5).coerceIn(3, 8),
            activeProjectId = prefs[Keys.ACTIVE_PROJECT_ID] ?: "",
            teamAssignments = assignments,
            openRouter = OpenRouterConfig(
                apiKey = prefs[Keys.OPENROUTER_API_KEY] ?: "",
                tier = tier,
                slotOverrides = overrides
            )
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.relayDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setDarkTheme(isDark: Boolean) {
        context.relayDataStore.edit { it[Keys.DARK_THEME] = isDark }
    }

    suspend fun setCooldownHours(hours: Int) {
        context.relayDataStore.edit { it[Keys.COOLDOWN_HOURS] = hours.coerceIn(1, 5) }
    }

    suspend fun setMaxActiveWebViews(max: Int) {
        context.relayDataStore.edit { it[Keys.MAX_ACTIVE_WEBVIEWS] = max.coerceIn(3, 8) }
    }

    suspend fun setActiveProjectId(projectId: String) {
        context.relayDataStore.edit { it[Keys.ACTIVE_PROJECT_ID] = projectId }
    }

    suspend fun setTeamRoleAssignment(role: TeamRelayRole, providerId: String) {
        context.relayDataStore.edit { prefs ->
            val key = when (role) {
                TeamRelayRole.RESEARCHER -> Keys.TEAM_RESEARCHER
                TeamRelayRole.PLANNER -> Keys.TEAM_PLANNER
                TeamRelayRole.BUILDER -> Keys.TEAM_BUILDER
                TeamRelayRole.REVIEWER -> Keys.TEAM_REVIEWER
            }
            prefs[key] = providerId
        }
    }

    suspend fun saveOpenRouterApiKey(apiKey: String) {
        context.relayDataStore.edit { it[Keys.OPENROUTER_API_KEY] = apiKey.trim() }
    }

    suspend fun setOpenRouterTier(tier: OpenRouterTier, clearOverrides: Boolean = false) {
        context.relayDataStore.edit { prefs ->
            prefs[Keys.OPENROUTER_TIER] = tier.name
            if (clearOverrides) {
                OpenRouterPresets.topSixProviderIds.forEach { pid ->
                    prefs.remove(openRouterOverrideKey(pid))
                }
            }
        }
    }

    suspend fun setOpenRouterSlotOverride(providerId: String, modelId: String?) {
        context.relayDataStore.edit { prefs ->
            val key = openRouterOverrideKey(providerId)
            if (modelId.isNullOrBlank()) prefs.remove(key)
            else prefs[key] = modelId.trim()
        }
    }

    suspend fun clearAllOpenRouterOverrides() {
        context.relayDataStore.edit { prefs ->
            OpenRouterPresets.topSixProviderIds.forEach { pid ->
                prefs.remove(openRouterOverrideKey(pid))
            }
        }
    }

    /** Local-only direct OpenAI-compatible endpoint config (never synced to Firestore). */
    suspend fun getDirectEndpoint(providerId: String): DirectEndpointConfig {
        val prefs = context.relayDataStore.data.first()
        return DirectEndpointConfig(
            baseUrl = prefs[endpointUrlKey(providerId)] ?: "",
            apiKey = prefs[endpointKeyKey(providerId)] ?: "",
            modelName = prefs[endpointModelKey(providerId)] ?: ""
        )
    }

    fun observeDirectEndpoints(providerIds: List<String>): Flow<Map<String, DirectEndpointConfig>> {
        return context.relayDataStore.data.map { prefs ->
            providerIds.associateWith { id ->
                DirectEndpointConfig(
                    baseUrl = prefs[endpointUrlKey(id)] ?: "",
                    apiKey = prefs[endpointKeyKey(id)] ?: "",
                    modelName = prefs[endpointModelKey(id)] ?: ""
                )
            }
        }
    }

    suspend fun saveDirectEndpoint(providerId: String, config: DirectEndpointConfig) {
        context.relayDataStore.edit { prefs ->
            prefs[endpointUrlKey(providerId)] = config.baseUrl.trim()
            prefs[endpointKeyKey(providerId)] = config.apiKey.trim()
            prefs[endpointModelKey(providerId)] = config.modelName.trim()
        }
    }
}
