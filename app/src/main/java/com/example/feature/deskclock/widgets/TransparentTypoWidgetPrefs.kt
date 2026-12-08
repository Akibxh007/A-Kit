package com.example.feature.deskclock.widgets

import android.content.Context
import android.content.SharedPreferences
import com.example.data.ThemePreferencesRepository

enum class TypoTimeStyle(val index: Int, val label: String) {
    SOLID_BOLD(0, "Solid Bold"),
    HORIZONTAL_CUT(1, "Horizontal Cut"),
    TALL_CONDENSED(2, "Tall Condensed"),
    GEOMETRIC_DISPLAY(3, "Geometric Display");

    companion object {
        fun fromIndex(idx: Int): TypoTimeStyle =
            entries.firstOrNull { it.index == ((idx % entries.size) + entries.size) % entries.size } ?: SOLID_BOLD
    }
}

enum class TypoDateStyle(val index: Int, val label: String) {
    CLEAN_BOLD(0, "Clean Bold"),
    STENCIL_CUT(1, "Stencil Cut"),
    GEOMETRIC_MONO(2, "Geometric Mono");

    companion object {
        fun fromIndex(idx: Int): TypoDateStyle =
            entries.firstOrNull { it.index == ((idx % entries.size) + entries.size) % entries.size } ?: CLEAN_BOLD
    }
}

data class TypoColorPreset(
    val index: Int,
    val label: String,
    val argbOrNullForAccent: Int?,
)

data class TransparentTypoWidgetConfig(
    val timeStyle: TypoTimeStyle = TypoTimeStyle.SOLID_BOLD,
    val timeColorIndex: Int = 0, // Deep Indigo default (#283593)
    val dateStyle: TypoDateStyle = TypoDateStyle.CLEAN_BOLD,
    val accentColorIndex: Int = 3, // Vibrant Coral-Red default (#E53935) for live seconds + thick bar
    val toolbarVisible: Boolean = false,
)

/**
 * Per-widget & default-template storage for the 100% native `TextClock` Xiaomi-style
 * Transparent Typographic Clock Widget (`4×2` resizable).
 *
 * Zero static Bitmaps, 100% offline, crash-safe (`runCatching`).
 */
object TransparentTypoWidgetPrefs {

    private const val PREFS_NAME = "akit_transparent_typo_widget_prefs"
    private const val KEY_DEFAULT_TIME_STYLE = "default_time_style"
    private const val KEY_DEFAULT_TIME_COLOR = "default_time_color"
    private const val KEY_DEFAULT_DATE_STYLE = "default_date_style"
    private const val KEY_DEFAULT_ACCENT_COLOR = "default_accent_color"

    val COLOR_PRESETS: List<TypoColorPreset> = listOf(
        TypoColorPreset(0, "Indigo", 0xFF283593.toInt()),
        TypoColorPreset(1, "Black", 0xFF000000.toInt()),
        TypoColorPreset(2, "White", 0xFFFFFFFF.toInt()),
        TypoColorPreset(3, "Coral", 0xFFE53935.toInt()),
        TypoColorPreset(4, "Yellow", 0xFFFBC02D.toInt()),
        TypoColorPreset(5, "Cyan", 0xFF00ACC1.toInt()),
        TypoColorPreset(6, "App Accent", null),
    )

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun resolveColorArgb(context: Context, colorIndex: Int): Int {
        val safeIdx = ((colorIndex % COLOR_PRESETS.size) + COLOR_PRESETS.size) % COLOR_PRESETS.size
        val preset = COLOR_PRESETS[safeIdx]
        return preset.argbOrNullForAccent ?: runCatching {
            ThemePreferencesRepository(context.applicationContext)
                .readCachedInitialPreferences()
                .accentSwatch
                .argbInt
        }.getOrDefault(0xFF00ACC1.toInt())
    }

    fun resolveColorArgb(colorIndex: Int, appAccentArgb: Int): Int {
        val safeIdx = ((colorIndex % COLOR_PRESETS.size) + COLOR_PRESETS.size) % COLOR_PRESETS.size
        return COLOR_PRESETS[safeIdx].argbOrNullForAccent ?: appAccentArgb
    }

    fun colorLabel(colorIndex: Int): String {
        val safeIdx = ((colorIndex % COLOR_PRESETS.size) + COLOR_PRESETS.size) % COLOR_PRESETS.size
        return COLOR_PRESETS[safeIdx].label
    }

