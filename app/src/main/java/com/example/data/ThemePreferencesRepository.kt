package com.example.data

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.safeGet
import com.example.core.safeGetOrNull
import com.example.core.safeGetString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ThemeMode(val storageKey: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark"),
    AMOLED("amoled");

    companion object {
        fun fromKey(key: String?): ThemeMode =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?: DARK
    }
}

enum class GaugeStyle(val storageKey: String, val label: String, val subtitle: String) {
    MINIMAL_THIN_ARC("minimal_thin", "Classic Thin Arc", "Clean 270° progress arc"),
    THICK_RING("thick_ring", "Thick Ring", "Bold high-contrast energy band"),
    SEGMENTED_TICK("segmented_tick", "Segmented Ticks", "Precision radial tick ring"),
    DOTTED_VORTEX("dotted_vortex", "Dotted Vortex", "Halftone concentric spiral"),
    VERTICAL_BATTERY_PILL("vertical_pill", "Vertical Battery Pill", "Liquid wave capsule level"),
    ANALOG_NEEDLE_DIAL("analog_needle", "Analog Needle Dial", "180° speedometer with pointer"),
    CONCENTRIC_ORBIT("concentric_orbit", "Concentric Orbit", "Dual-ring glowing orbit"),
    ATOMIC_SWIRL("atomic_swirl", "Atomic Swirl", "Rotating multi-petal orbits"),
    CORNER_BRACKETS_HUD("corner_brackets", "Corner Brackets HUD", "4-corner viewfinder frame"),
    LIVE_SPARKLINE_WAVE("sparkline_wave", "Live Sparkline Wave", "Animated waveform readout"),
    HORIZONTAL_BAR_STACK("bar_stack", "Horizontal Bar Stack", "Stacked power signal bars"),
    INVERTED_FUNNEL_BARS("funnel_bars", "Inverted Funnel Bars", "Tapered triangular bars"),
    DOUBLE_RING_NEON_ARC("double_ring_neon_arc", "Double-Ring Neon", "Outer dark-teal ring & glowing arc"),
    BRAIDED_WAVE_HELIX("braided_wave_helix", "Braided Wave Helix", "Intertwined dual-sine neon ring");

    companion object {
        fun fromKey(key: String?): GaugeStyle =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?: MINIMAL_THIN_ARC
    }
}

enum class FloatingPillStyle(val storageKey: String, val label: String, val subtitle: String) {
    COMPACT_SINGLE_LINE("compact_line", "Compact Single-Line", "Slim inline wattage & temp strip"),
    TWO_ROW_BOXED("two_row_boxed", "2-Row Boxed", "Structured dual-line telemetry card"),
    GLASS_PILL("glass_pill", "Glass Pill", "Frosted capsule with accent rim");

    companion object {
        fun fromKey(key: String?): FloatingPillStyle =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?: COMPACT_SINGLE_LINE
    }
}

enum class ClockNumberStyle(val storageKey: String, val label: String, val subtitle: String) {
    MINIMAL_DIGITAL("minimal_digital", "Minimal Digital", "Clean modern bold hour + thin minute"),
    BOLD_STACKED("bold_stacked", "Bold Stacked", "Large two-line Hour-over-Minute lockscreen"),
    RETRO_FLIP("retro_flip", "Retro Flip", "Crisp split-flap mechanical card clock"),
    ANALOG_HYBRID("analog_hybrid", "Analog Hybrid", "Glowing minimalist dial + digital readout"),
    OFF("off", "Off", "Hide clock on AOD"),
    EDITORIAL_SERIF("editorial_serif", "Editorial Serif", "High-contrast Didone display"),
    MONTSERRAT_BOLD("montserrat_bold", "Bold Geometric", "Montserrat Alternates Bold"),
    SLIM_LIGHT_MODERN("slim_light", "Slim Light", "Thin geometric modern"),
    RETRO_STENCIL("retro_stencil", "Retro Stencil", "Bold split-slab stencil"),
    OUTLINE_DIGITAL("outline_digital", "Outlined Hollow", "Stroke-outlined numerals"),
    EDITORIAL_DECORATIVE_SERIF("editorial_decorative_serif", "Decorative Serif", "Vintage serif with inline accents"),
    BOLD_ROUNDED_SANS("bold_rounded_sans", "Bold Rounded Sans", "Heavy soft-cornered digital"),
    GEOMETRIC_TECH_BLOCK("geometric_tech_block", "Geometric Tech Block", "Sharp squared futuristic digits");

    companion object {
        fun fromKey(key: String?): ClockNumberStyle = when (key) {
            "condensed_tech" -> SLIM_LIGHT_MODERN
            else -> entries.firstOrNull {
                it.storageKey.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true)
            } ?: EDITORIAL_SERIF
        }
    }
}

