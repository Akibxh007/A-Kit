package com.example.data

import android.content.Context
import android.net.Uri
import com.example.BuildConfig
import com.example.R
import com.example.core.LocaleManagerHelper
import com.example.feature.deskclock.DeskClockDateFormat
import com.example.feature.deskclock.DeskClockPreferences
import com.example.feature.deskclock.DeskClockRepository
import com.example.feature.deskclock.DeskClockSleepTimer
import com.example.feature.deskclock.DeskClockStyle
import com.example.feature.deskclock.DeskClockTheme
import com.example.feature.deskclock.WorldCityCatalog
import com.example.feature.deskclock.widgets.TransparentTypoClockWidgetProvider
import com.example.feature.drop.DropServerService
import com.example.feature.drop.p2p.P2pTransferService
import com.example.feature.power.AodVisualStyle
import com.example.feature.power.PowerAccentPreset
import com.example.feature.power.PowerMonitorService
import com.example.feature.power.PowerPreferencesStore
import com.example.feature.power.PowerSettings
import com.example.feature.power.PowerTelemetryEngine
import com.example.feature.power.TempUnit
import com.example.feature.snapclean.SnapCleanNotifications
import com.example.feature.snapclean.SnapCleanRepository
import com.example.feature.snapclean.SnapCleanSettings
import com.example.feature.snapclean.SnapCleanSweepWorker
import com.example.feature.snapclean.SnapCleanWatcherService
import com.example.feature.update.UpdateCheckWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Offline-first JSON Backup & Restore manager for all A-Kit user preferences.
 * Uses Android's built-in `org.json` APIs (zero extra dependencies) and SAF document URIs.
 */
object SettingsBackupManager {

    const val SCHEMA_VERSION = 1
    private const val APP_IDENTIFIER = "A-Kit"
    private const val MAX_BACKUP_BYTES = 512 * 1024 // 512 KB safety cap

    sealed interface ImportResult {
        data class Success(val restoredLanguageTag: String?) : ImportResult
        data class Error(val messageRes: Int) : ImportResult
    }

    fun defaultBackupFilename(now: Date = Date()): String {
        val dateStamp = SimpleDateFormat("yyyyMMdd", Locale.US).format(now)
        return "a-kit-backup-$dateStamp.json"
    }

