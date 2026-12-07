package com.example.feature.power

import android.content.Context
import android.content.SharedPreferences
import android.os.BatteryManager
import android.os.SystemClock
import androidx.compose.runtime.Immutable
import com.example.core.safeFinite
import com.example.core.safeGetFloat
import com.example.core.safeGetInt
import com.example.core.safeGetLong
import com.example.core.safeGetString
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

enum class BatteryHealthSource(
    val shortLabel: String,
    val badgeLabel: String,
    val detailDescription: String,
) {
    HARDWARE_SYSFS(
        shortLabel = "Hardware Sensor",
        badgeLabel = "HARDWARE SENSOR",
        detailDescription = "Read directly from the kernel battery fuel-gauge charge_full register.",
    ),
    HARDWARE_CHARGE_COUNTER(
        shortLabel = "Hardware Counter",
        badgeLabel = "HARDWARE COUNTER",
        detailDescription = "Normalized from Android's hardware coulomb counter (CHARGE_COUNTER ÷ charge %).",
    ),
    COULOMB_CALIBRATED(
        shortLabel = "Calibrated",
        badgeLabel = "COULOMB CALIBRATED",
        detailDescription = "Measured by integrating real charging current (ΔmAh ÷ Δ%) across charging sessions.",
    ),
    BASELINE_PENDING_CALIBRATION(
        shortLabel = "Calibrating on next charge",
        badgeLabel = "CALIBRATING ON NEXT CHARGE",
        detailDescription = "Baseline estimate using your rated design capacity. Plug in for ≥10% charge gain to auto-calibrate.",
    );

    companion object {
        fun fromName(name: String?): BatteryHealthSource =
            entries.firstOrNull { it.name == name } ?: BASELINE_PENDING_CALIBRATION
    }
}

@Immutable
data class BatteryHealthSnapshot(
    val estimatedFullCapacityMah: Int = 5000,
    val designCapacityMah: Int = 5000,
    val healthPercent: Int = 100,
    val source: BatteryHealthSource = BatteryHealthSource.BASELINE_PENDING_CALIBRATION,
    val calibrationSessionCount: Int = 0,
    val activeCalibrationDeltaPct: Int = 0,
    val activeCalibrationDeltaMah: Int = 0,
    val isActivelyCalibrating: Boolean = false,
    val lastCalibratedAtMs: Long = 0L,
) {
    val isMeasured: Boolean
        get() = source != BatteryHealthSource.BASELINE_PENDING_CALIBRATION
}

/**
 * Computes true Battery State of Health (SoH %) and Full Charge Capacity (mAh)
 * completely decoupled from current charge percentage (EXTRA_LEVEL).
 *
 * Prioritized pipeline:
 * 1. Kernel sysfs `charge_full` (validated within 50%–105% of design capacity).
 * 2. Hardware `BATTERY_PROPERTY_CHARGE_COUNTER` normalized by current charge fraction
 *    (`chargeCounter_mAh / (level / 100.0)`), EMA-stabilized and validated within 50%–105%.
 * 3. Universal Coulomb-Integration Calibration (`ΔmAh / (Δ% / 100.0)`) persisted in
 *    SharedPreferences for devices where hardware full-capacity registers are unavailable or 0.
 * 4. Baseline estimate from design capacity (PowerProfile / user selector) with clear
 *    "Calibrating on next charge" state until the first charging calibration finishes.
 */
