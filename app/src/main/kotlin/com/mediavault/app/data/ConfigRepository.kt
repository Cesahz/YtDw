package com.mediavault.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mediavault.app.BuildConfig
import com.mediavault.app.player.AudioEqualizerPreset
import com.mediavault.app.ui.theme.AppLanguage
import com.mediavault.core.library.SessionSnapshot
import com.mediavault.core.model.AudioBitrate
import com.mediavault.core.model.AudioFormat
import com.mediavault.core.model.DownloadConfig
import com.mediavault.core.model.MediaMode
import com.mediavault.core.model.VideoQuality
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode(val label: String) {
    OLED_DARK("Negro puro"),
    LIGHT("Claro"),
    DYNAMIC("Dinámico")
}

enum class BackgroundStyle(val label: String, val subtitle: String) {
    RIBBONS("Cintas", "Velo diagonal de seda luminosa y partículas"),
    BUBBLES("Burbujas", "Esferas translúcidas con halo flotando"),
    AURORA("Aurora", "Ondas difusas de nebulosa en capas suaves"),
    CONSTELLATION("Constelación", "Destellos estelares con enlaces geométricos")
}

data class AccentPreset(
    val name: String,
    val argb: Int
)

object AccentPalette {
    const val DEFAULT_ACCENT_ARGB: Int = 0xFFFF3B4E.toInt()

    val presets: List<AccentPreset> = listOf(
        AccentPreset("Carmesí", 0xFFFF3B4E.toInt()),
        AccentPreset("Púrpura", 0xFFA855F7.toInt()),
        AccentPreset("Zafiro", 0xFF3B82F6.toInt()),
        AccentPreset("Esmeralda", 0xFF10B981.toInt()),
        AccentPreset("Ámbar", 0xFFF59E0B.toInt()),
        AccentPreset("Fucsia", 0xFFEC4899.toInt()),
        AccentPreset("Cian", 0xFF06B6D4.toInt())
    )
}

enum class VaultSortOrder(val label: String) {
    RECENT("Más recientes"),
    OLDEST("Más antiguos"),
    NAME_AZ("Nombre A–Z"),
    DURATION_ASC("Duración (corta → larga)"),
    DURATION_DESC("Duración (larga → corta)"),
    SIZE_DESC("Mayor tamaño")
}

private val Context.configDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "media_vault_config",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

private val Context.sessionDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ytdw_session_state",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() }
)

class ConfigRepository(private val context: Context) {

    private object Keys {
        val MODE = stringPreferencesKey("mode")
        val VIDEO_QUALITY = stringPreferencesKey("video_quality")
        val AUDIO_FORMAT = stringPreferencesKey("audio_format")
        val AUDIO_BITRATE = stringPreferencesKey("audio_bitrate")
        val SUBTITLES = booleanPreferencesKey("subtitles")
        val WORKERS = intPreferencesKey("workers")
        val CUSTOM_FOLDER = stringPreferencesKey("custom_folder")
        val GENERATE_M3U8 = booleanPreferencesKey("generate_m3u8")
        val ENABLE_SPONSOR_BLOCK = booleanPreferencesKey("enable_sponsor_block")
        val ENABLE_AUDIO_NORMALIZATION = booleanPreferencesKey("enable_audio_normalization")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val APP_LANGUAGE = stringPreferencesKey("app_language")
        val GITHUB_REPO = stringPreferencesKey("github_repo")
        val INCLUDE_PRERELEASES = booleanPreferencesKey("include_prereleases")
        val REACTIVE_BACKGROUND = booleanPreferencesKey("reactive_background")
        val REDUCE_ANIMATIONS = booleanPreferencesKey("reduce_animations")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
        val PINNED_FOLDERS = stringPreferencesKey("pinned_folders")
        val VAULT_SORT_ORDER = stringPreferencesKey("vault_sort_order")
        val EQUALIZER_PRESET = stringPreferencesKey("equalizer_preset")
        val CROSSFADE_SECONDS = intPreferencesKey("crossfade_seconds")
        val ACCENT_COLOR_ARGB = intPreferencesKey("accent_color_argb")
        val BACKGROUND_STYLE = stringPreferencesKey("background_style")
        val MIN_MAPPED_AUDIO_DURATION_SEC = intPreferencesKey("min_mapped_audio_duration_sec")
        val LAST_VERIFIED_YTDLP_VERSION = stringPreferencesKey("last_verified_ytdlp_version")
        val EXCLUDE_NOISY_FOLDERS = booleanPreferencesKey("exclude_noisy_folders")
        val USE_ORIGINAL_COVER_ASPECT = booleanPreferencesKey("use_original_cover_aspect")
        val SESSION_SNAPSHOT = stringPreferencesKey("session_snapshot")
        val CLOUD_SYNC_ENABLED = booleanPreferencesKey("cloud_sync_enabled")
        val LAST_CLOUD_SYNC_MILLIS = longPreferencesKey("last_cloud_sync_millis")
        val LAST_YTDLP_UPDATE_CHECK_MILLIS = longPreferencesKey("last_ytdlp_update_check_millis")
        val METADATA_CROSS_REPAIR_V1_DONE = booleanPreferencesKey("metadata_cross_repair_v1_done")
    }