enum class ChargingSpeedMeterStyle(val storageKey: String, val label: String, val subtitle: String) {
    TACHOMETER_ARC("tachometer_arc", "Tachometer Arc", "Automotive curved speedometer arc & needle"),
    CYBER_SEGMENTED_BAR("cyber_segmented_bar", "Cyber Segmented Bar", "Glowing LED-style segmented wattage bar"),
    LINEAR_BOOST_GAUGE("linear_boost_gauge", "Linear Boost Gauge", "Sleek liquid-fill bar with live & peak W"),
    LIQUID_CAPSULE_PILL("liquid_capsule_pill", "Liquid Capsule Pill", "Smooth fluid capsule with inner glass sheen"),
    SEGMENTED_LED_MATRIX("segmented_led_matrix", "Segmented LED Matrix", "Dual-row precision LED dot matrix bar"),
    DUAL_PEAK_LIVE_TRACK("dual_peak_live_track", "Dual Peak & Live Track", "Twin parallel live wattage and peak tracks"),
    MINIMALIST_TYPO_READOUT("minimalist_typo_readout", "Minimalist Typo Readout", "Bold numeric speed readout & hairline rule"),
    ARC_SPEEDOMETER_PRO("arc_speedometer_pro", "Arc Speedometer Pro", "Wide dual-ring telemetry dial with glow tip"),
    STEPPED_BLOCK_METER("stepped_block_meter", "Stepped Block Meter", "Ascending equalizer power block ramp"),
    HORIZON_GLOW_BAR("horizon_glow_bar", "Horizon Glow Bar", "Center-out radiant neon horizon beam"),
    COMPACT_PILL_METER("compact_pill_meter", "Compact Pill Meter", "Single-line inline pill with live fill bar"),
    PRECISION_SCALE_GAUGE("precision_scale_gauge", "Precision Scale Gauge", "Calibrated ruler scale with sliding cursor");

    companion object {
        fun fromKey(key: String?): ChargingSpeedMeterStyle =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?: TACHOMETER_ARC
    }
}

enum class AppFontFamily(
    val storageKey: String,
    val label: String,
    val categoryTag: String,
    val sampleText: String,
) {
    SYSTEM_DEFAULT("system_default", "System Default", "NATIVE", "Clean Android system typography"),
    INTER("inter", "Inter", "UI SANS", "Ultra-legible neo-grotesque clarity"),
    OUTFIT("outfit", "Outfit", "GEOMETRIC", "Smooth modern geometric balance"),
    SPACE_GROTESK("space_grotesk", "Space Grotesk", "TECH", "Sharp proportional tech editorial"),
    POPPINS("poppins", "Poppins", "ROUNDED", "Friendly geometric circular forms"),
    PLUS_JAKARTA_SANS("plus_jakarta_sans", "Plus Jakarta Sans", "PRODUCT", "Crisp contemporary product sans"),
    JETBRAINS_MONO("jetbrains_mono", "JetBrains Mono", "MONO", "Precision tabular telemetry mono"),
    MONTSERRAT("montserrat", "Montserrat", "CLASSIC", "Bold urban geometric headlines"),
    SORA("sora", "Sora", "DIGITAL", "Futuristic low-contrast digital UI"),
    MANROPE("manrope", "Manrope", "MODERN", "Balanced semi-condensed legibility"),
    SYNE("syne", "Syne", "DISPLAY", "Distinctive wide artistic character");

    companion object {
        fun fromKey(key: String?): AppFontFamily =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?: SYSTEM_DEFAULT
    }
}

enum class BatteryDetailsCardStyle(val storageKey: String, val label: String, val subtitle: String) {
    OUTLINED_CARDS("outlined_cards", "Outlined Cards", "3 bordered rounded cards"),
    MINIMAL_BORDERLESS("minimal_borderless", "Minimal Columns", "Hairline-separated open row"),
    FILLED_DARK_PILLS("filled_pills", "Filled Dark Pills", "Solid #141714 elevated pills"),
    COMPACT_SINGLE_BAR("compact_bar", "Compact Bar", "Unified inline pill strip"),
    ICON_TOP_OUTLINED("icon_top_outlined", "Icon-Top Outlined", "Dark-cyan bordered icon cards"),
    MINIMAL_CIRCULAR_BADGES("minimal_circular_badges", "Minimal Circles", "Clean icon-free circular badges"),
    TOP_GLOW_GRADIENT("top_glow_gradient", "Top-Glow Gradient", "Top cyan glow fading into #070B0D");

    companion object {
        fun fromKey(key: String?): BatteryDetailsCardStyle =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?: OUTLINED_CARDS
    }
}

enum class AccentSwatch(val storageKey: String, val label: String, val argbInt: Int) {
    ELECTRIC_BLUE("electric_blue", "Blue", 0xFF38BDF8.toInt()),
    DYNAMIC_AUTO("dynamic_auto", "Auto", 0xFF7CE7A7.toInt()),
    CORAL_RED("coral_red", "Coral", 0xFFFF3B5C.toInt()),
    MAGENTA("magenta", "Magenta", 0xFFD946EF.toInt()),
    INDIGO("indigo", "Indigo", 0xFF6366F1.toInt()),
    CYAN("cyan", "Cyan", 0xFF00E5FF.toInt()),
    MINT("mint", "Mint", 0xFF10B981.toInt()),
    LIME("lime", "Lime", 0xFF84CC16.toInt()),
    AMBER("amber", "Amber", 0xFFF59E0B.toInt()),
    PURE_WHITE("pure_white", "White", 0xFFFFFFFF.toInt()),
    CUSTOM("custom", "Custom", 0xFF38BDF8.toInt());

    companion object {
        fun fromKey(key: String?): AccentSwatch = when (key) {
            "emerald_green" -> MINT
            "cyber_peach" -> AMBER
            "monochrome" -> PURE_WHITE
            else -> entries.firstOrNull {
                it.storageKey.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true)
            } ?: ELECTRIC_BLUE
        }

