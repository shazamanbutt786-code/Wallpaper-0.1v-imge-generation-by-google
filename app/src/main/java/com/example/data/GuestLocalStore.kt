package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.guestDataStore by preferencesDataStore(name = "lumina_guest_prefs")

class GuestLocalStore(private val context: Context) {

    private object Keys {
        val GUEST_MODE_ACTIVE = booleanPreferencesKey("guest_mode_active")
        val GUEST_CREDITS = longPreferencesKey("guest_credits")
        val GUEST_PRO = booleanPreferencesKey("guest_pro")
        val GUEST_WALLPAPERS_JSON = stringPreferencesKey("guest_wallpapers_json")
        val GUEST_PROMPTS_JSON = stringPreferencesKey("guest_prompts_json")
        val FAVORITE_WALLPAPER_IDS = stringSetPreferencesKey("favorite_wallpaper_ids")
        val FAVORITE_PROMPT_IDS = stringSetPreferencesKey("favorite_prompt_ids")
        val SELECTED_AI_ENGINE = stringPreferencesKey("selected_ai_engine")
    }

    val isGuestModeActive: Flow<Boolean> = context.guestDataStore.data
        .map { prefs -> prefs[Keys.GUEST_MODE_ACTIVE] ?: false }

    val selectedEngine: Flow<AiGenerationEngine> = context.guestDataStore.data
        .map { prefs ->
            val id = prefs[Keys.SELECTED_AI_ENGINE]
            AiGenerationEngine.entries.firstOrNull { it.id == id } ?: AiGenerationEngine.GEMINI_FLASH_LITE
        }

    val favoriteWallpaperIds: Flow<Set<String>> = context.guestDataStore.data
        .map { prefs -> prefs[Keys.FAVORITE_WALLPAPER_IDS] ?: emptySet() }

    val favoritePromptIds: Flow<Set<String>> = context.guestDataStore.data
        .map { prefs -> prefs[Keys.FAVORITE_PROMPT_IDS] ?: emptySet() }

    val guestProfileFlow: Flow<UserProfile> = context.guestDataStore.data
        .map { prefs ->
            UserProfile(
                userId = "guest",
                displayName = "Guest Creator",
                email = "",
                aiCredits = prefs[Keys.GUEST_CREDITS] ?: 5L,
                proActive = prefs[Keys.GUEST_PRO] ?: false
            )
        }

    val guestWallpapersFlow: Flow<List<WallpaperRecord>> = context.guestDataStore.data
        .map { prefs -> parseWallpapers(prefs[Keys.GUEST_WALLPAPERS_JSON]) }

    val guestPromptsFlow: Flow<List<PromptItem>> = context.guestDataStore.data
        .map { prefs -> parsePrompts(prefs[Keys.GUEST_PROMPTS_JSON]) }

    suspend fun setGuestModeActive(active: Boolean) {
        context.guestDataStore.edit { prefs ->
            prefs[Keys.GUEST_MODE_ACTIVE] = active
        }
    }

    suspend fun setSelectedEngine(engine: AiGenerationEngine) {
        context.guestDataStore.edit { prefs ->
            prefs[Keys.SELECTED_AI_ENGINE] = engine.id
        }
    }

    suspend fun toggleFavoriteWallpaper(wallpaperId: String) {
        context.guestDataStore.edit { prefs ->
            val current = (prefs[Keys.FAVORITE_WALLPAPER_IDS] ?: emptySet()).toMutableSet()
            if (!current.add(wallpaperId)) {
                current.remove(wallpaperId)
            }
            prefs[Keys.FAVORITE_WALLPAPER_IDS] = current
        }
    }

    suspend fun toggleFavoritePrompt(promptId: String) {
        context.guestDataStore.edit { prefs ->
            val current = (prefs[Keys.FAVORITE_PROMPT_IDS] ?: emptySet()).toMutableSet()
            if (!current.add(promptId)) {
                current.remove(promptId)
            }
            prefs[Keys.FAVORITE_PROMPT_IDS] = current
        }
    }

    suspend fun updateCreditsAndPro(deltaCredits: Long, proActive: Boolean? = null) {
        context.guestDataStore.edit { prefs ->
            val current = prefs[Keys.GUEST_CREDITS] ?: 5L
            prefs[Keys.GUEST_CREDITS] = (current + deltaCredits).coerceIn(0L, 100000L)
            if (proActive != null) {
                prefs[Keys.GUEST_PRO] = proActive
            }
        }
    }

