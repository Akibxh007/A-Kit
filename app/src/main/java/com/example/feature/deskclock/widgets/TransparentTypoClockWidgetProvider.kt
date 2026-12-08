package com.example.feature.deskclock.widgets

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.feature.deskclock.DeskClockActivity
import com.example.feature.deskclock.DeskClockRepository
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Xiaomi-Style Transparent Typographic Clock Home Screen Widget (`4×2` Resizable).
 *
 * - 100% transparent background floating cleanly over any wallpaper.
 * - Top Row: Offline time-of-day greeting + subtle tappable Settings Gear (`⚙`).
 * - Middle Hero Row: Massive ultra-bold `HHmm` (no colon, 4 Canvas Bitmap styles) + stacked
 *   3-letter uppercase weekday (`TUE`) and live-ticking native `TextClock` seconds (`01`–`59`)
 *   with crisp underline bar.
 * - Bottom Row: Bold stylized `MM/dd` date (3 Canvas Bitmap styles) + year (`2026.`) + live
 *   offline battery % & temperature (`87% · 32°C`).
 * - On-Widget Inline Customization: Tapping `⚙` toggles a compact 4-button vertical floating
 *   toolbar (`time style`, `COLOR`, `date style`, `color`) persisted per `appWidgetId`.
 */
class TransparentTypoClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        updateWidgets(context, appWidgetManager, appWidgetIds)
        scheduleNextMinuteTick(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        val appWidgetId = intent.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        )

        when (action) {
            ACTION_TOGGLE_TOOLBAR -> if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val cur = TransparentTypoWidgetPrefs.readWidgetConfig(context, appWidgetId)
                TransparentTypoWidgetPrefs.writeWidgetConfig(
                    context,
                    appWidgetId,
                    cur.copy(toolbarVisible = !cur.toolbarVisible),
                )
                refreshSingle(context, appWidgetId)
            }

            ACTION_CYCLE_TIME_STYLE -> if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val cur = TransparentTypoWidgetPrefs.readWidgetConfig(context, appWidgetId)
                val next = TypoTimeStyle.fromIndex(cur.timeStyle.index + 1)
                TransparentTypoWidgetPrefs.writeWidgetConfig(context, appWidgetId, cur.copy(timeStyle = next))
                refreshSingle(context, appWidgetId)
            }

            ACTION_CYCLE_TIME_COLOR -> if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val cur = TransparentTypoWidgetPrefs.readWidgetConfig(context, appWidgetId)
                val nextIdx = (cur.timeColorIndex + 1) % TransparentTypoWidgetPrefs.COLOR_PRESETS.size
                TransparentTypoWidgetPrefs.writeWidgetConfig(context, appWidgetId, cur.copy(timeColorIndex = nextIdx))
                refreshSingle(context, appWidgetId)
            }

            ACTION_CYCLE_DATE_STYLE -> if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val cur = TransparentTypoWidgetPrefs.readWidgetConfig(context, appWidgetId)
                val next = TypoDateStyle.fromIndex(cur.dateStyle.index + 1)
                TransparentTypoWidgetPrefs.writeWidgetConfig(context, appWidgetId, cur.copy(dateStyle = next))
                refreshSingle(context, appWidgetId)
            }

            ACTION_CYCLE_ACCENT_COLOR -> if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val cur = TransparentTypoWidgetPrefs.readWidgetConfig(context, appWidgetId)
                val nextIdx = (cur.accentColorIndex + 1) % TransparentTypoWidgetPrefs.COLOR_PRESETS.size
                TransparentTypoWidgetPrefs.writeWidgetConfig(context, appWidgetId, cur.copy(accentColorIndex = nextIdx))
                refreshSingle(context, appWidgetId)
            }

            ACTION_MINUTE_TICK,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            -> {
                refreshAll(context)
                scheduleNextMinuteTick(context)
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { TransparentTypoWidgetPrefs.deleteWidgetConfig(context, it) }
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        cancelMinuteTick(context)
    }

    companion object {
        const val ACTION_TOGGLE_TOOLBAR = "com.aistudio.akit.action.TYPO_WIDGET_TOGGLE_TOOLBAR"
        const val ACTION_CYCLE_TIME_STYLE = "com.aistudio.akit.action.TYPO_WIDGET_CYCLE_TIME_STYLE"
        const val ACTION_CYCLE_TIME_COLOR = "com.aistudio.akit.action.TYPO_WIDGET_CYCLE_TIME_COLOR"
        const val ACTION_CYCLE_DATE_STYLE = "com.aistudio.akit.action.TYPO_WIDGET_CYCLE_DATE_STYLE"
        const val ACTION_CYCLE_ACCENT_COLOR = "com.aistudio.akit.action.TYPO_WIDGET_CYCLE_ACCENT_COLOR"
        const val ACTION_MINUTE_TICK = "com.aistudio.akit.action.TYPO_WIDGET_MINUTE_TICK"

        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, TransparentTypoClockWidgetProvider::class.java),
                )
                if (ids.isNotEmpty()) {
                    updateWidgets(context, manager, ids)
                }
            }
        }

        private fun refreshSingle(context: Context, appWidgetId: Int) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                updateWidgets(context, manager, intArrayOf(appWidgetId))
            }
        }

        private fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val use24h = DeskClockRepository.readWidgetUse24Hour(context)
            val now = ZonedDateTime.now()
            val hhmm = TransparentTypoWidgetPrefs.formatHHmm(now, use24h)
            val greeting = TransparentTypoWidgetPrefs.greetingForHour(now.hour)
            val weekday = now.format(DateTimeFormatter.ofPattern("EEE", Locale.US)).uppercase(Locale.US)
            val dateText = now.format(DateTimeFormatter.ofPattern("MM/dd", Locale.US))
            val yearText = "${now.year}."
            val batteryLine = readOfflineBatterySummary(context)

            val launchIntent = Intent(context, DeskClockActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val launchPi = PendingIntent.getActivity(
                context,
                4041,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            appWidgetIds.forEach { widgetId ->
                runCatching {
                    val cfg = TransparentTypoWidgetPrefs.readWidgetConfig(context, widgetId)
                    val primaryArgb = TransparentTypoWidgetPrefs.resolveColorArgb(context, cfg.timeColorIndex)
                    val accentArgb = TransparentTypoWidgetPrefs.resolveColorArgb(context, cfg.accentColorIndex)

                    val timeBitmap = TransparentTypoWidgetPrefs.renderStylizedTimeBitmap(
                        hhmm = hhmm,
                        style = cfg.timeStyle,
                        colorArgb = primaryArgb,
                    )
                    val dateBitmap = TransparentTypoWidgetPrefs.renderStylizedDateBitmap(
                        dateText = dateText,
                        style = cfg.dateStyle,
                        colorArgb = accentArgb,
                    )

                    val views = RemoteViews(context.packageName, R.layout.widget_transparent_typo_clock)

                    // Top row: greeting + gear button
                    views.setTextViewText(R.id.typo_widget_greeting, greeting)
                    views.setTextColor(R.id.typo_widget_greeting, accentArgb)
                    views.setInt(R.id.typo_widget_gear, "setColorFilter", accentArgb)
                    views.setOnClickPendingIntent(
                        R.id.typo_widget_gear,
                        createWidgetActionPendingIntent(context, widgetId, ACTION_TOGGLE_TOOLBAR, 1),
                    )

                    // Middle Hero row: massive HHmm Bitmap + stacked Weekday / live ticking seconds / underline
                    views.setImageViewBitmap(R.id.typo_widget_time_bitmap, timeBitmap)
                    views.setTextViewText(R.id.typo_widget_weekday, weekday)
                    views.setTextColor(R.id.typo_widget_weekday, accentArgb)
                    views.setTextColor(R.id.typo_widget_seconds, accentArgb)
                    views.setInt(R.id.typo_widget_seconds_underline, "setBackgroundColor", accentArgb)

                    // Bottom row: stylized MM/dd + Year + Offline Battery % & Temp
                    views.setImageViewBitmap(R.id.typo_widget_date_bitmap, dateBitmap)
                    views.setTextViewText(R.id.typo_widget_year_battery, "$yearText  $batteryLine")
                    views.setTextColor(R.id.typo_widget_year_battery, accentArgb)

                    // Tap digits/hero area to launch Fullscreen Desk Clock
                    views.setOnClickPendingIntent(R.id.typo_widget_clock_tap_area, launchPi)

                    // Inline 4-button vertical customization toolbar (toggled per appWidgetId)
                    views.setViewVisibility(
                        R.id.typo_widget_inline_toolbar,
                        if (cfg.toolbarVisible) View.VISIBLE else View.GONE,
                    )
                    views.setOnClickPendingIntent(
                        R.id.typo_btn_time_style,
                        createWidgetActionPendingIntent(context, widgetId, ACTION_CYCLE_TIME_STYLE, 2),
                    )
                    views.setOnClickPendingIntent(
                        R.id.typo_btn_time_color,
                        createWidgetActionPendingIntent(context, widgetId, ACTION_CYCLE_TIME_COLOR, 3),
                    )
                    views.setOnClickPendingIntent(
                        R.id.typo_btn_date_style,
                        createWidgetActionPendingIntent(context, widgetId, ACTION_CYCLE_DATE_STYLE, 4),
                    )
                    views.setOnClickPendingIntent(
                        R.id.typo_btn_accent_color,
                        createWidgetActionPendingIntent(context, widgetId, ACTION_CYCLE_ACCENT_COLOR, 5),
                    )

                    appWidgetManager.updateAppWidget(widgetId, views)
                }
            }
        }

        private fun createWidgetActionPendingIntent(
            context: Context,
            appWidgetId: Int,
            action: String,
            slotOffset: Int,
        ): PendingIntent {
            val intent = Intent(context, TransparentTypoClockWidgetProvider::class.java).apply {
                this.action = action
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            }
            val requestCode = (appWidgetId * 13) + slotOffset + 7000
            return PendingIntent.getBroadcast(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun readOfflineBatterySummary(context: Context): String {
            return runCatching {
                val sticky = context.applicationContext.registerReceiver(
                    null,
                    IntentFilter(Intent.ACTION_BATTERY_CHANGED),
                ) ?: return@runCatching "--%"
                val level = sticky.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = sticky.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val pct = if (level >= 0) ((level * 100f) / scale).toInt().coerceIn(0, 100) else -1
                val tempTenths = sticky.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                val tempPart = if (tempTenths != Int.MIN_VALUE && tempTenths in -400..1200) {
                    String.format(Locale.US, " · %.0f°C", tempTenths / 10f)
                } else {
                    ""
                }
                if (pct >= 0) "$pct%$tempPart" else "--%"
            }.getOrDefault("--%")
        }

        private fun scheduleNextMinuteTick(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, TransparentTypoClockWidgetProvider::class.java),
                )
                if (ids.isEmpty()) {
                    cancelMinuteTick(context)
                    return
                }
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                val pi = buildMinuteTickPendingIntent(context)
                val nowMs = System.currentTimeMillis()
                val nextMinuteMs = ((nowMs / 60_000L) + 1L) * 60_000L + 120L
                // Non-wakeup RTC alarm: zero battery drain while screen sleeps, crisp refresh when awake
                alarmManager.set(AlarmManager.RTC, nextMinuteMs, pi)
            }
        }

        private fun cancelMinuteTick(context: Context) {
            runCatching {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                alarmManager.cancel(buildMinuteTickPendingIntent(context))
            }
        }

        private fun buildMinuteTickPendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, TransparentTypoClockWidgetProvider::class.java).apply {
                action = ACTION_MINUTE_TICK
            }
            return PendingIntent.getBroadcast(
                context,
                4099,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
    }
}
