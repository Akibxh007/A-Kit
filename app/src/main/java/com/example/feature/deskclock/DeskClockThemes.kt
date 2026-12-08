package com.example.feature.deskclock

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Immutable
data class DeskClockPalette(
    val bgTop: Color,
    val bgBottom: Color,
    val cardTop: Color,
    val cardBottom: Color,
    val cardBorder: Color,
    val hingeColor: Color,
    val hingeTickColor: Color,
    val digitColor: Color,
    val secondaryTextColor: Color,
    val accentColor: Color,
    val dockBackground: Color,
    val isLight: Boolean,
)

fun resolveDeskClockPalette(
    theme: DeskClockTheme,
    appAccentColor: Color,
): DeskClockPalette = when (theme) {
    DeskClockTheme.AMOLED_PURE_BLACK -> DeskClockPalette(
        bgTop = Color(0xFF000000),
        bgBottom = Color(0xFF000000),
        cardTop = Color(0xFF17181D),
        cardBottom = Color(0xFF121318),
        cardBorder = Color(0xFF282B34),
        hingeColor = Color(0xFF343846),
        hingeTickColor = Color(0xFF4B5163),
        digitColor = Color(0xFFF4F6FA),
        secondaryTextColor = Color(0xFF949AA8),
        accentColor = appAccentColor,
        dockBackground = Color(0xE6111317),
        isLight = false,
    )

    DeskClockTheme.CLASSIC_DARK_SLATE -> DeskClockPalette(
        bgTop = Color(0xFF0B0E14),
        bgBottom = Color(0xFF080B10),
        cardTop = Color(0xFF1F242E),
        cardBottom = Color(0xFF191E27),
        cardBorder = Color(0xFF303847),
        hingeColor = Color(0xFF3E485C),
        hingeTickColor = Color(0xFF56637D),
        digitColor = Color(0xFFEEF2F7),
        secondaryTextColor = Color(0xFF94A1B2),
        accentColor = Color(0xFF7CE7A7),
        dockBackground = Color(0xE6151A22),
        isLight = false,
    )

    DeskClockTheme.WARM_CREAM_PAPER -> DeskClockPalette(
        bgTop = Color(0xFFF5EFE4),
        bgBottom = Color(0xFFECE2D1),
        cardTop = Color(0xFFE0D4BF),
        cardBottom = Color(0xFFD6C8B0),
        cardBorder = Color(0xFFC2B194),
        hingeColor = Color(0xFFAC9A7D),
        hingeTickColor = Color(0xFF8F7D61),
        digitColor = Color(0xFF2A221A),
        secondaryTextColor = Color(0xFF6B5C4B),
        accentColor = Color(0xFFB36629),
        dockBackground = Color(0xF0FBF5EB),
        isLight = true,
    )

    DeskClockTheme.CLEAN_MINIMAL_LIGHT -> DeskClockPalette(
        bgTop = Color(0xFFF4F6FA),
        bgBottom = Color(0xFFECEFF5),
        cardTop = Color(0xFFE8ECF2),
        cardBottom = Color(0xFFDFE5EE),
        cardBorder = Color(0xFFCBD4E1),
        hingeColor = Color(0xFFB9C4D4),
        hingeTickColor = Color(0xFF9AA8BC),
        digitColor = Color(0xFF171B22),
        secondaryTextColor = Color(0xFF5B6778),
        accentColor = Color(0xFF1D6CE0),
        dockBackground = Color(0xF2FFFFFF),
        isLight = true,
    )

    DeskClockTheme.MOONLIT_FOREST -> DeskClockPalette(
        bgTop = Color(0xFF082047),
        bgBottom = Color(0xFF0A2E5C),
        cardTop = Color(0xEB0A2352),
        cardBottom = Color(0xF2071A40),
        cardBorder = Color(0x526EA8F5),
        hingeColor = Color(0xCC4B87DC),
        hingeTickColor = Color(0xFF6EA5F2),
        digitColor = Color(0xFFEBF4FF),
        secondaryTextColor = Color(0xFFBDD8F7),
        accentColor = Color(0xFF7EC0FF),
        dockBackground = Color(0xE6081D42),
        isLight = false,
    )

    DeskClockTheme.PURPLE_STARRY_CITY -> DeskClockPalette(
        bgTop = Color(0xFF1C0C42),
        bgBottom = Color(0xFF331868),
        cardTop = Color(0xEB160C32),
        cardBottom = Color(0xF2100826),
        cardBorder = Color(0x52B996FF),
        hingeColor = Color(0xCC8A63D9),
        hingeTickColor = Color(0xFFAE8BF5),
        digitColor = Color(0xFFF1E8FF),
        secondaryTextColor = Color(0xFFCFBDF2),
        accentColor = Color(0xFFC8A4FF),
        dockBackground = Color(0xE6140A2B),
        isLight = false,
    )

    DeskClockTheme.RED_PINE_DUSK -> DeskClockPalette(
        bgTop = Color(0xFF360B18),
        bgBottom = Color(0xFF6B1A22),
        cardTop = Color(0xEB1D0C0E),
        cardBottom = Color(0xF215080A),
        cardBorder = Color(0x52FF8B73),
        hingeColor = Color(0xCCC94B43),
        hingeTickColor = Color(0xFFE86C61),
        digitColor = Color(0xFFFFEAE2),
        secondaryTextColor = Color(0xFFF2BCB0),
        accentColor = Color(0xFFFF8C69),
        dockBackground = Color(0xE61C0A0D),
        isLight = false,
    )

    DeskClockTheme.SNOWY_NIGHT_FOREST -> DeskClockPalette(
        bgTop = Color(0xFF0B1C38),
        bgBottom = Color(0xFF193860),
        cardTop = Color(0xEB0E1E36),
        cardBottom = Color(0xF20A1629),
        cardBorder = Color(0x5295C8F5),
        hingeColor = Color(0xCC5893CC),
        hingeTickColor = Color(0xFF81B6EB),
        digitColor = Color(0xFFEDF6FF),
        secondaryTextColor = Color(0xFFC0D9F2),
        accentColor = Color(0xFF8CC8FF),
        dockBackground = Color(0xE60C1A30),
        isLight = false,
    )

    DeskClockTheme.MISTY_BLUE_MOUNTAINS -> DeskClockPalette(
        bgTop = Color(0xFF152C44),
        bgBottom = Color(0xFF2B5070),
        cardTop = Color(0xEB112438),
        cardBottom = Color(0xF20C1B2B),
        cardBorder = Color(0x5295C3E6),
        hingeColor = Color(0xCC548AB5),
        hingeTickColor = Color(0xFF7CB0D9),
        digitColor = Color(0xFFEEF6FC),
        secondaryTextColor = Color(0xFFC3DAEB),
        accentColor = Color(0xFF8CC6E8),
        dockBackground = Color(0xE60E1F30),
        isLight = false,
    )

    DeskClockTheme.PEACH_SUNSET_BEACH -> DeskClockPalette(
        bgTop = Color(0xFF47253B),
        bgBottom = Color(0xFF9C514B),
        cardTop = Color(0xEB221314),
        cardBottom = Color(0xF21A0E10),
        cardBorder = Color(0x52FFC2A3),
        hingeColor = Color(0xCCDB8360),
        hingeTickColor = Color(0xFFF2A480),
        digitColor = Color(0xFFFFF0E2),
        secondaryTextColor = Color(0xFFF5CCB8),
        accentColor = Color(0xFFFFB48A),
        dockBackground = Color(0xE6201113),
        isLight = false,
    )

    DeskClockTheme.AURORA_NIGHT -> DeskClockPalette(
        bgTop = Color(0xFF040F1C),
        bgBottom = Color(0xFF09222E),
        cardTop = Color(0xEB08181E),
        cardBottom = Color(0xF2051116),
        cardBorder = Color(0x5264F0C2),
        hingeColor = Color(0xCC3AC79B),
        hingeTickColor = Color(0xFF62EBBE),
        digitColor = Color(0xFFE6FFF6),
        secondaryTextColor = Color(0xFFAFE8D9),
        accentColor = Color(0xFF5DF2BE),
        dockBackground = Color(0xE606151B),
        isLight = false,
    )

    DeskClockTheme.RETRO_AMBER -> DeskClockPalette(
        bgTop = Color(0xFF080603),
        bgBottom = Color(0xFF060402),
        cardTop = Color(0xFF1D1609),
        cardBottom = Color(0xFF161006),
        cardBorder = Color(0xFF423015),
        hingeColor = Color(0xFF705016),
        hingeTickColor = Color(0xFF966C1F),
        digitColor = Color(0xFFFFB81C),
        secondaryTextColor = Color(0xFFC9973E),
        accentColor = Color(0xFFFFB81C),
        dockBackground = Color(0xE6171108),
        isLight = false,
    )

    DeskClockTheme.MATCH_APP_ACCENT -> DeskClockPalette(
        bgTop = Color(0xFF0A0D12),
        bgBottom = Color(0xFF07090D),
        cardTop = Color(0xEB141923),
        cardBottom = Color(0xF210141D),
        cardBorder = appAccentColor.copy(alpha = 0.42f),
        hingeColor = appAccentColor.copy(alpha = 0.52f),
        hingeTickColor = appAccentColor.copy(alpha = 0.72f),
        digitColor = Color(
            red = (appAccentColor.red * 0.30f + 0.70f).coerceIn(0f, 1f),
            green = (appAccentColor.green * 0.30f + 0.70f).coerceIn(0f, 1f),
            blue = (appAccentColor.blue * 0.30f + 0.70f).coerceIn(0f, 1f),
            alpha = 1f,
        ),
        secondaryTextColor = Color(0xFFA5B2C2),
        accentColor = appAccentColor,
        dockBackground = Color(0xE612161E),
        isLight = false,
    )
}

