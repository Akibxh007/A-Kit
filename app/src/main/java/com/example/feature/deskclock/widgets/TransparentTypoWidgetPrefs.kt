package com.example.feature.deskclock.widgets

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Typeface
import com.example.data.ThemePreferencesRepository
import java.time.ZonedDateTime
import java.util.Locale

enum class TypoTimeStyle(val index: Int, val label: String) {
    SOLID_BOLD(0, "Solid Bold"),
    HORIZONTAL_STRIPED(1, "Horizontal Cut"),
    HOLLOW_OUTLINE(2, "Hollow Outline"),
    TALL_CONDENSED(3, "Tall Condensed");

    companion object {
        fun fromIndex(idx: Int): TypoTimeStyle =
            entries.firstOrNull { it.index == ((idx % entries.size) + entries.size) % entries.size } ?: SOLID_BOLD
    }
}

enum class TypoDateStyle(val index: Int, val label: String) {
    CLEAN_BOLD(0, "Clean Bold"),
    DIAGONAL_STENCIL(1, "Diagonal Cut"),
    OUTLINE(2, "Outline");

    companion object {
        fun fromIndex(idx: Int): TypoDateStyle =
            entries.firstOrNull { it.index == ((idx % entries.size) + entries.size) % entries.size } ?: CLEAN_BOLD
    }
}

data class TypoColorPreset(
    val index: Int,
    val label: String,
    val argbOrNullForAccent: Int?,
)

data class TransparentTypoWidgetConfig(
    val timeStyle: TypoTimeStyle = TypoTimeStyle.SOLID_BOLD,
    val timeColorIndex: Int = 0, // Deep Indigo default (#283593)
    val dateStyle: TypoDateStyle = TypoDateStyle.CLEAN_BOLD,
    val accentColorIndex: Int = 0, // Deep Indigo default (#283593)
    val toolbarVisible: Boolean = false,
)

/**
 * Per-widget & default-template storage + high-DPI Canvas Bitmap renderer for the
 * Xiaomi-style Transparent Typographic Clock Widget (`4×2` resizable).
 *
 * 100% offline, crash-safe (`runCatching`), zero external dependencies.
 */
object TransparentTypoWidgetPrefs {

    private const val PREFS_NAME = "akit_transparent_typo_widget_prefs"
    private const val KEY_DEFAULT_TIME_STYLE = "default_time_style"
    private const val KEY_DEFAULT_TIME_COLOR = "default_time_color"
    private const val KEY_DEFAULT_DATE_STYLE = "default_date_style"
    private const val KEY_DEFAULT_ACCENT_COLOR = "default_accent_color"

    val COLOR_PRESETS: List<TypoColorPreset> = listOf(
        TypoColorPreset(0, "Indigo", 0xFF283593.toInt()),
        TypoColorPreset(1, "Black", 0xFF000000.toInt()),
        TypoColorPreset(2, "White", 0xFFFFFFFF.toInt()),
        TypoColorPreset(3, "Coral", 0xFFE53935.toInt()),
        TypoColorPreset(4, "Yellow", 0xFFFBC02D.toInt()),
        TypoColorPreset(5, "Cyan", 0xFF00ACC1.toInt()),
        TypoColorPreset(6, "App Accent", null),
    )

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun resolveColorArgb(context: Context, colorIndex: Int): Int {
        val safeIdx = ((colorIndex % COLOR_PRESETS.size) + COLOR_PRESETS.size) % COLOR_PRESETS.size
        val preset = COLOR_PRESETS[safeIdx]
        return preset.argbOrNullForAccent ?: runCatching {
            ThemePreferencesRepository(context.applicationContext)
                .readCachedInitialPreferences()
                .accentSwatch
                .argbInt
        }.getOrDefault(0xFF00ACC1.toInt())
    }

    fun resolveColorArgb(colorIndex: Int, appAccentArgb: Int): Int {
        val safeIdx = ((colorIndex % COLOR_PRESETS.size) + COLOR_PRESETS.size) % COLOR_PRESETS.size
        return COLOR_PRESETS[safeIdx].argbOrNullForAccent ?: appAccentArgb
    }

    fun colorLabel(colorIndex: Int): String {
        val safeIdx = ((colorIndex % COLOR_PRESETS.size) + COLOR_PRESETS.size) % COLOR_PRESETS.size
        return COLOR_PRESETS[safeIdx].label
    }