class BatteryHealthEstimator(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    // Persisted values loaded into memory with ClassCastException safety
    private var persistedDesignCapacityMah: Int = prefs.safeGetInt(KEY_DESIGN_CAPACITY_MAH, 0)
    private var persistedCalibratedFullMah: Double =
        prefs.safeGetFloat(KEY_CALIBRATED_FULL_MAH, 0f).toDouble().safeFinite(0.0)
    private var persistedHardwareFullMah: Double =
        prefs.safeGetFloat(KEY_HARDWARE_FULL_MAH, 0f).toDouble().safeFinite(0.0)
    private var persistedHardwareSource: BatteryHealthSource? =
        prefs.safeGetString(KEY_HARDWARE_SOURCE, null)?.let { BatteryHealthSource.fromName(it) }
            ?.takeIf { it == BatteryHealthSource.HARDWARE_SYSFS || it == BatteryHealthSource.HARDWARE_CHARGE_COUNTER }
    private var calibrationSessions: Int = prefs.safeGetInt(KEY_CALIBRATION_SESSIONS, 0).coerceAtLeast(0)
    private var lastCalibratedAtMs: Long = prefs.safeGetLong(KEY_LAST_CALIBRATED_AT_MS, 0L).coerceAtLeast(0L)

    // Cached sysfs probe so we don't hit disk every second
    private var lastSysfsProbeElapsedMs: Long = -SYSFS_PROBE_INTERVAL_MS
    private var cachedSysfsChargeFullMah: Double? = null
    private var cachedSysfsDesignMah: Double? = null

    // Live charging coulomb-integration state (uses monotonic elapsedRealtime)
    private var chargingSessionActive: Boolean = false
    private var sessionInitialPercent: Int = -1
    private var anchorPercent: Int = -1
    private var lastObservedChargingPercent: Int = -1
    private var accumulatedMah: Double = 0.0
    private var lastIntegrationElapsedMs: Long = 0L
    private var lastCommittedDeltaPct: Int = 0

    // Throttle SharedPreferences writes for hardware EMA
    private var lastHardwarePersistMs: Long = 0L

    fun syncDesignCapacity(designCapacityMah: Int) {
        val safeDesign = designCapacityMah.coerceIn(1000, 20000)
        if (persistedDesignCapacityMah != safeDesign) {
            persistedDesignCapacityMah = safeDesign
            prefs.edit().putInt(KEY_DESIGN_CAPACITY_MAH, safeDesign).apply()
            // Force a fresh sysfs check on next reading
            lastSysfsProbeElapsedMs = -SYSFS_PROBE_INTERVAL_MS
        }
    }

    fun getPersistedDesignCapacityOrNull(): Int? =
        persistedDesignCapacityMah.takeIf { it in 1500..15000 }

    fun evaluate(
        batteryManager: BatteryManager?,
        osLevelPercent: Int,
        osHealthCode: Int,
        isCharging: Boolean,
        calibratedAbsMaFloat: Float,
        effectiveDualCell: Boolean,
        designCapacityMah: Int,
        nowWallMs: Long = System.currentTimeMillis(),
        nowElapsedMs: Long = SystemClock.elapsedRealtime(),
    ): BatteryHealthSnapshot {
        val safeDesignMah = designCapacityMah.coerceIn(1000, 20000)
        if (persistedDesignCapacityMah != safeDesignMah) {
            persistedDesignCapacityMah = safeDesignMah
            prefs.edit().putInt(KEY_DESIGN_CAPACITY_MAH, safeDesignMah).apply()
        }

        val minValidMah = safeDesignMah * MIN_VALID_RATIO
        val maxValidMah = safeDesignMah * MAX_VALID_RATIO

        // Always update universal coulomb-integration calibration during charging sessions
        updateCoulombIntegrationCalibration(
            osLevelPercent = osLevelPercent,
            isCharging = isCharging,
            calibratedAbsMaFloat = calibratedAbsMaFloat,
            safeDesignMah = safeDesignMah,
            minValidMah = minValidMah,
            maxValidMah = maxValidMah,
            nowWallMs = nowWallMs,
            nowElapsedMs = nowElapsedMs,
        )

        // 1a. Primary: Kernel sysfs charge_full
        val sysfsFullMah = readValidatedSysfsChargeFullMah(
            safeDesignMah = safeDesignMah,
            effectiveDualCell = effectiveDualCell,
            minValidMah = minValidMah,
            maxValidMah = maxValidMah,
            nowElapsedMs = nowElapsedMs,
        )
        if (sysfsFullMah != null) {
            persistedHardwareFullMah = sysfsFullMah
            persistedHardwareSource = BatteryHealthSource.HARDWARE_SYSFS
            persistHardwareEstimateIfNeeded(sysfsFullMah, BatteryHealthSource.HARDWARE_SYSFS, nowWallMs)
            return buildSnapshot(
                estimatedFullMah = sysfsFullMah.roundToInt(),
                designMah = safeDesignMah,
                source = BatteryHealthSource.HARDWARE_SYSFS,
            )
        }

        // 1b. Primary: Hardware BATTERY_PROPERTY_CHARGE_COUNTER normalized by current level %
        val counterFullMah = readValidatedChargeCounterFullMah(
            batteryManager = batteryManager,
            osLevelPercent = osLevelPercent,
            effectiveDualCell = effectiveDualCell,
            safeDesignMah = safeDesignMah,
            minValidMah = minValidMah,
            maxValidMah = maxValidMah,
        )
        if (counterFullMah != null) {
            val stabilizedMah = stabilizeHardwareCounterEstimate(
                freshMah = counterFullMah,
                minValidMah = minValidMah,
                maxValidMah = maxValidMah,
            )
            persistedHardwareFullMah = stabilizedMah
            persistedHardwareSource = BatteryHealthSource.HARDWARE_CHARGE_COUNTER
            persistHardwareEstimateIfNeeded(
                stabilizedMah,
                BatteryHealthSource.HARDWARE_CHARGE_COUNTER,
                nowWallMs,
            )
            return buildSnapshot(
                estimatedFullMah = stabilizedMah.roundToInt(),
                designMah = safeDesignMah,
                source = BatteryHealthSource.HARDWARE_CHARGE_COUNTER,
            )
        }

        // 1c. If charge counter temporarily skipped (e.g. battery < 10%) but we already have a
        // valid persisted hardware reading within bounds for this design capacity, retain it steadily
        val savedHwSource = persistedHardwareSource
        if (savedHwSource != null && persistedHardwareFullMah in minValidMah..maxValidMah) {
            return buildSnapshot(
                estimatedFullMah = persistedHardwareFullMah.roundToInt(),
                designMah = safeDesignMah,
                source = savedHwSource,
            )
        }

        // 2. Universal Coulomb-Integration Calibration (persisted in SharedPreferences)
        if (persistedCalibratedFullMah in minValidMah..maxValidMah) {
            return buildSnapshot(
                estimatedFullMah = persistedCalibratedFullMah.roundToInt(),
                designMah = safeDesignMah,
                source = BatteryHealthSource.COULOMB_CALIBRATED,
            )
        }

        // 3. Initial baseline estimate when device lacks hardware registers & hasn't calibrated yet
        val baselineFactor = when (osHealthCode) {
            BatteryManager.BATTERY_HEALTH_DEAD -> 0.72
            BatteryManager.BATTERY_HEALTH_OVERHEAT,
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> 0.92
            else -> 1.00
        }
        val baselineMah = (safeDesignMah * baselineFactor).roundToInt()
        return buildSnapshot(
            estimatedFullMah = baselineMah,
            designMah = safeDesignMah,
            source = BatteryHealthSource.BASELINE_PENDING_CALIBRATION,
        )
    }

    private fun readValidatedSysfsChargeFullMah(
        safeDesignMah: Int,
        effectiveDualCell: Boolean,
        minValidMah: Double,
        maxValidMah: Double,
        nowElapsedMs: Long,
    ): Double? {
        if (nowElapsedMs - lastSysfsProbeElapsedMs >= SYSFS_PROBE_INTERVAL_MS) {
            lastSysfsProbeElapsedMs = nowElapsedMs
            cachedSysfsChargeFullMah = readFirstValidSysfsMah(SYSFS_CHARGE_FULL_PATHS)
            cachedSysfsDesignMah = readFirstValidSysfsMah(SYSFS_CHARGE_FULL_DESIGN_PATHS)
        }

        val rawFull = cachedSysfsChargeFullMah ?: return null
        val rawDesign = cachedSysfsDesignMah

        // If kernel exposes both charge_full and charge_full_design, use their exact ratio
        // mapped onto safeDesignMah (avoids 1S/2S scaling ambiguity completely).
        if (rawDesign != null && rawDesign >= 500.0) {
            val ratio = rawFull / rawDesign
            if (ratio in MIN_VALID_RATIO..MAX_VALID_RATIO) {
                return safeDesignMah * ratio
            }
        }

        val adjustedFull = if (effectiveDualCell && rawFull < safeDesignMah * 0.62) {
            rawFull * 2.0
        } else {
            rawFull
        }

        return adjustedFull.takeIf { it in minValidMah..maxValidMah }
    }

    private fun readValidatedChargeCounterFullMah(
        batteryManager: BatteryManager?,
        osLevelPercent: Int,
        effectiveDualCell: Boolean,
        safeDesignMah: Int,
        minValidMah: Double,
        maxValidMah: Double,
    ): Double? {
        if (batteryManager == null) return null
        // Require at least 10% charge (or 5% if no previous hardware estimate exists)
        // so integer percentage quantization doesn't distort capacity estimates.
        val minRequiredLevel = if (persistedHardwareFullMah in minValidMah..maxValidMah) 10 else 5
        if (osLevelPercent !in minRequiredLevel..100) return null

        val rawCounter = runCatching {
            batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        }.getOrNull() ?: return null

        if (rawCounter == Int.MIN_VALUE || rawCounter <= 0) return null

        // Standard Android API returns µAh; guard against rare OEM kernels reporting mAh directly.
        val remainingMah = when {
            rawCounter >= 50_000 -> rawCounter / 1000.0
            rawCounter in 100..25_000 -> rawCounter.toDouble()
            else -> return null
        }

        // Normalize remaining charge by current battery percentage to obtain Full Charge Capacity
        val levelFraction = osLevelPercent / 100.0
        if (levelFraction <= 0.0) return null
        var estimatedFullMah = (remainingMah / levelFraction).safeFinite(0.0)

        // Dual-cell (2S) packs sometimes report a single cell's capacity (~50% of pack rating)
        if (effectiveDualCell && estimatedFullMah < safeDesignMah * 0.62) {
            estimatedFullMah *= 2.0
        }

        return estimatedFullMah.takeIf { it.isFinite() && it in minValidMah..maxValidMah }
    }

    private fun stabilizeHardwareCounterEstimate(
        freshMah: Double,
        minValidMah: Double,
        maxValidMah: Double,
    ): Double {
        val safeFresh = freshMah.safeFinite(minValidMah)
        val previous = persistedHardwareFullMah
        if (!previous.isFinite() || previous <= 0.0 || previous !in minValidMah..maxValidMah) {
            return safeFresh
        }
        // Smooth gently so ±1% integer OS level rounding never causes SoH to jump
        // as charge moves from 20% -> 59% -> 83%.
        val deltaRatio = (abs(safeFresh - previous) / previous).safeFinite(0.0)
        val alpha = if (deltaRatio > 0.06) 0.05 else 0.12
        return ((previous * (1.0 - alpha)) + (safeFresh * alpha)).safeFinite(safeFresh)
    }

    private fun updateCoulombIntegrationCalibration(
        osLevelPercent: Int,
        isCharging: Boolean,
        calibratedAbsMaFloat: Float,
        safeDesignMah: Int,
        minValidMah: Double,
        maxValidMah: Double,
        nowWallMs: Long,
        nowElapsedMs: Long,
    ) {
        if (isCharging && osLevelPercent in 1..100) {
            if (!chargingSessionActive) {
                chargingSessionActive = true
                sessionInitialPercent = osLevelPercent
                anchorPercent = osLevelPercent
                lastObservedChargingPercent = osLevelPercent
                accumulatedMah = 0.0
                lastIntegrationElapsedMs = nowElapsedMs
                lastCommittedDeltaPct = 0
                return
            }

            val dtMs = (nowElapsedMs - lastIntegrationElapsedMs).coerceIn(0L, MAX_INTEGRATION_STEP_MS)
            lastIntegrationElapsedMs = nowElapsedMs

            // Re-anchor cleanly on the very first +1% OS tick after plugging in so we eliminate
            // the unknown initial fractional charge offset (e.g. plugged in at 41.8% vs 41.1%).
            if (anchorPercent == sessionInitialPercent && osLevelPercent == sessionInitialPercent + 1) {
                anchorPercent = osLevelPercent
                accumulatedMah = 0.0
                lastObservedChargingPercent = osLevelPercent
                lastCommittedDeltaPct = 0
                return
            }

            if (calibratedAbsMaFloat >= MIN_VALID_CHARGING_MA && dtMs > 0L) {
                val stepMah = calibratedAbsMaFloat.toDouble() * (dtMs.toDouble() / 3_600_000.0)
                accumulatedMah += stepMah
            }

            if (osLevelPercent > lastObservedChargingPercent) {
                lastObservedChargingPercent = osLevelPercent
            }

            val deltaPct = osLevelPercent - anchorPercent
            val gainedEnoughForCheckpoint =
                deltaPct >= MIN_LIVE_CALIBRATION_DELTA_PCT &&
                    (deltaPct - lastCommittedDeltaPct) >= CALIBRATION_CHECKPOINT_STEP_PCT

            if (gainedEnoughForCheckpoint && accumulatedMah >= safeDesignMah * 0.04) {
                val estimatedFullMah = accumulatedMah / (deltaPct / 100.0)
                if (estimatedFullMah in minValidMah..maxValidMah) {
                    commitCoulombCalibration(
                        measuredFullMah = estimatedFullMah,
                        minValidMah = minValidMah,
                        maxValidMah = maxValidMah,
                        incrementSessionCount = lastCommittedDeltaPct == 0,
                        nowWallMs = nowWallMs,
                    )
                    lastCommittedDeltaPct = deltaPct
                }
            }
        } else if (chargingSessionActive) {
            // Finalize session calibration on unplug if we gained >= 5% and haven't committed yet
            val deltaPct = lastObservedChargingPercent - anchorPercent
            if (deltaPct >= MIN_UNPLUG_CALIBRATION_DELTA_PCT &&
                deltaPct > lastCommittedDeltaPct &&
                accumulatedMah >= safeDesignMah * 0.03
            ) {
                val estimatedFullMah = accumulatedMah / (deltaPct / 100.0)
                if (estimatedFullMah in minValidMah..maxValidMah) {
                    commitCoulombCalibration(
                        measuredFullMah = estimatedFullMah,
                        minValidMah = minValidMah,
                        maxValidMah = maxValidMah,
                        incrementSessionCount = lastCommittedDeltaPct == 0,
                        nowWallMs = nowWallMs,
                    )
                }
            }
            resetChargingCalibrationState()
        }
    }

    private fun commitCoulombCalibration(
        measuredFullMah: Double,
        minValidMah: Double,
        maxValidMah: Double,
        incrementSessionCount: Boolean,
        nowWallMs: Long,
    ) {
        val safeMeasured = measuredFullMah.safeFinite(0.0)
        if (safeMeasured !in minValidMah..maxValidMah) return
        val blended = if (persistedCalibratedFullMah in minValidMah..maxValidMah) {
            ((persistedCalibratedFullMah * 0.65) + (safeMeasured * 0.35)).safeFinite(safeMeasured)
        } else {
            safeMeasured
        }
        val safeFloat = blended.toFloat().safeFinite(0f)
        if (safeFloat <= 0f) return
        persistedCalibratedFullMah = blended
        if (incrementSessionCount) {
            calibrationSessions += 1
        }
        lastCalibratedAtMs = nowWallMs
        runCatching {
            prefs.edit()
                .putFloat(KEY_CALIBRATED_FULL_MAH, safeFloat)
                .putInt(KEY_CALIBRATION_SESSIONS, calibrationSessions)
                .putLong(KEY_LAST_CALIBRATED_AT_MS, nowWallMs)
                .apply()
        }
    }

    private fun persistHardwareEstimateIfNeeded(
        fullMah: Double,
        source: BatteryHealthSource,
        nowWallMs: Long,
    ) {
        val safeFloat = fullMah.safeFinite(0.0).toFloat().safeFinite(0f)
        if (safeFloat <= 0f) return
        if (nowWallMs - lastHardwarePersistMs < HARDWARE_PERSIST_INTERVAL_MS && lastCalibratedAtMs > 0L) {
            return
        }
        lastHardwarePersistMs = nowWallMs
        lastCalibratedAtMs = nowWallMs
        runCatching {
            prefs.edit()
                .putFloat(KEY_HARDWARE_FULL_MAH, safeFloat)
                .putString(KEY_HARDWARE_SOURCE, source.name)
                .putLong(KEY_LAST_CALIBRATED_AT_MS, nowWallMs)
                .apply()
        }
    }

    private fun resetChargingCalibrationState() {
        chargingSessionActive = false
        sessionInitialPercent = -1
        anchorPercent = -1
        lastObservedChargingPercent = -1
        accumulatedMah = 0.0
        lastIntegrationElapsedMs = 0L
        lastCommittedDeltaPct = 0
    }

    private fun buildSnapshot(
        estimatedFullMah: Int,
        designMah: Int,
        source: BatteryHealthSource,
    ): BatteryHealthSnapshot {
        val safeDesign = designMah.coerceAtLeast(1000)
        val clampedEstMah = estimatedFullMah.coerceAtLeast(500)
        val healthPct = ((clampedEstMah.toDouble() / safeDesign.toDouble()) * 100.0)
            .safeFinite(100.0)
            .roundToInt()
            .coerceIn(40, 100)
        val activeDeltaPct = if (chargingSessionActive && anchorPercent >= 0) {
            (lastObservedChargingPercent - anchorPercent).coerceAtLeast(0)
        } else {
            0
        }
        return BatteryHealthSnapshot(
            estimatedFullCapacityMah = clampedEstMah,
            designCapacityMah = safeDesign,
            healthPercent = healthPct,
            source = source,
            calibrationSessionCount = calibrationSessions,
            activeCalibrationDeltaPct = activeDeltaPct,
            activeCalibrationDeltaMah = if (chargingSessionActive) accumulatedMah.safeFinite(0.0).roundToInt() else 0,
            isActivelyCalibrating = chargingSessionActive && source == BatteryHealthSource.BASELINE_PENDING_CALIBRATION,
            lastCalibratedAtMs = lastCalibratedAtMs,
        )
    }

    companion object {
        private const val PREFS_NAME = "akit_battery_health_prefs"
        private const val KEY_DESIGN_CAPACITY_MAH = "design_capacity_mah"
        private const val KEY_CALIBRATED_FULL_MAH = "calibrated_full_capacity_mah"
        private const val KEY_HARDWARE_FULL_MAH = "hardware_full_capacity_mah"
        private const val KEY_HARDWARE_SOURCE = "hardware_health_source"
        private const val KEY_CALIBRATION_SESSIONS = "calibration_session_count"
        private const val KEY_LAST_CALIBRATED_AT_MS = "last_calibrated_at_ms"

        private const val MIN_VALID_RATIO = 0.50
        private const val MAX_VALID_RATIO = 1.05

        private const val SYSFS_PROBE_INTERVAL_MS = 60_000L
        private const val HARDWARE_PERSIST_INTERVAL_MS = 30_000L
        private const val MAX_INTEGRATION_STEP_MS = 30_000L
        private const val MIN_VALID_CHARGING_MA = 40f
        private const val MIN_LIVE_CALIBRATION_DELTA_PCT = 10
        private const val MIN_UNPLUG_CALIBRATION_DELTA_PCT = 5
        private const val CALIBRATION_CHECKPOINT_STEP_PCT = 5

        private val SYSFS_CHARGE_FULL_PATHS = listOf(
            "/sys/class/power_supply/battery/charge_full",
            "/sys/class/power_supply/bms/charge_full",
            "/sys/class/power_supply/maxfg/charge_full",
            "/sys/class/power_supply/battery/batt_full_capacity",
        )

        private val SYSFS_CHARGE_FULL_DESIGN_PATHS = listOf(
            "/sys/class/power_supply/battery/charge_full_design",
            "/sys/class/power_supply/bms/charge_full_design",
            "/sys/class/power_supply/maxfg/charge_full_design",
        )

        fun readHardwareDesignCapacityFromSysfs(): Int? {
            val mah = readFirstValidSysfsMah(SYSFS_CHARGE_FULL_DESIGN_PATHS)?.roundToInt() ?: return null
            return mah.takeIf { it in 1500..15000 }
        }

        private fun readFirstValidSysfsMah(paths: List<String>): Double? {
            for (path in paths) {
                val file = File(path)
                if (!file.exists() || !file.canRead()) continue
                val parsed = runCatching {
                    file.readText().trim().toLongOrNull()
                }.getOrNull() ?: continue
                if (parsed <= 0L) continue
                val normalizedMah = when {
                    parsed >= 50_000L -> parsed / 1000.0 // µAh -> mAh
                    parsed in 500L..25_000L -> parsed.toDouble() // already mAh
                    else -> null
                }
                if (normalizedMah != null) return normalizedMah
            }
            return null
        }
    }
}
