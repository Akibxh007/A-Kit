package com.example.feature.deskclock.widgets

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Color as AndroidColor
import com.example.data.ThemePreferencesRepository

enum class TypoTimeStyle(val index: Int, val label: String) {
    ULTRA_BOLD_SOLID(0, "Ultra-Bold"),
    HORIZONTAL_CUT(1, "Stencil Split"),
    TALL_CONDENSED(2, "Tall Condensed"),
    GEOMETRIC_DISPLAY(3, "Geometric");

    companion object {
        fun fromIndex(idx: Int): TypoTimeStyle =
            entries.firstOrNull { it.index == ((idx % entries.size) + entries.size) % entries.size } ?: ULTRA_BOLD_SOLID
    }
}

enum class TypoDateStyle(val index: Int, val label: String) {
    HEAVY_POSTER(0, "Poster Bold"),
    STENCIL_SPLIT(1, "Stencil Split"),
    EDITORIAL_MONO(2, "Editorial Mono");

    companion object {
        fun fromIndex(idx: Int): TypoDateStyle =
            entries.firstOrNull { it.index == ((idx % entries.size) + entries.size) % entries.size } ?: HEAVY_POSTER
    }
}

enum class TypoGreetingPrefix(val key: String, val chipLabel: String, val prefixText: String) {
    HELLO("hello", "Hello,", "Hello,"),
    HEY("hey", "Hey,", "Hey,"),
    NONE("none", "None", "");

    companion object {
        fun fromKey(key: String?): TypoGreetingPrefix =
            entries.firstOrNull { it.key == key } ?: HELLO
    }
}

data class TypoPrimaryColorPreset(
    val index: Int,
    val label: String,
    val argbOrNullForAccent: Int?,
)

data class TypoSecondaryThemePreset(
    val index: Int,
    val label: String,
    val secondaryTextArgb: Int,
    val secondsAccentArgb: Int,
)

data class TransparentTypoWidgetConfig(
    val timeStyle: TypoTimeStyle = TypoTimeStyle.ULTRA_BOLD_SOLID,
    val timeColorIndex: Int = 0, // Vibrant Yellow (#FBC02D) default for HHmm ONLY
    val dateStyle: TypoDateStyle = TypoDateStyle.HEAVY_POSTER,
    val secondaryPresetIndex: Int = 0, // Pure White secondary + Coral-Red seconds & bar default
    val prefixMode: TypoGreetingPrefix = TypoGreetingPrefix.HELLO,
    val customText: String = "",
    val toolbarVisible: Boolean = false,
)

/**
 * Per-widget & default-template storage for the 100% native `TextClock` Xiaomi-style
 * Transparent Typographic Clock Widget (`4×2` resizable).
 *
 * - `COLOR` (`timeColorIndex`) changes ONLY the giant `HH` and `mm` digits.
 * - `color` (`secondaryPresetIndex`) changes `Morning`, `TUE`, `12/08`, `2026.`, `Hello, ...`,
 *   gear tint, and the `ss` + underline accent together via 7 high-contrast curated presets.
 * - Personal greeting (`prefixMode` + `customText`) replaces battery/temp completely.
 */
object TransparentTypoWidgetPrefs {

    private const val PREFS_NAME = "akit_transparent_typo_widget_prefs"
    private const val KEY_DEFAULT_TIME_STYLE = "default_time_style"
    private const val KEY_DEFAULT_TIME_COLOR = "default_time_color_v3"
    private const val KEY_DEFAULT_DATE_STYLE = "default_date_style"
    private const val KEY_DEFAULT_SECONDARY_PRESET = "default_secondary_preset_v3"
    private const val KEY_DEFAULT_PREFIX_MODE = "default_prefix_mode"
    private const val KEY_DEFAULT_CUSTOM_TEXT = "default_custom_text"

    const val DEFAULT_FALLBACK_GREETING = "Have a great day"
    const val MAX_CUSTOM_TEXT_LENGTH = 32

    /** `COLOR` button — Primary `HHmm` Clock Digits ONLY */
    val PRIMARY_COLOR_PRESETS: List<TypoPrimaryColorPreset> = listOf(
        TypoPrimaryColorPreset(0, "Yellow", 0xFFFBC02D.toInt()),
        TypoPrimaryColorPreset(1, "White", 0xFFFFFFFF.toInt()),
        TypoPrimaryColorPreset(2, "Black", 0xFF111111.toInt()),
        TypoPrimaryColorPreset(3, "Indigo", 0xFF283593.toInt()),
        TypoPrimaryColorPreset(4, "Coral", 0xFFE53935.toInt()),
        TypoPrimaryColorPreset(5, "Cyan", 0xFF00ACC1.toInt()),
        TypoPrimaryColorPreset(6, "Sunset", 0xFFFF7043.toInt()),
        TypoPrimaryColorPreset(7, "App Accent", null),
    )

