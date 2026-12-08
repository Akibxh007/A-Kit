package com.example.feature.deskclock

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.safeGet
import com.example.core.safeGetBoolean
import com.example.core.safeGetOrNull
import com.example.core.safeGetString
import com.example.data.AppFontFamily
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

private val Context.deskClockDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "akit_desk_clock_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class DeskClockRepository(private val context: Context) {

    private object Keys {
        val CLOCK_STYLE = stringPreferencesKey("clock_style")
        val THEME = stringPreferencesKey("theme")
        val CLOCK_FONT = stringPreferencesKey("clock_font")
        val USE_24_HOUR = booleanPreferencesKey("use_24_hour")
        val SHOW_LEADING_ZERO = booleanPreferencesKey("show_leading_zero")
        val DATE_FORMAT = stringPreferencesKey("date_format")
        val FLIP_ANIM = booleanPreferencesKey("flip_anim")
        val FLIP_AXIS_LINE = booleanPreferencesKey("flip_axis_line")
        val SHOW_SECONDS = booleanPreferencesKey("show_seconds")
        val SHOW_WEEKDAY = booleanPreferencesKey("show_weekday")
        val SHOW_DATE = booleanPreferencesKey("show_date")
        val SHOW_BATTERY_POWER = booleanPreferencesKey("show_battery_power")
        val SHOW_UPCOMING_ALARM = booleanPreferencesKey("show_upcoming_alarm")
        val SHOW_CUSTOM_TAG = booleanPreferencesKey("show_custom_tag")
        val CUSTOM_TAG_TEXT = stringPreferencesKey("custom_tag_text")
        val SLEEP_TIMER = stringPreferencesKey("sleep_timer")
        val MECHANICAL_FLIP_SOUND = booleanPreferencesKey("mechanical_flip_sound")
        val AMOLED_BURN_IN_SHIFT = booleanPreferencesKey("amoled_burn_in_shift")
        val WIDGET_DARK_STYLE = booleanPreferencesKey("widget_dark_style")
        val WORLD_CITIES = stringPreferencesKey("world_cities")
    }

    private fun decode(p: Preferences): DeskClockPreferences {
        val rawCities = p.safeGetOrNull(Keys.WORLD_CITIES)
        val parsedCities = if (rawCities.isNullOrBlank()) {
            WorldCityCatalog.DEFAULT_CITY_ZONES
        } else {
            rawCities.split("|")
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .take(18)
                .ifEmpty { WorldCityCatalog.DEFAULT_CITY_ZONES }
        }
        return DeskClockPreferences(
            clockStyle = DeskClockStyle.fromKey(p.safeGetOrNull(Keys.CLOCK_STYLE)),
            theme = DeskClockTheme.fromKey(p.safeGetOrNull(Keys.THEME)),
            clockFont = AppFontFamily.fromKey(p.safeGetOrNull(Keys.CLOCK_FONT)),
            use24HourFormat = p.safeGet(Keys.USE_24_HOUR, false),
            showLeadingZero = p.safeGet(Keys.SHOW_LEADING_ZERO, true),
            dateFormat = DeskClockDateFormat.fromKey(p.safeGetOrNull(Keys.DATE_FORMAT)),
            flipAnimationEnabled = p.safeGet(Keys.FLIP_ANIM, true),
            showFlipAxisLine = p.safeGet(Keys.FLIP_AXIS_LINE, true),
            showSeconds = p.safeGet(Keys.SHOW_SECONDS, true),
            showWeekday = p.safeGet(Keys.SHOW_WEEKDAY, true),
            showDate = p.safeGet(Keys.SHOW_DATE, true),
            showBatteryAndPower = p.safeGet(Keys.SHOW_BATTERY_POWER, true),
            showUpcomingAlarm = p.safeGet(Keys.SHOW_UPCOMING_ALARM, true),
            showCustomTag = p.safeGet(Keys.SHOW_CUSTOM_TAG, true),
            customTagText = p.safeGet(Keys.CUSTOM_TAG_TEXT, "Stay Focused").take(42),
            sleepTimer = DeskClockSleepTimer.fromKey(p.safeGetOrNull(Keys.SLEEP_TIMER)),
            mechanicalFlipSound = p.safeGet(Keys.MECHANICAL_FLIP_SOUND, false),
            amoledBurnInShift = p.safeGet(Keys.AMOLED_BURN_IN_SHIFT, true),
            widgetDarkStyle = p.safeGet(Keys.WIDGET_DARK_STYLE, true),
            worldCityZoneIds = parsedCities,
        )
    }

    val preferencesFlow: Flow<DeskClockPreferences> = context.deskClockDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { p -> runCatching { decode(p) }.getOrDefault(DeskClockPreferences()) }
        .catch { emit(DeskClockPreferences()) }

    suspend fun update(transform: (DeskClockPreferences) -> DeskClockPreferences) {
        var latest = DeskClockPreferences()
        runCatching {
            context.deskClockDataStore.edit { p ->
                val current = runCatching { decode(p) }.getOrDefault(DeskClockPreferences())
                val updated = transform(current)
                latest = updated
                p[Keys.CLOCK_STYLE] = updated.clockStyle.key
                p[Keys.THEME] = updated.theme.key
                p[Keys.CLOCK_FONT] = updated.clockFont.storageKey
                p[Keys.USE_24_HOUR] = updated.use24HourFormat
                p[Keys.SHOW_LEADING_ZERO] = updated.showLeadingZero
                p[Keys.DATE_FORMAT] = updated.dateFormat.key
                p[Keys.FLIP_ANIM] = updated.flipAnimationEnabled
                p[Keys.FLIP_AXIS_LINE] = updated.showFlipAxisLine
                p[Keys.SHOW_SECONDS] = updated.showSeconds
                p[Keys.SHOW_WEEKDAY] = updated.showWeekday
                p[Keys.SHOW_DATE] = updated.showDate
                p[Keys.SHOW_BATTERY_POWER] = updated.showBatteryAndPower
                p[Keys.SHOW_UPCOMING_ALARM] = updated.showUpcomingAlarm
                p[Keys.SHOW_CUSTOM_TAG] = updated.showCustomTag
                p[Keys.CUSTOM_TAG_TEXT] = updated.customTagText.take(42)
                p[Keys.SLEEP_TIMER] = updated.sleepTimer.key
                p[Keys.MECHANICAL_FLIP_SOUND] = updated.mechanicalFlipSound
                p[Keys.AMOLED_BURN_IN_SHIFT] = updated.amoledBurnInShift
                p[Keys.WIDGET_DARK_STYLE] = updated.widgetDarkStyle
                p[Keys.WORLD_CITIES] = updated.worldCityZoneIds.take(18).joinToString("|")
            }
            mirrorForWidgets(context.applicationContext, latest)
            refreshAllDeskClockWidgets(context.applicationContext)
        }
    }

    companion object {
        private const val WIDGET_MIRROR_PREFS = "akit_desk_clock_widget_mirror"
        private const val KEY_MIRROR_DARK = "widget_dark"
        private const val KEY_MIRROR_24H = "use_24h"
        private const val KEY_MIRROR_AXIS = "flip_axis"
        private const val KEY_MIRROR_CITIES = "world_cities"

        fun mirrorForWidgets(context: Context, prefs: DeskClockPreferences) {
            runCatching {
                context.getSharedPreferences(WIDGET_MIRROR_PREFS, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_MIRROR_DARK, prefs.widgetDarkStyle)
                    .putBoolean(KEY_MIRROR_24H, prefs.use24HourFormat)
                    .putBoolean(KEY_MIRROR_AXIS, prefs.showFlipAxisLine)
                    .putString(KEY_MIRROR_CITIES, prefs.worldCityZoneIds.take(6).joinToString("|"))
                    .apply()
            }
        }

        fun readWidgetDarkStyle(context: Context): Boolean =
            context.applicationContext
                .getSharedPreferences(WIDGET_MIRROR_PREFS, Context.MODE_PRIVATE)
                .safeGetBoolean(KEY_MIRROR_DARK, true)

        fun readWidgetUse24Hour(context: Context): Boolean =
            context.applicationContext
                .getSharedPreferences(WIDGET_MIRROR_PREFS, Context.MODE_PRIVATE)
                .safeGetBoolean(KEY_MIRROR_24H, false)

        fun readWidgetCities(context: Context): List<String> {
            val raw = context.applicationContext
                .getSharedPreferences(WIDGET_MIRROR_PREFS, Context.MODE_PRIVATE)
                .safeGetString(KEY_MIRROR_CITIES, null)
            return if (raw.isNullOrBlank()) {
                WorldCityCatalog.DEFAULT_CITY_ZONES.take(3)
            } else {
                raw.split("|").map { it.trim() }.filter { it.isNotBlank() }.take(3)
                    .ifEmpty { WorldCityCatalog.DEFAULT_CITY_ZONES.take(3) }
            }
        }

        fun refreshAllDeskClockWidgets(context: Context) {
            runCatching {
                val app = context.applicationContext
                val manager = AppWidgetManager.getInstance(app) ?: return
                val providers = listOf(
                    "com.example.feature.deskclock.widgets.TransparentTypoClockWidgetProvider",
                    "com.example.feature.deskclock.widgets.FlipClockWidgetProvider",
                    "com.example.feature.deskclock.widgets.MinimalClockWidgetProvider",
                    "com.example.feature.deskclock.widgets.WorldClockWidgetProvider",
                )
                providers.forEach { className ->
                    runCatching {
                        val cls = Class.forName(className)
                        val cn = ComponentName(app, cls)
                        val ids = manager.getAppWidgetIds(cn)
                        if (ids != null && ids.isNotEmpty()) {
                            val intent = Intent(app, cls).apply {
                                action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
                                putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
                            }
                            app.sendBroadcast(intent)
                        }
                    }
                }
            }
        }
    }
}