@Composable
fun DeskClockBackgroundCanvas(
    theme: DeskClockTheme,
    appAccentColor: Color,
    animate: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val palette = resolveDeskClockPalette(theme, appAccentColor)
    val phase = if (animate && theme.isScenic) {
        val transition = rememberInfiniteTransition(label = "desk_clock_scenic")
        val value by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 20_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "scenic_phase",
        )
        value
    } else {
        0.25f
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawDeskClockThemeScene(
            theme = theme,
            palette = palette,
            phase = phase,
        )
    }
}

private fun DrawScope.drawDeskClockThemeScene(
    theme: DeskClockTheme,
    palette: DeskClockPalette,
    phase: Float,
) {
    drawRect(
        brush = Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom)),
        size = size,
    )

    when (theme) {
        DeskClockTheme.AMOLED_PURE_BLACK,
        DeskClockTheme.CLASSIC_DARK_SLATE,
        DeskClockTheme.CLEAN_MINIMAL_LIGHT,
        -> Unit

        DeskClockTheme.WARM_CREAM_PAPER -> drawWarmCreamPaperTexture()
        DeskClockTheme.RETRO_AMBER -> drawRetroAmberGlow()
        DeskClockTheme.MATCH_APP_ACCENT -> drawMatchAccentGlow(palette.accentColor)
        DeskClockTheme.MOONLIT_FOREST -> drawMoonlitForest(phase)
        DeskClockTheme.PURPLE_STARRY_CITY -> drawPurpleStarryCity(phase)
        DeskClockTheme.RED_PINE_DUSK -> drawRedPineDusk(phase)
        DeskClockTheme.SNOWY_NIGHT_FOREST -> drawSnowyNightForest(phase)
        DeskClockTheme.MISTY_BLUE_MOUNTAINS -> drawMistyBlueMountains(phase)
        DeskClockTheme.PEACH_SUNSET_BEACH -> drawPeachSunsetBeach(phase)
        DeskClockTheme.AURORA_NIGHT -> drawAuroraNight(phase)
    }
}