    val configFlow: Flow<DownloadConfig> = context.configDataStore.data.map { prefs ->
        val mode = prefs[Keys.MODE]?.let { runCatching { MediaMode.valueOf(it) }.getOrNull() }
            ?: MediaMode.AUDIO
        val videoQuality = prefs[Keys.VIDEO_QUALITY]?.let { runCatching { VideoQuality.valueOf(it) }.getOrNull() }
            ?: VideoQuality.P720
        val audioFormat = prefs[Keys.AUDIO_FORMAT]?.let { runCatching { AudioFormat.valueOf(it) }.getOrNull() }
            ?: AudioFormat.M4A
        val audioBitrate = prefs[Keys.AUDIO_BITRATE]?.let { runCatching { AudioBitrate.valueOf(it) }.getOrNull() }
            ?: AudioBitrate.K192
        val subtitles = prefs[Keys.SUBTITLES] ?: false
        val workers = (prefs[Keys.WORKERS] ?: 1).coerceIn(DownloadConfig.MIN_WORKERS, DownloadConfig.MAX_WORKERS)
        val customFolder = prefs[Keys.CUSTOM_FOLDER]?.takeIf { it.isNotBlank() }
        val generateM3u8 = prefs[Keys.GENERATE_M3U8] ?: true
        val sponsorBlock = prefs[Keys.ENABLE_SPONSOR_BLOCK] ?: false
        val audioNorm = prefs[Keys.ENABLE_AUDIO_NORMALIZATION] ?: false

        DownloadConfig(
            mode = mode,
            videoQuality = videoQuality,
            audioFormat = audioFormat,
            audioBitrate = audioBitrate,
            downloadSubtitles = subtitles,
            workers = workers,
            customFolder = customFolder,
            generateM3u8ForAudio = generateM3u8,
            enableSponsorBlock = sponsorBlock,
            enableAudioNormalization = audioNorm
        )
    }

    val themeModeFlow: Flow<ThemeMode> = context.configDataStore.data.map { prefs ->
        prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.OLED_DARK
    }

    val appLanguageFlow: Flow<AppLanguage> = context.configDataStore.data.map { prefs ->
        AppLanguage.fromTag(prefs[Keys.APP_LANGUAGE])
    }

    val githubRepoFlow: Flow<String> = context.configDataStore.data.map { prefs ->
        prefs[Keys.GITHUB_REPO]?.takeIf { it.isNotBlank() } ?: BuildConfig.GITHUB_REPO
    }

