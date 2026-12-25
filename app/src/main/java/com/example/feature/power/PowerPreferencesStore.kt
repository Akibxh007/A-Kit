package com.example.feature.power

import android.content.Context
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
import com.example.core.AtomicFileStore
import com.example.core.CrashLoopBreaker
import com.example.core.safeFinite
import com.example.core.safeGet
import com.example.core.safeGetOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.io.File

private val Context.powerSuiteDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "akit_power_suite_prefs",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class PowerPreferencesStore(private val context: Context) {

    private object Keys {
        val TEMP_UNIT = stringPreferencesKey("temp_unit")
        val DUAL_CELL = booleanPreferencesKey("dual_cell")
        val DUAL_CELL_USER_OVERRIDDEN = booleanPreferencesKey("dual_cell_user_overridden")
        val DESIGN_CAPACITY_MAH = intPreferencesKey("design_capacity_mah")
        val HUD_ENABLED = booleanPreferencesKey("hud_enabled")
        val HUD_OPACITY = floatPreferencesKey("hud_opacity")
        val HUD_ACCENT = stringPreferencesKey("hud_accent")
        val AOD_STYLE = stringPreferencesKey("aod_style")
        val AOD_ACCENT = stringPreferencesKey("aod_accent")
        val HIGH_ALARM_ENABLED = booleanPreferencesKey("high_alarm_enabled")
        val HIGH_ALARM_THRESHOLD = intPreferencesKey("high_alarm_threshold")
        val LOW_ALARM_ENABLED = booleanPreferencesKey("low_alarm_enabled")
        val LOW_ALARM_THRESHOLD = intPreferencesKey("low_alarm_threshold")
        val OVERHEAT_ALARM_ENABLED = booleanPreferencesKey("overheat_alarm_enabled")
        val OVERHEAT_ALARM_THRESHOLD = intPreferencesKey("overheat_alarm_threshold")
        val ALARM_SOUND_ENABLED = booleanPreferencesKey("alarm_sound_enabled")
        val CHARGING_SUMMARY_NOTIF_ENABLED = booleanPreferencesKey("charging_summary_notif_enabled")
        val SESSION_HISTORY_RAW = stringPreferencesKey("session_history_raw")
        val BRACKET_STATS_RAW = stringPreferencesKey("bracket_stats_raw")
    }

    private fun decodeSettings(p: Preferences): PowerSettings {
        val rawOpacity = p.safeGet(Keys.HUD_OPACITY, 0.88f).takeIf { it.isFinite() } ?: 0.88f
        val userOverridden = p.safeGet(Keys.DUAL_CELL_USER_OVERRIDDEN, false)
        return PowerSettings(
            tempUnit = TempUnit.fromKey(p.safeGetOrNull(Keys.TEMP_UNIT)),
            dualCellMode = if (userOverridden) p.safeGet(Keys.DUAL_CELL, false) else false,
            dualCellUserOverridden = userOverridden,
            designCapacityMah = p.safeGet(Keys.DESIGN_CAPACITY_MAH, detectHardwareDesignCapacity(context))
                .coerceIn(1000, 20000),
            hudEnabled = p.safeGet(Keys.HUD_ENABLED, false),
            hudOpacity = rawOpacity.coerceIn(0.4f, 1.0f),
            hudAccent = PowerAccentPreset.fromKey(p.safeGetOrNull(Keys.HUD_ACCENT)),
            aodStyle = AodVisualStyle.fromKey(p.safeGetOrNull(Keys.AOD_STYLE)),
            aodAccent = PowerAccentPreset.fromKey(p.safeGetOrNull(Keys.AOD_ACCENT)),
            highChargeAlarmEnabled = p.safeGet(Keys.HIGH_ALARM_ENABLED, false),
            highChargeThreshold = p.safeGet(Keys.HIGH_ALARM_THRESHOLD, 85).coerceIn(60, 100),
            lowBatteryAlarmEnabled = p.safeGet(Keys.LOW_ALARM_ENABLED, false),
            lowBatteryThreshold = p.safeGet(Keys.LOW_ALARM_THRESHOLD, 20).coerceIn(5, 45),
            overheatAlarmEnabled = p.safeGet(Keys.OVERHEAT_ALARM_ENABLED, false),
            overheatThresholdC = p.safeGet(Keys.OVERHEAT_ALARM_THRESHOLD, 42).coerceIn(35, 52),
            alarmSoundEnabled = p.safeGet(Keys.ALARM_SOUND_ENABLED, true),
            chargingSummaryNotificationEnabled = p.safeGet(Keys.CHARGING_SUMMARY_NOTIF_ENABLED, true),
        )
    }

    val settingsFlow: Flow<PowerSettings> = context.powerSuiteDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { p -> runCatching { decodeSettings(p) }.getOrDefault(PowerSettings()) }
        .catch { emit(PowerSettings()) }
        .flowOn(Dispatchers.IO)

    val sessionHistoryFlow: Flow<List<ChargingSessionRecord>> = context.powerSuiteDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { p -> runCatching { decodeSessions(p.safeGet(Keys.SESSION_HISTORY_RAW, "")) }.getOrDefault(emptyList()) }
        .catch { emit(emptyList()) }
        .flowOn(Dispatchers.IO)

    val bracketStatsFlow: Flow<List<LevelBracketStat>> = context.powerSuiteDataStore.data
        .catch { emit(emptyPreferences()) }
        .map { p -> runCatching { decodeBrackets(p.safeGet(Keys.BRACKET_STATS_RAW, "")) }.getOrDefault(defaultBracketStats()) }
        .catch { emit(defaultBracketStats()) }
        .flowOn(Dispatchers.IO)

    private fun telemetryHistoryFile(): File =
        File(context.applicationContext.filesDir, CrashLoopBreaker.TELEMETRY_HISTORY_FILE_NAME)

    /**
     * Loads persisted ring-buffer telemetry samples exclusively on [Dispatchers.IO].
     * If the file exceeds 150 KB or throws any parsing exception, deletes ONLY the corrupted
     * history file and returns an empty list cleanly without crashing.
     */
    suspend fun loadTelemetryHistorySafely(): List<TelemetrySample> = withContext(Dispatchers.IO) {
        val file = telemetryHistoryFile()
        runCatching {
            if (!file.exists() || !file.isFile) return@withContext emptyList()
            if (file.length() > CrashLoopBreaker.CORRUPT_FILE_MAX_BYTES) {
                runCatching { file.delete() }
                return@withContext emptyList()
            }
            val raw = AtomicFileStore.readTextSafely(
                target = file,
                maxBytes = CrashLoopBreaker.CORRUPT_FILE_MAX_BYTES,
                deleteIfCorrupt = true,
            ) ?: return@withContext emptyList()

            val parsed = decodeTelemetrySamples(raw)
            if (parsed.isEmpty() && raw.isNotBlank()) {
                runCatching { file.delete() }
            }
            parsed
        }.getOrElse {
            runCatching { file.delete() }
            emptyList()
        }
    }

    /**
     * Atomically saves a strictly capped ring-buffer of telemetry samples (max 250 samples AND
     * <= 64 KB on disk) via sibling `.tmp` + fsync + rename on [Dispatchers.IO].
     */
    suspend fun saveTelemetryHistoryAtomically(samples: List<TelemetrySample>) = withContext(Dispatchers.IO) {
        runCatching {
            val cleaned = sanitizeTelemetrySamples(samples, maxSamples = MAX_RING_BUFFER_SAMPLES)
            val encoded = encodeTelemetrySamplesWithinByteCap(cleaned, CrashLoopBreaker.MAX_HISTORY_FILE_BYTES.toInt())
            AtomicFileStore.writeTextAtomically(telemetryHistoryFile(), encoded)
        }
    }

    suspend fun clearTelemetryHistory() = withContext(Dispatchers.IO) {
        runCatching {
            val f = telemetryHistoryFile()
            if (f.exists()) f.delete()
            val tmp = File(f.parentFile, "${f.name}.tmp")
            if (tmp.exists()) tmp.delete()
        }
    }

    suspend fun updateSettings(transform: (PowerSettings) -> PowerSettings) {
        runCatching {
            context.powerSuiteDataStore.edit { p ->
                val current = runCatching { decodeSettings(p) }.getOrDefault(PowerSettings())
                val updated = transform(current)
                p[Keys.TEMP_UNIT] = updated.tempUnit.key
                p[Keys.DUAL_CELL] = updated.dualCellMode
                p[Keys.DUAL_CELL_USER_OVERRIDDEN] = updated.dualCellUserOverridden
                p[Keys.DESIGN_CAPACITY_MAH] = updated.designCapacityMah.coerceIn(1000, 20000)
                p[Keys.HUD_ENABLED] = updated.hudEnabled
                p[Keys.HUD_OPACITY] = updated.hudOpacity.takeIf { it.isFinite() }?.coerceIn(0.4f, 1.0f) ?: 0.88f
                p[Keys.HUD_ACCENT] = updated.hudAccent.key
                p[Keys.AOD_STYLE] = updated.aodStyle.key
                p[Keys.AOD_ACCENT] = updated.aodAccent.key
                p[Keys.HIGH_ALARM_ENABLED] = updated.highChargeAlarmEnabled
                p[Keys.HIGH_ALARM_THRESHOLD] = updated.highChargeThreshold.coerceIn(60, 100)
                p[Keys.LOW_ALARM_ENABLED] = updated.lowBatteryAlarmEnabled
                p[Keys.LOW_ALARM_THRESHOLD] = updated.lowBatteryThreshold.coerceIn(5, 45)
                p[Keys.OVERHEAT_ALARM_ENABLED] = updated.overheatAlarmEnabled
                p[Keys.OVERHEAT_ALARM_THRESHOLD] = updated.overheatThresholdC.coerceIn(35, 52)
                p[Keys.ALARM_SOUND_ENABLED] = updated.alarmSoundEnabled
                p[Keys.CHARGING_SUMMARY_NOTIF_ENABLED] = updated.chargingSummaryNotificationEnabled
            }
        }
    }

    suspend fun saveSession(record: ChargingSessionRecord) {
        runCatching {
            context.powerSuiteDataStore.edit { p ->
                val existing = decodeSessions(p.safeGet(Keys.SESSION_HISTORY_RAW, ""))
                val merged = (listOf(record) + existing).take(15)
                p[Keys.SESSION_HISTORY_RAW] = encodeSessions(merged)
            }
        }
    }

    suspend fun clearSessions() {
        runCatching {
            context.powerSuiteDataStore.edit { p ->
                p.remove(Keys.SESSION_HISTORY_RAW)
                p.remove(Keys.BRACKET_STATS_RAW)
            }
        }
    }

    suspend fun saveBracketStats(stats: List<LevelBracketStat>) {
        runCatching {
            context.powerSuiteDataStore.edit { p ->
                p[Keys.BRACKET_STATS_RAW] = encodeBrackets(stats)
            }
        }
    }

    private fun encodeSessions(list: List<ChargingSessionRecord>): String =
        list.take(MAX_SESSIONS).joinToString("\n") { s ->
            listOf(
                s.id.replace("|", "_").replace("\n", ""),
                s.startedAtMs.coerceAtLeast(0L),
                s.endedAtMs.coerceAtLeast(0L),
                s.startPercent.coerceIn(0, 100),
                s.endPercent.coerceIn(0, 100),
                s.peakWatts.safeFinite(0f).coerceIn(0f, 300f),
                s.avgWatts.safeFinite(0f).coerceIn(0f, 300f),
                s.maxTempCelsius.safeFinite(25f).coerceIn(-20f, 95f),
                s.isDualCell,
            ).joinToString("|")
        }

    private fun decodeSessions(raw: String): List<ChargingSessionRecord> {
        if (raw.isBlank() || raw.length > MAX_RAW_PAYLOAD_CHARS) return emptyList()
        return raw.lineSequence().take(MAX_SESSIONS).mapNotNull { line ->
            val parts = line.split("|")
            if (parts.size < 9) return@mapNotNull null
            runCatching {
                ChargingSessionRecord(
                    id = parts[0],
                    startedAtMs = parts[1].toLong().coerceAtLeast(0L),
                    endedAtMs = parts[2].toLong().coerceAtLeast(0L),
                    startPercent = parts[3].toInt().coerceIn(0, 100),
                    endPercent = parts[4].toInt().coerceIn(0, 100),
                    peakWatts = parts[5].toFloat().safeFinite(0f).coerceIn(0f, 300f),
                    avgWatts = parts[6].toFloat().safeFinite(0f).coerceIn(0f, 300f),
                    maxTempCelsius = parts[7].toFloat().safeFinite(25f).coerceIn(-20f, 95f),
                    isDualCell = parts[8].toBoolean(),
                )
            }.getOrNull()
        }.toList()
    }

    private fun encodeBrackets(stats: List<LevelBracketStat>): String =
        stats.take(16).joinToString("\n") { b ->
            listOf(
                b.id.replace("|", "_"),
                b.avgWatts.safeFinite(0f).coerceIn(0f, 300f),
                b.peakWatts.safeFinite(0f).coerceIn(0f, 300f),
                b.sampleCount.coerceAtLeast(0),
            ).joinToString("|")
        }

    private fun decodeBrackets(raw: String): List<LevelBracketStat> {
        val defaults = defaultBracketStats()
        if (raw.isBlank() || raw.length > MAX_RAW_PAYLOAD_CHARS) return defaults
        val parsed = raw.lineSequence().take(16).mapNotNull { line ->
            val p = line.split("|")
            if (p.size < 4) return@mapNotNull null
            runCatching {
                val avg = p[1].toFloat().safeFinite(0f).coerceIn(0f, 300f)
                val peak = p[2].toFloat().safeFinite(0f).coerceIn(0f, 300f)
                val count = p[3].toInt().coerceAtLeast(0)
                p[0] to Triple(avg, peak, count)
            }.getOrNull()
        }.toMap()
        return defaults.map { base ->
            val saved = parsed[base.id]
            if (saved != null) {
                base.copy(avgWatts = saved.first, peakWatts = saved.second, sampleCount = saved.third)
            } else {
                base
            }
        }
    }

    private fun encodeTelemetrySamplesWithinByteCap(
        samples: List<TelemetrySample>,
        maxBytes: Int,
    ): String {
        if (samples.isEmpty()) return ""
        val trimmed = samples.takeLast(MAX_RING_BUFFER_SAMPLES)
        val lines = ArrayList<String>(trimmed.size)
        var totalBytes = 0
        // Iterate from newest to oldest so oldest samples are trimmed first if approaching 64 KB
        for (i in trimmed.lastIndex downTo 0) {
            val s = trimmed[i]
            val line = listOf(
                s.timestampMs.coerceAtLeast(0L),
                s.watts.safeFinite(0f).coerceIn(0f, 300f),
                s.tempCelsius.safeFinite(25f).coerceIn(-30f, 95f),
                s.levelPercent.coerceIn(0, 100),
                s.currentMa.coerceIn(-50_000, 50_000),
                s.voltageMv.coerceIn(0, 20_000),
                s.healthPercent.coerceIn(0, 100),
                s.estimatedCapacityMah.coerceIn(0, 30_000),
            ).joinToString(",")
            val lineBytes = line.length + 1
            if (totalBytes + lineBytes > maxBytes) break
            lines.add(line)
            totalBytes += lineBytes
        }
        lines.reverse()
        return lines.joinToString("\n")
    }

    private fun decodeTelemetrySamples(raw: String): List<TelemetrySample> {
        if (raw.isBlank() || raw.length > MAX_RAW_PAYLOAD_CHARS) return emptyList()
        val parsed = raw.lineSequence()
            .filter { it.isNotBlank() }
            .mapNotNull { line ->
                val p = line.split(",")
                if (p.size < 8) return@mapNotNull null
                runCatching {
                    val sample = TelemetrySample(
                        timestampMs = p[0].toLong(),
                        watts = p[1].toFloat(),
                        tempCelsius = p[2].toFloat(),
                        levelPercent = p[3].toInt(),
                        currentMa = p[4].toInt(),
                        voltageMv = p[5].toInt(),
                        healthPercent = p[6].toInt(),
                        estimatedCapacityMah = p[7].toInt(),
                    )
                    if (sample.isPhysicallyValid()) sample else null
                }.getOrNull()
            }
            .toList()
        return sanitizeTelemetrySamples(parsed, maxSamples = MAX_RING_BUFFER_SAMPLES)
    }

    private val MAX_SESSIONS get() = 15
    private val MAX_RING_BUFFER_SAMPLES get() = 250
    private val MAX_RAW_PAYLOAD_CHARS get() = 65_536

    companion object {
        @Suppress("PrivateApi")
        fun detectHardwareDesignCapacity(context: Context): Int {
            BatteryHealthEstimator.readHardwareDesignCapacityFromSysfs()?.let { return it }
            return runCatching {
                val powerProfileClass = Class.forName("com.android.internal.os.PowerProfile")
                val instance = powerProfileClass
                    .getConstructor(Context::class.java)
                    .newInstance(context.applicationContext)
                val capacity = powerProfileClass
                    .getMethod("getBatteryCapacity")
                    .invoke(instance) as? Double
                val rounded = capacity?.toInt() ?: 0
                if (rounded in 1500..15000) rounded else 5000
            }.getOrDefault(5000)
        }
    }
}