        fun resolveArgb(swatch: AccentSwatch, customArgb: Int, isCharging: Boolean): Int = when (swatch) {
            DYNAMIC_AUTO -> if (isCharging) 0xFF7CE7A7.toInt() else 0xFFF9B384.toInt()
            CUSTOM -> customArgb
            else -> swatch.argbInt
        }
    }
}

enum class AodMetricSlot(val storageKey: String, val label: String) {
    TEMP("temp", "Temp"),
    VOLTAGE("voltage", "Voltage"),
    ESTIMATE("estimate", "Estimate"),
    CURRENT("current", "Current"),
    WATTAGE("wattage", "Wattage"),
    HEALTH("health", "Health");

    companion object {
        val DEFAULT_THREE: List<AodMetricSlot> = listOf(TEMP, VOLTAGE, ESTIMATE)

        fun decodeList(raw: String?): List<AodMetricSlot> {
            if (raw.isNullOrBlank()) return DEFAULT_THREE
            val parsed = raw.split(",")
                .mapNotNull { key ->
                    entries.firstOrNull {
                        it.storageKey.equals(key.trim(), ignoreCase = true) || it.name.equals(key.trim(), ignoreCase = true)
                    }
                }
                .distinct()
            return if (parsed.size == 3) parsed else DEFAULT_THREE
        }

        fun encodeList(list: List<AodMetricSlot>): String =
            list.take(3).joinToString(",") { it.storageKey }
    }
}

enum class AodDimTimeout(val storageKey: String, val label: String, val delayMs: Long?) {
    NEVER("never", "Never", null),
    SEC_30("30s", "30s", 30_000L),
    MIN_1("1m", "1m", 60_000L),
    MIN_5("5m", "5m", 300_000L);

    companion object {
        fun fromKey(key: String?): AodDimTimeout =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?: NEVER
    }
}

enum class AodHideTimeout(val storageKey: String, val label: String, val delayMs: Long?) {
    NEVER("never", "Never", null),
    MIN_1("1m", "1m", 60_000L),
    MIN_5("5m", "5m", 300_000L),
    MIN_15("15m", "15m", 900_000L);

    companion object {
        fun fromKey(key: String?): AodHideTimeout =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?: NEVER
    }
}

enum class AodDateFormatOption(val storageKey: String, val pattern: String, val sampleLabel: String) {
    EEE_MMM_D("eee_mmm_d", "EEE, MMM d", "Wed, Nov 26"),
    EEE_D_MMM("eee_d_mmm", "EEE, d MMM", "Thu, 26 Nov"),
    D_MMM_YYYY("d_mmm_yyyy", "d MMM yyyy", "26 Nov 2026"),
    EEEE_MMM_D("eeee_mmm_d", "EEEE, MMM d", "Wednesday, Nov 26");

    fun formatDate(date: Date = Date()): String =
        runCatching { SimpleDateFormat(pattern, Locale.getDefault()).format(date) }.getOrDefault(sampleLabel)

    companion object {
        fun fromKey(key: String?): AodDateFormatOption =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?: EEE_MMM_D
    }
}

enum class AodMediaVisibilityMode(val storageKey: String, val label: String, val subtitle: String) {
    AUTO("auto", "Auto", "Visible while playing + 30 min after pause"),
    ALWAYS_SHOW("always_show", "Always Show", "Always show last active or paused track"),
    HIDDEN("hidden", "Hidden", "Never show music widget on AOD");

    companion object {
        fun fromKey(key: String?): AodMediaVisibilityMode =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?: AUTO
    }
}