private fun DrawScope.drawWarmCreamPaperTexture() {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x38FFFBF2), Color.Transparent),
            center = Offset(size.width * 0.5f, size.height * 0.35f),
            radius = size.maxDimension * 0.65f,
        ),
        radius = size.maxDimension * 0.65f,
        center = Offset(size.width * 0.5f, size.height * 0.35f),
    )
}

private fun DrawScope.drawRetroAmberGlow() {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x20FFB300), Color(0x0AFF8F00), Color.Transparent),
            center = Offset(size.width * 0.5f, size.height * 0.5f),
            radius = size.maxDimension * 0.62f,
        ),
        radius = size.maxDimension * 0.62f,
        center = Offset(size.width * 0.5f, size.height * 0.5f),
    )
}

private fun DrawScope.drawMatchAccentGlow(accent: Color) {
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(accent.copy(alpha = 0.18f), accent.copy(alpha = 0.05f), Color.Transparent),
            center = Offset(size.width * 0.5f, size.height * 0.38f),
            radius = size.maxDimension * 0.68f,
        ),
        radius = size.maxDimension * 0.68f,
        center = Offset(size.width * 0.5f, size.height * 0.38f),
    )
}

/**
 * 5. Moonlit Forest — Deep midnight teal-indigo sky, luminous full moon halo,
 * and 3 atmospheric depth layers of misty pine silhouettes.
 */
