package com.mediavault.app.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.res.Configuration
import android.content.res.Resources
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.os.ConfigurationCompat
import com.mediavault.app.R
import com.mediavault.app.data.AccentPreset
import com.mediavault.app.data.BackgroundStyle
import com.mediavault.app.data.ThemeMode
import com.mediavault.app.data.VaultSortOrder
import com.mediavault.app.player.AudioEqualizerPreset
import com.mediavault.core.importer.VersionIteratorMode
import com.mediavault.core.library.DurationFilter
import com.mediavault.core.stats.StatsTimeWindow
import java.util.Locale

enum class AppLanguage(val tag: String) {
    SYSTEM(""),
    ES("es"),
    EN("en");

    companion object {
        fun fromTag(raw: String?): AppLanguage =
            entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) ||
                    (it.tag.isNotEmpty() && it.tag.equals(raw, ignoreCase = true))
            } ?: SYSTEM
    }
}

fun resolveEffectiveLocale(
    language: AppLanguage,
    systemLocale: Locale = ConfigurationCompat.getLocales(Resources.getSystem().configuration)[0]
        ?: Locale.getDefault()
): Locale = when (language) {
    AppLanguage.ES -> Locale.forLanguageTag("es")
    AppLanguage.EN -> Locale.forLanguageTag("en")
    AppLanguage.SYSTEM -> systemLocale
}

fun Context.withAppLanguage(language: AppLanguage): Context {
    if (language == AppLanguage.SYSTEM) return this
    val locale = Locale.forLanguageTag(language.tag)
    val cfg = Configuration(resources.configuration).apply {
        setLocale(locale)
        setLayoutDirection(locale)
    }
    return createConfigurationContext(cfg)
}

val LocalAppLocale = staticCompositionLocalOf<Locale> { Locale.getDefault() }

tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private class LocalizedContextWrapper(
    base: Context,
    private val localizedResources: Resources
) : ContextWrapper(base) {
    override fun getResources(): Resources = localizedResources
}

@Composable
fun ProvideAppLanguage(
    language: AppLanguage,
    content: @Composable () -> Unit
) {
    if (language == AppLanguage.SYSTEM) {
        val sysLocale = resolveEffectiveLocale(AppLanguage.SYSTEM)
        CompositionLocalProvider(
            LocalAppLocale provides sysLocale,
            content = content
        )
        return
    }
    val baseContext = LocalContext.current
    val baseConfiguration = LocalConfiguration.current
    val (localizedConfig, wrappedContext, locale) = remember(baseContext, baseConfiguration, language) {
        val loc = Locale.forLanguageTag(language.tag)
        val cfg = Configuration(baseConfiguration).apply {
            setLocale(loc)
            setLayoutDirection(loc)
        }
        val configContext = baseContext.createConfigurationContext(cfg)
        Triple(cfg, LocalizedContextWrapper(baseContext, configContext.resources), loc)
    }
    CompositionLocalProvider(
        LocalConfiguration provides localizedConfig,
        LocalContext provides wrappedContext,
        LocalAppLocale provides locale,
        content = content
    )
}

private fun AppLanguage.labelResId(): Int = when (this) {
    AppLanguage.SYSTEM -> R.string.common_lang_system
    AppLanguage.ES -> R.string.common_lang_es
    AppLanguage.EN -> R.string.common_lang_en
}

@Composable
fun AppLanguage.localizedLabel(): String = stringResource(labelResId())

fun AppLanguage.localizedLabel(context: Context): String = context.getString(labelResId())

private fun ThemeMode.labelResId(): Int = when (this) {
    ThemeMode.OLED_DARK -> R.string.common_theme_oled_dark
    ThemeMode.LIGHT -> R.string.common_theme_light
    ThemeMode.DYNAMIC -> R.string.common_theme_dynamic
}

@Composable
fun ThemeMode.localizedLabel(): String = stringResource(labelResId())

fun ThemeMode.localizedLabel(context: Context): String = context.getString(labelResId())

private fun BackgroundStyle.labelResId(): Int = when (this) {
    BackgroundStyle.RIBBONS -> R.string.common_bg_ribbons_label
    BackgroundStyle.BUBBLES -> R.string.common_bg_bubbles_label
    BackgroundStyle.AURORA -> R.string.common_bg_aurora_label
    BackgroundStyle.CONSTELLATION -> R.string.common_bg_constellation_label
}

private fun BackgroundStyle.subtitleResId(): Int = when (this) {
    BackgroundStyle.RIBBONS -> R.string.common_bg_ribbons_subtitle
    BackgroundStyle.BUBBLES -> R.string.common_bg_bubbles_subtitle
    BackgroundStyle.AURORA -> R.string.common_bg_aurora_subtitle
    BackgroundStyle.CONSTELLATION -> R.string.common_bg_constellation_subtitle
}

@Composable
fun BackgroundStyle.localizedLabel(): String = stringResource(labelResId())

fun BackgroundStyle.localizedLabel(context: Context): String = context.getString(labelResId())

@Composable
fun BackgroundStyle.localizedSubtitle(): String = stringResource(subtitleResId())

fun BackgroundStyle.localizedSubtitle(context: Context): String = context.getString(subtitleResId())