    suspend fun writeBackupToUri(
        context: Context,
        uri: Uri,
        themeRepo: ThemePreferencesRepository,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val json = exportSettingsJson(context, themeRepo).getOrThrow()
            val resolver = context.applicationContext.contentResolver
            resolver.openOutputStream(uri, "wt")?.use { out ->
                OutputStreamWriter(out, Charsets.UTF_8).use { writer ->
                    writer.write(json)
                    writer.flush()
                }
            } ?: error("Unable to open output stream for backup URI")
        }
    }

    suspend fun readAndRestoreFromUri(
        context: Context,
        uri: Uri,
        themeRepo: ThemePreferencesRepository,
    ): ImportResult = withContext(Dispatchers.IO) {
        val jsonText = runCatching {
            val resolver = context.applicationContext.contentResolver
            resolver.openInputStream(uri)?.use { input ->
                val buffer = StringBuilder()
                BufferedReader(InputStreamReader(input, Charsets.UTF_8)).use { reader ->
                    val chunk = CharArray(4096)
                    var total = 0
                    while (true) {
                        val read = reader.read(chunk)
                        if (read <= 0) break
                        total += read
                        if (total > MAX_BACKUP_BYTES) {
                            return@withContext ImportResult.Error(R.string.backup_error_invalid_file)
                        }
                        buffer.append(chunk, 0, read)
                    }
                }
                buffer.toString()
            } ?: return@withContext ImportResult.Error(R.string.backup_error_read_failed)
        }.getOrElse {
            return@withContext ImportResult.Error(R.string.backup_error_read_failed)
        }

        importSettingsJson(context, jsonText, themeRepo)
    }

    suspend fun exportSettingsJson(
        context: Context,
        themeRepo: ThemePreferencesRepository,
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val appCtx = context.applicationContext
            val appPrefs = themeRepo.preferencesFlow.first()
            val powerStore = PowerPreferencesStore(appCtx)
            val powerSettings = powerStore.settingsFlow.first()
            val snapRepo = SnapCleanRepository(appCtx)
            val snapSettings = snapRepo.getSettingsOnce()
            val clockRepo = DeskClockRepository(appCtx)
            val clockPrefs = clockRepo.preferencesFlow.first()
            val languageTag = LocaleManagerHelper.getCurrentLanguageTag(appCtx)

            val isoFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }

            val root = JSONObject().apply {
                put("schemaVersion", SCHEMA_VERSION)
                put("app", APP_IDENTIFIER)
                put("appVersion", BuildConfig.VERSION_NAME)
                put("exportedAt", isoFormat.format(Date()))
                put("settings", encodeAllSettings(appPrefs, languageTag, powerSettings, snapSettings, clockPrefs))
            }
            root.toString(2)
        }
    }

    suspend fun importSettingsJson(
        context: Context,
        jsonText: String,
        themeRepo: ThemePreferencesRepository,
    ): ImportResult = withContext(Dispatchers.IO) {
        val root = runCatching { JSONObject(jsonText.trim()) }.getOrElse {
            return@withContext ImportResult.Error(R.string.backup_error_invalid_json)
        }

        val version = root.optInt("schemaVersion", -1)
        if (version != SCHEMA_VERSION) {
            return@withContext ImportResult.Error(R.string.backup_error_unsupported_version)
        }

        val appName = root.optString("app", "")
        if (appName.isNotEmpty() && !appName.equals(APP_IDENTIFIER, ignoreCase = true)) {
            return@withContext ImportResult.Error(R.string.backup_error_invalid_file)
        }

        val settingsObj = root.optJSONObject("settings")
            ?: return@withContext ImportResult.Error(R.string.backup_error_invalid_file)

        val appCtx = context.applicationContext
        val currentAppPrefs = runCatching { themeRepo.preferencesFlow.first() }.getOrDefault(AppPreferences())
        val powerStore = PowerPreferencesStore(appCtx)
        val currentPower = runCatching { powerStore.settingsFlow.first() }.getOrDefault(PowerSettings())
        val snapRepo = SnapCleanRepository(appCtx)
        val currentSnap = runCatching { snapRepo.getSettingsOnce() }.getOrDefault(SnapCleanSettings())
        val clockRepo = DeskClockRepository(appCtx)
        val currentClock = runCatching { clockRepo.preferencesFlow.first() }.getOrDefault(DeskClockPreferences())

        val restoredAppPrefs = decodeAppPreferences(settingsObj.optJSONObject("app"), currentAppPrefs)
        val restoredPower = decodePowerSettings(settingsObj.optJSONObject("power"), currentPower)
        val restoredSnap = decodeSnapCleanSettings(settingsObj.optJSONObject("snapclean"), currentSnap)
        val restoredClock = decodeDeskClockPreferences(settingsObj.optJSONObject("deskClock"), currentClock)
        val restoredLanguageTag = if (settingsObj.has("languageTag") && settingsObj.opt("languageTag") is String) {
            normalizeAllowedLanguageTag(settingsObj.optString("languageTag", ""))
        } else {
            null
        }

        val applyResult = runCatching {
            themeRepo.updatePreferences { restoredAppPrefs.copy(onboardingGuideCompleted = it.onboardingGuideCompleted) }
            powerStore.updateSettings { restoredPower }
            snapRepo.setAutoWatchEnabled(restoredSnap.autoWatchEnabled)
            snapRepo.setDefaultRetentionHours(restoredSnap.defaultRetentionHours)
            clockRepo.update { restoredClock }

            rehydrateAfterImport(appCtx, restoredAppPrefs, restoredSnap)
        }

        if (applyResult.isFailure) {
            return@withContext ImportResult.Error(R.string.backup_error_read_failed)
        }

        ImportResult.Success(restoredLanguageTag = restoredLanguageTag)
    }

    /**
     * Recreates all notification channels and restarts background watchers/workers immediately
     * after restoring a JSON backup (e.g. after Clear Data or on a fresh device).
     */
    suspend fun rehydrateAfterImport(
        context: Context,
        restoredAppPrefs: AppPreferences,
        restoredSnap: SnapCleanSettings,
    ) {
        val appCtx = context.applicationContext
        createNotificationChannels(appCtx)

        PowerTelemetryEngine.updateDesignPreferences(restoredAppPrefs)
        PowerTelemetryEngine.setAutoLaunchAodOnPlugIn(restoredAppPrefs.autoLaunchAodOnPlugIn, syncService = false)
        DeskClockRepository.refreshAllDeskClockWidgets(appCtx)
        TransparentTypoClockWidgetProvider.refreshAll(appCtx)

        if (restoredSnap.autoWatchEnabled) {
            runCatching { SnapCleanWatcherService.restart(appCtx) }
        } else {
            runCatching { SnapCleanWatcherService.stop(appCtx) }
        }
        runCatching { SnapCleanSweepWorker.reschedulePendingSweeps(appCtx) }
    }

    fun createNotificationChannels(context: Context) {
        val appCtx = context.applicationContext
        runCatching { PowerMonitorService.ensureChannelsStatic(appCtx) }
        runCatching { SnapCleanNotifications.ensureChannels(appCtx) }
        runCatching { UpdateCheckWorker.ensureChannel(appCtx) }
        runCatching { DropServerService.ensureChannel(appCtx) }
        runCatching { P2pTransferService.ensureChannel(appCtx) }
    }

    private fun encodeAllSettings(
        app: AppPreferences,
        languageTag: String,
        power: PowerSettings,
        snap: SnapCleanSettings,
        clock: DeskClockPreferences,
    ): JSONObject = JSONObject().apply {
        put("languageTag", languageTag)

        put("app", JSONObject().apply {
            put("themeMode", app.themeMode.storageKey)
            put("dynamicColor", app.dynamicColor)
            put("uiStyle", app.uiStyle.storageKey)
            put("appFontFamily", app.appFontFamily.storageKey)
            put("aodBackgroundTheme", app.aodBackgroundTheme.storageKey)
            put("chargingSpeedMeterStyle", app.chargingSpeedMeterStyle.storageKey)
            put("autoLaunchAodOnPlugIn", app.autoLaunchAodOnPlugIn)
            put("defaultStartupTab", app.defaultStartupTab)
            put("snapCleanRetentionHours", app.snapCleanRetentionHours)
            put("gaugeStyle", app.gaugeStyle.storageKey)
            put("floatingPillStyle", app.floatingPillStyle.storageKey)
            put("clockNumberStyle", app.clockNumberStyle.storageKey)
            put("batteryDetailsStyle", app.batteryDetailsStyle.storageKey)
            put("accentSwatch", app.accentSwatch.storageKey)
            put("customAccentArgb", app.customAccentArgb)
            put("speedometerBrightness", app.speedometerBrightness.toDouble())
            put("aodSelectedMetrics", JSONArray(app.aodSelectedMetrics.map { it.storageKey }))
            put("showWattsInsteadOfMa", app.showWattsInsteadOfMa)
            put("percentagePrimaryDisplay", app.percentagePrimaryDisplay)
            put("showMoreInfoButton", app.showMoreInfoButton)
            put("aodMediaVisibilityMode", app.aodMediaVisibilityMode.storageKey)
            put("showMediaControls", app.showMediaControls)
            put("showAodNotifications", app.showAodNotifications)
            put("showTorchButton", app.showTorchButton)
            put("showCameraButton", app.showCameraButton)
            put("powerSavingMode", app.powerSavingMode)
            put("dimScreenAfter", app.dimScreenAfter.storageKey)
            put("hideScreenAfter", app.hideScreenAfter.storageKey)
            put("hideOnScheduleEnabled", app.hideOnScheduleEnabled)
            put("hideScheduleFromMinutes", app.hideScheduleFromMinutes)
            put("hideScheduleUntilMinutes", app.hideScheduleUntilMinutes)
            put("doubleTapToExit", app.doubleTapToExit)
            put("oledBurnInProtection", app.oledBurnInProtection)
            put("dateFormatOption", app.dateFormatOption.storageKey)
            put("use24HourTime", app.use24HourTime)
            put("aodCustomBgDim", app.aodCustomBgDim.toDouble())
            put("aodCustomBgBlur", app.aodCustomBgBlur.toDouble())
        })

        put("power", JSONObject().apply {
            put("tempUnit", power.tempUnit.key)
            put("dualCellMode", power.dualCellMode)
            put("dualCellUserOverridden", power.dualCellUserOverridden)
            put("designCapacityMah", power.designCapacityMah)
            put("hudEnabled", power.hudEnabled)
            put("hudOpacity", power.hudOpacity.toDouble())
            put("hudAccent", power.hudAccent.key)
            put("aodStyle", power.aodStyle.key)
            put("aodAccent", power.aodAccent.key)
            put("highChargeAlarmEnabled", power.highChargeAlarmEnabled)
            put("highChargeThreshold", power.highChargeThreshold)
            put("lowBatteryAlarmEnabled", power.lowBatteryAlarmEnabled)
            put("lowBatteryThreshold", power.lowBatteryThreshold)
            put("overheatAlarmEnabled", power.overheatAlarmEnabled)
            put("overheatThresholdC", power.overheatThresholdC)
            put("alarmSoundEnabled", power.alarmSoundEnabled)
            put("chargingSummaryNotificationEnabled", power.chargingSummaryNotificationEnabled)
        })

        put("snapclean", JSONObject().apply {
            put("autoWatchEnabled", snap.autoWatchEnabled)
            put("defaultRetentionHours", snap.defaultRetentionHours)
        })

        put("deskClock", JSONObject().apply {
            put("clockStyle", clock.clockStyle.key)
            put("theme", clock.theme.key)
            put("clockFont", clock.clockFont.storageKey)
            put("use24HourFormat", clock.use24HourFormat)
            put("showLeadingZero", clock.showLeadingZero)
            put("dateFormat", clock.dateFormat.key)
            put("flipAnimationEnabled", clock.flipAnimationEnabled)
            put("showFlipAxisLine", clock.showFlipAxisLine)
            put("showSeconds", clock.showSeconds)
            put("showWeekday", clock.showWeekday)
            put("showDate", clock.showDate)
            put("showBatteryAndPower", clock.showBatteryAndPower)
            put("showUpcomingAlarm", clock.showUpcomingAlarm)
            put("showCustomTag", clock.showCustomTag)
            put("customTagText", clock.customTagText)
            put("sleepTimer", clock.sleepTimer.key)
            put("mechanicalFlipSound", clock.mechanicalFlipSound)
            put("amoledBurnInShift", clock.amoledBurnInShift)
            put("widgetDarkStyle", clock.widgetDarkStyle)
            put("worldCityZoneIds", JSONArray(clock.worldCityZoneIds))
        })
    }

    private fun decodeAppPreferences(obj: JSONObject?, fallback: AppPreferences): AppPreferences {
        if (obj == null) return fallback
        val allowedTabs = setOf("power", "clock", "design", "snapclean", "drop")
        val decodedMetrics = obj.optJSONArray("aodSelectedMetrics")?.let { arr ->
            val raw = (0 until arr.length()).mapNotNull { idx ->
                (arr.opt(idx) as? String)?.trim()
            }.joinToString(",")
            AodMetricSlot.decodeList(raw)
        } ?: fallback.aodSelectedMetrics

        val mediaMode = obj.safeString("aodMediaVisibilityMode")
            ?.let { AodMediaVisibilityMode.fromKey(it) }
            ?: fallback.aodMediaVisibilityMode

        return fallback.copy(
            themeMode = obj.safeString("themeMode")?.let { ThemeMode.fromKey(it) } ?: fallback.themeMode,
            dynamicColor = obj.safeBool("dynamicColor", fallback.dynamicColor),
            uiStyle = obj.safeString("uiStyle")?.let { AppUiStyle.fromKey(it) } ?: fallback.uiStyle,
            appFontFamily = obj.safeString("appFontFamily")?.let { AppFontFamily.fromKey(it) } ?: fallback.appFontFamily,
            aodBackgroundTheme = obj.safeString("aodBackgroundTheme")?.let { AodBackgroundTheme.fromKey(it) } ?: fallback.aodBackgroundTheme,
            chargingSpeedMeterStyle = obj.safeString("chargingSpeedMeterStyle")?.let { ChargingSpeedMeterStyle.fromKey(it) } ?: fallback.chargingSpeedMeterStyle,
            autoLaunchAodOnPlugIn = obj.safeBool("autoLaunchAodOnPlugIn", fallback.autoLaunchAodOnPlugIn),
            defaultStartupTab = obj.safeString("defaultStartupTab")?.takeIf { it in allowedTabs } ?: fallback.defaultStartupTab,
            snapCleanRetentionHours = obj.safeInt("snapCleanRetentionHours", fallback.snapCleanRetentionHours).coerceIn(1, 720),
            gaugeStyle = obj.safeString("gaugeStyle")?.let { GaugeStyle.fromKey(it) } ?: fallback.gaugeStyle,
            floatingPillStyle = obj.safeString("floatingPillStyle")?.let { FloatingPillStyle.fromKey(it) } ?: fallback.floatingPillStyle,
            clockNumberStyle = obj.safeString("clockNumberStyle")?.let { ClockNumberStyle.fromKey(it) } ?: fallback.clockNumberStyle,
            batteryDetailsStyle = obj.safeString("batteryDetailsStyle")?.let { BatteryDetailsCardStyle.fromKey(it) } ?: fallback.batteryDetailsStyle,
            accentSwatch = obj.safeString("accentSwatch")?.let { AccentSwatch.fromKey(it) } ?: fallback.accentSwatch,
            customAccentArgb = obj.safeInt("customAccentArgb", fallback.customAccentArgb),
            speedometerBrightness = obj.safeFloat("speedometerBrightness", fallback.speedometerBrightness).coerceIn(0.20f, 1.0f),
            aodSelectedMetrics = decodedMetrics,
            showWattsInsteadOfMa = obj.safeBool("showWattsInsteadOfMa", fallback.showWattsInsteadOfMa),
            percentagePrimaryDisplay = obj.safeBool("percentagePrimaryDisplay", fallback.percentagePrimaryDisplay),
            showMoreInfoButton = obj.safeBool("showMoreInfoButton", fallback.showMoreInfoButton),
            aodMediaVisibilityMode = mediaMode,
            showMediaControls = mediaMode != AodMediaVisibilityMode.HIDDEN,
            showAodNotifications = obj.safeBool("showAodNotifications", fallback.showAodNotifications),
            showTorchButton = obj.safeBool("showTorchButton", fallback.showTorchButton),
            showCameraButton = obj.safeBool("showCameraButton", fallback.showCameraButton),
            powerSavingMode = obj.safeBool("powerSavingMode", fallback.powerSavingMode),
            dimScreenAfter = obj.safeString("dimScreenAfter")?.let { AodDimTimeout.fromKey(it) } ?: fallback.dimScreenAfter,
            hideScreenAfter = obj.safeString("hideScreenAfter")?.let { AodHideTimeout.fromKey(it) } ?: fallback.hideScreenAfter,
            hideOnScheduleEnabled = obj.safeBool("hideOnScheduleEnabled", fallback.hideOnScheduleEnabled),
            hideScheduleFromMinutes = obj.safeInt("hideScheduleFromMinutes", fallback.hideScheduleFromMinutes).coerceIn(0, 1439),
            hideScheduleUntilMinutes = obj.safeInt("hideScheduleUntilMinutes", fallback.hideScheduleUntilMinutes).coerceIn(0, 1439),
            doubleTapToExit = obj.safeBool("doubleTapToExit", fallback.doubleTapToExit),
            oledBurnInProtection = obj.safeBool("oledBurnInProtection", fallback.oledBurnInProtection),
            dateFormatOption = obj.safeString("dateFormatOption")?.let { AodDateFormatOption.fromKey(it) } ?: fallback.dateFormatOption,
            use24HourTime = obj.safeBool("use24HourTime", fallback.use24HourTime),
            aodCustomBgDim = obj.safeFloat("aodCustomBgDim", fallback.aodCustomBgDim).coerceIn(0f, 0.90f),
            aodCustomBgBlur = obj.safeFloat("aodCustomBgBlur", fallback.aodCustomBgBlur).coerceIn(0f, 1f),
        )
    }

    private fun decodePowerSettings(obj: JSONObject?, fallback: PowerSettings): PowerSettings {
        if (obj == null) return fallback
        return fallback.copy(
            tempUnit = obj.safeString("tempUnit")?.let { TempUnit.fromKey(it) } ?: fallback.tempUnit,
            dualCellMode = obj.safeBool("dualCellMode", fallback.dualCellMode),
            dualCellUserOverridden = obj.safeBool("dualCellUserOverridden", fallback.dualCellUserOverridden),
            designCapacityMah = obj.safeInt("designCapacityMah", fallback.designCapacityMah).coerceIn(1000, 20000),
            hudEnabled = obj.safeBool("hudEnabled", fallback.hudEnabled),
            hudOpacity = obj.safeFloat("hudOpacity", fallback.hudOpacity).coerceIn(0.4f, 1.0f),
            hudAccent = obj.safeString("hudAccent")?.let { PowerAccentPreset.fromKey(it) } ?: fallback.hudAccent,
            aodStyle = obj.safeString("aodStyle")?.let { AodVisualStyle.fromKey(it) } ?: fallback.aodStyle,
            aodAccent = obj.safeString("aodAccent")?.let { PowerAccentPreset.fromKey(it) } ?: fallback.aodAccent,
            highChargeAlarmEnabled = obj.safeBool("highChargeAlarmEnabled", fallback.highChargeAlarmEnabled),
            highChargeThreshold = obj.safeInt("highChargeThreshold", fallback.highChargeThreshold).coerceIn(60, 100),
            lowBatteryAlarmEnabled = obj.safeBool("lowBatteryAlarmEnabled", fallback.lowBatteryAlarmEnabled),
            lowBatteryThreshold = obj.safeInt("lowBatteryThreshold", fallback.lowBatteryThreshold).coerceIn(5, 45),
            overheatAlarmEnabled = obj.safeBool("overheatAlarmEnabled", fallback.overheatAlarmEnabled),
            overheatThresholdC = obj.safeInt("overheatThresholdC", fallback.overheatThresholdC).coerceIn(35, 52),
            alarmSoundEnabled = obj.safeBool("alarmSoundEnabled", fallback.alarmSoundEnabled),
            chargingSummaryNotificationEnabled = obj.safeBool(
                "chargingSummaryNotificationEnabled",
                fallback.chargingSummaryNotificationEnabled,
            ),
        )
    }

    private fun decodeSnapCleanSettings(obj: JSONObject?, fallback: SnapCleanSettings): SnapCleanSettings {
        if (obj == null) return fallback
        return fallback.copy(
            autoWatchEnabled = obj.safeBool("autoWatchEnabled", fallback.autoWatchEnabled),
            defaultRetentionHours = obj.safeInt("defaultRetentionHours", fallback.defaultRetentionHours).coerceIn(1, 720),
        )
    }

    private fun decodeDeskClockPreferences(obj: JSONObject?, fallback: DeskClockPreferences): DeskClockPreferences {
        if (obj == null) return fallback
        val decodedCities = obj.optJSONArray("worldCityZoneIds")?.let { arr ->
            (0 until arr.length())
                .mapNotNull { idx -> (arr.opt(idx) as? String)?.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
                .take(18)
                .ifEmpty { WorldCityCatalog.DEFAULT_CITY_ZONES }
        } ?: fallback.worldCityZoneIds

        return fallback.copy(
            clockStyle = obj.safeString("clockStyle")?.let { DeskClockStyle.fromKey(it) } ?: fallback.clockStyle,
            theme = obj.safeString("theme")?.let { DeskClockTheme.fromKey(it) } ?: fallback.theme,
            clockFont = obj.safeString("clockFont")?.let { AppFontFamily.fromKey(it) } ?: fallback.clockFont,
            use24HourFormat = obj.safeBool("use24HourFormat", fallback.use24HourFormat),
            showLeadingZero = obj.safeBool("showLeadingZero", fallback.showLeadingZero),
            dateFormat = obj.safeString("dateFormat")?.let { DeskClockDateFormat.fromKey(it) } ?: fallback.dateFormat,
            flipAnimationEnabled = obj.safeBool("flipAnimationEnabled", fallback.flipAnimationEnabled),
            showFlipAxisLine = obj.safeBool("showFlipAxisLine", fallback.showFlipAxisLine),
            showSeconds = obj.safeBool("showSeconds", fallback.showSeconds),
            showWeekday = obj.safeBool("showWeekday", fallback.showWeekday),
            showDate = obj.safeBool("showDate", fallback.showDate),
            showBatteryAndPower = obj.safeBool("showBatteryAndPower", fallback.showBatteryAndPower),
            showUpcomingAlarm = obj.safeBool("showUpcomingAlarm", fallback.showUpcomingAlarm),
            showCustomTag = obj.safeBool("showCustomTag", fallback.showCustomTag),
            customTagText = (obj.safeString("customTagText") ?: fallback.customTagText).take(42),
            sleepTimer = obj.safeString("sleepTimer")?.let { DeskClockSleepTimer.fromKey(it) } ?: fallback.sleepTimer,
            mechanicalFlipSound = obj.safeBool("mechanicalFlipSound", fallback.mechanicalFlipSound),
            amoledBurnInShift = obj.safeBool("amoledBurnInShift", fallback.amoledBurnInShift),
            widgetDarkStyle = obj.safeBool("widgetDarkStyle", fallback.widgetDarkStyle),
            worldCityZoneIds = decodedCities,
        )
    }

    private fun normalizeAllowedLanguageTag(raw: String): String? {
        val allowed = LocaleManagerHelper.supportedLanguages.map { it.tag }.toSet()
        val trimmed = raw.trim()
        return when {
            trimmed in allowed -> trimmed
            trimmed.equals("id", ignoreCase = true) -> "in"
            trimmed.equals("zh", ignoreCase = true) -> "zh-CN"
            else -> null
        }
    }

    private fun JSONObject.safeString(key: String): String? {
        if (!has(key)) return null
        val value = opt(key)
        return value as? String
    }

    private fun JSONObject.safeBool(key: String, fallback: Boolean): Boolean {
        if (!has(key)) return fallback
        val value = opt(key)
        return if (value is Boolean) value else fallback
    }

    private fun JSONObject.safeInt(key: String, fallback: Int): Int {
        if (!has(key)) return fallback
        val value = opt(key)
        return when (value) {
            is Int -> value
            is Long -> value.toInt()
            is Double -> if (value.isFinite()) value.toInt() else fallback
            else -> fallback
        }
    }

    private fun JSONObject.safeFloat(key: String, fallback: Float): Float {
        if (!has(key)) return fallback
        val value = opt(key)
        return when (value) {
            is Double -> if (value.isFinite()) value.toFloat() else fallback
            is Float -> if (value.isFinite()) value else fallback
            is Int -> value.toFloat()
            is Long -> value.toFloat()
            else -> fallback
        }
    }
}
