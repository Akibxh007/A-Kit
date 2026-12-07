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
import com.example.feature.deskclock.WorldCityCatalog

class WorldClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val isDark = DeskClockRepository.readWidgetDarkStyle(context)
        val use24Hour = DeskClockRepository.readWidgetUse24Hour(context)
        val rawZones = DeskClockRepository.readWidgetCities(context)
        val cities = buildList {
            rawZones.forEach { add(WorldCityCatalog.resolveCity(it)) }
            WorldCityCatalog.DEFAULT_CITY_ZONES.forEach { fallback ->
                if (size < 3 && none { it.zoneId == fallback }) {
                    add(WorldCityCatalog.resolveCity(fallback))
                }
            }
        }.take(3)

        val cityIds = listOf(R.id.widget_world_city_1, R.id.widget_world_city_2, R.id.widget_world_city_3)
        val clockIds = listOf(R.id.widget_world_time_1, R.id.widget_world_time_2, R.id.widget_world_time_3)
        val timeFmt = if (use24Hour) "HH:mm" else "h:mm a"

        appWidgetIds.forEach { widgetId ->
            runCatching {
                val views = RemoteViews(context.packageName, R.layout.widget_world_clock)
                views.setInt(
                    R.id.widget_world_root,
                    "setBackgroundResource",
                    if (isDark) R.drawable.widget_flip_bg_dark else R.drawable.widget_flip_bg_light,
                )

                val primaryText = if (isDark) Color.parseColor("#F3F6FA") else Color.parseColor("#161D26")
                val headerAccent = if (isDark) Color.parseColor("#7CE7A7") else Color.parseColor("#1D6CE0")
                views.setTextColor(R.id.widget_world_header, headerAccent)

                cities.forEachIndexed { idx, city ->
                    views.setTextViewText(cityIds[idx], city.city)
                    views.setTextColor(cityIds[idx], primaryText)
                    views.setTextColor(clockIds[idx], primaryText)
                    views.setString(clockIds[idx], "setTimeZone", city.zoneId)
                    views.setCharSequence(clockIds[idx], "setFormat12Hour", timeFmt)
                    views.setCharSequence(clockIds[idx], "setFormat24Hour", timeFmt)
                }

                val launchIntent = Intent(context, DeskClockActivity::class.java).apply {
                    putExtra(DeskClockActivity.EXTRA_INITIAL_MODE, DeskClockMode.WORLD_CLOCK.key)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pi = PendingIntent.getActivity(
                    context,
                    103,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_world_root, pi)
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
