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

class MinimalClockWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val isDark = DeskClockRepository.readWidgetDarkStyle(context)
        val use24Hour = DeskClockRepository.readWidgetUse24Hour(context)

        appWidgetIds.forEach { widgetId ->
            runCatching {
                val views = RemoteViews(context.packageName, R.layout.widget_minimal_clock)
                views.setInt(
                    R.id.widget_minimal_root,
                    "setBackgroundResource",
                    if (isDark) R.drawable.widget_flip_bg_dark else R.drawable.widget_flip_bg_light,
                )

                val digitColor = if (isDark) Color.parseColor("#F3F6FA") else Color.parseColor("#161D26")
                val subColor = if (isDark) Color.parseColor("#9AA6B5") else Color.parseColor("#5A6778")
                views.setTextColor(R.id.widget_minimal_time, digitColor)
                views.setTextColor(R.id.widget_minimal_date, subColor)

                val timeFmt = if (use24Hour) "HH:mm" else "h:mm"
                views.setCharSequence(R.id.widget_minimal_time, "setFormat12Hour", timeFmt)
                views.setCharSequence(R.id.widget_minimal_time, "setFormat24Hour", timeFmt)
                val dateFmt = if (use24Hour) "EEEE, MMM d" else "EEEE, MMM d • a"
                views.setCharSequence(R.id.widget_minimal_date, "setFormat12Hour", dateFmt)
                views.setCharSequence(R.id.widget_minimal_date, "setFormat24Hour", dateFmt)

                val launchIntent = Intent(context, DeskClockActivity::class.java).apply {
                    putExtra(DeskClockActivity.EXTRA_INITIAL_MODE, DeskClockMode.CLOCK.key)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                }
                val pi = PendingIntent.getActivity(
                    context,
                    102,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                views.setOnClickPendingIntent(R.id.widget_minimal_root, pi)
                appWidgetManager.updateAppWidget(widgetId, views)
            }
        }
    }
}