enum class AppUiStyle(
    val storageKey: String,
    val label: String,
    val shortBadge: String,
    val subtitle: String,
) {
    LIQUID_GLASS("liquid_glass", "Liquid Glass", "iOS 26", "Glossy 3D refractive glass & specular bevels"),
    GLASSMORPHISM("glassmorphism", "Glassmorphism", "FROST", "Translucent frosted panels & crisp light rims"),
    NEUMORPHISM("neumorphism", "Neumorphism", "SOFT 3D", "Soft extruded monochromatic dual shadows"),
    CLAYMORPHISM("claymorphism", "Claymorphism", "PUFFY", "Playful inflated 3D inner-lit rounded clay"),
    AURORA_UI("aurora_ui", "Aurora UI", "MESH", "Luminous multi-hue ambient gradients & glow"),
    FLUENT_DESIGN("fluent_design", "Fluent Design", "MICA", "Tinted acrylic depth & clean reveal borders"),
    MATERIAL_UI("material_ui", "Material UI", "MUI", "Crisp elevated solid cards & bold shadows"),
    APPLE_HIG("apple_hig", "Apple HIG", "iOS", "Minimal grouped surfaces & hairline dividers"),
    MATERIAL_YOU("material_you", "Material You", "M3", "Expressive M3 tonal containers & pill accents"),
    ONE_UI("one_ui", "One UI", "SAMSUNG", "Generous rounded grouped cards & bold rhythm"),
    CARBON_DESIGN("carbon_design", "Carbon Design", "IBM", "Sharp geometric engineering grid cards");

    companion object {
        fun fromKey(key: String?): AppUiStyle =
            entries.firstOrNull { it.storageKey.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?: LIQUID_GLASS
    }
}

/**
 * 7 High-Craft, Meaningful Charging AOD Background Animations.
 * Safely migrates any legacy v1.7.0 theme keys without crashing.
 */
enum class AodBackgroundTheme(
    val storageKey: String,
    val label: String,
    val subtitle: String,
) {
    PURE_AMOLED_BLACK(
        "pure_amoled_black",
        "Pure AMOLED Black",
        "100% true #000000 • Zero burn-in",
    ),
    POWER_STREAM(
        "power_stream",
        "Power Stream (USB-C Flow)",
        "Luminous energy streams flowing up from USB-C into gauge",
    ),
    LIQUID_CHARGE_LEVEL(
        "liquid_charge_level",
        "Liquid Charge Level",
        "Multi-layered wave rising to exact live battery %",
    ),
    ELECTRIC_FLUX_ARCS(
        "electric_flux_arcs",
        "Electric Flux Arcs",
        "Glowing plasma & lightning arcs converging on fast charge",
    ),
    CINEMATIC_AURORA_RIBBON(
        "cinematic_aurora_ribbon",
        "Cinematic Aurora Ribbon",
        "Multi-layered silky aurora curtains across AMOLED black",
    ),
    ORBITAL_ENERGY_CORE(
        "orbital_energy_core",
        "Orbital Energy Core",
        "3D tilted glowing energy rings & orbiting charge nodes",
    ),
    SONIC_PULSE_WAVES(
        "sonic_pulse_waves",
        "Sonic Pulse Waves",
        "Layered concentric energy shockwaves radiating from gauge",
    );

    companion object {
        fun fromKey(key: String?): AodBackgroundTheme {
            if (key.isNullOrBlank()) return PURE_AMOLED_BLACK
            val direct = entries.firstOrNull {
                it.storageKey.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true)
            }
            if (direct != null) return direct
            // Graceful migration from removed v1.7.0 keys -> closest high-craft equivalent or Pure Black
            return when (key.lowercase(Locale.US)) {
                "aurora_silk", "liquid_mesh", "nebula_dust" -> CINEMATIC_AURORA_RIBBON
                "rising_energy_orbs", "matrix_rain" -> POWER_STREAM
                "pulse_ripples" -> SONIC_PULSE_WAVES
                "quantum_rings", "solar_eclipse" -> ORBITAL_ENERGY_CORE
                "volt_sparks", "plasma_wave", "edge_horizon_glow" -> ELECTRIC_FLUX_ARCS
                else -> PURE_AMOLED_BLACK
            }
        }
    }
}

@Immutable
data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val uiStyle: AppUiStyle = AppUiStyle.LIQUID_GLASS,
    val appFontFamily: AppFontFamily = AppFontFamily.SYSTEM_DEFAULT,
    val aodBackgroundTheme: AodBackgroundTheme = AodBackgroundTheme.PURE_AMOLED_BLACK,
    val chargingSpeedMeterStyle: ChargingSpeedMeterStyle = ChargingSpeedMeterStyle.TACHOMETER_ARC,
    val autoLaunchAodOnPlugIn: Boolean = false,
    val defaultStartupTab: String = "power",
    val snapCleanRetentionHours: Int = 72,
    val gaugeStyle: GaugeStyle = GaugeStyle.MINIMAL_THIN_ARC,
    val floatingPillStyle: FloatingPillStyle = FloatingPillStyle.COMPACT_SINGLE_LINE,
    val clockNumberStyle: ClockNumberStyle = ClockNumberStyle.EDITORIAL_SERIF,
    val batteryDetailsStyle: BatteryDetailsCardStyle = BatteryDetailsCardStyle.OUTLINED_CARDS,
    val accentSwatch: AccentSwatch = AccentSwatch.ELECTRIC_BLUE,
    val customAccentArgb: Int = 0xFF38BDF8.toInt(),
    val speedometerBrightness: Float = 1.0f,
    // What Appears on Screen
    val aodSelectedMetrics: List<AodMetricSlot> = AodMetricSlot.DEFAULT_THREE,
    val showWattsInsteadOfMa: Boolean = true,
    val percentagePrimaryDisplay: Boolean = true,
    val showMoreInfoButton: Boolean = true,
    val aodMediaVisibilityMode: AodMediaVisibilityMode = AodMediaVisibilityMode.AUTO,
    val showMediaControls: Boolean = true,
    val showAodNotifications: Boolean = false,
    val showTorchButton: Boolean = true,
    val showCameraButton: Boolean = true,
    // Behavior
    val powerSavingMode: Boolean = false,
    val dimScreenAfter: AodDimTimeout = AodDimTimeout.NEVER,
    val hideScreenAfter: AodHideTimeout = AodHideTimeout.NEVER,
    val hideOnScheduleEnabled: Boolean = false,
    val hideScheduleFromMinutes: Int = 22 * 60, // 10:00 PM
    val hideScheduleUntilMinutes: Int = 6 * 60, // 6:00 AM
    val doubleTapToExit: Boolean = true,
    val oledBurnInProtection: Boolean = true,
    // Format
    val dateFormatOption: AodDateFormatOption = AodDateFormatOption.EEE_MMM_D,
    val use24HourTime: Boolean = false,
    // Custom Charging AOD Background Image (zero storage permission PickVisualMedia)
    val aodCustomBgEnabled: Boolean = false,
    val aodCustomBgVersion: Int = 0,
    val aodCustomBgDim: Float = 0.45f,
    val aodCustomBgBlur: Float = 0f,
    // Onboarding
    val onboardingGuideCompleted: Boolean = false,
)

