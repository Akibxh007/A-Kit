package com.example.feature.power.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.SystemClock
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.feature.power.PowerTelemetryEngine
import com.example.feature.power.TempUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Lightweight, 100% offline snapshot used to render all 9 Power & Battery AppWidgets.
 * Always falls back to the sticky ACTION_BATTERY_CHANGED intent and BatteryManager properties
 * so widgets render real hardware values even when the main process just woke up cold.
 */
internal data class PowerWidgetSnapshot(
    val levelPercent: Int,
    val isCharging: Boolean,
    val statusLabel: String,
    val pluggedLabel: String,
    val tempCelsius: Float,
    val tempUnit: TempUnit,
    val voltageMv: Int,
    val signedCurrentMa: Int,
    val watts: Float,
    val healthPercent: Int,
    val healthLabel: String,
    val estimatedCapacityMah: Int,
    val estimateShort: String,
    val estimateLong: String,
) {
    val tempFormatted: String
        get() = if (tempUnit == TempUnit.FAHRENHEIT) {
            val f = (tempCelsius * 9f / 5f) + 32f
            String.format(Locale.US, "%.1f°F", f)
        } else {
            String.format(Locale.US, "%.1f°C", tempCelsius)
        }

    val voltageFormatted: String
        get() = String.format(Locale.US, "%.2f V", voltageMv / 1000f)

    val currentFormatted: String
        get() = if (signedCurrentMa >= 0) "+${signedCurrentMa} mA" else "${signedCurrentMa} mA"

    val wattsFormatted: String
        get() = String.format(Locale.US, "%.1f W", watts)

    val levelFormatted: String
        get() = "$levelPercent%"

    val healthFormatted: String
        get() = "$healthPercent%"
}

object PowerWidgetUpdater {

    private const val MIN_THROTTLE_INTERVAL_MS = 15_000L

    @Volatile
    private var lastUpdateElapsedMs: Long = 0L

    @Volatile
    private var lastPushedLevel: Int = -1

    @Volatile
    private var lastPushedCharging: Boolean? = null

    private val providerClasses: List<Class<out AppWidgetProvider>> = listOf(
        BatteryQuickWidgetProvider::class.java,
        TempWidgetProvider::class.java,
        VoltageWidgetProvider::class.java,
        CurrentWidgetProvider::class.java,
        WattageWidgetProvider::class.java,
        BatteryHealthWidgetProvider::class.java,
        EstimateWidgetProvider::class.java,
        CompactTelemetryBarWidgetProvider::class.java,
        PowerOverviewWidgetProvider::class.java,
    )

    fun maybeUpdateWidgetsThrottled(context: Context) {
        val now = SystemClock.elapsedRealtime()
        val live = PowerTelemetryEngine.state.value
        val stateChanged = live.levelPercent != lastPushedLevel || live.isCharging != lastPushedCharging
        if (!stateChanged && (now - lastUpdateElapsedMs) < MIN_THROTTLE_INTERVAL_MS) {
            return
        }
        updateAllWidgets(context)
    }

    fun updateAllWidgets(context: Context) {
        runCatching {
            val appCtx = context.applicationContext
            val manager = AppWidgetManager.getInstance(appCtx)
            val snapshot = readSnapshot(appCtx)
            lastUpdateElapsedMs = SystemClock.elapsedRealtime()
            lastPushedLevel = snapshot.levelPercent
            lastPushedCharging = snapshot.isCharging

            val launchIntent = buildOpenPowerPendingIntent(appCtx)
            providerClasses.forEach { cls ->
                val ids = manager.getAppWidgetIds(ComponentName(appCtx, cls))
                if (ids != null && ids.isNotEmpty()) {
                    val views = buildViewsForProvider(appCtx, cls, snapshot, launchIntent)
                    manager.updateAppWidget(ids, views)
                }
            }
        }
    }

