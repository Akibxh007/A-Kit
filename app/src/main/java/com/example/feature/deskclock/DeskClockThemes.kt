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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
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
    DeskClockTheme.PURE_AMOLED_BLACK -> DeskClockPalette(
        bgTop = Color(0xFF000000),
        bgBottom = Color(0xFF000000),
        cardTop = Color(0xFF121417),
        cardBottom = Color(0xFF0B0D10),
        cardBorder = Color(0xFF232830),
        hingeColor = Color(0xFF000000),
        digitColor = Color(0xFFF3F6FA),
        secondaryTextColor = Color(0xFF8C97A6),
        accentColor = appAccentColor,
        dockBackground = Color(0xD610141A),
        isLight = false,
    )

    DeskClockTheme.CLASSIC_DARK_SLATE -> DeskClockPalette(
        bgTop = Color(0xFF14181F),
        bgBottom = Color(0xFF0B0E13),
        cardTop = Color(0xFF232933),
        cardBottom = Color(0xFF191E26),
        cardBorder = Color(0xFF343D4B),
        hingeColor = Color(0xFF0A0D12),
        digitColor = Color(0xFFF2F5F8),
        secondaryTextColor = Color(0xFF9AA6B5),
        accentColor = Color(0xFF7CE7A7),
        dockBackground = Color(0xD6181F28),
        isLight = false,
    )

    DeskClockTheme.CLEAN_LIGHT -> DeskClockPalette(
        bgTop = Color(0xFFF3F5F8),
        bgBottom = Color(0xFFE7ECF2),
        cardTop = Color(0xFFFFFFFF),
        cardBottom = Color(0xFFF3F6FA),
        cardBorder = Color(0xFFD2DBE6),
        hingeColor = Color(0xFFD5DDE8),
        digitColor = Color(0xFF161D26),
        secondaryTextColor = Color(0xFF5A6778),
        accentColor = Color(0xFF1D6CE0),
        dockBackground = Color(0xE8FFFFFF),
        isLight = true,
    )

    DeskClockTheme.WARM_CREAM_PAPER -> DeskClockPalette(
        bgTop = Color(0xFFF6EFE2),
        bgBottom = Color(0xFFEADFC9),
        cardTop = Color(0xFFFFFAF0),
        cardBottom = Color(0xFFF3E8D4),
        cardBorder = Color(0xFFD8C7AA),
        hingeColor = Color(0xFFD4C1A3),
        digitColor = Color(0xFF2C2318),
        secondaryTextColor = Color(0xFF73624C),
        accentColor = Color(0xFFB86B28),
        dockBackground = Color(0xECFCF5E8),
        isLight = true,
    )

    DeskClockTheme.MIDNIGHT_NAVY -> DeskClockPalette(
        bgTop = Color(0xFF0A1428),
        bgBottom = Color(0xFF050B17),
        cardTop = Color(0xFF132240),
        cardBottom = Color(0xFF0D182F),
        cardBorder = Color(0xFF284273),
        hingeColor = Color(0xFF050A14),
        digitColor = Color(0xFFEBF3FF),
        secondaryTextColor = Color(0xFF8AA4CF),
        accentColor = Color(0xFF64B5FF),
        dockBackground = Color(0xD80F1D38),
        isLight = false,
    )

    DeskClockTheme.RETRO_AMBER -> DeskClockPalette(
        bgTop = Color(0xFF171008),
        bgBottom = Color(0xFF0D0804),
        cardTop = Color(0xFF261A0E),
        cardBottom = Color(0xFF1B1209),
        cardBorder = Color(0xFF4D3418),
        hingeColor = Color(0xFF0B0603),
        digitColor = Color(0xFFFFB547),
        secondaryTextColor = Color(0xFFC48B44),
        accentColor = Color(0xFFFF981A),
        dockBackground = Color(0xD821150A),
        isLight = false,
    )

    DeskClockTheme.CYBER_NEON -> DeskClockPalette(
        bgTop = Color(0xFF0B061A),
        bgBottom = Color(0xFF040A16),
        cardTop = Color(0xFF15102E),
        cardBottom = Color(0xFF0E1529),
        cardBorder = Color(0xFF39D9FF),
        hingeColor = Color(0xFF05040E),
        digitColor = Color(0xFF7CF7FF),
        secondaryTextColor = Color(0xFFD28CFF),
        accentColor = Color(0xFFFF4EDB),
        dockBackground = Color(0xD8140F2B),
        isLight = false,
    )

    DeskClockTheme.MATCH_APP_ACCENT -> DeskClockPalette(
        bgTop = Color(0xFF0E141B),
        bgBottom = Color(0xFF080C12),
        cardTop = Color(0xFF19222C),
        cardBottom = Color(0xFF121922),
        cardBorder = appAccentColor.copy(alpha = 0.45f),
        hingeColor = Color(0xFF080B10),
        digitColor = appAccentColor,
        secondaryTextColor = Color(0xFFA6B8C9),
        accentColor = appAccentColor,
        dockBackground = Color(0xD8121A24),
        isLight = false,
    )

    DeskClockTheme.MOONLIT_FOREST -> DeskClockPalette(
        bgTop = Color(0xFF0C1829),
        bgBottom = Color(0xFF07111C),
        cardTop = Color(0xCC132234),
        cardBottom = Color(0xCC0C1726),
        cardBorder = Color(0x55A7D5FF),
        hingeColor = Color(0xCC060D16),
        digitColor = Color(0xFFEFF7FF),
        secondaryTextColor = Color(0xFFB0C9E2),
        accentColor = Color(0xFF8CD8FF),
        dockBackground = Color(0xCC0D1B2C),
        isLight = false,
    )

    DeskClockTheme.STARRY_NIGHT -> DeskClockPalette(
        bgTop = Color(0xFF070B1E),
        bgBottom = Color(0xFF030510),
        cardTop = Color(0xCC111936),
        cardBottom = Color(0xCC0A0F24),
        cardBorder = Color(0x559BB6FF),
        hingeColor = Color(0xCC030510),
        digitColor = Color(0xFFF3F6FF),
        secondaryTextColor = Color(0xFFA5B5DF),
        accentColor = Color(0xFFA6C8FF),
        dockBackground = Color(0xCC0D142E),
        isLight = false,
    )

    DeskClockTheme.SUNSET_HORIZON -> DeskClockPalette(
        bgTop = Color(0xFF2E173B),
        bgBottom = Color(0xFF1C0E22),
        cardTop = Color(0xCC3B1D36),
        cardBottom = Color(0xCC241126),
        cardBorder = Color(0x66FF9D6C),
        hingeColor = Color(0xCC150A18),
        digitColor = Color(0xFFFFEFE3),
        secondaryTextColor = Color(0xFFFFC19E),
        accentColor = Color(0xFFFF965E),
        dockBackground = Color(0xCC2A132C),
        isLight = false,
    )

    DeskClockTheme.OCEAN_MIST -> DeskClockPalette(
        bgTop = Color(0xFF082633),
        bgBottom = Color(0xFF04141D),
        cardTop = Color(0xCC0E3342),
        cardBottom = Color(0xCC09222E),
        cardBorder = Color(0x556CE6E0),
        hingeColor = Color(0xCC041118),
        digitColor = Color(0xFFEAFCFF),
        secondaryTextColor = Color(0xFF9CD8DE),
        accentColor = Color(0xFF56E3D7),
        dockBackground = Color(0xCC092430),
        isLight = false,
    )

    DeskClockTheme.AURORA_GLOW -> DeskClockPalette(
        bgTop = Color(0xFF061621),
        bgBottom = Color(0xFF050A14),
        cardTop = Color(0xCC0F2230),
        cardBottom = Color(0xCC0A1522),
        cardBorder = Color(0x666BF5C8),
        hingeColor = Color(0xCC040910),
        digitColor = Color(0xFFF0FFF9),
        secondaryTextColor = Color(0xFF9EE4D4),
        accentColor = Color(0xFF57F2B8),
        dockBackground = Color(0xCC0A1A26),
        isLight = false,
    )

    DeskClockTheme.SAKURA_DUSK -> DeskClockPalette(
        bgTop = Color(0xFF2A162D),
        bgBottom = Color(0xFF150B1A),
        cardTop = Color(0xCC3B1E3E),
        cardBottom = Color(0xCC231228),
        cardBorder = Color(0x66FFB2D0),
        hingeColor = Color(0xCC130917),
        digitColor = Color(0xFFFFF2F7),
        secondaryTextColor = Color(0xFFF3B8D1),
        accentColor = Color(0xFFFF9EC6),
        dockBackground = Color(0xCC29142E),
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
                animation = tween(durationMillis = 16_000, easing = LinearEasing),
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
    // Base backdrop gradient
    drawRect(
        brush = Brush.verticalGradient(listOf(palette.bgTop, palette.bgBottom)),
        size = size,
    )

    when (theme) {
        DeskClockTheme.MATCH_APP_ACCENT -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.accentColor.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.35f),
                    radius = size.maxDimension * 0.65f,
                ),
                radius = size.maxDimension * 0.65f,
                center = Offset(size.width * 0.5f, size.height * 0.35f),
            )
        }

        DeskClockTheme.CYBER_NEON -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x38FF4EDB), Color.Transparent),
                    center = Offset(size.width * 0.2f, size.height * 0.25f),
                    radius = size.maxDimension * 0.55f,
                ),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0x3039D9FF), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.78f),
                    radius = size.maxDimension * 0.55f,
                ),
            )
        }

        DeskClockTheme.MOONLIT_FOREST -> drawMoonlitForest(phase)
        DeskClockTheme.STARRY_NIGHT -> drawStarryNight(phase)
        DeskClockTheme.SUNSET_HORIZON -> drawSunsetHorizon(phase)
        DeskClockTheme.OCEAN_MIST -> drawOceanMist(phase)
        DeskClockTheme.AURORA_GLOW -> drawAuroraGlow(phase)
        DeskClockTheme.SAKURA_DUSK -> drawSakuraDusk(phase)
        else -> Unit
    }
}

