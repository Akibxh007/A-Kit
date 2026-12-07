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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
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
        cardTop = Color(0xFF161618),
        cardBottom = Color(0xFF121214),
        cardBorder = Color(0xFF232428),
        hingeColor = Color(0xFF000000),
        hingeTickColor = Color(0xFF2B2C32),
        digitColor = Color(0xFFF2F2F2),
        secondaryTextColor = Color(0xFF90949E),
        accentColor = appAccentColor,
        dockBackground = Color(0xDD111317),
        isLight = false,
    )

    DeskClockTheme.CLASSIC_DARK_SLATE -> DeskClockPalette(
        bgTop = Color(0xFF0D1015),
        bgBottom = Color(0xFF0A0C11),
        cardTop = Color(0xFF1E222B),
        cardBottom = Color(0xFF191D25),
        cardBorder = Color(0xFF2B313E),
        hingeColor = Color(0xFF090B0F),
        hingeTickColor = Color(0xFF343B49),
        digitColor = Color(0xFFE8ECF2),
        secondaryTextColor = Color(0xFF8F9AA9),
        accentColor = Color(0xFF7CE7A7),
        dockBackground = Color(0xDD151A22),
        isLight = false,
    )

    DeskClockTheme.WARM_CREAM_PAPER -> DeskClockPalette(
        bgTop = Color(0xFFF4EDE2),
        bgBottom = Color(0xFFECE2D2),
        cardTop = Color(0xFFE8DEC9),
        cardBottom = Color(0xFFE2D5BE),
        cardBorder = Color(0xFFD0C1A7),
        hingeColor = Color(0xFFCBBBA0),
        hingeTickColor = Color(0xFFB5A285),
        digitColor = Color(0xFF2A241E),
        secondaryTextColor = Color(0xFF6E5F4E),
        accentColor = Color(0xFFB36629),
        dockBackground = Color(0xEEFBF5EB),
        isLight = true,
    )

    DeskClockTheme.CLEAN_MINIMAL_LIGHT -> DeskClockPalette(
        bgTop = Color(0xFFF2F4F8),
        bgBottom = Color(0xFFEAEFF5),
        cardTop = Color(0xFFFFFFFF),
        cardBottom = Color(0xFFF8FAFC),
        cardBorder = Color(0xFFD5DCE6),
        hingeColor = Color(0xFFDCE2EB),
        hingeTickColor = Color(0xFFBFC8D6),
        digitColor = Color(0xFF1A1D21),
        secondaryTextColor = Color(0xFF5F6B7A),
        accentColor = Color(0xFF1D6CE0),
        dockBackground = Color(0xF0FFFFFF),
        isLight = true,
    )

    DeskClockTheme.MOONLIT_FOREST -> DeskClockPalette(
        bgTop = Color(0xFF07131E),
        bgBottom = Color(0xFF091B24),
        cardTop = Color(0xD40E1F26),
        cardBottom = Color(0xD40A171D),
        cardBorder = Color(0x3D88C6D6),
        hingeColor = Color(0xE8040C10),
        hingeTickColor = Color(0xFF274552),
        digitColor = Color(0xFFF0F7FA),
        secondaryTextColor = Color(0xFFB2CDD9),
        accentColor = Color(0xFF8BD4E8),
        dockBackground = Color(0xD90A1820),
        isLight = false,
    )

    DeskClockTheme.PURPLE_STARRY_CITY -> DeskClockPalette(
        bgTop = Color(0xFF120B24),
        bgBottom = Color(0xFF21123A),
        cardTop = Color(0xD41B122E),
        cardBottom = Color(0xD4140D23),
        cardBorder = Color(0x3DB99CFF),
        hingeColor = Color(0xE80A0614),
        hingeTickColor = Color(0xFF3E2C61),
        digitColor = Color(0xFFF3EEFF),
        secondaryTextColor = Color(0xFFC3B3E3),
        accentColor = Color(0xFFC4A1FF),
        dockBackground = Color(0xD9160E26),
        isLight = false,
    )

    DeskClockTheme.RED_PINE_DUSK -> DeskClockPalette(
        bgTop = Color(0xFF220C14),
        bgBottom = Color(0xFF42151B),
        cardTop = Color(0xD4261015),
        cardBottom = Color(0xD41C0B0F),
        cardBorder = Color(0x3DFF9A85),
        hingeColor = Color(0xE8100508),
        hingeTickColor = Color(0xFF52252C),
        digitColor = Color(0xFFFFF3EC),
        secondaryTextColor = Color(0xFFE6B6A8),
        accentColor = Color(0xFFFF906E),
        dockBackground = Color(0xD9210D12),
        isLight = false,
    )

    DeskClockTheme.SNOWY_NIGHT_FOREST -> DeskClockPalette(
        bgTop = Color(0xFF0A1424),
        bgBottom = Color(0xFF15273E),
        cardTop = Color(0xD4122031),
        cardBottom = Color(0xD40D1826),
        cardBorder = Color(0x3D9DC8F0),
        hingeColor = Color(0xE8060D16),
        hingeTickColor = Color(0xFF314D6B),
        digitColor = Color(0xFFF2F8FF),
        secondaryTextColor = Color(0xFFB3CCE3),
        accentColor = Color(0xFF8CC8FF),
        dockBackground = Color(0xD90E1B2B),
        isLight = false,
    )

    DeskClockTheme.MISTY_BLUE_MOUNTAINS -> DeskClockPalette(
        bgTop = Color(0xFF132436),
        bgBottom = Color(0xFF264159),
        cardTop = Color(0xD4152434),
        cardBottom = Color(0xD40F1B28),
        cardBorder = Color(0x3D97BDD9),
        hingeColor = Color(0xE808111A),
        hingeTickColor = Color(0xFF34516B),
        digitColor = Color(0xFFF3F8FC),
        secondaryTextColor = Color(0xFFBBD1E3),
        accentColor = Color(0xFF8CC6E8),
        dockBackground = Color(0xD9101E2B),
        isLight = false,
    )

    DeskClockTheme.PEACH_SUNSET_BEACH -> DeskClockPalette(
        bgTop = Color(0xFF3B2431),
        bgBottom = Color(0xFF7D4949),
        cardTop = Color(0xD4281A18),
        cardBottom = Color(0xD41E1311),
        cardBorder = Color(0x3DFFC4A8),
        hingeColor = Color(0xE8120A09),
        hingeTickColor = Color(0xFF543833),
        digitColor = Color(0xFFFFF5EB),
        secondaryTextColor = Color(0xFFF0C9B8),
        accentColor = Color(0xFFFFB48A),
        dockBackground = Color(0xD9241715),
        isLight = false,
    )

    DeskClockTheme.AURORA_NIGHT -> DeskClockPalette(
        bgTop = Color(0xFF040B12),
        bgBottom = Color(0xFF07161E),
        cardTop = Color(0xD40C171C),
        cardBottom = Color(0xD4081115),
        cardBorder = Color(0x3D6CF0C2),
        hingeColor = Color(0xE803080A),
        hingeTickColor = Color(0xFF234648),
        digitColor = Color(0xFFEFFFF9),
        secondaryTextColor = Color(0xFFA6DDD0),
        accentColor = Color(0xFF5DF2BE),
        dockBackground = Color(0xD9081318),
        isLight = false,
    )

    DeskClockTheme.RETRO_AMBER -> DeskClockPalette(
        bgTop = Color(0xFF090704),
        bgBottom = Color(0xFF070503),
        cardTop = Color(0xFF1C160B),
        cardBottom = Color(0xFF161108),
        cardBorder = Color(0xFF382A14),
        hingeColor = Color(0xFF060402),
        hingeTickColor = Color(0xFF4A371A),
        digitColor = Color(0xFFFFB300),
        secondaryTextColor = Color(0xFFC4923A),
        accentColor = Color(0xFFFFB300),
        dockBackground = Color(0xDD171108),
        isLight = false,
    )

    DeskClockTheme.MATCH_APP_ACCENT -> DeskClockPalette(
        bgTop = Color(0xFF0B0D12),
        bgBottom = Color(0xFF080A0E),
        cardTop = Color(0xFF171B23),
        cardBottom = Color(0xFF12161D),
        cardBorder = appAccentColor.copy(alpha = 0.35f),
        hingeColor = Color(0xFF07090D),
        hingeTickColor = appAccentColor.copy(alpha = 0.42f),
        digitColor = Color(
            red = (appAccentColor.red * 0.45f + 0.55f).coerceIn(0f, 1f),
            green = (appAccentColor.green * 0.45f + 0.55f).coerceIn(0f, 1f),
            blue = (appAccentColor.blue * 0.45f + 0.55f).coerceIn(0f, 1f),
            alpha = 1f,
        ),
        secondaryTextColor = Color(0xFF9EAAB8),
        accentColor = appAccentColor,
        dockBackground = Color(0xDD12161E),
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
            colors = listOf(Color(0xFF06101B), Color(0xFF0B2230), Color(0xFF102E3B), Color(0xFF07161E)),
        ),
        size = size,
    )

    // Delicate faint stars in upper sky
    for (i in 0 until 24) {
        val sx = (((i * 67 + 13) % 96) + 2) / 100f * w
        val sy = (((i * 29 + 7) % 48) + 4) / 100f * h
        val alpha = 0.22f + 0.35f * sin(phase * 2.0 * PI + i).toFloat()
        drawCircle(
            color = Color(0xFFD7EEFF).copy(alpha = alpha.coerceIn(0.12f, 0.55f)),
            radius = (0.9f + (i % 2) * 0.6f) * (size.minDimension / 420f).coerceIn(0.6f, 1.5f),
            center = Offset(sx, sy),
        )
    }

    // Glowing full moon in upper right sky
    val moonCenter = Offset(w * 0.78f, h * 0.22f)
    val moonR = (size.minDimension * 0.075f).coerceAtLeast(8f)
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x52D8F2FF), Color(0x208AC8E0), Color.Transparent),
            center = moonCenter,
            radius = moonR * 4.8f,
        ),
        radius = moonR * 4.8f,
        center = moonCenter,
    )
    drawCircle(color = Color(0xFFF3FAFF), radius = moonR, center = moonCenter)

    // Layer 1 (far misty ridge + pines)
    drawPineForestLayer(
        baseY = h * 0.72f,
        treeHeightScale = 0.14f,
        count = 22,
        seed = 11,
        color = Color(0xFF12303D),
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
            colors = listOf(Color(0xFF0D071C), Color(0xFF1B1036), Color(0xFF2D194E), Color(0xFF180D2B)),
        ),
        size = size,
    )

    // Subtle twilight horizon bloom
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x368D5CE6), Color.Transparent),
            center = Offset(w * 0.5f, h * 0.86f),
            radius = size.maxDimension * 0.55f,
        ),
        radius = size.maxDimension * 0.55f,
        center = Offset(w * 0.5f, h * 0.86f),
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
                Color(0xFF1E0912),
                Color(0xFF4D1422),
                Color(0xFF9C2E32),
                Color(0xFFD96443),
                Color(0xFF330E16),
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
            colors = listOf(Color(0xFF08111F), Color(0xFF112338), Color(0xFF1C3852), Color(0xFF0E1E2E)),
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
            colors = listOf(Color(0xFF102030), Color(0xFF213C54), Color(0xFF3A5C75), Color(0xFF172B3D)),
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

    // Dusk sky
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF312036),
                Color(0xFF6B3949),
                Color(0xFFC46A5E),
                Color(0xFFF5A97E),
                Color(0xFFFFD4A3),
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

        val topHue = if (i % 2 == 0) Color(0x36865CFF) else Color(0x323CD2FF)
        val midHue = Color(0x463AF0B0)

        drawOval(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Transparent,
                    topHue,
                    midHue,
                    Color(0x1E2EE6A8),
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
 * Compact horizontal thumbnail for the Hub quick-strip AND full 16:10 showcase card for the
 * 2-column full-screen Theme Picker overlay. Renders crisp miniature `23 | 45` matte flip cards
 * over the theme's live Compose Canvas art.
 */
@Composable
fun DeskClockThemeThumbnail(
    theme: DeskClockTheme,
    selected: Boolean,
    appAccentColor: Color,
    onClick: () -> Unit,
    fontFamily: FontFamily = FontFamily.SansSerif,
    largeGridCard: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val palette = resolveDeskClockPalette(theme, appAccentColor)
    val corner = if (largeGridCard) 20.dp else 16.dp

    Column(
        modifier = modifier
            .let { if (largeGridCard) it.fillMaxWidth() else it.width(136.dp) }
            .clip(RoundedCornerShape(corner))
            .clickable(onClick = onClick)
            .testTag("desk_clock_theme_${theme.key}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .let { if (largeGridCard) it.aspectRatio(1.6f) else it.height(84.dp) }
                .clip(RoundedCornerShape(corner))
                .border(
                    width = if (selected) 2.5.dp else 1.dp,
                    color = if (selected) appAccentColor else Color.White.copy(alpha = 0.14f),
                    shape = RoundedCornerShape(corner),
                ),
        ) {
            DeskClockBackgroundCanvas(
                theme = theme,
                appAccentColor = appAccentColor,
                animate = false,
                modifier = Modifier.fillMaxSize(),
            )

            // Crisp miniature `23 | 45` matte split-flap cards
            Row(
                modifier = Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(if (largeGridCard) 8.dp else 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val tileW = if (largeGridCard) 54.dp else 40.dp
                val tileH = if (largeGridCard) 58.dp else 44.dp
                val digitSp = if (largeGridCard) 28.sp else 20.sp
                val tileCorner = if (largeGridCard) 11.dp else 9.dp

                listOf("23", "45").forEach { digits ->
                    Box(
                        modifier = Modifier
                            .size(width = tileW, height = tileH)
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
                            letterSpacing = (-1).sp,
                            maxLines = 1,
                            softWrap = false,
                            style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                        )
                        // Subtle mechanical center split line
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.5.dp)
                                .background(palette.hingeColor.copy(alpha = if (palette.isLight) 0.72f else 0.90f)),
                        )
                    }
                }
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                        .size(if (largeGridCard) 24.dp else 20.dp)
                        .clip(CircleShape)
                        .background(appAccentColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected theme",
                        tint = Color(0xFF070C10),
                        modifier = Modifier.size(if (largeGridCard) 15.dp else 13.dp),
                    )
                }
            }
        }

        Text(
            text = theme.label,
            color = if (selected) {
                appAccentColor
            } else if (largeGridCard) {
                Color(0xFFE6ECF2)
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = if (largeGridCard) 13.sp else 11.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
