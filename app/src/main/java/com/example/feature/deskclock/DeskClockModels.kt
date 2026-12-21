package com.example.feature.deskclock

import androidx.compose.runtime.Immutable
import com.example.data.AppFontFamily
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

enum class DeskClockStyle(
    val key: String,
    val label: String,
    val subtitle: String,
) {
    FLIP_CLOCK("flip_clock", "Flip Clock", "Mechanical split-flap 3D cards"),
    MINIMAL_DIGITAL("minimal_digital", "Minimal Digital", "Crisp typographic standby clock"),
    BOLD_STACKED("bold_stacked", "Bold Stacked", "Oversized stacked editorial digits"),
    ANALOG_CLASSIC("analog_classic", "Analog Classic", "Smooth sweeping horology dial");

    companion object {
        fun fromKey(key: String?): DeskClockStyle =
            entries.firstOrNull { it.key == key || it.name == key } ?: FLIP_CLOCK
    }
}

/**
 * 18 high-craft, 100% free & offline Desk Clock themes rendered purely via Jetpack Compose Canvas
 * (13 classic/scenic themes + 5 lifecycle-aware animated Live Themes).
 * Legacy theme keys from earlier builds safely migrate to their closest visual counterpart.
 */
enum class DeskClockTheme(
    val key: String,
    val label: String,
    val isLight: Boolean,
    val isScenic: Boolean,
    val isLive: Boolean = false,
) {
    AMOLED_PURE_BLACK("pure_amoled_black", "AMOLED Pure Black", false, false),
    CLASSIC_DARK_SLATE("classic_dark_slate", "Classic Dark Slate", false, false),
    WARM_CREAM_PAPER("warm_cream_paper", "Warm Cream Paper", true, false),
    CLEAN_MINIMAL_LIGHT("clean_minimal_light", "Clean Minimal Light", true, false),
    MOONLIT_FOREST("moonlit_forest", "Moonlit Forest", false, true),
    PURPLE_STARRY_CITY("purple_starry_city", "Purple Starry City", false, true),
    RED_PINE_DUSK("red_pine_dusk", "Red Pine Dusk", false, true),
    SNOWY_NIGHT_FOREST("snowy_night_forest", "Snowy Night Forest", false, true),
    MISTY_BLUE_MOUNTAINS("misty_blue_mountains", "Misty Blue Mountains", false, true),
    PEACH_SUNSET_BEACH("peach_sunset_beach", "Peach Sunset Beach", false, true),
    AURORA_NIGHT("aurora_night", "Aurora Night", false, true),
    RETRO_AMBER("retro_amber", "Retro Amber", false, false),
    MATCH_APP_ACCENT("match_app_accent", "Match App Accent", false, false),

    // 5 Offline Hardware-Accelerated Live Canvas Themes
    LIVE_AURORA_AMBIENT("live_aurora_ambient", "Aurora Ambient", false, true, true),
    LIVE_MIDNIGHT_FIREFLIES("live_midnight_fireflies", "Midnight Fireflies", false, true, true),
    LIVE_RAIN_ON_GLASS("live_rain_on_glass", "Rain on Glass", false, true, true),
    LIVE_CYBER_SYNTH_GRID("live_cyber_synth_grid", "Cyber Synth Grid", false, true, true),
    LIVE_BREATHING_SUNSET("live_breathing_sunset", "Breathing Sunset", false, true, true);

    companion object {
        val liveThemes: List<DeskClockTheme> by lazy { entries.filter { it.isLive } }
        val staticThemes: List<DeskClockTheme> by lazy { entries.filterNot { it.isLive } }

        fun fromKey(key: String?): DeskClockTheme {
            if (key.isNullOrBlank()) return CLASSIC_DARK_SLATE
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?.let { return it }
            return when (key.lowercase(Locale.US)) {
                "clean_light" -> CLEAN_MINIMAL_LIGHT
                "midnight_navy" -> SNOWY_NIGHT_FOREST
                "cyber_neon" -> PURPLE_STARRY_CITY
                "starry_night" -> PURPLE_STARRY_CITY
                "sunset_horizon" -> RED_PINE_DUSK
                "ocean_mist" -> MISTY_BLUE_MOUNTAINS
                "aurora_glow" -> AURORA_NIGHT
                "sakura_dusk" -> PEACH_SUNSET_BEACH
                else -> CLASSIC_DARK_SLATE
            }
        }
    }
}