    /** `color` button — Secondary Text (`Morning`, `TUE`, `MM/dd`, `yyyy.`, `Hello, ...`) + Seconds & Bar Accent */
    val SECONDARY_PRESETS: List<TypoSecondaryThemePreset> = listOf(
        TypoSecondaryThemePreset(0, "White · Coral", 0xFFFFFFFF.toInt(), 0xFFE53935.toInt()),
        TypoSecondaryThemePreset(1, "Black · Coral", 0xFF121212.toInt(), 0xFFE53935.toInt()),
        TypoSecondaryThemePreset(2, "White · Cyan", 0xFFFFFFFF.toInt(), 0xFF00E5FF.toInt()),
        TypoSecondaryThemePreset(3, "White · Yellow", 0xFFFFFFFF.toInt(), 0xFFFFD54F.toInt()),
        TypoSecondaryThemePreset(4, "Black · Indigo", 0xFF121212.toInt(), 0xFF283593.toInt()),
        TypoSecondaryThemePreset(5, "Soft White", 0xFFF2F2F2.toInt(), 0xFFFFFFFF.toInt()),
        TypoSecondaryThemePreset(6, "Pitch Black", 0xFF121212.toInt(), 0xFF121212.toInt()),
    )

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun resolvePrimaryColorArgb(context: Context, colorIndex: Int): Int {
        val safeIdx = ((colorIndex % PRIMARY_COLOR_PRESETS.size) + PRIMARY_COLOR_PRESETS.size) % PRIMARY_COLOR_PRESETS.size
        val preset = PRIMARY_COLOR_PRESETS[safeIdx]
        return preset.argbOrNullForAccent ?: runCatching {
            ThemePreferencesRepository(context.applicationContext)
                .readCachedInitialPreferences()
                .accentSwatch
                .argbInt
        }.getOrDefault(0xFF00ACC1.toInt())
    }

    fun resolvePrimaryColorArgb(colorIndex: Int, appAccentArgb: Int): Int {
        val safeIdx = ((colorIndex % PRIMARY_COLOR_PRESETS.size) + PRIMARY_COLOR_PRESETS.size) % PRIMARY_COLOR_PRESETS.size
        return PRIMARY_COLOR_PRESETS[safeIdx].argbOrNullForAccent ?: appAccentArgb
    }

    fun primaryColorLabel(colorIndex: Int): String {
        val safeIdx = ((colorIndex % PRIMARY_COLOR_PRESETS.size) + PRIMARY_COLOR_PRESETS.size) % PRIMARY_COLOR_PRESETS.size
        return PRIMARY_COLOR_PRESETS[safeIdx].label
    }

    fun resolveSecondaryPreset(presetIndex: Int): TypoSecondaryThemePreset {
        val safeIdx = ((presetIndex % SECONDARY_PRESETS.size) + SECONDARY_PRESETS.size) % SECONDARY_PRESETS.size
        return SECONDARY_PRESETS[safeIdx]
    }

    /**
     * Picks an unmistakably contrasting horizontal cut-bar tint against the digit color
     * so Stencil Split is clearly visible on any dark or light wallpaper.
     */
    fun computeContrastingCutBarArgb(digitArgb: Int, accentArgb: Int): Int {
        val r = AndroidColor.red(digitArgb)
        val g = AndroidColor.green(digitArgb)
        val b = AndroidColor.blue(digitArgb)
        val luminance = (0.299f * r + 0.587f * g + 0.114f * b) / 255f
        return if (luminance >= 0.52f) {
            0xEB101318.toInt() // Crisp deep obsidian cut across bright Yellow / White / Cyan / Sunset digits
        } else {
            // If digits are dark (Black / Indigo), use bright ice-white or bright accent cut
            val ar = AndroidColor.red(accentArgb)
            val ag = AndroidColor.green(accentArgb)
            val ab = AndroidColor.blue(accentArgb)
            val accentLum = (0.299f * ar + 0.587f * ag + 0.114f * ab) / 255f
            if (accentLum >= 0.42f) {
                (accentArgb and 0x00FFFFFF) or 0xEB000000.toInt()
            } else {
                0xEBF2F5FA.toInt()
            }
        }
    }

    fun formatPersonalGreeting(prefix: TypoGreetingPrefix, customText: String): String {
        val clean = customText.trim().take(MAX_CUSTOM_TEXT_LENGTH)
        if (clean.isEmpty()) return DEFAULT_FALLBACK_GREETING
        return if (prefix.prefixText.isEmpty()) {
            clean
        } else {
            "${prefix.prefixText} $clean"
        }
    }