private fun DrawScope.drawMoonlitForest(phase: Float) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF071E45), Color(0xFF0E3773), Color(0xFF1A5299), Color(0xFF08224A)),
        ),
        size = size,
    )

    // Crisp twinkling stars in upper cerulean sky
    for (i in 0 until 26) {
        val sx = (((i * 67 + 13) % 96) + 2) / 100f * w
        val sy = (((i * 29 + 7) % 48) + 4) / 100f * h
        val alpha = 0.30f + 0.45f * sin(phase * 2.0 * PI + i).toFloat()
        drawCircle(
            color = Color(0xFFE3F4FF).copy(alpha = alpha.coerceIn(0.18f, 0.72f)),
            radius = (1.0f + (i % 2) * 0.65f) * (size.minDimension / 400f).coerceIn(0.6f, 1.6f),
            center = Offset(sx, sy),
        )
    }

    // Luminous full moon + atmospheric halo in upper right sky
    val moonCenter = Offset(w * 0.79f, h * 0.21f)
    val moonR = (size.minDimension * 0.082f).coerceAtLeast(9f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x70DCEFFF), Color(0x2E74B6F7), Color.Transparent),
            center = moonCenter,
            radius = moonR * 4.8f,
        ),
        radius = moonR * 4.8f,
        center = moonCenter,
    )
    drawCircle(color = Color(0xFFF6FBFF), radius = moonR, center = moonCenter)

    // Layer 1 (far misty cerulean ridge + pines)
    drawPineForestLayer(
        baseY = h * 0.72f,
        treeHeightScale = 0.14f,
        count = 22,
        seed = 11,
        color = Color(0xFF15437A),
    )

    // Atmospheric low valley mist
    val drift = sin(phase * 2.0 * PI).toFloat() * w * 0.03f
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color(0x2EAADCEB), Color.Transparent),
            startY = h * 0.62f,
            endY = h * 0.90f,
        ),
        topLeft = Offset(drift, h * 0.62f),
        size = Size(w, h * 0.28f),
    )

    // Layer 2 (mid-ground pines)
    drawPineForestLayer(
        baseY = h * 0.81f,
        treeHeightScale = 0.17f,
        count = 17,
        seed = 23,
        color = Color(0xFF0A1D26),
    )

    // Layer 3 (foreground dark silhouettes)
    drawPineForestLayer(
        baseY = h * 0.91f,
        treeHeightScale = 0.21f,
        count = 13,
        seed = 37,
        color = Color(0xFF040D12),
    )
}

/**
 * 6. Purple Starry City — Deep violet-indigo twilight, twinkling starfield + crescent moon,
 * and distant city skyline silhouette with tiny warm glowing window dots.
 */
private fun DrawScope.drawPurpleStarryCity(phase: Float) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF17093B), Color(0xFF2F1569), Color(0xFF4F2494), Color(0xFF231047)),
        ),
        size = size,
    )

    // Vivid royal violet horizon bloom
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x52B078FF), Color.Transparent),
            center = Offset(w * 0.5f, h * 0.84f),
            radius = size.maxDimension * 0.58f,
        ),
        radius = size.maxDimension * 0.58f,
        center = Offset(w * 0.5f, h * 0.84f),
    )

    // Twinkling multi-size starfield
    for (i in 0 until 46) {
        val sx = (((i * 73 + 17) % 98) + 1) / 100f * w
        val sy = (((i * 37 + 9) % 72) + 3) / 100f * h
        val twinkle = 0.35f + 0.65f * sin(phase * 2.0 * PI + i * 0.85).toFloat()
        val r = (0.9f + (i % 3) * 0.65f) * (size.minDimension / 430f).coerceIn(0.6f, 1.6f)
        drawCircle(
            color = Color(0xFFEEE5FF).copy(alpha = twinkle.coerceIn(0.18f, 0.92f)),
            radius = r,
            center = Offset(sx, sy),
        )
    }

    // Thin crescent moon in upper left
    val moonC = Offset(w * 0.20f, h * 0.20f)
    val moonR = (size.minDimension * 0.055f).coerceAtLeast(7f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x3CE0CCFF), Color.Transparent),
            center = moonC,
            radius = moonR * 3.5f,
        ),
        radius = moonR * 3.5f,
        center = moonC,
    )
    drawCircle(color = Color(0xFFF6EEFF), radius = moonR, center = moonC)
    drawCircle(color = Color(0xFF130B27), radius = moonR * 0.86f, center = Offset(moonC.x + moonR * 0.36f, moonC.y - moonR * 0.14f))

    // Distant skyline layer
    val backBuildings = 18
    val backW = w / backBuildings
    for (i in 0 until backBuildings) {
        val bh = h * (0.10f + ((i * 29 + 7) % 9) * 0.014f)
        drawRect(
            color = Color(0xFF1A0F30),
            topLeft = Offset(i * backW, h - bh),
            size = Size(backW + 1f, bh),
        )
    }

    // Foreground skyline + tiny warm golden window lights
    val frontBuildings = 14
    val frontW = w / frontBuildings
    for (i in 0 until frontBuildings) {
        val bh = h * (0.075f + ((i * 41 + 3) % 8) * 0.015f)
        val bx = i * frontW
        val by = h - bh
        drawRect(
            color = Color(0xFF0C0617),
            topLeft = Offset(bx, by),
            size = Size(frontW + 1f, bh),
        )
        // Warm window dots
        val cols = 3
        val rows = (bh / (h * 0.025f)).toInt().coerceIn(2, 6)
        val winW = (frontW * 0.11f).coerceIn(1.5f, 4.5f)
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                if ((i * 7 + r * 5 + c * 3) % 3 == 0) {
                    val wx = bx + frontW * (0.20f + c * 0.26f)
                    val wy = by + bh * (0.18f + r * (0.72f / rows))
                    drawRect(
                        color = Color(0xFFFFD891).copy(alpha = 0.55f),
                        topLeft = Offset(wx, wy),
                        size = Size(winW, winW * 1.15f),
                    )
                }
            }
        }
    }
}