/**
 * Date patterns intentionally exclude weekday tokens (`EEE` / `EEEE`) so weekday is never
 * duplicated when `showWeekday` and `showDate` are both enabled.
 */
enum class DeskClockDateFormat(
    val key: String,
    val label: String,
    val pattern: String,
) {
    ISO_SLASH("iso_slash", "2026/12/07", "yyyy/MM/dd"),
    MONTH_DAY_YEAR("month_day_year", "Dec 7, 2026", "MMM d, yyyy"),
    DAY_MONTH_YEAR("day_month_year", "07 Dec 2026", "dd MMM yyyy");

    fun format(dateTime: ZonedDateTime): String =
        runCatching { dateTime.format(DateTimeFormatter.ofPattern(pattern, Locale.US)) }
            .getOrDefault(dateTime.toLocalDate().toString())

    companion object {
        fun fromKey(key: String?): DeskClockDateFormat {
            if (key.isNullOrBlank()) return ISO_SLASH
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) || it.name.equals(key, ignoreCase = true) }
                ?.let { return it }
            return when (key.lowercase(Locale.US)) {
                "short_weekday" -> MONTH_DAY_YEAR
                else -> ISO_SLASH
            }
        }
    }
}

enum class DeskClockSleepTimer(
    val key: String,
    val label: String,
    val durationMinutes: Int,
) {
    OFF("off", "Off", 0),
    MIN_15("15m", "15m", 15),
    MIN_30("30m", "30m", 30),
    MIN_60("60m", "60m", 60),
    MIN_120("120m", "120m", 120);

    companion object {
        fun fromKey(key: String?): DeskClockSleepTimer =
            entries.firstOrNull { it.key == key || it.name == key } ?: OFF
    }
}

enum class DeskClockMode(
    val key: String,
    val label: String,
) {
    CLOCK("clock", "Flip Clock"),
    WORLD_CLOCK("world_clock", "World Clock"),
    FOCUS_TIMER("focus_timer", "Focus Timer"),
    STOPWATCH("stopwatch", "Stopwatch");
}

@Immutable
data class DeskClockPreferences(
    val clockStyle: DeskClockStyle = DeskClockStyle.FLIP_CLOCK,
    val theme: DeskClockTheme = DeskClockTheme.CLASSIC_DARK_SLATE,
    val clockFont: AppFontFamily = AppFontFamily.SPACE_GROTESK,
    val use24HourFormat: Boolean = false,
    val showLeadingZero: Boolean = true,
    val dateFormat: DeskClockDateFormat = DeskClockDateFormat.ISO_SLASH,
    val flipAnimationEnabled: Boolean = true,
    val showFlipAxisLine: Boolean = true,
    val showSeconds: Boolean = true,
    val showWeekday: Boolean = true,
    val showDate: Boolean = true,
    val showBatteryAndPower: Boolean = true,
    val showUpcomingAlarm: Boolean = true,
    val showCustomTag: Boolean = true,
    val customTagText: String = "Stay Focused",
    val sleepTimer: DeskClockSleepTimer = DeskClockSleepTimer.OFF,
    val mechanicalFlipSound: Boolean = false,
    val amoledBurnInShift: Boolean = true,
    val widgetDarkStyle: Boolean = true,
    val worldCityZoneIds: List<String> = WorldCityCatalog.DEFAULT_CITY_ZONES,
)

@Immutable
data class WorldCityInfo(
    val city: String,
    val country: String,
    val zoneId: String,
) {
    val searchKey: String = "${city.lowercase(Locale.US)} ${country.lowercase(Locale.US)} ${zoneId.lowercase(Locale.US)}"
}

/**
 * 100% offline global city & IANA time zone catalog powered by Android's built-in `java.time.ZoneId`.
 */
object WorldCityCatalog {