    fun readDefaultConfig(context: Context): TransparentTypoWidgetConfig {
        val p = prefs(context)
        val ts = runCatching { p.getInt(KEY_DEFAULT_TIME_STYLE, 0) }.getOrDefault(0)
        val tc = runCatching { p.getInt(KEY_DEFAULT_TIME_COLOR, 0) }.getOrDefault(0)
        val ds = runCatching { p.getInt(KEY_DEFAULT_DATE_STYLE, 0) }.getOrDefault(0)
        val sp = runCatching { p.getInt(KEY_DEFAULT_SECONDARY_PRESET, 0) }.getOrDefault(0)
        val pm = runCatching { p.getString(KEY_DEFAULT_PREFIX_MODE, TypoGreetingPrefix.HELLO.key) }.getOrNull()
        val ct = runCatching { p.getString(KEY_DEFAULT_CUSTOM_TEXT, "") }.getOrNull().orEmpty()
        return TransparentTypoWidgetConfig(
            timeStyle = TypoTimeStyle.fromIndex(ts),
            timeColorIndex = ((tc % PRIMARY_COLOR_PRESETS.size) + PRIMARY_COLOR_PRESETS.size) % PRIMARY_COLOR_PRESETS.size,
            dateStyle = TypoDateStyle.fromIndex(ds),
            secondaryPresetIndex = ((sp % SECONDARY_PRESETS.size) + SECONDARY_PRESETS.size) % SECONDARY_PRESETS.size,
            prefixMode = TypoGreetingPrefix.fromKey(pm),
            customText = ct.take(MAX_CUSTOM_TEXT_LENGTH),
            toolbarVisible = false,
        )
    }

    fun writeDefaultConfig(context: Context, config: TransparentTypoWidgetConfig) {
        runCatching {
            prefs(context).edit()
                .putInt(KEY_DEFAULT_TIME_STYLE, config.timeStyle.index)
                .putInt(KEY_DEFAULT_TIME_COLOR, config.timeColorIndex)
                .putInt(KEY_DEFAULT_DATE_STYLE, config.dateStyle.index)
                .putInt(KEY_DEFAULT_SECONDARY_PRESET, config.secondaryPresetIndex)
                .putString(KEY_DEFAULT_PREFIX_MODE, config.prefixMode.key)
                .putString(KEY_DEFAULT_CUSTOM_TEXT, config.customText.trim().take(MAX_CUSTOM_TEXT_LENGTH))
                .apply()
        }
    }

    fun readWidgetConfig(context: Context, appWidgetId: Int): TransparentTypoWidgetConfig {
        val p = prefs(context)
        val def = readDefaultConfig(context)
        val ts = runCatching { p.getInt("w_${appWidgetId}_ts", def.timeStyle.index) }.getOrDefault(def.timeStyle.index)
        val tc = runCatching { p.getInt("w_${appWidgetId}_tc3", def.timeColorIndex) }.getOrDefault(def.timeColorIndex)
        val ds = runCatching { p.getInt("w_${appWidgetId}_ds", def.dateStyle.index) }.getOrDefault(def.dateStyle.index)
        val sp = runCatching { p.getInt("w_${appWidgetId}_sp3", def.secondaryPresetIndex) }.getOrDefault(def.secondaryPresetIndex)
        val pm = runCatching { p.getString("w_${appWidgetId}_pm", def.prefixMode.key) }.getOrNull()
        val ct = runCatching { p.getString("w_${appWidgetId}_ct", def.customText) }.getOrNull() ?: def.customText
        val tb = runCatching { p.getBoolean("w_${appWidgetId}_tb", false) }.getOrDefault(false)
        return TransparentTypoWidgetConfig(
            timeStyle = TypoTimeStyle.fromIndex(ts),
            timeColorIndex = ((tc % PRIMARY_COLOR_PRESETS.size) + PRIMARY_COLOR_PRESETS.size) % PRIMARY_COLOR_PRESETS.size,
            dateStyle = TypoDateStyle.fromIndex(ds),
            secondaryPresetIndex = ((sp % SECONDARY_PRESETS.size) + SECONDARY_PRESETS.size) % SECONDARY_PRESETS.size,
            prefixMode = TypoGreetingPrefix.fromKey(pm),
            customText = ct.take(MAX_CUSTOM_TEXT_LENGTH),
            toolbarVisible = tb,
        )
    }

    fun writeWidgetConfig(context: Context, appWidgetId: Int, config: TransparentTypoWidgetConfig) {
        runCatching {
            prefs(context).edit()
                .putInt("w_${appWidgetId}_ts", config.timeStyle.index)
                .putInt("w_${appWidgetId}_tc3", config.timeColorIndex)
                .putInt("w_${appWidgetId}_ds", config.dateStyle.index)
                .putInt("w_${appWidgetId}_sp3", config.secondaryPresetIndex)
                .putString("w_${appWidgetId}_pm", config.prefixMode.key)
                .putString("w_${appWidgetId}_ct", config.customText.trim().take(MAX_CUSTOM_TEXT_LENGTH))
                .putBoolean("w_${appWidgetId}_tb", config.toolbarVisible)
                .apply()
        }
    }

    fun deleteWidgetConfig(context: Context, appWidgetId: Int) {
        runCatching {
            prefs(context).edit()
                .remove("w_${appWidgetId}_ts")
                .remove("w_${appWidgetId}_tc")
                .remove("w_${appWidgetId}_tc3")
                .remove("w_${appWidgetId}_ds")
                .remove("w_${appWidgetId}_ac")
                .remove("w_${appWidgetId}_sp3")
                .remove("w_${appWidgetId}_pm")
                .remove("w_${appWidgetId}_ct")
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