/**
 * 7. Red Pine Dusk — Crimson, rust & burgundy twilight sky, glowing low sun,
 * layered mountain ridges and dark pine silhouettes.
 */
private fun DrawScope.drawRedPineDusk(phase: Float) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF2C0916),
                Color(0xFF6B1427),
                Color(0xFFC43436),
                Color(0xFFF27B4E),
                Color(0xFF42101A),
            ),
        ),
        size = size,
    )

    val sunY = h * (0.66f + sin(phase * 2.0 * PI).toFloat() * 0.01f)
    val sunCenter = Offset(w * 0.5f, sunY)
    val sunR = size.minDimension * 0.13f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xCCFFE1B2), Color(0x66FF7852), Color.Transparent),
            center = sunCenter,
            radius = sunR * 2.8f,
        ),
        radius = sunR * 2.8f,
        center = sunCenter,
    )
    drawCircle(color = Color(0xFFFFD9A0), radius = sunR * 0.72f, center = sunCenter)

    // Distant ridge
    drawMountainRidge(
        baseY = h * 0.72f,
        peaks = listOf(0.0f to 0.06f, 0.22f to 0.14f, 0.46f to 0.05f, 0.72f to 0.16f, 1.0f to 0.08f),
        color = Color(0xFF42121D),
    )

    // Mid-ridge + pine line
    drawMountainRidge(
        baseY = h * 0.81f,
        peaks = listOf(0.0f to 0.08f, 0.30f to 0.04f, 0.58f to 0.12f, 0.86f to 0.06f, 1.0f to 0.10f),
        color = Color(0xFF280B13),
    )

    drawPineForestLayer(
        baseY = h * 0.90f,
        treeHeightScale = 0.18f,
        count = 16,
        seed = 19,
        color = Color(0xFF130509),
    )
}

/**
 * 8. Snowy Night Forest — Deep arctic blue-slate sky, snow-dusted evergreens,
 * and gentle drifting snowfall bokeh dots.
 */
private fun DrawScope.drawSnowyNightForest(phase: Float) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF0A1933), Color(0xFF17355C), Color(0xFF265382), Color(0xFF122945)),
        ),
        size = size,
    )

    // Soft moonlight wash from above
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x34A8D8FF), Color.Transparent),
            center = Offset(w * 0.32f, h * 0.18f),
            radius = size.maxDimension * 0.55f,
        ),
        radius = size.maxDimension * 0.55f,
        center = Offset(w * 0.32f, h * 0.18f),
    )

    // Far snowy hills
    drawMountainRidge(
        baseY = h * 0.78f,
        peaks = listOf(0.0f to 0.04f, 0.28f to 0.09f, 0.62f to 0.04f, 0.88f to 0.08f, 1.0f to 0.05f),
        color = Color(0xFF1B334B),
    )

    // Layered evergreen forest with subtle snow-frost top edge
    drawPineForestLayer(
        baseY = h * 0.84f,
        treeHeightScale = 0.16f,
        count = 19,
        seed = 29,
        color = Color(0xFF112436),
        snowCapColor = Color(0x44CFE8FF),
    )
    drawPineForestLayer(
        baseY = h * 0.93f,
        treeHeightScale = 0.20f,
        count = 14,
        seed = 43,
        color = Color(0xFF081420),
        snowCapColor = Color(0x55E2F2FF),
    )

    // Drifting soft snowfall bokeh dots
    for (i in 0 until 34) {
        val baseX = ((i * 59 + 11) % 100) / 100f
        val baseY = ((i * 37 + 5) % 100) / 100f
        val y = ((baseY + phase * (0.45f + (i % 3) * 0.18f)) % 1f) * h
        val x = (baseX * w) + sin(phase * 2.0 * PI + i).toFloat() * 10f
        val r = (1.4f + (i % 4) * 1.1f) * (size.minDimension / 420f).coerceIn(0.65f, 1.55f)
        drawCircle(
            color = Color(0xFFEAF6FF).copy(alpha = 0.24f + (i % 3) * 0.18f),
            radius = r,
            center = Offset(x, y),
        )
    }
}

/**
 * 9. Misty Blue Mountains — Calm layered monochrome steel-blue mountain ranges
 * receding into luminous atmospheric fog.
 */