    val includePrereleasesFlow: Flow<Boolean> = context.configDataStore.data.map { prefs ->
        prefs[Keys.INCLUDE_PRERELEASES] ?: BuildConfig.VERSION_NAME.contains('-')
    }

    val reduceAnimationsFlow: Flow<Boolean> = context.configDataStore.data.map { prefs ->
        prefs[Keys.REDUCE_ANIMATIONS] ?: !(prefs[Keys.REACTIVE_BACKGROUND] ?: true)
    }

    val recentSearchesFlow: Flow<List<String>> = context.configDataStore.data.map { prefs ->
        prefs[Keys.RECENT_SEARCHES]
            ?.split('\n')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.distinct()
            ?.take(MAX_RECENT_SEARCHES)
            .orEmpty()
    }

    val pinnedFoldersFlow: Flow<Set<String>> = context.configDataStore.data.map { prefs ->
        prefs[Keys.PINNED_FOLDERS]
            ?.split('\n')
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            .orEmpty()
    }

    val vaultSortOrderFlow: Flow<VaultSortOrder> = context.configDataStore.data.map { prefs ->
        prefs[Keys.VAULT_SORT_ORDER]?.let { runCatching { VaultSortOrder.valueOf(it) }.getOrNull() }
            ?: VaultSortOrder.RECENT
    }

    val equalizerPresetFlow: Flow<AudioEqualizerPreset> = context.configDataStore.data.map { prefs ->
        prefs[Keys.EQUALIZER_PRESET]?.let { runCatching { AudioEqualizerPreset.valueOf(it) }.getOrNull() }
            ?: AudioEqualizerPreset.NORMAL
    }

    val crossfadeSecondsFlow: Flow<Int> = context.configDataStore.data.map { prefs ->
        (prefs[Keys.CROSSFADE_SECONDS] ?: 0).coerceIn(0, 8)
    }

    val accentColorArgbFlow: Flow<Int> = context.configDataStore.data.map { prefs ->
        prefs[Keys.ACCENT_COLOR_ARGB] ?: AccentPalette.DEFAULT_ACCENT_ARGB
    }

    val backgroundStyleFlow: Flow<BackgroundStyle> = context.configDataStore.data.map { prefs ->
        prefs[Keys.BACKGROUND_STYLE]?.let { runCatching { BackgroundStyle.valueOf(it) }.getOrNull() }
            ?: BackgroundStyle.RIBBONS
    }

    val minMappedAudioDurationSecFlow: Flow<Int> = context.configDataStore.data.map { prefs ->
        (prefs[Keys.MIN_MAPPED_AUDIO_DURATION_SEC] ?: DEFAULT_MIN_MAPPED_DURATION_SEC).coerceIn(0, 600)
    }

    val excludeNoisyFoldersFlow: Flow<Boolean> = context.configDataStore.data.map { prefs ->
        prefs[Keys.EXCLUDE_NOISY_FOLDERS] ?: true
    }

    val useOriginalCoverAspectFlow: Flow<Boolean> = context.configDataStore.data.map { prefs ->
        prefs[Keys.USE_ORIGINAL_COVER_ASPECT] ?: false
    }

    val sessionSnapshotFlow: Flow<SessionSnapshot?> = context.sessionDataStore.data.map { prefs ->
        SessionSnapshot.decode(prefs[Keys.SESSION_SNAPSHOT])
    }

    suspend fun loadSessionSnapshotOnce(): SessionSnapshot? {
        val primary = runCatching {
            SessionSnapshot.decode(context.sessionDataStore.data.first()[Keys.SESSION_SNAPSHOT])
        }.getOrNull()
        if (primary != null) return primary
        // Migración única y transparente desde el DataStore global en versiones anteriores
        val legacyRaw = runCatching {
            context.configDataStore.data.first()[Keys.SESSION_SNAPSHOT]
        }.getOrNull() ?: return null
        val legacy = SessionSnapshot.decode(legacyRaw)
        if (legacy != null) {
            runCatching {
                context.sessionDataStore.edit { it[Keys.SESSION_SNAPSHOT] = legacyRaw }
                context.configDataStore.edit { it.remove(Keys.SESSION_SNAPSHOT) }
            }
        }
        return legacy
    }

