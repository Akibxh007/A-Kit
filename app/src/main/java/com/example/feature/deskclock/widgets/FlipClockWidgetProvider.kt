package com.example.feature.deskclock.widgets

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.example.R
import com.example.feature.deskclock.DeskClockActivity
import com.example.feature.deskclock.DeskClockMode
import com.example.feature.deskclock.DeskClockRepository

class FlipClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val isDark = DeskClockRepository.readWidgetDarkStyle(context)
        val use24Hour = DeskClockRepository.readWidgetUse24Hour(context)

        appWidgetIds.forEach { widgetId ->
            runCatching {
                val views = RemoteViews(context.packageName, R.layout.widget_flip_clock)
                views.setInt(
                    R.id.widget_flip_root,
                    "setBackgroundResource",
                    if (isDark) R.drawable.widget_flip_bg_dark else R.drawable.widget_flip_bg_light,
                )
                val tileRes = if (isDark) R.drawable.widget_flip_tile_dark else R.drawable.widget_flip_tile_light
                views.setInt(R.id.widget_flip_hour_tile, "setBackgroundResource", tileRes)
                views.setInt(R.id.widget_flip_minute_tile, "setBackgroundResource", tileRes)

                val digitColor = if (isDark) Color.parseColor("#F3F6FA") else Color.parseColor("#161D26")
                val subColor = if (isDark) Color.parseColor("#9AA6B5") else Color.parseColor("#5A6778")
                val hingeColor = if (isDark) Color.parseColor("#CC0A0E14") else Color.parseColor("#CCD5DDE8")

                views.setTextColor(R.id.widget_flip_hour, digitColor)
                views.setTextColor(R.id.widget_flip_minute, digitColor)
                views.setTextColor(R.id.widget_flip_date, subColor)
                views.setInt(R.id.widget_flip_hour_hinge, "setBackgroundColor", hingeColor)
                views.setInt(R.id.widget_flip_minute_hinge, "setBackgroundColor", hingeColor)

                val hourFmt = if (use24Hour) "HH" else "hh"
                views.setCharSequence(R.id.widget_flip_hour, "setFormat12Hour", hourFmt)
                views.setCharSequence(R.id.widget_flip_hour, "setFormat24Hour", hourFmt)
                val dateFmt = if (use24Hour) "EEE, MMM d" else "EEE, MMM d  •  a"
                views.setCharSequence(R.id.widget_flip_date, "setFormat12Hour", dateFmt)
                views.setCharSequence(R.id.widget_flip_date, "setFormat24Hour", dateFmt)

                val launchIntent = Intent(context, DeskClockActivity::class.java).apply {
                    putExtra(DeskClockActivity.EXTRA_INITIAL_MODE, DeskClockMode.CLOCK.key)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pi = PendingIntent.getActivity(
                    context,
                    101,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_flip_root, pi)
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