private fun DrawScope.drawMoonlitForest(phase: Float) {
    val w = size.width
    val h = size.height
    val moonCenter = Offset(w * 0.78f, h * 0.22f)
    val moonRadius = (size.minDimension * 0.085f).coerceAtLeast(10f)

    // Atmospheric moon halo
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x55CFEAFF), Color(0x1889C4FF), Color.Transparent),
            center = moonCenter,
            radius = moonRadius * 4.2f,
        ),
        radius = moonRadius * 4.2f,
        center = moonCenter,
    )
    drawCircle(color = Color(0xFFF2F9FF), radius = moonRadius, center = moonCenter)

    // Distant ridge
    val backRidge = Path().apply {
        moveTo(0f, h)
        lineTo(0f, h * 0.68f)
        quadraticTo(w * 0.25f, h * 0.58f, w * 0.52f, h * 0.66f)
        quadraticTo(w * 0.78f, h * 0.73f, w, h * 0.60f)
        lineTo(w, h)
        close()
    }
    drawPath(backRidge, color = Color(0xFF0E2136))

    // Subtle mist glow
    val mistDrift = sin(phase * 2f * PI).toFloat() * w * 0.04f
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color(0x2899D0FF), Color.Transparent),
            startY = h * 0.58f,
            endY = h * 0.86f,
        ),
        topLeft = Offset(mistDrift, h * 0.58f),
        size = size.copy(height = h * 0.28f),
    )

    // Pine tree silhouettes along bottom horizon
    val treeCount = 16
    val step = w / treeCount
    val treeColor = Color(0xFF050D17)
    for (i in 0..treeCount) {
        val cx = i * step + (if (i % 2 == 0) step * 0.2f else -step * 0.1f)
        val treeH = h * (0.14f + ((i * 37) % 10) * 0.014f)
        val treeW = step * (0.85f + ((i * 19) % 5) * 0.1f)
        val treePath = Path().apply {
            moveTo(cx, h - treeH)
            lineTo(cx - treeW * 0.55f, h)
            lineTo(cx + treeW * 0.55f, h)
            close()
        }
        drawPath(treePath, color = treeColor)
    }
}

