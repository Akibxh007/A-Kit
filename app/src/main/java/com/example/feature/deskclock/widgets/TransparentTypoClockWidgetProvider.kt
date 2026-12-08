package com.example.feature.deskclock.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.widget.RemoteViews
import com.example.R
import com.example.feature.deskclock.DeskClockActivity
import com.example.feature.deskclock.DeskClockRepository
import java.time.ZonedDateTime

/**
 * Xiaomi-Style Transparent Typographic Clock Home Screen Widget (`4×2` Resizable).
 *
 * - **100% Native Android `TextClock`** for `HH`, `mm`, `EEE`, `ss`, `MM/dd`, and `yyyy.` — zero
 *   static Bitmaps and zero minute freezing on any Android version.
 * - **True Two-Tone Contrast:** `COLOR` tints ONLY `HH` & `mm` digits; `color` cycles curated
 *   secondary text (`Morning`, `TUE`, `MM/dd`, `yyyy.`, `Hello, ...`) + vibrant `ss` & bar presets.
 * - **Personal Greeting:** Tapping `Hello, ...` or the toolbar `text` button opens the lightweight
 *   floating [WidgetTextEditActivity] directly over the Home Screen (zero battery/temp polling).
 * - **True Dynamic Resizing:** Scales every text view smoothly via `onAppWidgetOptionsChanged`
 *   and `getAppWidgetOptions` across phones and tablets.
 */
class TransparentTypoClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        appWidgetIds.forEach { widgetId ->
            updateSingleWidget(context, appWidgetManager, widgetId, null)
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        updateSingleWidget(context, appWidgetManager, appWidgetId, newOptions)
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
                val nextIdx = (cur.timeColorIndex + 1) % TransparentTypoWidgetPrefs.PRIMARY_COLOR_PRESETS.size
                TransparentTypoWidgetPrefs.writeWidgetConfig(context, appWidgetId, cur.copy(timeColorIndex = nextIdx))
                refreshSingle(context, appWidgetId)
            }

            ACTION_CYCLE_DATE_STYLE -> if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val cur = TransparentTypoWidgetPrefs.readWidgetConfig(context, appWidgetId)
                val next = TypoDateStyle.fromIndex(cur.dateStyle.index + 1)
                TransparentTypoWidgetPrefs.writeWidgetConfig(context, appWidgetId, cur.copy(dateStyle = next))
                refreshSingle(context, appWidgetId)
            }

            ACTION_CYCLE_SECONDARY_PRESET -> if (appWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val cur = TransparentTypoWidgetPrefs.readWidgetConfig(context, appWidgetId)
                val nextIdx = (cur.secondaryPresetIndex + 1) % TransparentTypoWidgetPrefs.SECONDARY_PRESETS.size
                TransparentTypoWidgetPrefs.writeWidgetConfig(
                    context,
                    appWidgetId,
                    cur.copy(secondaryPresetIndex = nextIdx),
                )
                refreshSingle(context, appWidgetId)
            }

            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_USER_PRESENT,
            -> {
                refreshAll(context)
            }
        }
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        appWidgetIds.forEach { TransparentTypoWidgetPrefs.deleteWidgetConfig(context, it) }
    }

    companion object {
        const val ACTION_TOGGLE_TOOLBAR = "com.aistudio.akit.action.TYPO_WIDGET_TOGGLE_TOOLBAR"
        const val ACTION_CYCLE_TIME_STYLE = "com.aistudio.akit.action.TYPO_WIDGET_CYCLE_TIME_STYLE"
        const val ACTION_CYCLE_TIME_COLOR = "com.aistudio.akit.action.TYPO_WIDGET_CYCLE_TIME_COLOR"
        const val ACTION_CYCLE_DATE_STYLE = "com.aistudio.akit.action.TYPO_WIDGET_CYCLE_DATE_STYLE"
        const val ACTION_CYCLE_SECONDARY_PRESET = "com.aistudio.akit.action.TYPO_WIDGET_CYCLE_ACCENT_COLOR"

        private const val BASE_WIDGET_WIDTH_DP = 240f
        private const val BASE_WIDGET_HEIGHT_DP = 130f

        private val TIME_STYLE_CONTAINERS = intArrayOf(
            R.id.typo_time_style_0,
            R.id.typo_time_style_1,
            R.id.typo_time_style_2,
            R.id.typo_time_style_3,
        )

        private val HOUR_TEXTCLOCK_IDS = intArrayOf(
            R.id.typo_hh_0,
            R.id.typo_hh_1,
            R.id.typo_hh_2,
            R.id.typo_hh_3,
        )

        private val MINUTE_TEXTCLOCK_IDS = intArrayOf(
            R.id.typo_mm_0,
            R.id.typo_mm_1,
            R.id.typo_mm_2,
            R.id.typo_mm_3,
        )

        private val TIME_STYLE_BASE_SP = floatArrayOf(68f, 68f, 76f, 56f)

        private val DATE_STYLE_CONTAINERS = intArrayOf(
            R.id.typo_date_style_0,
            R.id.typo_date_style_1_container,
            R.id.typo_date_style_2,
        )

        private val DATE_TEXTCLOCK_IDS = intArrayOf(
            R.id.typo_date_style_0,
            R.id.typo_date_style_1,
            R.id.typo_date_style_2,
        )

        private val DATE_STYLE_BASE_SP = floatArrayOf(36f, 37f, 32f)

        fun refreshAll(context: Context) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                val ids = manager.getAppWidgetIds(
                    ComponentName(context, TransparentTypoClockWidgetProvider::class.java),
                )
                ids.forEach { widgetId ->
                    updateSingleWidget(context, manager, widgetId, null)
                }
            }
        }

        fun refreshSingle(context: Context, appWidgetId: Int) {
            runCatching {
                val manager = AppWidgetManager.getInstance(context) ?: return
                updateSingleWidget(context, manager, appWidgetId, null)
            }
        }

        private fun computeScaleFactor(options: Bundle?): Float {
            val minW = (options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0) ?: 0)
                .let { if (it > 0) it.toFloat() else BASE_WIDGET_WIDTH_DP }
            val minH = (options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) ?: 0)
                .let { if (it > 0) it.toFloat() else BASE_WIDGET_HEIGHT_DP }
            return minOf(minW / BASE_WIDGET_WIDTH_DP, minH / BASE_WIDGET_HEIGHT_DP)
                .coerceIn(0.68f, 1.85f)
        }

        private fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int,
            explicitOptions: Bundle?,
        ) {
            runCatching {
                val options = explicitOptions ?: appWidgetManager.getAppWidgetOptions(appWidgetId)
                val scale = computeScaleFactor(options)

                val use24h = DeskClockRepository.readWidgetUse24Hour(context)
                val hourFormat = if (use24h) "HH" else "hh"
                val now = ZonedDateTime.now()
                val greeting = TransparentTypoWidgetPrefs.greetingForHour(now.hour)

                val cfg = TransparentTypoWidgetPrefs.readWidgetConfig(context, appWidgetId)
                val primaryDigitArgb = TransparentTypoWidgetPrefs.resolvePrimaryColorArgb(context, cfg.timeColorIndex)
                val secondaryPreset = TransparentTypoWidgetPrefs.resolveSecondaryPreset(cfg.secondaryPresetIndex)
                val secondaryTextArgb = secondaryPreset.secondaryTextArgb
                val secondsAccentArgb = secondaryPreset.secondsAccentArgb
                val timeCutBarArgb = TransparentTypoWidgetPrefs.computeContrastingCutBarArgb(
                    digitArgb = primaryDigitArgb,
                    accentArgb = secondsAccentArgb,
                )
                val personalLine = TransparentTypoWidgetPrefs.formatPersonalGreeting(cfg.prefixMode, cfg.customText)

                val launchIntent = Intent(context, DeskClockActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val launchPi = PendingIntent.getActivity(
                    context,
                    4041,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )

                val editTextPi = createEditTextPendingIntent(context, appWidgetId)

                val views = RemoteViews(context.packageName, R.layout.widget_transparent_typo_clock)

                // Row 1: Offline Greeting + Tappable Gear Icon (Secondary Preset Text Color)
                views.setTextViewText(R.id.typo_widget_greeting, greeting)
                views.setTextColor(R.id.typo_widget_greeting, secondaryTextArgb)
                views.setTextViewTextSize(R.id.typo_widget_greeting, TypedValue.COMPLEX_UNIT_SP, 16f * scale)
                views.setInt(R.id.typo_widget_gear, "setColorFilter", secondaryTextArgb)
                views.setOnClickPendingIntent(
                    R.id.typo_widget_gear,
                    createWidgetActionPendingIntent(context, appWidgetId, ACTION_TOGGLE_TOOLBAR, 1),
                )

                // Row 2 Left: 4 Native TextClock HH + mm Variants (Primary COLOR ONLY)
                TIME_STYLE_CONTAINERS.forEachIndexed { idx, containerId ->
                    views.setViewVisibility(
                        containerId,
                        if (idx == cfg.timeStyle.index) View.VISIBLE else View.GONE,
                    )
                }
                HOUR_TEXTCLOCK_IDS.forEachIndexed { idx, hhId ->
                    views.setCharSequence(hhId, "setFormat12Hour", hourFormat)
                    views.setCharSequence(hhId, "setFormat24Hour", hourFormat)
                    views.setTextColor(hhId, primaryDigitArgb)
                    views.setTextViewTextSize(hhId, TypedValue.COMPLEX_UNIT_SP, TIME_STYLE_BASE_SP[idx] * scale)
                }
                MINUTE_TEXTCLOCK_IDS.forEachIndexed { idx, mmId ->
                    views.setTextColor(mmId, primaryDigitArgb)
                    views.setTextViewTextSize(mmId, TypedValue.COMPLEX_UNIT_SP, TIME_STYLE_BASE_SP[idx] * scale)
                }
                views.setInt(R.id.typo_time_midline_bar, "setBackgroundColor", timeCutBarArgb)

                // Row 2 Right: Flush Uppercase EEE (Secondary) + Vibrant Live Ticking Seconds & 3.5dp Bar (Accent)
                views.setTextColor(R.id.typo_widget_weekday, secondaryTextArgb)
                views.setTextViewTextSize(R.id.typo_widget_weekday, TypedValue.COMPLEX_UNIT_SP, 20f * scale)
                views.setTextColor(R.id.typo_widget_seconds, secondsAccentArgb)
                views.setTextViewTextSize(R.id.typo_widget_seconds, TypedValue.COMPLEX_UNIT_SP, 32f * scale)
                views.setInt(R.id.typo_widget_seconds_underline, "setBackgroundColor", secondsAccentArgb)

                // Row 3 Left: 3 Native MM/dd Date Variants (Secondary Preset Text Color + Accent Cut Bar)
                DATE_STYLE_CONTAINERS.forEachIndexed { idx, containerId ->
                    views.setViewVisibility(
                        containerId,
                        if (idx == cfg.dateStyle.index) View.VISIBLE else View.GONE,
                    )
                }
                DATE_TEXTCLOCK_IDS.forEachIndexed { idx, dateId ->
                    views.setTextColor(dateId, secondaryTextArgb)
                    views.setTextViewTextSize(dateId, TypedValue.COMPLEX_UNIT_SP, DATE_STYLE_BASE_SP[idx] * scale)
                }
                views.setInt(R.id.typo_date_midline_bar, "setBackgroundColor", secondsAccentArgb)

                // Row 3 Right: Native yyyy. + Tappable Personal Greeting ("Hello, Akib Jabed")
                views.setTextColor(R.id.typo_widget_year, secondaryTextArgb)
                views.setTextViewTextSize(R.id.typo_widget_year, TypedValue.COMPLEX_UNIT_SP, 15.5f * scale)
                views.setTextViewText(R.id.typo_widget_personal_text, personalLine)
                views.setTextColor(R.id.typo_widget_personal_text, secondaryTextArgb)
                views.setTextViewTextSize(R.id.typo_widget_personal_text, TypedValue.COMPLEX_UNIT_SP, 13.5f * scale)
                views.setOnClickPendingIntent(R.id.typo_widget_personal_text, editTextPi)

                // Tap main clock digits to open Fullscreen Desk Clock
                views.setOnClickPendingIntent(R.id.typo_widget_clock_tap_area, launchPi)

                // Collapsible 5-button vertical floating toolbar (persisted per appWidgetId)
                views.setViewVisibility(
                    R.id.typo_widget_inline_toolbar,
                    if (cfg.toolbarVisible) View.VISIBLE else View.GONE,
                )
                views.setOnClickPendingIntent(
                    R.id.typo_btn_time_style,
                    createWidgetActionPendingIntent(context, appWidgetId, ACTION_CYCLE_TIME_STYLE, 2),
                )
                views.setOnClickPendingIntent(
                    R.id.typo_btn_time_color,
                    createWidgetActionPendingIntent(context, appWidgetId, ACTION_CYCLE_TIME_COLOR, 3),
                )
                views.setOnClickPendingIntent(
                    R.id.typo_btn_date_style,
                    createWidgetActionPendingIntent(context, appWidgetId, ACTION_CYCLE_DATE_STYLE, 4),
                )
                views.setOnClickPendingIntent(
                    R.id.typo_btn_accent_color,
                    createWidgetActionPendingIntent(context, appWidgetId, ACTION_CYCLE_SECONDARY_PRESET, 5),
                )
                views.setOnClickPendingIntent(R.id.typo_btn_edit_text, editTextPi)

                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        private fun createEditTextPendingIntent(
            context: Context,
            appWidgetId: Int,
        ): PendingIntent {
            val intent = Intent(context, WidgetTextEditActivity::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
            }
            val requestCode = (appWidgetId * 17) + 9100
            return PendingIntent.getActivity(
                context,
                requestCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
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
    }
}