    suspend fun saveWallpaper(
        title: String,
        prompt: String,
        category: String,
        localFileName: String,
        width: Int,
        height: Int,
        upscaled: Boolean
    ) {
        context.guestDataStore.edit { prefs ->
            val existing = parseWallpapers(prefs[Keys.GUEST_WALLPAPERS_JSON]).toMutableList()
            val record = WallpaperRecord(
                id = "guest_wall_${System.currentTimeMillis()}",
                userId = "guest",
                title = title.trim().ifBlank { "Custom Wallpaper" }.take(100),
                prompt = prompt.trim().take(1000),
                category = category.trim().ifBlank { "AI Studio" }.take(40),
                localFileName = localFileName,
                width = width.toLong(),
                height = height.toLong(),
                upscaled = upscaled
            )
            existing.add(0, record)
            prefs[Keys.GUEST_WALLPAPERS_JSON] = encodeWallpapers(existing)
        }
    }

    suspend fun deleteWallpaper(wallpaperId: String) {
        context.guestDataStore.edit { prefs ->
            val updated = parseWallpapers(prefs[Keys.GUEST_WALLPAPERS_JSON])
                .filterNot { it.id == wallpaperId }
            prefs[Keys.GUEST_WALLPAPERS_JSON] = encodeWallpapers(updated)
        }
    }

    suspend fun saveGuestPrompt(
        title: String,
        promptText: String,
        category: String,
        aspectRatio: String
    ) {
        context.guestDataStore.edit { prefs ->
            val existing = parsePrompts(prefs[Keys.GUEST_PROMPTS_JSON]).toMutableList()
            val item = PromptItem(
                id = "guest_prompt_${System.currentTimeMillis()}",
                authorId = "guest",
                authorName = "You (Local)",
                title = title.trim().take(80),
                promptText = promptText.trim().take(1000),
                category = category.trim().ifBlank { "Abstract" }.take(40),
                aspectRatio = if (aspectRatio in CuratedCatalog.aspectRatios) aspectRatio else "9:16",
                status = "private",
                officialAdmin = false,
                usageCount = 0L
            )
            existing.add(0, item)
            prefs[Keys.GUEST_PROMPTS_JSON] = encodePrompts(existing)
        }
    }

    suspend fun deleteGuestPrompt(promptId: String) {
        context.guestDataStore.edit { prefs ->
            val updated = parsePrompts(prefs[Keys.GUEST_PROMPTS_JSON])
                .filterNot { it.id == promptId }
            prefs[Keys.GUEST_PROMPTS_JSON] = encodePrompts(updated)
        }
    }

    private fun parseWallpapers(raw: String?): List<WallpaperRecord> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { idx ->
                val obj = array.getJSONObject(idx)
                WallpaperRecord(
                    id = obj.optString("id"),
                    userId = "guest",
                    title = obj.optString("title", "Custom Wallpaper"),
                    prompt = obj.optString("prompt"),
                    category = obj.optString("category", "AI Studio"),
                    localFileName = obj.optString("localFileName"),
                    width = obj.optLong("width", 1080L),
                    height = obj.optLong("height", 1920L),
                    upscaled = obj.optBoolean("upscaled", false)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeWallpapers(items: List<WallpaperRecord>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("prompt", item.prompt)
                    put("category", item.category)
                    put("localFileName", item.localFileName)
                    put("width", item.width)
                    put("height", item.height)
                    put("upscaled", item.upscaled)
                }
            )
        }
        return array.toString()
    }

    private fun parsePrompts(raw: String?): List<PromptItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(raw)
            (0 until array.length()).map { idx ->
                val obj = array.getJSONObject(idx)
                PromptItem(
                    id = obj.optString("id"),
                    authorId = "guest",
                    authorName = obj.optString("authorName", "You (Local)"),
                    title = obj.optString("title", "Untitled Prompt"),
                    promptText = obj.optString("promptText"),
                    category = obj.optString("category", "Abstract"),
                    aspectRatio = obj.optString("aspectRatio", "9:16"),
                    status = obj.optString("status", "private"),
                    officialAdmin = false,
                    usageCount = obj.optLong("usageCount", 0L)
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodePrompts(items: List<PromptItem>): String {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("authorName", item.authorName)
                    put("title", item.title)
                    put("promptText", item.promptText)
                    put("category", item.category)
                    put("aspectRatio", item.aspectRatio)
                    put("status", item.status)
                    put("usageCount", item.usageCount)
                }
            )
        }
        return array.toString()
    }
}