private fun AccentPreset.nameResId(): Int? = when (argb) {
    0xFFFF3B4E.toInt() -> R.string.common_accent_crimson
    0xFFA855F7.toInt() -> R.string.common_accent_purple
    0xFF3B82F6.toInt() -> R.string.common_accent_sapphire
    0xFF10B981.toInt() -> R.string.common_accent_emerald
    0xFFF59E0B.toInt() -> R.string.common_accent_amber
    0xFFEC4899.toInt() -> R.string.common_accent_fuchsia
    0xFF06B6D4.toInt() -> R.string.common_accent_cyan
    else -> null
}

@Composable
fun AccentPreset.localizedName(): String = nameResId()?.let { stringResource(it) } ?: name

fun AccentPreset.localizedName(context: Context): String = nameResId()?.let { context.getString(it) } ?: name

private fun VaultSortOrder.labelResId(): Int = when (this) {
    VaultSortOrder.RECENT -> R.string.common_sort_recent
    VaultSortOrder.OLDEST -> R.string.common_sort_oldest
    VaultSortOrder.NAME_AZ -> R.string.common_sort_name_az
    VaultSortOrder.DURATION_ASC -> R.string.common_sort_duration_asc
    VaultSortOrder.DURATION_DESC -> R.string.common_sort_duration_desc
    VaultSortOrder.SIZE_DESC -> R.string.common_sort_size_desc
}

@Composable
fun VaultSortOrder.localizedLabel(): String = stringResource(labelResId())

fun VaultSortOrder.localizedLabel(context: Context): String = context.getString(labelResId())

private fun AudioEqualizerPreset.labelResId(): Int = when (this) {
    AudioEqualizerPreset.NORMAL -> R.string.common_eq_normal_label
    AudioEqualizerPreset.BASS_BOOST -> R.string.common_eq_bass_boost_label
    AudioEqualizerPreset.VOCALS -> R.string.common_eq_vocals_label
    AudioEqualizerPreset.ACOUSTIC -> R.string.common_eq_acoustic_label
    AudioEqualizerPreset.ELECTRONIC -> R.string.common_eq_electronic_label
    AudioEqualizerPreset.DYNAMIC -> R.string.common_eq_dynamic_label
}

private fun AudioEqualizerPreset.subtitleResId(): Int = when (this) {
    AudioEqualizerPreset.NORMAL -> R.string.common_eq_normal_subtitle
    AudioEqualizerPreset.BASS_BOOST -> R.string.common_eq_bass_boost_subtitle
    AudioEqualizerPreset.VOCALS -> R.string.common_eq_vocals_subtitle
    AudioEqualizerPreset.ACOUSTIC -> R.string.common_eq_acoustic_subtitle
    AudioEqualizerPreset.ELECTRONIC -> R.string.common_eq_electronic_subtitle
    AudioEqualizerPreset.DYNAMIC -> R.string.common_eq_dynamic_subtitle
}

@Composable
fun AudioEqualizerPreset.localizedLabel(): String = stringResource(labelResId())

fun AudioEqualizerPreset.localizedLabel(context: Context): String = context.getString(labelResId())

@Composable
fun AudioEqualizerPreset.localizedSubtitle(): String = stringResource(subtitleResId())

fun AudioEqualizerPreset.localizedSubtitle(context: Context): String = context.getString(subtitleResId())

private fun DurationFilter.labelResId(): Int = when (this) {
    DurationFilter.ALL -> R.string.common_duration_all
    DurationFilter.UNDER_5M -> R.string.common_duration_under_5m
    DurationFilter.BETWEEN_5_20M -> R.string.common_duration_between_5_20m
    DurationFilter.OVER_20M -> R.string.common_duration_over_20m
}

@Composable
fun DurationFilter.localizedLabel(): String = stringResource(labelResId())

fun DurationFilter.localizedLabel(context: Context): String = context.getString(labelResId())

private fun StatsTimeWindow.labelResId(): Int = when (this) {
    StatsTimeWindow.WEEK -> R.string.common_stats_window_week
    StatsTimeWindow.MONTH -> R.string.common_stats_window_month
    StatsTimeWindow.YEAR -> R.string.common_stats_window_year
    StatsTimeWindow.ALL_TIME -> R.string.common_stats_window_all_time
}

@Composable
fun StatsTimeWindow.localizedLabel(): String = stringResource(labelResId())

fun StatsTimeWindow.localizedLabel(context: Context): String = context.getString(labelResId())

private fun VersionIteratorMode.labelResId(): Int = when (this) {
    VersionIteratorMode.OFFICIAL -> R.string.common_version_official
    VersionIteratorMode.COVER -> R.string.common_version_cover
    VersionIteratorMode.OTHER_ARTIST -> R.string.common_version_other_artist
    VersionIteratorMode.SLOWED -> R.string.common_version_slowed
    VersionIteratorMode.ACOUSTIC -> R.string.common_version_acoustic
    VersionIteratorMode.LIVE -> R.string.common_version_live
    VersionIteratorMode.REMIX -> R.string.common_version_remix
}

@Composable
fun VersionIteratorMode.localizedLabel(): String = stringResource(labelResId())

fun VersionIteratorMode.localizedLabel(context: Context): String = context.getString(labelResId())