    fun readDefaultConfig(context: Context): TransparentTypoWidgetConfig {
        val p = prefs(context)
        val ts = runCatching { p.getInt(KEY_DEFAULT_TIME_STYLE, 0) }.getOrDefault(0)
        val tc = runCatching { p.getInt(KEY_DEFAULT_TIME_COLOR, 0) }.getOrDefault(0)
        val ds = runCatching { p.getInt(KEY_DEFAULT_DATE_STYLE, 0) }.getOrDefault(0)
        val ac = runCatching { p.getInt(KEY_DEFAULT_ACCENT_COLOR, 3) }.getOrDefault(3)
        return TransparentTypoWidgetConfig(
            timeStyle = TypoTimeStyle.fromIndex(ts),
            timeColorIndex = ((tc % COLOR_PRESETS.size) + COLOR_PRESETS.size) % COLOR_PRESETS.size,
            dateStyle = TypoDateStyle.fromIndex(ds),
            accentColorIndex = ((ac % COLOR_PRESETS.size) + COLOR_PRESETS.size) % COLOR_PRESETS.size,
            toolbarVisible = false,
        )
    }

    fun writeDefaultConfig(context: Context, config: TransparentTypoWidgetConfig) {
        runCatching {
            prefs(context).edit()
                .putInt(KEY_DEFAULT_TIME_STYLE, config.timeStyle.index)
                .putInt(KEY_DEFAULT_TIME_COLOR, config.timeColorIndex)
                .putInt(KEY_DEFAULT_DATE_STYLE, config.dateStyle.index)
                .putInt(KEY_DEFAULT_ACCENT_COLOR, config.accentColorIndex)
                .apply()
        }
    }

    fun readWidgetConfig(context: Context, appWidgetId: Int): TransparentTypoWidgetConfig {
        val p = prefs(context)
        val def = readDefaultConfig(context)
        val ts = runCatching { p.getInt("w_${appWidgetId}_ts", def.timeStyle.index) }.getOrDefault(def.timeStyle.index)
        val tc = runCatching { p.getInt("w_${appWidgetId}_tc", def.timeColorIndex) }.getOrDefault(def.timeColorIndex)
        val ds = runCatching { p.getInt("w_${appWidgetId}_ds", def.dateStyle.index) }.getOrDefault(def.dateStyle.index)
        val ac = runCatching { p.getInt("w_${appWidgetId}_ac", def.accentColorIndex) }.getOrDefault(def.accentColorIndex)
        val tb = runCatching { p.getBoolean("w_${appWidgetId}_tb", false) }.getOrDefault(false)
        return TransparentTypoWidgetConfig(
            timeStyle = TypoTimeStyle.fromIndex(ts),
            timeColorIndex = ((tc % COLOR_PRESETS.size) + COLOR_PRESETS.size) % COLOR_PRESETS.size,
            dateStyle = TypoDateStyle.fromIndex(ds),
            accentColorIndex = ((ac % COLOR_PRESETS.size) + COLOR_PRESETS.size) % COLOR_PRESETS.size,
            toolbarVisible = tb,
        )
    }

    fun writeWidgetConfig(context: Context, appWidgetId: Int, config: TransparentTypoWidgetConfig) {
        runCatching {
            prefs(context).edit()
                .putInt("w_${appWidgetId}_ts", config.timeStyle.index)
                .putInt("w_${appWidgetId}_tc", config.timeColorIndex)
                .putInt("w_${appWidgetId}_ds", config.dateStyle.index)
                .putInt("w_${appWidgetId}_ac", config.accentColorIndex)
                .putBoolean("w_${appWidgetId}_tb", config.toolbarVisible)
                .apply()
        }
    }

    fun deleteWidgetConfig(context: Context, appWidgetId: Int) {
        runCatching {
            prefs(context).edit()
                .remove("w_${appWidgetId}_ts")
                .remove("w_${appWidgetId}_tc")
                .remove("w_${appWidgetId}_ds")
                .remove("w_${appWidgetId}_ac")
                .remove("w_${appWidgetId}_tb")
                .apply()
        }
    }

    fun greetingForHour(hour24: Int): String = when (hour24) {
        in 5..11 -> "Morning"
        in 12..16 -> "Afternoon"
        in 17..20 -> "Evening"
        else -> "Night"
    }
}