private fun DrawScope.drawMistyBlueMountains(phase: Float) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF152E47), Color(0xFF2B5275), Color(0xFF4B799E), Color(0xFF1C3852)),
        ),
        size = size,
    )

    val drift = sin(phase * 2.0 * PI).toFloat() * w * 0.025f

    // 4 atmospheric mountain ranges separated by soft fog veils
    drawMountainRidge(
        baseY = h * 0.56f,
        peaks = listOf(0.0f to 0.05f, 0.24f to 0.13f, 0.52f to 0.06f, 0.80f to 0.15f, 1.0f to 0.07f),
        color = Color(0xFF2B4A64),
    )
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color(0x30A6CCE6), Color.Transparent),
            startY = h * 0.50f,
            endY = h * 0.68f,
        ),
        topLeft = Offset(drift, h * 0.50f),
        size = Size(w, h * 0.18f),
    )
    drawMountainRidge(
        baseY = h * 0.69f,
        peaks = listOf(0.0f to 0.09f, 0.18f to 0.04f, 0.44f to 0.14f, 0.70f to 0.07f, 0.92f to 0.12f, 1.0f to 0.08f),
        color = Color(0xFF1E374D),
    )
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color(0x2899C2DE), Color.Transparent),
            startY = h * 0.64f,
            endY = h * 0.82f,
        ),
        topLeft = Offset(-drift, h * 0.64f),
        size = Size(w, h * 0.18f),
    )
    drawMountainRidge(
        baseY = h * 0.82f,
        peaks = listOf(0.0f to 0.07f, 0.30f to 0.12f, 0.60f to 0.05f, 0.84f to 0.11f, 1.0f to 0.06f),
        color = Color(0xFF132536),
    )
    drawMountainRidge(
        baseY = h * 0.92f,
        peaks = listOf(0.0f to 0.06f, 0.25f to 0.03f, 0.55f to 0.08f, 0.85f to 0.04f, 1.0f to 0.07f),
        color = Color(0xFF0A1622),
    )
}

/**
 * 10. Peach Sunset Beach — Soft pastel peach, coral & golden dusk sky over a calm
 * reflective twilight ocean horizon with gentle water shimmer.
 */
private fun DrawScope.drawPeachSunsetBeach(phase: Float) {
    val w = size.width
    val h = size.height
    val horizonY = h * 0.64f

    // Vibrant golden-peach-coral dusk sky
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF402342),
                Color(0xFF8C4154),
                Color(0xFFDE7462),
                Color(0xFFFFB584),
                Color(0xFFFFDFAA),
            ),
            startY = 0f,
            endY = horizonY,
        ),
        size = Size(w, horizonY + 2f),
    )

    // Soft setting sun on horizon
    val sunCenter = Offset(w * 0.5f, horizonY - size.minDimension * 0.02f)
    val sunR = size.minDimension * 0.12f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xDDFFF1D0), Color(0x66FFB284), Color.Transparent),
            center = sunCenter,
            radius = sunR * 2.5f,
        ),
        radius = sunR * 2.5f,
        center = sunCenter,
    )
    drawCircle(color = Color(0xFFFFEBC4), radius = sunR * 0.68f, center = sunCenter)

    // Calm reflective ocean below horizon
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF5A313D), Color(0xFF301B27), Color(0xFF190F17)),
            startY = horizonY,
            endY = h,
        ),
        topLeft = Offset(0f, horizonY),
        size = Size(w, h - horizonY),
    )

    // Sun reflection shimmer ripples across water
    for (i in 0 until 11) {
        val t = i / 10f
        val ry = horizonY + (h - horizonY) * (0.06f + t * 0.78f)
        val shimmerShift = sin(phase * 2.0 * PI + i * 0.9).toFloat() * w * 0.015f
        val barW = w * (0.28f - t * 0.16f).coerceAtLeast(0.06f)
        val barH = (2.5f + t * 2.2f).coerceIn(2f, 5f)
        drawRect(
            color = Color(0xFFFFD5A8).copy(alpha = (0.44f - t * 0.30f).coerceAtLeast(0.08f)),
            topLeft = Offset(w * 0.5f - barW * 0.5f + shimmerShift, ry),
            size = Size(barW, barH),
        )
    }
}

/**
 * 11. Aurora Night — Deep starry night with soft vertical northern-lights curtains
 * (emerald fading into teal & violet via multi-stop radial blooms — ZERO harsh diagonal bars)
 * above a dark ridge silhouette.
 */