    fun readDefaultConfig(context: Context): TransparentTypoWidgetConfig {
        val p = prefs(context)
        val ts = runCatching { p.getInt(KEY_DEFAULT_TIME_STYLE, 0) }.getOrDefault(0)
        val tc = runCatching { p.getInt(KEY_DEFAULT_TIME_COLOR, 0) }.getOrDefault(0)
        val ds = runCatching { p.getInt(KEY_DEFAULT_DATE_STYLE, 0) }.getOrDefault(0)
        val ac = runCatching { p.getInt(KEY_DEFAULT_ACCENT_COLOR, 0) }.getOrDefault(0)
        return TransparentTypoWidgetConfig(
            timeStyle = TypoTimeStyle.fromIndex(ts),
            timeColorIndex = ((tc % COLOR_PRESETS.size) + COLOR_PRESETS.size) % COLOR_PRESETS.size,
            dateStyle = TypoDateStyle.fromIndex(ds),
            accentColorIndex = ((ac % COLOR_PRESETS.size) + COLOR_PRESETS.size) % COLOR_PRESETS.size,
            toolbarVisible = false,
        )
    }

    fun writeDefaultConfig(context: Context, config: TransparentTypoWidgetConfig) {
        runCatching {
            prefs(context).edit()
                .putInt(KEY_DEFAULT_TIME_STYLE, config.timeStyle.index)
                .putInt(KEY_DEFAULT_TIME_COLOR, config.timeColorIndex)
                .putInt(KEY_DEFAULT_DATE_STYLE, config.dateStyle.index)
                .putInt(KEY_DEFAULT_ACCENT_COLOR, config.accentColorIndex)
                .apply()
        }
    }

    fun readWidgetConfig(context: Context, appWidgetId: Int): TransparentTypoWidgetConfig {
        val p = prefs(context)
        val def = readDefaultConfig(context)
        val ts = runCatching { p.getInt("w_${appWidgetId}_ts", def.timeStyle.index) }.getOrDefault(def.timeStyle.index)
        val tc = runCatching { p.getInt("w_${appWidgetId}_tc", def.timeColorIndex) }.getOrDefault(def.timeColorIndex)
        val ds = runCatching { p.getInt("w_${appWidgetId}_ds", def.dateStyle.index) }.getOrDefault(def.dateStyle.index)
        val ac = runCatching { p.getInt("w_${appWidgetId}_ac", def.accentColorIndex) }.getOrDefault(def.accentColorIndex)
        val tb = runCatching { p.getBoolean("w_${appWidgetId}_tb", false) }.getOrDefault(false)
        return TransparentTypoWidgetConfig(
            timeStyle = TypoTimeStyle.fromIndex(ts),
            timeColorIndex = ((tc % COLOR_PRESETS.size) + COLOR_PRESETS.size) % COLOR_PRESETS.size,
            dateStyle = TypoDateStyle.fromIndex(ds),
            accentColorIndex = ((ac % COLOR_PRESETS.size) + COLOR_PRESETS.size) % COLOR_PRESETS.size,
            toolbarVisible = tb,
        )
    }

    fun writeWidgetConfig(context: Context, appWidgetId: Int, config: TransparentTypoWidgetConfig) {
        runCatching {
            prefs(context).edit()
                .putInt("w_${appWidgetId}_ts", config.timeStyle.index)
                .putInt("w_${appWidgetId}_tc", config.timeColorIndex)
                .putInt("w_${appWidgetId}_ds", config.dateStyle.index)
                .putInt("w_${appWidgetId}_ac", config.accentColorIndex)
                .putBoolean("w_${appWidgetId}_tb", config.toolbarVisible)
                .apply()
        }
    }

    fun deleteWidgetConfig(context: Context, appWidgetId: Int) {
        runCatching {
            prefs(context).edit()
                .remove("w_${appWidgetId}_ts")
                .remove("w_${appWidgetId}_tc")
                .remove("w_${appWidgetId}_ds")
                .remove("w_${appWidgetId}_ac")
                .remove("w_${appWidgetId}_tb")
                .apply()
        }
    }

    fun greetingForHour(hour24: Int): String = when (hour24) {
        in 5..11 -> "Morning"
        in 12..16 -> "Afternoon"
        in 17..20 -> "Evening"
        else -> "Night"
    }

    fun formatHHmm(now: ZonedDateTime, use24Hour: Boolean): String {
        val h = if (use24Hour) {
            now.hour
        } else {
            val h12 = now.hour % 12
            if (h12 == 0) 12 else h12
        }
        return String.format(Locale.US, "%02d%02d", h, now.minute)
    }