    val DEFAULT_CITY_ZONES: List<String> = listOf(
        "Asia/Dhaka",
        "Europe/London",
        "America/New_York",
        "Asia/Tokyo",
        "Asia/Dubai",
        "Asia/Singapore",
    )

    val ALL_CITIES: List<WorldCityInfo> = listOf(
        WorldCityInfo("Dhaka", "Bangladesh", "Asia/Dhaka"),
        WorldCityInfo("London", "United Kingdom", "Europe/London"),
        WorldCityInfo("New York", "United States", "America/New_York"),
        WorldCityInfo("Tokyo", "Japan", "Asia/Tokyo"),
        WorldCityInfo("Dubai", "UAE", "Asia/Dubai"),
        WorldCityInfo("Singapore", "Singapore", "Asia/Singapore"),
        WorldCityInfo("Los Angeles", "United States", "America/Los_Angeles"),
        WorldCityInfo("San Francisco", "United States", "America/Los_Angeles"),
        WorldCityInfo("Chicago", "United States", "America/Chicago"),
        WorldCityInfo("Denver", "United States", "America/Denver"),
        WorldCityInfo("Toronto", "Canada", "America/Toronto"),
        WorldCityInfo("Vancouver", "Canada", "America/Vancouver"),
        WorldCityInfo("Mexico City", "Mexico", "America/Mexico_City"),
        WorldCityInfo("Sao Paulo", "Brazil", "America/Sao_Paulo"),
        WorldCityInfo("Buenos Aires", "Argentina", "America/Argentina/Buenos_Aires"),
        WorldCityInfo("Bogota", "Colombia", "America/Bogota"),
        WorldCityInfo("Santiago", "Chile", "America/Santiago"),
        WorldCityInfo("Honolulu", "United States", "Pacific/Honolulu"),
        WorldCityInfo("Anchorage", "United States", "America/Anchorage"),
        WorldCityInfo("Paris", "France", "Europe/Paris"),
        WorldCityInfo("Berlin", "Germany", "Europe/Berlin"),
        WorldCityInfo("Madrid", "Spain", "Europe/Madrid"),
        WorldCityInfo("Rome", "Italy", "Europe/Rome"),
        WorldCityInfo("Amsterdam", "Netherlands", "Europe/Amsterdam"),
        WorldCityInfo("Zurich", "Switzerland", "Europe/Zurich"),
        WorldCityInfo("Stockholm", "Sweden", "Europe/Stockholm"),
        WorldCityInfo("Warsaw", "Poland", "Europe/Warsaw"),
        WorldCityInfo("Vienna", "Austria", "Europe/Vienna"),
        WorldCityInfo("Dublin", "Ireland", "Europe/Dublin"),
        WorldCityInfo("Lisbon", "Portugal", "Europe/Lisbon"),
        WorldCityInfo("Athens", "Greece", "Europe/Athens"),
        WorldCityInfo("Istanbul", "Turkey", "Europe/Istanbul"),
        WorldCityInfo("Helsinki", "Finland", "Europe/Helsinki"),
        WorldCityInfo("Moscow", "Russia", "Europe/Moscow"),
        WorldCityInfo("Cairo", "Egypt", "Africa/Cairo"),
        WorldCityInfo("Johannesburg", "South Africa", "Africa/Johannesburg"),
        WorldCityInfo("Lagos", "Nigeria", "Africa/Lagos"),
        WorldCityInfo("Nairobi", "Kenya", "Africa/Nairobi"),
        WorldCityInfo("Casablanca", "Morocco", "Africa/Casablanca"),
        WorldCityInfo("Riyadh", "Saudi Arabia", "Asia/Riyadh"),
        WorldCityInfo("Doha", "Qatar", "Asia/Qatar"),
        WorldCityInfo("Kuwait City", "Kuwait", "Asia/Kuwait"),
        WorldCityInfo("Tehran", "Iran", "Asia/Tehran"),
        WorldCityInfo("Karachi", "Pakistan", "Asia/Karachi"),
        WorldCityInfo("Mumbai", "India", "Asia/Kolkata"),
        WorldCityInfo("New Delhi", "India", "Asia/Kolkata"),
        WorldCityInfo("Bengaluru", "India", "Asia/Kolkata"),
        WorldCityInfo("Kathmandu", "Nepal", "Asia/Kathmandu"),
        WorldCityInfo("Colombo", "Sri Lanka", "Asia/Colombo"),
        WorldCityInfo("Yangon", "Myanmar", "Asia/Yangon"),
        WorldCityInfo("Bangkok", "Thailand", "Asia/Bangkok"),
        WorldCityInfo("Ho Chi Minh", "Vietnam", "Asia/Ho_Chi_Minh"),
        WorldCityInfo("Jakarta", "Indonesia", "Asia/Jakarta"),
        WorldCityInfo("Kuala Lumpur", "Malaysia", "Asia/Kuala_Lumpur"),
        WorldCityInfo("Hong Kong", "China", "Asia/Hong_Kong"),
        WorldCityInfo("Shanghai", "China", "Asia/Shanghai"),
        WorldCityInfo("Taipei", "Taiwan", "Asia/Taipei"),
        WorldCityInfo("Manila", "Philippines", "Asia/Manila"),
        WorldCityInfo("Seoul", "South Korea", "Asia/Seoul"),
        WorldCityInfo("Perth", "Australia", "Australia/Perth"),
        WorldCityInfo("Sydney", "Australia", "Australia/Sydney"),
        WorldCityInfo("Melbourne", "Australia", "Australia/Melbourne"),
        WorldCityInfo("Brisbane", "Australia", "Australia/Brisbane"),
        WorldCityInfo("Auckland", "New Zealand", "Pacific/Auckland"),
    )