private fun DrawScope.drawAuroraNight(phase: Float) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF030812), Color(0xFF06131D), Color(0xFF071B22), Color(0xFF040B10)),
        ),
        size = size,
    )

    // Crisp distant stars
    for (i in 0 until 32) {
        val sx = (((i * 71 + 19) % 96) + 2) / 100f * w
        val sy = (((i * 31 + 11) % 60) + 4) / 100f * h
        val alpha = 0.25f + 0.45f * sin(phase * 2.0 * PI + i).toFloat()
        drawCircle(
            color = Color(0xFFE6FFF8).copy(alpha = alpha.coerceIn(0.15f, 0.72f)),
            radius = (0.9f + (i % 3) * 0.5f) * (size.minDimension / 420f).coerceIn(0.6f, 1.5f),
            center = Offset(sx, sy),
        )
    }

    // Soft overlapping vertical northern-lights curtains using radial-feathering columns
    val curtainCount = 9
    for (i in 0 until curtainCount) {
        val frac = (i + 0.5f) / curtainCount
        val sway = sin(phase * 2.0 * PI + i * 0.75).toFloat() * w * 0.035f
        val cx = w * frac + sway
        val topY = h * (0.14f + sin(i * 1.15).toFloat() * 0.08f)
        val height = h * (0.44f + cos(i * 0.9).toFloat() * 0.08f)
        val colW = w * 0.24f

        val topHue = if (i % 2 == 0) Color(0x4E9A6CFF) else Color(0x4845DCFF)
        val midHue = Color(0x623FFFC0)

        drawOval(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    topHue,
                    midHue,
                    Color(0x2E32F0B4),
                    Color.Transparent,
                ),
                startY = topY,
                endY = topY + height,
            ),
            topLeft = Offset(cx - colW * 0.5f, topY),
            size = Size(colW, height),
        )
    }

    // Soft ambient emerald horizon haze
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x303CF2B8), Color(0x1642B8FF), Color.Transparent),
            center = Offset(w * 0.5f, h * 0.48f),
            radius = size.maxDimension * 0.55f,
        ),
        radius = size.maxDimension * 0.55f,
        center = Offset(w * 0.5f, h * 0.48f),
    )

    // Dark mountain & pine silhouette grounding the horizon
    drawMountainRidge(
        baseY = h * 0.84f,
        peaks = listOf(0.0f to 0.06f, 0.26f to 0.12f, 0.54f to 0.05f, 0.82f to 0.13f, 1.0f to 0.07f),
        color = Color(0xFF040D12),
    )
    drawPineForestLayer(
        baseY = h * 0.94f,
        treeHeightScale = 0.14f,
        count = 16,
        seed = 53,
        color = Color(0xFF02070A),
    )
}

private fun DrawScope.drawMountainRidge(
    baseY: Float,
    peaks: List<Pair<Float, Float>>,
    color: Color,
) {
    val w = size.width
    val h = size.height
    val path = Path().apply {
        moveTo(0f, h)
        peaks.forEachIndexed { index, (xFrac, heightFrac) ->
            val px = w * xFrac
            val py = baseY - h * heightFrac
            if (index == 0) {
                lineTo(px, py)
            } else {
                val prev = peaks[index - 1]
                val midX = (w * prev.first + px) * 0.5f
                val midY = ((baseY - h * prev.second) + py) * 0.5f
                quadraticTo(w * prev.first, baseY - h * prev.second, midX, midY)
                lineTo(px, py)
            }
        }
        lineTo(w, h)
        close()
    }
    drawPath(path, color = color)
}

private fun DrawScope.drawPineForestLayer(
    baseY: Float,
    treeHeightScale: Float,
    count: Int,
    seed: Int,
    color: Color,
    snowCapColor: Color? = null,
) {
    val w = size.width
    val h = size.height
    val step = w / count
    // Fill ground beneath trees
    drawRect(
        color = color,
        topLeft = Offset(0f, baseY),
        size = Size(w, (h - baseY).coerceAtLeast(0f)),
    )
    for (i in 0..count) {
        val jitter = ((((i * seed + 7) % 10) - 5) / 10f) * step * 0.35f
        val cx = i * step + jitter
        val treeH = h * (treeHeightScale * (0.72f + ((i * 17 + seed) % 7) * 0.08f))
        val treeW = step * (0.95f + ((i * 13 + seed) % 4) * 0.16f)
        val topY = baseY - treeH

        // 2-tier natural pine silhouette
        val path = Path().apply {
            moveTo(cx, topY)
            lineTo(cx - treeW * 0.38f, topY + treeH * 0.48f)
            lineTo(cx - treeW * 0.20f, topY + treeH * 0.44f)
            lineTo(cx - treeW * 0.58f, baseY + 4f)
            lineTo(cx + treeW * 0.58f, baseY + 4f)
            lineTo(cx + treeW * 0.20f, topY + treeH * 0.44f)
            lineTo(cx + treeW * 0.38f, topY + treeH * 0.48f)
            close()
        }
        drawPath(path, color = color)

        if (snowCapColor != null) {
            val cap = Path().apply {
                moveTo(cx, topY)
                lineTo(cx - treeW * 0.22f, topY + treeH * 0.26f)
                lineTo(cx + treeW * 0.22f, topY + treeH * 0.26f)
                close()
            }
            drawPath(cap, color = snowCapColor)
        }
    }
}

/**
 * Compact horizontal thumbnail for the Hub quick-strip AND dense full-bleed `16:10` showcase card
 * for the 2-column full-screen Theme Picker overlay.
 *
 * Renders the **actual live current time** (`hourText` | `minuteText`) inside tall condensed bold
 * flip tiles with a crisp contrasting center split line filling ~75% of each preview card.
 */