    /**
     * Renders massive ultra-bold `HHmm` (NO colon) onto a crisp transparent high-DPI [Bitmap]
     * supporting all 4 Xiaomi-style typographic treatments:
     * 0 = Solid Heavy Bold, 1 = Horizontal Cut / Striped, 2 = Hollow Outline, 3 = Tall Condensed.
     */
    fun renderStylizedTimeBitmap(
        hhmm: String,
        style: TypoTimeStyle,
        colorArgb: Int,
    ): Bitmap {
        val widthPx = 760
        val heightPx = 280
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            letterSpacing = when (style) {
                TypoTimeStyle.TALL_CONDENSED -> -0.085f
                TypoTimeStyle.HOLLOW_OUTLINE -> -0.045f
                else -> -0.06f
            }
            textScaleX = when (style) {
                TypoTimeStyle.TALL_CONDENSED -> 0.72f
                TypoTimeStyle.HOLLOW_OUTLINE -> 0.88f
                else -> 0.90f
            }
            textSize = when (style) {
                TypoTimeStyle.TALL_CONDENSED -> 262f
                else -> 244f
            }
            isFakeBoldText = style != TypoTimeStyle.HOLLOW_OUTLINE
            if (style == TypoTimeStyle.HOLLOW_OUTLINE) {
                this.style = Paint.Style.STROKE
                strokeWidth = 9.5f
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            } else {
                this.style = Paint.Style.FILL
            }
        }

        // Fit width gracefully if a system font runs slightly wide
        val bounds = Rect()
        paint.getTextBounds(hhmm, 0, hhmm.length, bounds)
        val maxDrawW = widthPx - 28f
        if (bounds.width() > maxDrawW && bounds.width() > 0) {
            paint.textSize *= (maxDrawW / bounds.width())
            paint.getTextBounds(hhmm, 0, hhmm.length, bounds)
        }

        val x = 10f - bounds.left
        val y = (heightPx + bounds.height()) / 2f - bounds.bottom

        // Draw onto an offscreen layer so PorterDuff.Mode.CLEAR stripes carve clean transparent bands
        val layerId = canvas.saveLayer(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), null)
        canvas.drawText(hhmm, x, y, paint)

        if (style == TypoTimeStyle.HORIZONTAL_STRIPED) {
            val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.TRANSPARENT
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            }
            val top = y + bounds.top
            val bottom = y + bounds.bottom
            val glyphH = (bottom - top).coerceAtLeast(40f)
            val stripeCount = 9
            val step = glyphH / stripeCount
            val cutThickness = step * 0.28f
            for (i in 1 until stripeCount) {
                val cy = top + i * step
                canvas.drawRect(0f, cy - cutThickness * 0.5f, widthPx.toFloat(), cy + cutThickness * 0.5f, clearPaint)
            }
        }
        canvas.restoreToCount(layerId)

        return bitmap
    }

    /**
     * Renders bold `MM/dd` date onto a crisp transparent high-DPI [Bitmap] supporting all 3 styles:
     * 0 = Clean Bold, 1 = Diagonal Stencil Cut, 2 = Outline.
     */
    fun renderStylizedDateBitmap(
        dateText: String,
        style: TypoDateStyle,
        colorArgb: Int,
    ): Bitmap {
        val widthPx = 320
        val heightPx = 92
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
            letterSpacing = -0.03f
            textScaleX = 0.92f
            textSize = 70f
            isFakeBoldText = style != TypoDateStyle.OUTLINE
            if (style == TypoDateStyle.OUTLINE) {
                this.style = Paint.Style.STROKE
                strokeWidth = 3.8f
                strokeJoin = Paint.Join.ROUND
            } else {
                this.style = Paint.Style.FILL
            }
        }

        val bounds = Rect()
        paint.getTextBounds(dateText, 0, dateText.length, bounds)
        val maxDrawW = widthPx - 16f
        if (bounds.width() > maxDrawW && bounds.width() > 0) {
            paint.textSize *= (maxDrawW / bounds.width())
            paint.getTextBounds(dateText, 0, dateText.length, bounds)
        }

        val x = 6f - bounds.left
        val y = (heightPx + bounds.height()) / 2f - bounds.bottom

        val layerId = canvas.saveLayer(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), null)
        canvas.drawText(dateText, x, y, paint)

        if (style == TypoDateStyle.DIAGONAL_STENCIL) {
            val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.TRANSPARENT
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                strokeWidth = 5.5f
                this.style = Paint.Style.STROKE
            }
            var sx = -40f
            while (sx < widthPx + 80f) {
                canvas.drawLine(sx, heightPx.toFloat(), sx + 48f, 0f, clearPaint)
                sx += 26f
            }
        }
        canvas.restoreToCount(layerId)

        return bitmap
    }
}