private fun DrawScope.drawStarryNight(phase: Float) {
    val w = size.width
    val h = size.height
    // Soft diagonal nebula veil
    drawLine(
        brush = Brush.linearGradient(
            colors = listOf(Color.Transparent, Color(0x22688CFF), Color(0x1EA67BFF), Color.Transparent),
            start = Offset(0f, h * 0.8f),
            end = Offset(w, h * 0.15f),
        ),
        start = Offset(0f, h * 0.8f),
        end = Offset(w, h * 0.15f),
        strokeWidth = size.minDimension * 0.36f,
    )

    // Deterministic twinkling starfield (44 stars)
    for (i in 0 until 44) {
        val sx = (((i * 73 + 19) % 100) / 100f) * w
        val sy = (((i * 41 + 11) % 100) / 100f) * h * 0.86f
        val twinkle = 0.45f + 0.55f * sin((phase * 2f * PI + i * 0.7)).toFloat()
        val r = (1.1f + (i % 3) * 0.75f) * (size.minDimension / 420f).coerceIn(0.6f, 1.8f)
        drawCircle(
            color = Color(0xFFE6EEFF).copy(alpha = twinkle.coerceIn(0.2f, 0.95f)),
            radius = r,
            center = Offset(sx, sy),
        )
    }
}