@Composable
fun DeskClockThemeThumbnail(
    theme: DeskClockTheme,
    selected: Boolean,
    appAccentColor: Color,
    onClick: () -> Unit,
    fontFamily: FontFamily = FontFamily.SansSerif,
    hourText: String = "06",
    minuteText: String = "17",
    largeGridCard: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = resolveDeskClockPalette(theme, appAccentColor)
    val corner = if (largeGridCard) 18.dp else 16.dp
    val shape = RoundedCornerShape(corner)

    if (largeGridCard) {
        // Dense full-bleed 16:10 card — zero text-label gutters beneath cards
        BoxWithConstraints(
            modifier = modifier
                .fillMaxWidth()
                .aspectRatio(1.6f)
                .clip(shape)
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) appAccentColor else Color.White.copy(alpha = 0.16f),
                    shape = shape,
                )
                .clickable(onClick = onClick)
                .testTag("desk_clock_theme_${theme.key}"),
        ) {
            DeskClockBackgroundCanvas(
                theme = theme,
                appAccentColor = appAccentColor,
                animate = false,
                modifier = Modifier.fillMaxSize(),
            )

            // Giant live HH | MM condensed bold flip tiles filling ~75% of the preview card
            val tileGap = (maxWidth * 0.045f).coerceIn(6.dp, 10.dp)
            val tileH = (maxHeight * 0.74f).coerceAtLeast(52.dp)
            val tileW = ((maxWidth * 0.80f - tileGap) / 2f).coerceAtMost(tileH * 1.06f)
            val digitSp = (tileH.value * 0.78f).coerceIn(26f, 64f).sp
            val tileCorner = (tileW * 0.16f).coerceIn(8.dp, 14.dp)

            Row(
                modifier = Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(tileGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf(hourText, minuteText).forEach { digits ->
                    Box(
                        modifier = Modifier
                            .size(width = tileW, height = tileH)
                            .shadow(
                                elevation = if (palette.isLight) 4.dp else 8.dp,
                                shape = RoundedCornerShape(tileCorner),
                                ambientColor = Color.Black.copy(alpha = 0.45f),
                                spotColor = Color.Black.copy(alpha = 0.55f),
                            )
                            .clip(RoundedCornerShape(tileCorner))
                            .background(Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom))),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = digits,
                            fontFamily = fontFamily,
                            color = palette.digitColor,
                            fontWeight = FontWeight.Black,
                            fontSize = digitSp,
                            lineHeight = digitSp,
                            letterSpacing = 1.sp,
                            maxLines = 1,
                            softWrap = false,
                            style = TextStyle(
                                fontFeatureSettings = "tnum",
                                platformStyle = PlatformTextStyle(includeFontPadding = false),
                            ),
                            modifier = Modifier.graphicsLayer {
                                scaleX = 0.84f
                                scaleY = 1.06f
                            },
                        )
                        // Clearly visible contrasting center split line
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp)
                                .background(palette.hingeColor),
                        )
                    }
                }
            }

            // Small rounded checkmark badge in bottom-end corner for active theme
            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .size(24.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(appAccentColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected theme ${theme.label}",
                        tint = Color(0xFF070C10),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
    } else {
        // Compact horizontal thumbnail for the Hub quick-strip
        Column(
            modifier = modifier
                .width(136.dp)
                .clip(shape)
                .clickable(onClick = onClick)
                .testTag("desk_clock_theme_${theme.key}"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .clip(shape)
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) appAccentColor else Color.White.copy(alpha = 0.14f),
                        shape = shape,
                    ),
            ) {
                DeskClockBackgroundCanvas(
                    theme = theme,
                    appAccentColor = appAccentColor,
                    animate = false,
                    modifier = Modifier.fillMaxSize(),
                )

                Row(
                    modifier = Modifier.align(Alignment.Center),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    listOf(hourText, minuteText).forEach { digits ->
                        Box(
                            modifier = Modifier
                                .size(width = 48.dp, height = 56.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = digits,
                                fontFamily = fontFamily,
                                color = palette.digitColor,
                                fontWeight = FontWeight.Black,
                                fontSize = 30.sp,
                                lineHeight = 30.sp,
                                letterSpacing = 1.sp,
                                maxLines = 1,
                                softWrap = false,
                                style = TextStyle(
                                    fontFeatureSettings = "tnum",
                                    platformStyle = PlatformTextStyle(includeFontPadding = false),
                                ),
                                modifier = Modifier.graphicsLayer {
                                    scaleX = 0.84f
                                    scaleY = 1.06f
                                },
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(1.8.dp)
                                    .background(palette.hingeColor),
                            )
                        }
                    }
                }

                if (selected) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(6.dp)
                            .size(20.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(appAccentColor),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = "Selected theme",
                            tint = Color(0xFF070C10),
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
            }

            Text(
                text = theme.label,
                color = if (selected) appAccentColor else MaterialTheme.colorScheme.onSurface,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