    val cloudSyncEnabledFlow: Flow<Boolean> = context.configDataStore.data.map { prefs ->
        prefs[Keys.CLOUD_SYNC_ENABLED] ?: false
    }

    val lastCloudSyncMillisFlow: Flow<Long> = context.configDataStore.data.map { prefs ->
        prefs[Keys.LAST_CLOUD_SYNC_MILLIS] ?: 0L
    }

    suspend fun save(config: DownloadConfig) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.MODE] = config.mode.name
            prefs[Keys.VIDEO_QUALITY] = config.videoQuality.name
            prefs[Keys.AUDIO_FORMAT] = config.audioFormat.name
            prefs[Keys.AUDIO_BITRATE] = config.audioBitrate.name
            prefs[Keys.SUBTITLES] = config.downloadSubtitles
            prefs[Keys.WORKERS] = config.workers
            if (config.customFolder.isNullOrBlank()) {
                prefs.remove(Keys.CUSTOM_FOLDER)
            } else {
                prefs[Keys.CUSTOM_FOLDER] = config.customFolder!!
            }
            prefs[Keys.GENERATE_M3U8] = config.generateM3u8ForAudio
            prefs[Keys.ENABLE_SPONSOR_BLOCK] = config.enableSponsorBlock
            prefs[Keys.ENABLE_AUDIO_NORMALIZATION] = config.enableAudioNormalization
        }
    }

    suspend fun saveThemeMode(themeMode: ThemeMode) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = themeMode.name
        }
    }

    suspend fun setAppLanguage(language: AppLanguage) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.APP_LANGUAGE] = language.tag
        }
    }

    suspend fun saveGithubRepo(repoSlug: String) {
        context.configDataStore.edit { prefs ->
            val trimmed = repoSlug.trim()
            if (trimmed.isBlank()) prefs.remove(Keys.GITHUB_REPO)
            else prefs[Keys.GITHUB_REPO] = trimmed
        }
    }

    suspend fun saveIncludePrereleases(enabled: Boolean) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.INCLUDE_PRERELEASES] = enabled
        }
    }

    suspend fun saveReduceAnimations(enabled: Boolean) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.REDUCE_ANIMATIONS] = enabled
            prefs[Keys.REACTIVE_BACKGROUND] = !enabled
        }
    }

    suspend fun addRecentSearch(query: String) {
        val clean = query.trim().replace('\n', ' ')
        if (clean.isEmpty()) return
        context.configDataStore.edit { prefs ->
            val current = prefs[Keys.RECENT_SEARCHES]
                ?.split('\n')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && !it.equals(clean, ignoreCase = true) }
                .orEmpty()
            val updated = (listOf(clean) + current).take(MAX_RECENT_SEARCHES)
            prefs[Keys.RECENT_SEARCHES] = updated.joinToString("\n")
        }
    }

    suspend fun removeRecentSearch(query: String) {
        context.configDataStore.edit { prefs ->
            val updated = prefs[Keys.RECENT_SEARCHES]
                ?.split('\n')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() && !it.equals(query.trim(), ignoreCase = true) }
                .orEmpty()
            if (updated.isEmpty()) prefs.remove(Keys.RECENT_SEARCHES)
            else prefs[Keys.RECENT_SEARCHES] = updated.joinToString("\n")
        }
    }

    suspend fun clearRecentSearches() {
        context.configDataStore.edit { prefs ->
            prefs.remove(Keys.RECENT_SEARCHES)
        }
    }

    suspend fun togglePinnedFolder(folderName: String) {
        val clean = folderName.replace('\n', ' ').replace('\r', ' ').trim()
        if (clean.isEmpty()) return
        context.configDataStore.edit { prefs ->
            val current = prefs[Keys.PINNED_FOLDERS]
                ?.split('\n')
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableSet()
                ?: mutableSetOf()
            if (!current.remove(clean)) {
                current.add(clean)
            }
            if (current.isEmpty()) prefs.remove(Keys.PINNED_FOLDERS)
            else prefs[Keys.PINNED_FOLDERS] = current.joinToString("\n")
        }
    }

    suspend fun getLastVerifiedYtDlpVersion(): String? {
        return context.configDataStore.data.first()[Keys.LAST_VERIFIED_YTDLP_VERSION]
    }

    suspend fun setLastVerifiedYtDlpVersion(version: String) {
        val clean = version.trim()
        if (clean.isEmpty()) return
        context.configDataStore.edit { prefs ->
            prefs[Keys.LAST_VERIFIED_YTDLP_VERSION] = clean
        }
    }

    suspend fun saveVaultSortOrder(order: VaultSortOrder) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.VAULT_SORT_ORDER] = order.name
        }
    }

    suspend fun saveEqualizerPreset(preset: AudioEqualizerPreset) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.EQUALIZER_PRESET] = preset.name
        }
    }

    suspend fun saveCrossfadeSeconds(seconds: Int) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.CROSSFADE_SECONDS] = seconds.coerceIn(0, 8)
        }
    }

    suspend fun saveAccentColorArgb(argb: Int) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.ACCENT_COLOR_ARGB] = argb
        }
    }

    suspend fun saveBackgroundStyle(style: BackgroundStyle) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.BACKGROUND_STYLE] = style.name
        }
    }

    suspend fun saveMinMappedAudioDurationSec(seconds: Int) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.MIN_MAPPED_AUDIO_DURATION_SEC] = seconds.coerceIn(0, 600)
        }
    }

    suspend fun saveExcludeNoisyFolders(exclude: Boolean) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.EXCLUDE_NOISY_FOLDERS] = exclude
        }
    }

    suspend fun saveUseOriginalCoverAspect(enabled: Boolean) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.USE_ORIGINAL_COVER_ASPECT] = enabled
        }
    }

    suspend fun saveSessionSnapshot(snapshot: SessionSnapshot) {
        context.sessionDataStore.edit { prefs ->
            prefs[Keys.SESSION_SNAPSHOT] = snapshot.encode()
        }
    }

    suspend fun getLastYtDlpUpdateCheckMillis(): Long =
        runCatching { context.configDataStore.data.first()[Keys.LAST_YTDLP_UPDATE_CHECK_MILLIS] ?: 0L }
            .getOrDefault(0L)

    suspend fun saveLastYtDlpUpdateCheckMillis(timestampMillis: Long) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.LAST_YTDLP_UPDATE_CHECK_MILLIS] = timestampMillis
        }
    }

    suspend fun isMetadataCrossRepairV1Done(): Boolean =
        runCatching { context.configDataStore.data.first()[Keys.METADATA_CROSS_REPAIR_V1_DONE] ?: false }
            .getOrDefault(false)

    suspend fun markMetadataCrossRepairV1Done() {
        context.configDataStore.edit { prefs ->
            prefs[Keys.METADATA_CROSS_REPAIR_V1_DONE] = true
        }
    }

    suspend fun saveCloudSyncState(enabled: Boolean, lastSyncMillis: Long) {
        context.configDataStore.edit { prefs ->
            prefs[Keys.CLOUD_SYNC_ENABLED] = enabled
            prefs[Keys.LAST_CLOUD_SYNC_MILLIS] = lastSyncMillis
        }
    }

    companion object {
        private const val MAX_RECENT_SEARCHES = 8
        const val DEFAULT_MIN_MAPPED_DURATION_SEC = 30
    }
}