private fun DrawScope.drawSunsetHorizon(phase: Float) {
    val w = size.width
    val h = size.height
    // Warm dusk sky gradient
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color(0xFF1F1133),
                Color(0xFF6B284C),
                Color(0xFFD9644A),
                Color(0xFFFFB266),
            ),
            startY = 0f,
            endY = h * 0.76f,
        ),
        size = size,
    )

    val sunCenter = Offset(w * 0.5f, h * (0.64f + sin(phase * 2f * PI).toFloat() * 0.015f))
    val sunR = size.minDimension * 0.16f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFFFFE5A8), Color(0xAAFF965E), Color.Transparent),
            center = sunCenter,
            radius = sunR * 2.2f,
        ),
        radius = sunR * 2.2f,
        center = sunCenter,
    )
    drawCircle(color = Color(0xFFFFDF9B), radius = sunR * 0.78f, center = sunCenter)

    // Layered dusk mountains
    val backMtn = Path().apply {
        moveTo(0f, h)
        lineTo(0f, h * 0.72f)
        lineTo(w * 0.24f, h * 0.58f)
        lineTo(w * 0.48f, h * 0.70f)
        lineTo(w * 0.74f, h * 0.56f)
        lineTo(w, h * 0.69f)
        lineTo(w, h)
        close()
    }
    drawPath(backMtn, color = Color(0xFF321633))

    val frontMtn = Path().apply {
        moveTo(0f, h)
        lineTo(0f, h * 0.80f)
        lineTo(w * 0.30f, h * 0.68f)
        lineTo(w * 0.62f, h * 0.80f)
        lineTo(w * 0.88f, h * 0.70f)
        lineTo(w, h * 0.78f)
        lineTo(w, h)
        close()
    }
    drawPath(frontMtn, color = Color(0xFF1A0B1F))
}

private fun DrawScope.drawOceanMist(phase: Float) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF0A2D3D), Color(0xFF082230), Color(0xFF04121B)),
        ),
        size = size,
    )

    val layers = listOf(
        Triple(0.62f, Color(0x3656E3D7), 1.0f),
        Triple(0.72f, Color(0x4535B8C4), -1.3f),
        Triple(0.83f, Color(0x66126B82), 1.6f),
    )
    layers.forEachIndexed { idx, (baseYFrac, color, speed) ->
        val path = Path().apply {
            val baseY = h * baseYFrac
            val amp = h * (0.025f + idx * 0.008f)
            moveTo(0f, h)
            lineTo(0f, baseY)
            val steps = 20
            for (s in 0..steps) {
                val x = (s.toFloat() / steps) * w
                val theta = (s.toFloat() / steps) * 2f * PI + phase * 2f * PI * speed + idx
                val y = baseY + sin(theta).toFloat() * amp
                lineTo(x, y)
            }
            lineTo(w, h)
            close()
        }
        drawPath(path, color = color)
    }
}