    fun resolveCity(zoneId: String): WorldCityInfo {
        return ALL_CITIES.firstOrNull { it.zoneId == zoneId } ?: run {
            val cityPart = zoneId.substringAfterLast('/').replace('_', ' ').ifBlank { zoneId }
            val regionPart = zoneId.substringBefore('/', "UTC").replace('_', ' ')
            WorldCityInfo(city = cityPart, country = regionPart, zoneId = zoneId)
        }
    }

    fun search(query: String): List<WorldCityInfo> {
        val trimmed = query.trim().lowercase(Locale.US)
        if (trimmed.isBlank()) return ALL_CITIES
        return ALL_CITIES.filter { it.searchKey.contains(trimmed) }
    }

    fun formatRelativeOffset(targetZoneId: String, localNow: ZonedDateTime = ZonedDateTime.now()): String {
        val targetZone = runCatching { ZoneId.of(targetZoneId) }.getOrElse { ZoneId.systemDefault() }
        val targetNow = localNow.withZoneSameInstant(targetZone)

        val dayLabel = when {
            targetNow.toLocalDate().isAfter(localNow.toLocalDate()) -> "Tomorrow"
            targetNow.toLocalDate().isBefore(localNow.toLocalDate()) -> "Yesterday"
            else -> "Today"
        }

        val diffSeconds = targetNow.offset.totalSeconds - localNow.offset.totalSeconds
        if (diffSeconds == 0) return "$dayLabel, Same Time"

        val sign = if (diffSeconds > 0) "+" else "-"
        val absMinutes = abs(diffSeconds) / 60
        val hours = absMinutes / 60
        val mins = absMinutes % 60
        val offsetStr = when {
            mins == 0 -> "$sign${hours} HRS"
            hours == 0 -> "$sign${mins}M"
            else -> "$sign${hours}H ${mins}M"
        }
        return "$dayLabel, $offsetStr"
    }

    fun formatCityTime(
        targetZoneId: String,
        use24Hour: Boolean,
        localNow: ZonedDateTime = ZonedDateTime.now(),
    ): Pair<String, String> {
        val targetZone = runCatching { ZoneId.of(targetZoneId) }.getOrElse { ZoneId.systemDefault() }
        val targetNow = localNow.withZoneSameInstant(targetZone)
        return if (use24Hour) {
            targetNow.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US)) to ""
        } else {
            val timePart = targetNow.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))
            val amPm = targetNow.format(DateTimeFormatter.ofPattern("a", Locale.US)).uppercase(Locale.US)
            timePart to amPm
        }
    }
}