    internal fun updateWidgetIds(
        context: Context,
        manager: AppWidgetManager,
        providerClass: Class<out AppWidgetProvider>,
        widgetIds: IntArray,
    ) {
        if (widgetIds.isEmpty()) return
        runCatching {
            val appCtx = context.applicationContext
            val snapshot = readSnapshot(appCtx)
            val launchIntent = buildOpenPowerPendingIntent(appCtx)
            val views = buildViewsForProvider(appCtx, providerClass, snapshot, launchIntent)
            manager.updateAppWidget(widgetIds, views)
        }
    }

    private fun buildOpenPowerPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_OPEN_POWER_TAB, true)
        }
        return PendingIntent.getActivity(
            context,
            9201,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun readSnapshot(context: Context): PowerWidgetSnapshot {
        val live = PowerTelemetryEngine.state.value
        if (live.hasLiveReading) {
            return PowerWidgetSnapshot(
                levelPercent = live.levelPercent.coerceIn(0, 100),
                isCharging = live.isCharging,
                statusLabel = live.statusLabel,
                pluggedLabel = live.pluggedLabel,
                tempCelsius = live.temperatureCelsius,
                tempUnit = live.settings.tempUnit,
                voltageMv = live.effectiveVoltageMv,
                signedCurrentMa = live.currentNowMa,
                watts = live.wattage,
                healthPercent = live.healthEstimatePercent.coerceIn(0, 100),
                healthLabel = live.healthLabel,
                estimatedCapacityMah = live.estimatedCapacityMah,
                estimateShort = live.estimatedTimeShort,
                estimateLong = live.estimatedTimeLabel,
            )
        }

        // Cold process fallback: read sticky ACTION_BATTERY_CHANGED + BatteryManager directly
        val sticky = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager

        val rawLevel = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = (sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100).coerceAtLeast(1)
        val percent = if (rawLevel >= 0) ((rawLevel * 100) / scale).coerceIn(0, 100) else 0
        val tempTenths = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 250) ?: 250
        val tempC = (tempTenths / 10f).coerceIn(-40f, 120f)
        val rawMv = sticky?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0
        val voltageMv = when {
            rawMv in 1..20 -> rawMv * 1000
            rawMv > 100_000 -> rawMv / 1000
            else -> rawMv
        }
        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            ?: BatteryManager.BATTERY_STATUS_UNKNOWN
        val plugged = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val health = sticky?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            ?: BatteryManager.BATTERY_HEALTH_UNKNOWN

        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged != 0
        val statusLabel = when (status) {
            BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
            BatteryManager.BATTERY_STATUS_FULL -> "Full"
            BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
            else -> "Standby"
        }
        val pluggedLabel = when (plugged) {
            BatteryManager.BATTERY_PLUGGED_AC -> "AC Fast"
            BatteryManager.BATTERY_PLUGGED_USB -> "USB"
            BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
            else -> "Battery"
        }
        val healthLabel = when (health) {
            BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
            BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheat"
            BatteryManager.BATTERY_HEALTH_DEAD -> "Degraded"
            BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over Volt"
            BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
            else -> "Normal"
        }

        val rawCurrent = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
            ?.takeIf { it != Int.MIN_VALUE && it != 0 }
            ?: bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
                ?.takeIf { it != Int.MIN_VALUE && it != 0 }
            ?: 0
        val absMa = if (abs(rawCurrent) >= 10_000) abs(rawCurrent) / 1000f else abs(rawCurrent).toFloat()
        val signedMa = if (isCharging) absMa.roundToInt() else -absMa.roundToInt()
        val watts = (voltageMv / 1000f) * (absMa / 1000f)

        val estimateShort = if (isCharging) {
            if (percent >= 100) "Full" else "--"
        } else {
            "--"
        }
        val estimateLong = if (isCharging) {
            if (percent >= 100) "Fully Charged" else "Charging"
        } else {
            "On Battery"
        }

        return PowerWidgetSnapshot(
            levelPercent = percent,
            isCharging = isCharging,
            statusLabel = statusLabel,
            pluggedLabel = pluggedLabel,
            tempCelsius = tempC,
            tempUnit = live.settings.tempUnit,
            voltageMv = voltageMv,
            signedCurrentMa = signedMa,
            watts = watts,
            healthPercent = live.healthEstimatePercent.coerceIn(0, 100),
            healthLabel = healthLabel,
            estimatedCapacityMah = live.estimatedCapacityMah,
            estimateShort = estimateShort,
            estimateLong = estimateLong,
        )
    }

    private fun buildViewsForProvider(
        context: Context,
        cls: Class<out AppWidgetProvider>,
        s: PowerWidgetSnapshot,
        launchIntent: PendingIntent,
    ): RemoteViews {
        val statusAccent = if (s.isCharging) 0xFF00E676.toInt() else 0xFF00E5FF.toInt()
        val tempAccent = when {
            s.tempCelsius >= 43f -> 0xFFFF5252.toInt()
            s.tempCelsius >= 38f -> 0xFFFFB74D.toInt()
            else -> 0xFF4FC3F7.toInt()
        }

        return when (cls) {
            BatteryQuickWidgetProvider::class.java -> {
                RemoteViews(context.packageName, R.layout.widget_power_battery_quick).apply {
                    setOnClickPendingIntent(R.id.widget_power_root, launchIntent)
                    setTextViewText(R.id.widget_bq_level, s.levelFormatted)
                    setTextViewText(R.id.widget_bq_status, "${s.statusLabel} • ${s.pluggedLabel}")
                    setTextColor(R.id.widget_bq_status, statusAccent)
                    setProgressBar(R.id.widget_bq_progress, 100, s.levelPercent, false)
                    setTextViewText(R.id.widget_bq_watts, s.wattsFormatted)
                    setTextViewText(R.id.widget_bq_temp, s.tempFormatted)
                    setTextViewText(R.id.widget_bq_eta, s.estimateShort)
                }
            }
            TempWidgetProvider::class.java -> {
                RemoteViews(context.packageName, R.layout.widget_power_temp).apply {
                    setOnClickPendingIntent(R.id.widget_power_root, launchIntent)
                    setTextViewText(R.id.widget_temp_value, s.tempFormatted)
                    setTextColor(R.id.widget_temp_value, tempAccent)
                    setTextViewText(
                        R.id.widget_temp_sub,
                        when {
                            s.tempCelsius >= 43f -> "Warm Alert"
                            s.tempCelsius >= 38f -> "Slightly Warm"
                            else -> "Normal Thermal"
                        },
                    )
                }
            }
            VoltageWidgetProvider::class.java -> {
                RemoteViews(context.packageName, R.layout.widget_power_voltage).apply {
                    setOnClickPendingIntent(R.id.widget_power_root, launchIntent)
                    setTextViewText(R.id.widget_voltage_value, s.voltageFormatted)
                    setTextViewText(R.id.widget_voltage_sub, "${s.voltageMv} mV")
                }
            }
            CurrentWidgetProvider::class.java -> {
                RemoteViews(context.packageName, R.layout.widget_power_current).apply {
                    setOnClickPendingIntent(R.id.widget_power_root, launchIntent)
                    setTextViewText(R.id.widget_current_value, s.currentFormatted)
                    setTextColor(R.id.widget_current_value, statusAccent)
                    setTextViewText(R.id.widget_current_sub, if (s.isCharging) "Input Draw" else "Discharge")
                }
            }
            WattageWidgetProvider::class.java -> {
                RemoteViews(context.packageName, R.layout.widget_power_wattage).apply {
                    setOnClickPendingIntent(R.id.widget_power_root, launchIntent)
                    setTextViewText(R.id.widget_watt_value, s.wattsFormatted)
                    setTextColor(R.id.widget_watt_value, statusAccent)
                    setTextViewText(R.id.widget_watt_sub, s.pluggedLabel)
                }
            }
            BatteryHealthWidgetProvider::class.java -> {
                RemoteViews(context.packageName, R.layout.widget_power_health).apply {
                    setOnClickPendingIntent(R.id.widget_power_root, launchIntent)
                    setTextViewText(R.id.widget_health_value, "${s.healthFormatted} ${s.healthLabel}")
                    setTextViewText(R.id.widget_health_sub, "~${s.estimatedCapacityMah} mAh")
                }
            }
            EstimateWidgetProvider::class.java -> {
                RemoteViews(context.packageName, R.layout.widget_power_estimate).apply {
                    setOnClickPendingIntent(R.id.widget_power_root, launchIntent)
                    setTextViewText(R.id.widget_est_value, s.estimateShort)
                    setTextViewText(R.id.widget_est_sub, s.estimateLong)
                }
            }
            CompactTelemetryBarWidgetProvider::class.java -> {
                RemoteViews(context.packageName, R.layout.widget_power_compact_bar).apply {
                    setOnClickPendingIntent(R.id.widget_power_root, launchIntent)
                    setTextViewText(R.id.widget_bar_level, s.levelFormatted)
                    setTextColor(R.id.widget_bar_level, statusAccent)
                    setTextViewText(R.id.widget_bar_watts, s.wattsFormatted)
                    setTextViewText(R.id.widget_bar_temp, s.tempFormatted)
                    setTextViewText(R.id.widget_bar_current, s.currentFormatted)
                }
            }
            else -> {
                RemoteViews(context.packageName, R.layout.widget_power_overview).apply {
                    setOnClickPendingIntent(R.id.widget_power_root, launchIntent)
                    setTextViewText(R.id.widget_ov_level, s.levelFormatted)
                    setTextViewText(R.id.widget_ov_status, "${s.statusLabel} • ${s.pluggedLabel}")
                    setTextColor(R.id.widget_ov_status, statusAccent)
                    setProgressBar(R.id.widget_ov_progress, 100, s.levelPercent, false)
                    setTextViewText(R.id.widget_ov_watts, s.wattsFormatted)
                    setTextViewText(R.id.widget_ov_temp, s.tempFormatted)
                    setTextViewText(R.id.widget_ov_voltage, s.voltageFormatted)
                    setTextViewText(R.id.widget_ov_current, s.currentFormatted)
                    setTextViewText(R.id.widget_ov_health, "${s.healthFormatted} ${s.healthLabel}")
                    setTextViewText(R.id.widget_ov_eta, s.estimateShort)
                }
            }
        }
    }
}

abstract class BasePowerWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        PowerWidgetUpdater.updateWidgetIds(context, appWidgetManager, javaClass, appWidgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        when (intent.action) {
            AppWidgetManager.ACTION_APPWIDGET_UPDATE,
            Intent.ACTION_POWER_CONNECTED,
            Intent.ACTION_POWER_DISCONNECTED,
            Intent.ACTION_BATTERY_LOW,
            Intent.ACTION_BATTERY_OKAY,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> {
                val manager = AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(ComponentName(context, javaClass))
                PowerWidgetUpdater.updateWidgetIds(context, manager, javaClass, ids)
            }
        }
    }
}

class BatteryQuickWidgetProvider : BasePowerWidgetProvider()
class TempWidgetProvider : BasePowerWidgetProvider()
class VoltageWidgetProvider : BasePowerWidgetProvider()
class CurrentWidgetProvider : BasePowerWidgetProvider()
class WattageWidgetProvider : BasePowerWidgetProvider()
class BatteryHealthWidgetProvider : BasePowerWidgetProvider()
class EstimateWidgetProvider : BasePowerWidgetProvider()
class CompactTelemetryBarWidgetProvider : BasePowerWidgetProvider()
class PowerOverviewWidgetProvider : BasePowerWidgetProvider()