private fun DrawScope.drawAuroraGlow(phase: Float) {
    val w = size.width
    val h = size.height
    val shift = sin(phase * 2f * PI).toFloat() * w * 0.08f

    // Ribbon 1: Emerald -> Cyan
    val ribbon1 = Path().apply {
        moveTo(-w * 0.1f, h * 0.42f)
        cubicTo(
            w * 0.25f + shift, h * 0.12f,
            w * 0.65f - shift, h * 0.54f,
            w * 1.1f, h * 0.20f,
        )
        lineTo(w * 1.1f, h * 0.48f)
        cubicTo(
            w * 0.65f - shift, h * 0.72f,
            w * 0.25f + shift, h * 0.34f,
            -w * 0.1f, h * 0.64f,
        )
        close()
    }
    drawPath(
        path = ribbon1,
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                Color(0x4844F2B5),
                Color(0x4042C8FF),
                Color(0x36A56EFF),
                Color.Transparent,
            ),
        ),
    )

    // Ribbon 2: Violet -> Mint glow
    val ribbon2 = Path().apply {
        moveTo(-w * 0.1f, h * 0.24f)
        cubicTo(
            w * 0.35f - shift, h * 0.46f,
            w * 0.70f + shift, h * 0.10f,
            w * 1.1f, h * 0.36f,
        )
        lineTo(w * 1.1f, h * 0.56f)
        cubicTo(
            w * 0.70f + shift, h * 0.28f,
            w * 0.35f - shift, h * 0.66f,
            -w * 0.1f, h * 0.44f,
        )
        close()
    }
    drawPath(
        path = ribbon2,
        brush = Brush.horizontalGradient(
            colors = listOf(
                Color.Transparent,
                Color(0x388B68FF),
                Color(0x444BF5C2),
                Color.Transparent,
            ),
        ),
    )
}

private fun DrawScope.drawSakuraDusk(phase: Float) {
    val w = size.width
    val h = size.height
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF281330), Color(0xFF471F46), Color(0xFF1A0C20)),
        ),
        size = size,
    )
    // Soft twilight moon glow
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(Color(0x40FFC4DE), Color.Transparent),
            center = Offset(w * 0.24f, h * 0.24f),
            radius = size.maxDimension * 0.48f,
        ),
    )
    // Drifting sakura petals
    for (i in 0 until 22) {
        val baseX = ((i * 53 + 17) % 100) / 100f
        val baseY = ((i * 31 + 7) % 100) / 100f
        val px = ((baseX + phase * (0.35f + (i % 3) * 0.12f)) % 1.0f) * w
        val py = ((baseY + phase * (0.55f + (i % 4) * 0.10f)) % 1.0f) * h
        val sway = cos((phase * 2f * PI + i)).toFloat() * 8f
        val petalR = (3.2f + (i % 3) * 1.6f) * (size.minDimension / 420f).coerceIn(0.65f, 1.5f)
        drawCircle(
            color = Color(0xFFFFB7D5).copy(alpha = 0.55f + (i % 3) * 0.14f),
            radius = petalR,
            center = Offset(px + sway, py),
        )
    }
}

@Composable
fun DeskClockThemeThumbnail(
    theme: DeskClockTheme,
    selected: Boolean,
    appAccentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = resolveDeskClockPalette(theme, appAccentColor)
    Column(
        modifier = modifier
            .width(118.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("desk_clock_theme_${theme.key}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(78.dp)
                .clip(RoundedCornerShape(18.dp))
                .border(
                    width = if (selected) 2.2.dp else 1.dp,
                    color = if (selected) appAccentColor else palette.cardBorder.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(18.dp),
                ),
        ) {
            DeskClockBackgroundCanvas(
                theme = theme,
                appAccentColor = appAccentColor,
                animate = false,
                modifier = Modifier.fillMaxSize(),
            )
            // Mini flip cards inside thumbnail
            Row(
                modifier = Modifier.align(Alignment.Center),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                listOf("09", "41").forEach { digits ->
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Brush.verticalGradient(listOf(palette.cardTop, palette.cardBottom)))
                            .border(0.75.dp, palette.cardBorder.copy(alpha = 0.7f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = digits,
                            color = palette.digitColor,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            maxLines = 1,
                        )
                    }
                }
            }

            if (selected) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(appAccentColor),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected theme",
                        tint = Color.Black,
                        modifier = Modifier.size(13.dp),
                    )
                }
            }
        }

        Text(
            text = theme.label,
            color = if (selected) appAccentColor else androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