private val Context.akitDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "akit_local_preferences",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class ThemePreferencesRepository(private val context: Context) {

    private val fastPrefs by lazy {
        context.applicationContext.getSharedPreferences(FAST_STYLE_PREFS_NAME, Context.MODE_PRIVATE)
    }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val APP_UI_STYLE = stringPreferencesKey("app_ui_style")
        val APP_FONT_FAMILY = stringPreferencesKey("app_font_family")
        val AOD_BACKGROUND_THEME = stringPreferencesKey("aod_background_theme")
        val CHARGING_SPEED_METER_STYLE = stringPreferencesKey("charging_speed_meter_style")
        val AUTO_LAUNCH_AOD = booleanPreferencesKey("auto_launch_aod_on_plug")
        val DEFAULT_STARTUP_TAB = stringPreferencesKey("default_startup_tab")
        val SNAPCLEAN_RETENTION_HOURS = intPreferencesKey("snapclean_retention_hours")
        val GAUGE_STYLE = stringPreferencesKey("design_gauge_style")
        val FLOATING_PILL_STYLE = stringPreferencesKey("design_floating_pill_style")
        val CLOCK_NUMBER_STYLE = stringPreferencesKey("design_clock_number_style")
        val BATTERY_DETAILS_STYLE = stringPreferencesKey("design_battery_details_style")
        val ACCENT_SWATCH = stringPreferencesKey("design_accent_swatch")
        val CUSTOM_ACCENT_ARGB = intPreferencesKey("design_custom_accent_argb")
        val SPEEDOMETER_BRIGHTNESS = floatPreferencesKey("design_speedometer_brightness")

        val AOD_SELECTED_METRICS = stringPreferencesKey("aod_selected_metrics")
        val SHOW_WATTS_INSTEAD_OF_MA = booleanPreferencesKey("aod_show_watts_instead_of_ma")
        val PERCENTAGE_PRIMARY_DISPLAY = booleanPreferencesKey("aod_percentage_primary_display")
        val SHOW_MORE_INFO_BUTTON = booleanPreferencesKey("aod_show_more_info_button")
        val AOD_MEDIA_VISIBILITY_MODE = stringPreferencesKey("aod_media_visibility_mode")
        val SHOW_MEDIA_CONTROLS = booleanPreferencesKey("aod_show_media_controls")
        val SHOW_AOD_NOTIFICATIONS = booleanPreferencesKey("aod_show_notifications")
        val SHOW_TORCH_BUTTON = booleanPreferencesKey("aod_show_torch_button")
        val SHOW_CAMERA_BUTTON = booleanPreferencesKey("aod_show_camera_button")

        val POWER_SAVING_MODE = booleanPreferencesKey("aod_power_saving_mode")
        val DIM_SCREEN_AFTER = stringPreferencesKey("aod_dim_screen_after")
        val HIDE_SCREEN_AFTER = stringPreferencesKey("aod_hide_screen_after")
        val HIDE_ON_SCHEDULE_ENABLED = booleanPreferencesKey("aod_hide_on_schedule_enabled")
        val HIDE_SCHEDULE_FROM_MINUTES = intPreferencesKey("aod_hide_schedule_from_minutes")
        val HIDE_SCHEDULE_UNTIL_MINUTES = intPreferencesKey("aod_hide_schedule_until_minutes")
        val DOUBLE_TAP_TO_EXIT = booleanPreferencesKey("aod_double_tap_to_exit")
        val OLED_BURN_IN_PROTECTION = booleanPreferencesKey("aod_oled_burn_in_protection")

        val DATE_FORMAT_OPTION = stringPreferencesKey("aod_date_format_option")
        val USE_24_HOUR_TIME = booleanPreferencesKey("global_use_24_hour_time")
        val AOD_CUSTOM_BG_ENABLED = booleanPreferencesKey("aod_custom_bg_enabled")
        val AOD_CUSTOM_BG_VERSION = intPreferencesKey("aod_custom_bg_version")
        val AOD_CUSTOM_BG_DIM = floatPreferencesKey("aod_custom_bg_dim")
        val AOD_CUSTOM_BG_BLUR = floatPreferencesKey("aod_custom_bg_blur")
        val ONBOARDING_GUIDE_COMPLETED = booleanPreferencesKey("onboarding_guide_completed")
    }

    fun readCachedInitialPreferences(): AppPreferences {
        return runCatching {
            val cachedUiStyle = AppUiStyle.fromKey(fastPrefs.safeGetString(KEY_FAST_UI_STYLE, null))
            val cachedFont = AppFontFamily.fromKey(fastPrefs.safeGetString(KEY_FAST_FONT_FAMILY, null))
            val cachedAodBg = AodBackgroundTheme.fromKey(fastPrefs.safeGetString(KEY_FAST_AOD_BG, null))
            val cachedSpeedMeter = ChargingSpeedMeterStyle.fromKey(fastPrefs.safeGetString(KEY_FAST_SPEED_METER, null))
            val cachedTheme = ThemeMode.fromKey(fastPrefs.safeGetString(KEY_FAST_THEME_MODE, null))
            val cachedAccent = AccentSwatch.fromKey(fastPrefs.safeGetString(KEY_FAST_ACCENT, null))
            val cachedCustomArgb = runCatching { fastPrefs.getInt(KEY_FAST_CUSTOM_ACCENT_ARGB, 0xFF38BDF8.toInt()) }
                .getOrDefault(0xFF38BDF8.toInt())
            AppPreferences(
                themeMode = cachedTheme,
                uiStyle = cachedUiStyle,
                appFontFamily = cachedFont,
                aodBackgroundTheme = cachedAodBg,
                chargingSpeedMeterStyle = cachedSpeedMeter,
                accentSwatch = cachedAccent,
                customAccentArgb = cachedCustomArgb,
            )
        }.getOrDefault(AppPreferences())
    }

    val preferencesFlow: Flow<AppPreferences> = context.akitDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { prefs -> decodePreferences(prefs) }
        .catch { emit(readCachedInitialPreferences()) }
        .flowOn(Dispatchers.IO)

    private fun decodePreferences(prefs: Preferences): AppPreferences {
        return runCatching {
            val rawBrightness = prefs.safeGet(Keys.SPEEDOMETER_BRIGHTNESS, 1.0f)
                .takeIf { it.isFinite() } ?: 1.0f
            val storedUiKey = prefs.safeGetOrNull(Keys.APP_UI_STYLE)
                ?: runCatching { fastPrefs.safeGetString(KEY_FAST_UI_STYLE, null) }.getOrNull()
            val storedFontKey = prefs.safeGetOrNull(Keys.APP_FONT_FAMILY)
                ?: runCatching { fastPrefs.safeGetString(KEY_FAST_FONT_FAMILY, null) }.getOrNull()
            val storedAodBgKey = prefs.safeGetOrNull(Keys.AOD_BACKGROUND_THEME)
                ?: runCatching { fastPrefs.safeGetString(KEY_FAST_AOD_BG, null) }.getOrNull()
            val storedMeterKey = prefs.safeGetOrNull(Keys.CHARGING_SPEED_METER_STYLE)
                ?: runCatching { fastPrefs.safeGetString(KEY_FAST_SPEED_METER, null) }.getOrNull()

            val mediaModeRaw = prefs.safeGetOrNull(Keys.AOD_MEDIA_VISIBILITY_MODE)
            val resolvedMediaMode = if (mediaModeRaw != null) {
                AodMediaVisibilityMode.fromKey(mediaModeRaw)
            } else {
                AodMediaVisibilityMode.AUTO
            }

            AppPreferences(
                themeMode = ThemeMode.fromKey(prefs.safeGetOrNull(Keys.THEME_MODE)),
                dynamicColor = prefs.safeGet(Keys.DYNAMIC_COLOR, false),
                uiStyle = AppUiStyle.fromKey(storedUiKey),
                appFontFamily = AppFontFamily.fromKey(storedFontKey),
                aodBackgroundTheme = AodBackgroundTheme.fromKey(storedAodBgKey),
                chargingSpeedMeterStyle = ChargingSpeedMeterStyle.fromKey(storedMeterKey),
                autoLaunchAodOnPlugIn = prefs.safeGet(Keys.AUTO_LAUNCH_AOD, false),
                defaultStartupTab = prefs.safeGet(Keys.DEFAULT_STARTUP_TAB, "power"),
                snapCleanRetentionHours = prefs.safeGet(Keys.SNAPCLEAN_RETENTION_HOURS, 72).coerceIn(1, 720),
                gaugeStyle = GaugeStyle.fromKey(prefs.safeGetOrNull(Keys.GAUGE_STYLE)),
                floatingPillStyle = FloatingPillStyle.fromKey(prefs.safeGetOrNull(Keys.FLOATING_PILL_STYLE)),
                clockNumberStyle = ClockNumberStyle.fromKey(prefs.safeGetOrNull(Keys.CLOCK_NUMBER_STYLE)),
                batteryDetailsStyle = BatteryDetailsCardStyle.fromKey(prefs.safeGetOrNull(Keys.BATTERY_DETAILS_STYLE)),
                accentSwatch = AccentSwatch.fromKey(prefs.safeGetOrNull(Keys.ACCENT_SWATCH)),
                customAccentArgb = prefs.safeGet(Keys.CUSTOM_ACCENT_ARGB, 0xFF38BDF8.toInt()),
                speedometerBrightness = rawBrightness.coerceIn(0.20f, 1.0f),
                aodSelectedMetrics = AodMetricSlot.decodeList(prefs.safeGetOrNull(Keys.AOD_SELECTED_METRICS)),
                showWattsInsteadOfMa = prefs.safeGet(Keys.SHOW_WATTS_INSTEAD_OF_MA, true),
                percentagePrimaryDisplay = prefs.safeGet(Keys.PERCENTAGE_PRIMARY_DISPLAY, true),
                showMoreInfoButton = prefs.safeGet(Keys.SHOW_MORE_INFO_BUTTON, true),
                aodMediaVisibilityMode = resolvedMediaMode,
                showMediaControls = resolvedMediaMode != AodMediaVisibilityMode.HIDDEN,
                showAodNotifications = prefs.safeGet(Keys.SHOW_AOD_NOTIFICATIONS, false),
                showTorchButton = prefs.safeGet(Keys.SHOW_TORCH_BUTTON, true),
                showCameraButton = prefs.safeGet(Keys.SHOW_CAMERA_BUTTON, true),
                powerSavingMode = prefs.safeGet(Keys.POWER_SAVING_MODE, false),
                dimScreenAfter = AodDimTimeout.fromKey(prefs.safeGetOrNull(Keys.DIM_SCREEN_AFTER)),
                hideScreenAfter = AodHideTimeout.fromKey(prefs.safeGetOrNull(Keys.HIDE_SCREEN_AFTER)),
                hideOnScheduleEnabled = prefs.safeGet(Keys.HIDE_ON_SCHEDULE_ENABLED, false),
                hideScheduleFromMinutes = prefs.safeGet(Keys.HIDE_SCHEDULE_FROM_MINUTES, 22 * 60).coerceIn(0, 1439),
                hideScheduleUntilMinutes = prefs.safeGet(Keys.HIDE_SCHEDULE_UNTIL_MINUTES, 6 * 60).coerceIn(0, 1439),
                doubleTapToExit = prefs.safeGet(Keys.DOUBLE_TAP_TO_EXIT, true),
                oledBurnInProtection = prefs.safeGet(Keys.OLED_BURN_IN_PROTECTION, true),
                dateFormatOption = AodDateFormatOption.fromKey(prefs.safeGetOrNull(Keys.DATE_FORMAT_OPTION)),
                use24HourTime = prefs.safeGet(Keys.USE_24_HOUR_TIME, false),
                aodCustomBgEnabled = prefs.safeGet(Keys.AOD_CUSTOM_BG_ENABLED, false),
                aodCustomBgVersion = prefs.safeGet(Keys.AOD_CUSTOM_BG_VERSION, 0),
                aodCustomBgDim = prefs.safeGet(Keys.AOD_CUSTOM_BG_DIM, 0.45f).let { if (it.isFinite()) it else 0.45f }.coerceIn(0f, 0.90f),
                aodCustomBgBlur = prefs.safeGet(Keys.AOD_CUSTOM_BG_BLUR, 0f).let { if (it.isFinite()) it else 0f }.coerceIn(0f, 1f),
                onboardingGuideCompleted = prefs.safeGet(Keys.ONBOARDING_GUIDE_COMPLETED, false),
            )
        }.getOrDefault(AppPreferences())
    }

    suspend fun updatePreferences(transform: (AppPreferences) -> AppPreferences) {
        var latestUpdated: AppPreferences? = null
        runCatching {
            context.akitDataStore.edit { prefs ->
                val current = decodePreferences(prefs)
                val updated = transform(current)
                latestUpdated = updated
                prefs[Keys.THEME_MODE] = updated.themeMode.storageKey
                prefs[Keys.DYNAMIC_COLOR] = updated.dynamicColor
                prefs[Keys.APP_UI_STYLE] = updated.uiStyle.storageKey
                prefs[Keys.APP_FONT_FAMILY] = updated.appFontFamily.storageKey
                prefs[Keys.AOD_BACKGROUND_THEME] = updated.aodBackgroundTheme.storageKey
                prefs[Keys.CHARGING_SPEED_METER_STYLE] = updated.chargingSpeedMeterStyle.storageKey
                prefs[Keys.AUTO_LAUNCH_AOD] = updated.autoLaunchAodOnPlugIn
                prefs[Keys.DEFAULT_STARTUP_TAB] = updated.defaultStartupTab
                prefs[Keys.SNAPCLEAN_RETENTION_HOURS] = updated.snapCleanRetentionHours
                prefs[Keys.GAUGE_STYLE] = updated.gaugeStyle.storageKey
                prefs[Keys.FLOATING_PILL_STYLE] = updated.floatingPillStyle.storageKey
                prefs[Keys.CLOCK_NUMBER_STYLE] = updated.clockNumberStyle.storageKey
                prefs[Keys.BATTERY_DETAILS_STYLE] = updated.batteryDetailsStyle.storageKey
                prefs[Keys.ACCENT_SWATCH] = updated.accentSwatch.storageKey
                prefs[Keys.CUSTOM_ACCENT_ARGB] = updated.customAccentArgb
                prefs[Keys.SPEEDOMETER_BRIGHTNESS] = updated.speedometerBrightness
                    .let { if (it.isFinite()) it else 1.0f }
                    .coerceIn(0.20f, 1.0f)

                prefs[Keys.AOD_SELECTED_METRICS] = AodMetricSlot.encodeList(updated.aodSelectedMetrics)
                prefs[Keys.SHOW_WATTS_INSTEAD_OF_MA] = updated.showWattsInsteadOfMa
                prefs[Keys.PERCENTAGE_PRIMARY_DISPLAY] = updated.percentagePrimaryDisplay
                prefs[Keys.SHOW_MORE_INFO_BUTTON] = updated.showMoreInfoButton
                prefs[Keys.AOD_MEDIA_VISIBILITY_MODE] = updated.aodMediaVisibilityMode.storageKey
                prefs[Keys.SHOW_MEDIA_CONTROLS] = updated.aodMediaVisibilityMode != AodMediaVisibilityMode.HIDDEN
                prefs[Keys.SHOW_AOD_NOTIFICATIONS] = updated.showAodNotifications
                prefs[Keys.SHOW_TORCH_BUTTON] = updated.showTorchButton
                prefs[Keys.SHOW_CAMERA_BUTTON] = updated.showCameraButton

                prefs[Keys.POWER_SAVING_MODE] = updated.powerSavingMode
                prefs[Keys.DIM_SCREEN_AFTER] = updated.dimScreenAfter.storageKey
                prefs[Keys.HIDE_SCREEN_AFTER] = updated.hideScreenAfter.storageKey
                prefs[Keys.HIDE_ON_SCHEDULE_ENABLED] = updated.hideOnScheduleEnabled
                prefs[Keys.HIDE_SCHEDULE_FROM_MINUTES] = updated.hideScheduleFromMinutes.coerceIn(0, 1439)
                prefs[Keys.HIDE_SCHEDULE_UNTIL_MINUTES] = updated.hideScheduleUntilMinutes.coerceIn(0, 1439)
                prefs[Keys.DOUBLE_TAP_TO_EXIT] = updated.doubleTapToExit
                prefs[Keys.OLED_BURN_IN_PROTECTION] = updated.oledBurnInProtection

                prefs[Keys.DATE_FORMAT_OPTION] = updated.dateFormatOption.storageKey
                prefs[Keys.USE_24_HOUR_TIME] = updated.use24HourTime
                prefs[Keys.AOD_CUSTOM_BG_ENABLED] = updated.aodCustomBgEnabled
                prefs[Keys.AOD_CUSTOM_BG_VERSION] = updated.aodCustomBgVersion
                prefs[Keys.AOD_CUSTOM_BG_DIM] = updated.aodCustomBgDim.let { if (it.isFinite()) it else 0.45f }.coerceIn(0f, 0.90f)
                prefs[Keys.AOD_CUSTOM_BG_BLUR] = updated.aodCustomBgBlur.let { if (it.isFinite()) it else 0f }.coerceIn(0f, 1f)
                prefs[Keys.ONBOARDING_GUIDE_COMPLETED] = updated.onboardingGuideCompleted
            }
        }
        latestUpdated?.let { u ->
            runCatching {
                fastPrefs.edit()
                    .putString(KEY_FAST_UI_STYLE, u.uiStyle.storageKey)
                    .putString(KEY_FAST_FONT_FAMILY, u.appFontFamily.storageKey)
                    .putString(KEY_FAST_AOD_BG, u.aodBackgroundTheme.storageKey)
                    .putString(KEY_FAST_SPEED_METER, u.chargingSpeedMeterStyle.storageKey)
                    .putString(KEY_FAST_THEME_MODE, u.themeMode.storageKey)
                    .putString(KEY_FAST_ACCENT, u.accentSwatch.storageKey)
                    .putInt(KEY_FAST_CUSTOM_ACCENT_ARGB, u.customAccentArgb)
                    .apply()
            }
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) = updatePreferences { it.copy(themeMode = mode) }
    suspend fun setDynamicColor(enabled: Boolean) = updatePreferences { it.copy(dynamicColor = enabled) }
    suspend fun setUiStyle(style: AppUiStyle) = updatePreferences { it.copy(uiStyle = style) }
    suspend fun setAppFontFamily(font: AppFontFamily) = updatePreferences { it.copy(appFontFamily = font) }
    suspend fun setAodBackgroundTheme(theme: AodBackgroundTheme) = updatePreferences { it.copy(aodBackgroundTheme = theme) }
    suspend fun setChargingSpeedMeterStyle(style: ChargingSpeedMeterStyle) = updatePreferences { it.copy(chargingSpeedMeterStyle = style) }
    suspend fun setAutoLaunchAodOnPlugIn(enabled: Boolean) = updatePreferences { it.copy(autoLaunchAodOnPlugIn = enabled) }
    suspend fun setDefaultStartupTab(tabRoute: String) = updatePreferences { it.copy(defaultStartupTab = tabRoute) }
    suspend fun setSnapCleanRetentionHours(hours: Int) = updatePreferences { it.copy(snapCleanRetentionHours = hours) }
    suspend fun setGaugeStyle(style: GaugeStyle) = updatePreferences { it.copy(gaugeStyle = style) }
    suspend fun setFloatingPillStyle(style: FloatingPillStyle) = updatePreferences { it.copy(floatingPillStyle = style) }
    suspend fun setClockNumberStyle(style: ClockNumberStyle) = updatePreferences { it.copy(clockNumberStyle = style) }
    suspend fun setAccentSwatch(swatch: AccentSwatch) = updatePreferences { it.copy(accentSwatch = swatch) }
    suspend fun setCustomAccentArgb(argb: Int) = updatePreferences {
        it.copy(accentSwatch = AccentSwatch.CUSTOM, customAccentArgb = argb)
    }
    suspend fun setOnboardingGuideCompleted(completed: Boolean) = updatePreferences {
        it.copy(onboardingGuideCompleted = completed)
    }

    companion object {
        private const val FAST_STYLE_PREFS_NAME = "akit_ui_style_prefs"
        private const val KEY_FAST_UI_STYLE = "app_ui_style"
        private const val KEY_FAST_FONT_FAMILY = "app_font_family"
        private const val KEY_FAST_AOD_BG = "aod_background_theme"
        private const val KEY_FAST_SPEED_METER = "charging_speed_meter_style"
        private const val KEY_FAST_THEME_MODE = "theme_mode"
        private const val KEY_FAST_ACCENT = "accent_swatch"
        private const val KEY_FAST_CUSTOM_ACCENT_ARGB = "custom_accent_argb"
    }
}
