package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppUiStyle
import com.example.ui.theme.LocalAKitDesign
import com.example.ui.theme.MonoLabelStyle

/**
 * Multi-Style UI Design Engine supporting 11 distinct visual architectures across Light & Dark modes,
 * engineered for steady 60fps rendering on mid-range GPUs (Snapdragon 685) with zero per-card blur.
 */

@Composable
fun activeAppUiStyle(): AppUiStyle = LocalAKitDesign.current.uiStyle

@Composable
fun isAkitDarkTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.45f

fun resolveStyleShape(
    style: AppUiStyle,
    fallbackShape: Shape,
    isPill: Boolean = false,
): Shape {
    if (isPill) {
        return when (style) {
            AppUiStyle.CARBON_DESIGN -> RoundedCornerShape(3.dp)
            AppUiStyle.FLUENT_DESIGN -> RoundedCornerShape(8.dp)
            AppUiStyle.MATERIAL_UI -> RoundedCornerShape(10.dp)
            else -> fallbackShape
        }
    }
    return when (style) {
        AppUiStyle.LIQUID_GLASS -> RoundedCornerShape(24.dp)
        AppUiStyle.GLASSMORPHISM -> RoundedCornerShape(22.dp)
        AppUiStyle.NEUMORPHISM -> RoundedCornerShape(22.dp)
        AppUiStyle.CLAYMORPHISM -> RoundedCornerShape(28.dp)
        AppUiStyle.AURORA_UI -> RoundedCornerShape(24.dp)
        AppUiStyle.FLUENT_DESIGN -> RoundedCornerShape(10.dp)
        AppUiStyle.MATERIAL_UI -> RoundedCornerShape(12.dp)
        AppUiStyle.APPLE_HIG -> RoundedCornerShape(14.dp)
        AppUiStyle.MATERIAL_YOU -> RoundedCornerShape(24.dp)
        AppUiStyle.ONE_UI -> RoundedCornerShape(26.dp)
        AppUiStyle.CARBON_DESIGN -> RoundedCornerShape(2.dp)
    }
}

private fun styleCornerDp(style: AppUiStyle, isPill: Boolean): Dp {
    if (isPill) {
        return when (style) {
            AppUiStyle.CARBON_DESIGN -> 3.dp
            AppUiStyle.FLUENT_DESIGN -> 8.dp
            AppUiStyle.MATERIAL_UI -> 10.dp
            else -> 28.dp
        }
    }
    return when (style) {
        AppUiStyle.LIQUID_GLASS -> 24.dp
        AppUiStyle.GLASSMORPHISM -> 22.dp
        AppUiStyle.NEUMORPHISM -> 22.dp
        AppUiStyle.CLAYMORPHISM -> 28.dp
        AppUiStyle.AURORA_UI -> 24.dp
        AppUiStyle.FLUENT_DESIGN -> 10.dp
        AppUiStyle.MATERIAL_UI -> 12.dp
        AppUiStyle.APPLE_HIG -> 14.dp
        AppUiStyle.MATERIAL_YOU -> 24.dp
        AppUiStyle.ONE_UI -> 26.dp
        AppUiStyle.CARBON_DESIGN -> 2.dp
    }
}

@Composable
fun akitModalContainerColor(style: AppUiStyle = activeAppUiStyle()): Color {
    val isDark = isAkitDarkTheme()
    return when (style) {
        AppUiStyle.LIQUID_GLASS -> if (isDark) Color(0xEC0E1620) else Color(0xF5F2F8FE)
        AppUiStyle.GLASSMORPHISM -> if (isDark) Color(0xE8131E2C) else Color(0xF2EEF6FC)
        AppUiStyle.NEUMORPHISM -> if (isDark) Color(0xFF1E222A) else Color(0xFFE8ECF2)
        AppUiStyle.CLAYMORPHISM -> if (isDark) Color(0xFF1F1D2E) else Color(0xFFF6F1FD)
        AppUiStyle.AURORA_UI -> if (isDark) Color(0xEC101423) else Color(0xF4F3F1FC)
        AppUiStyle.FLUENT_DESIGN -> if (isDark) Color(0xF51E2229) else Color(0xFAF4F6FA)
        AppUiStyle.MATERIAL_UI -> if (isDark) Color(0xFF1A1A1D) else Color(0xFFFFFFFF)
        AppUiStyle.APPLE_HIG -> if (isDark) Color(0xFF161618) else Color(0xFFF2F2F7)
        AppUiStyle.MATERIAL_YOU -> MaterialTheme.colorScheme.surfaceContainerLow
        AppUiStyle.ONE_UI -> if (isDark) Color(0xFF121215) else Color(0xFFF2F2F2)
        AppUiStyle.CARBON_DESIGN -> if (isDark) Color(0xFF161616) else Color(0xFFF4F4F4)
    }
}

/**
 * Full-screen reactive backdrop behind Scaffold so Liquid Glass, Glassmorphism, Aurora UI,
 * Neumorphism, Claymorphism, Fluent, Apple HIG, One UI, and Carbon each have an authentic canvas.
 */
@Composable
fun AkitStyleBackdrop(
    style: AppUiStyle,
    accentColor: Color,
    isDark: Boolean = isAkitDarkTheme(),
    isAmoled: Boolean = LocalAKitDesign.current.isAmoledMode,
    modifier: Modifier = Modifier,
) {
    val materialBg = MaterialTheme.colorScheme.background
    val cyan = Color(0xFF00E5FF)
    val violet = Color(0xFF7C4DFF)
    val emerald = Color(0xFF10B981)

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return@Canvas

        when (style) {
            AppUiStyle.LIQUID_GLASS -> {
                val baseTop = when {
                    isAmoled -> Color(0xFF03070D)
                    isDark -> Color(0xFF09121C)
                    else -> Color(0xFFEAF2FA)
                }
                val baseMid = when {
                    isAmoled -> Color(0xFF050910)
                    isDark -> Color(0xFF0D1724)
                    else -> Color(0xFFF3F8FD)
                }
                val baseBot = when {
                    isAmoled -> Color(0xFF000000)
                    isDark -> Color(0xFF070E16)
                    else -> Color(0xFFE6EFF8)
                }
                drawRect(Brush.verticalGradient(listOf(baseTop, baseMid, baseBot)))

                // Soft ambient refractive mesh orbs so clear 3D glass cards visibly refract color depth
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isDark) 0.22f else 0.20f),
                            Color.Transparent,
                        ),
                        center = Offset(w * 0.86f, h * 0.14f),
                        radius = w * 0.72f,
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.86f, h * 0.14f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            cyan.copy(alpha = if (isDark) 0.15f else 0.16f),
                            Color.Transparent,
                        ),
                        center = Offset(w * 0.14f, h * 0.46f),
                        radius = w * 0.68f,
                    ),
                    radius = w * 0.68f,
                    center = Offset(w * 0.14f, h * 0.46f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            violet.copy(alpha = if (isDark) 0.14f else 0.13f),
                            Color.Transparent,
                        ),
                        center = Offset(w * 0.82f, h * 0.82f),
                        radius = w * 0.66f,
                    ),
                    radius = w * 0.66f,
                    center = Offset(w * 0.82f, h * 0.82f),
                )
            }

            AppUiStyle.GLASSMORPHISM -> {
                val colors = if (isDark) {
                    listOf(Color(0xFF0A1422), Color(0xFF13243A), Color(0xFF0B1A26))
                } else {
                    listOf(Color(0xFFDCEBF8), Color(0xFFEEF5FC), Color(0xFFE0EBF7))
                }
                drawRect(Brush.linearGradient(colors, start = Offset.Zero, end = Offset(w, h)))
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = if (isDark) 0.24f else 0.22f), Color.Transparent),
                        center = Offset(w * 0.22f, h * 0.20f),
                        radius = w * 0.65f,
                    ),
                    radius = w * 0.65f,
                    center = Offset(w * 0.22f, h * 0.20f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(emerald.copy(alpha = if (isDark) 0.16f else 0.14f), Color.Transparent),
                        center = Offset(w * 0.80f, h * 0.72f),
                        radius = w * 0.62f,
                    ),
                    radius = w * 0.62f,
                    center = Offset(w * 0.80f, h * 0.72f),
                )
            }

            AppUiStyle.NEUMORPHISM -> {
                drawRect(color = if (isDark) Color(0xFF1E222A) else Color(0xFFE8ECF2))
            }

            AppUiStyle.CLAYMORPHISM -> {
                val bg = if (isDark) Color(0xFF191826) else Color(0xFFF1ECFA)
                drawRect(color = bg)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = if (isDark) 0.12f else 0.14f), Color.Transparent),
                        center = Offset(w * 0.85f, h * 0.18f),
                        radius = w * 0.70f,
                    ),
                    radius = w * 0.70f,
                    center = Offset(w * 0.85f, h * 0.18f),
                )
            }

            AppUiStyle.AURORA_UI -> {
                val base = if (isDark) Color(0xFF070B16) else Color(0xFFEDF2FC)
                drawRect(color = base)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentColor.copy(alpha = if (isDark) 0.32f else 0.26f), Color.Transparent),
                        center = Offset(w * 0.20f, h * 0.16f),
                        radius = w * 0.78f,
                    ),
                    radius = w * 0.78f,
                    center = Offset(w * 0.20f, h * 0.16f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(violet.copy(alpha = if (isDark) 0.26f else 0.20f), Color.Transparent),
                        center = Offset(w * 0.88f, h * 0.36f),
                        radius = w * 0.75f,
                    ),
                    radius = w * 0.75f,
                    center = Offset(w * 0.88f, h * 0.36f),
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(emerald.copy(alpha = if (isDark) 0.22f else 0.18f), Color.Transparent),
                        center = Offset(w * 0.30f, h * 0.84f),
                        radius = w * 0.72f,
                    ),
                    radius = w * 0.72f,
                    center = Offset(w * 0.30f, h * 0.84f),
                )
            }

            AppUiStyle.FLUENT_DESIGN -> {
                val mica = if (isDark) Color(0xFF1A1E24) else Color(0xFFF3F5F8)
                drawRect(color = mica)
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(accentColor.copy(alpha = if (isDark) 0.07f else 0.05f), Color.Transparent),
                    ),
                )
            }

            AppUiStyle.MATERIAL_UI -> {
                drawRect(color = if (isDark) Color(0xFF121214) else Color(0xFFFAFAFA))
            }

            AppUiStyle.APPLE_HIG -> {
                drawRect(color = if (isDark) Color(0xFF000000) else Color(0xFFF2F2F7))
            }

            AppUiStyle.MATERIAL_YOU -> {
                drawRect(color = materialBg)
            }

            AppUiStyle.ONE_UI -> {
                drawRect(color = if (isDark) Color(0xFF000000) else Color(0xFFF2F2F2))
            }

            AppUiStyle.CARBON_DESIGN -> {
                drawRect(color = if (isDark) Color(0xFF161616) else Color(0xFFF4F4F4))
            }
        }
    }
}

/**
 * Unified reactive surface modifier implementing all 11 AppUiStyle architectures in Light & Dark modes.
 */
fun Modifier.akitSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    selected: Boolean = false,
    accentColor: Color = Color(0xFF38BDF8),
    elevation: Dp = 8.dp,
    styleOverride: AppUiStyle? = null,
    isPill: Boolean = false,
    showAmbientGlow: Boolean = true,
): Modifier = composed {
    val style = styleOverride ?: activeAppUiStyle()
    val isDark = isAkitDarkTheme()
    val effectiveShape = resolveStyleShape(style, shape, isPill = isPill)
    val cornerRadiusDp = styleCornerDp(style, isPill = isPill)
    val cyan = Color(0xFF00E5FF)

    when (style) {
        AppUiStyle.LIQUID_GLASS -> {
            // Authentic glossy iOS 26 clear 3D glass: translucent fill + bright specular bevel + glass sheen
            val baseFill = when {
                isDark && selected -> Color(0x9C152433)
                isDark -> Color(0x78101822)
                selected -> Color(0xD4E8F5FF)
                else -> Color(0xB8FFFFFF)
            }
            val sheenBrush = Brush.verticalGradient(
                colors = if (isDark) {
                    listOf(
                        Color.White.copy(alpha = if (selected) 0.22f else 0.14f),
                        Color.White.copy(alpha = 0.02f),
                        accentColor.copy(alpha = if (selected) 0.14f else 0.05f),
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.85f),
                        Color.White.copy(alpha = 0.18f),
                        accentColor.copy(alpha = if (selected) 0.14f else 0.06f),
                    )
                },
            )
            val rimBrush = Brush.verticalGradient(
                colors = if (isDark) {
                    listOf(
                        Color.White.copy(alpha = if (selected) 0.50f else 0.36f),
                        Color.White.copy(alpha = 0.08f),
                        if (selected) accentColor.copy(alpha = 0.45f) else cyan.copy(alpha = 0.20f),
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.98f),
                        accentColor.copy(alpha = 0.16f),
                        accentColor.copy(alpha = if (selected) 0.46f else 0.24f),
                    )
                },
            )
            this
                .then(
                    if (elevation > 0.dp) {
                        Modifier.shadow(
                            elevation = elevation + 2.dp,
                            shape = effectiveShape,
                            ambientColor = Color.Black.copy(alpha = if (isDark) 0.50f else 0.16f),
                            spotColor = accentColor.copy(alpha = if (isDark) 0.22f else 0.14f),
                        )
                    } else {
                        Modifier
                    },
                )
                .clip(effectiveShape)
                .background(baseFill, effectiveShape)
                .background(sheenBrush, effectiveShape)
                .then(
                    if (showAmbientGlow) {
                        Modifier.drawBehind {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        accentColor.copy(alpha = if (selected) 0.20f else if (isDark) 0.10f else 0.07f),
                                        Color.Transparent,
                                    ),
                                    center = Offset(size.width * 0.86f, size.height * 0.12f),
                                    radius = size.maxDimension.coerceAtLeast(10f) * 0.62f,
                                ),
                                radius = size.maxDimension.coerceAtLeast(10f) * 0.62f,
                                center = Offset(size.width * 0.86f, size.height * 0.12f),
                            )
                        }
                    } else {
                        Modifier
                    },
                )
                .border(
                    width = if (selected) 1.4.dp else 1.1.dp,
                    brush = rimBrush,
                    shape = effectiveShape,
                )
        }

        AppUiStyle.GLASSMORPHISM -> {
            val fill = when {
                isDark && selected -> Color.White.copy(alpha = 0.18f)
                isDark -> Color.White.copy(alpha = 0.11f)
                selected -> Color.White.copy(alpha = 0.72f)
                else -> Color.White.copy(alpha = 0.56f)
            }
            val borderColor = when {
                selected -> accentColor.copy(alpha = 0.65f)
                isDark -> Color.White.copy(alpha = 0.24f)
                else -> Color.White.copy(alpha = 0.88f)
            }
            this
                .then(
                    if (elevation > 0.dp) {
                        Modifier.shadow(
                            elevation = (elevation * 0.7f).coerceAtLeast(2.dp),
                            shape = effectiveShape,
                            ambientColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.12f),
                            spotColor = Color.Black.copy(alpha = if (isDark) 0.30f else 0.10f),
                        )
                    } else {
                        Modifier
                    },
                )
                .clip(effectiveShape)
                .background(fill, effectiveShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color.White.copy(alpha = if (isDark) 0.09f else 0.34f),
                            Color.Transparent,
                            accentColor.copy(alpha = if (selected) 0.14f else 0.04f),
                        ),
                    ),
                    effectiveShape,
                )
                .border(width = 1.dp, color = borderColor, shape = effectiveShape)
        }

        AppUiStyle.NEUMORPHISM -> {
            // Soft extruded monochromatic 3D surface with opposing light top-left & dark bottom-right shadows
            val baseSurface = if (isDark) Color(0xFF1E222A) else Color(0xFFE8ECF2)
            val surfaceTint = if (selected) lerp(baseSurface, accentColor, if (isDark) 0.14f else 0.10f) else baseSurface
            val lightHighlight = if (isDark) Color(0xFF2B313D) else Color(0xFFFFFFFF)
            val darkDrop = if (isDark) Color(0xFF12151B) else Color(0xFFC5CDD9)

            this
                .drawBehind {
                    val cr = CornerRadius(cornerRadiusDp.toPx(), cornerRadiusDp.toPx())
                    val offsetPx = if (isPill) 2.5.dp.toPx() else 4.dp.toPx()
                    // Top-left soft bright glow
                    drawRoundRect(
                        color = lightHighlight.copy(alpha = if (isDark) 0.68f else 0.86f),
                        topLeft = Offset(-offsetPx, -offsetPx),
                        size = size,
                        cornerRadius = cr,
                    )
                    // Bottom-right soft dark drop shadow
                    drawRoundRect(
                        color = darkDrop.copy(alpha = if (isDark) 0.85f else 0.78f),
                        topLeft = Offset(offsetPx, offsetPx),
                        size = size,
                        cornerRadius = cr,
                    )
                }
                .clip(effectiveShape)
                .background(surfaceTint, effectiveShape)
                .border(
                    width = if (selected) 1.3.dp else 0.8.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            if (selected) accentColor.copy(alpha = 0.65f) else lightHighlight.copy(alpha = 0.55f),
                            darkDrop.copy(alpha = 0.45f),
                        ),
                    ),
                    shape = effectiveShape,
                )
        }

        AppUiStyle.CLAYMORPHISM -> {
            // Puffy, playful 3D clay surfaces with inner top-left shine and inner bottom-right depth
            val clayFill = when {
                isDark && selected -> lerp(Color(0xFF26233B), accentColor, 0.22f)
                isDark -> Color(0xFF252338)
                selected -> lerp(Color(0xFFFDFBFF), accentColor, 0.14f)
                else -> Color(0xFFFAF6FF)
            }
            val outerShadow = if (isDark) Color.Black.copy(alpha = 0.55f) else accentColor.copy(alpha = 0.22f)
            val innerBright = if (isDark) Color.White.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.95f)
            val innerShade = if (isDark) Color(0xFF0E0D18).copy(alpha = 0.65f) else Color(0xFFD5CBE8).copy(alpha = 0.80f)

            this
                .shadow(
                    elevation = (elevation + 4.dp).coerceAtMost(14.dp),
                    shape = effectiveShape,
                    ambientColor = outerShadow,
                    spotColor = outerShadow,
                )
                .clip(effectiveShape)
                .background(clayFill, effectiveShape)
                .drawBehind {
                    val cr = CornerRadius(cornerRadiusDp.toPx(), cornerRadiusDp.toPx())
                    // Inner bottom-right soft clay rim
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, innerShade),
                            startY = size.height * 0.62f,
                            endY = size.height,
                        ),
                        cornerRadius = cr,
                    )
                    // Inner top-left puffy gloss highlight
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(innerBright, Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.26f,
                        ),
                        cornerRadius = cr,
                    )
                }
                .border(
                    width = if (selected) 2.dp else 1.5.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            innerBright,
                            if (selected) accentColor.copy(alpha = 0.72f) else innerShade,
                        ),
                    ),
                    shape = effectiveShape,
                )
        }

        AppUiStyle.AURORA_UI -> {
            val fill = if (isDark) Color(0xBA111728) else Color(0xD6FFFFFF)
            val violet = Color(0xFF8B5CF6)
            val emerald = Color(0xFF10B981)
            this
                .shadow(
                    elevation = elevation,
                    shape = effectiveShape,
                    ambientColor = violet.copy(alpha = if (isDark) 0.34f else 0.16f),
                    spotColor = accentColor.copy(alpha = if (isDark) 0.28f else 0.16f),
                )
                .clip(effectiveShape)
                .background(fill, effectiveShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            accentColor.copy(alpha = if (selected) 0.22f else 0.11f),
                            violet.copy(alpha = if (isDark) 0.08f else 0.06f),
                            emerald.copy(alpha = if (isDark) 0.09f else 0.06f),
                        ),
                    ),
                    effectiveShape,
                )
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            accentColor.copy(alpha = if (selected) 0.78f else 0.42f),
                            violet.copy(alpha = 0.38f),
                            emerald.copy(alpha = 0.35f),
                        ),
                    ),
                    shape = effectiveShape,
                )
        }

        AppUiStyle.FLUENT_DESIGN -> {
            // Microsoft Fluent Mica/Acrylic: crisp 10dp corners, reveal hairline rim, subtle top light
            val fill = when {
                isDark && selected -> Color(0xE8242B35)
                isDark -> Color(0xE021262E)
                selected -> Color(0xF5EDF4FC)
                else -> Color(0xF2FFFFFF)
            }
            this
                .shadow(
                    elevation = (elevation * 0.45f).coerceAtLeast(2.dp),
                    shape = effectiveShape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.35f else 0.10f),
                )
                .clip(effectiveShape)
                .background(fill, effectiveShape)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            if (selected) accentColor.copy(alpha = 0.75f) else if (isDark) Color.White.copy(alpha = 0.18f) else Color(0xFFD6DCE5),
                            if (isDark) Color.White.copy(alpha = 0.07f) else Color(0xFFE1E6EE),
                        ),
                    ),
                    shape = effectiveShape,
                )
        }

        AppUiStyle.MATERIAL_UI -> {
            val fill = when {
                isDark && selected -> lerp(Color(0xFF1F2229), accentColor, 0.14f)
                isDark -> Color(0xFF1D1F24)
                selected -> lerp(Color.White, accentColor, 0.08f)
                else -> Color.White
            }
            this
                .shadow(
                    elevation = if (selected) 8.dp else 4.dp,
                    shape = effectiveShape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.55f else 0.18f),
                    spotColor = Color.Black.copy(alpha = if (isDark) 0.50f else 0.18f),
                )
                .clip(effectiveShape)
                .background(fill, effectiveShape)
                .border(
                    width = if (selected) 1.5.dp else 0.8.dp,
                    color = if (selected) accentColor else if (isDark) Color(0xFF30343D) else Color(0xFFE0E3E7),
                    shape = effectiveShape,
                )
        }

        AppUiStyle.APPLE_HIG -> {
            val fill = when {
                isDark && selected -> Color(0xFF262629)
                isDark -> Color(0xFF1C1C1E)
                selected -> Color(0xFFF5F8FD)
                else -> Color(0xFFFFFFFF)
            }
            this
                .clip(effectiveShape)
                .background(fill, effectiveShape)
                .border(
                    width = if (selected) 1.2.dp else 0.5.dp,
                    color = if (selected) accentColor.copy(alpha = 0.75f) else if (isDark) Color(0xFF38383A) else Color(0xFFD1D1D6),
                    shape = effectiveShape,
                )
        }

        AppUiStyle.MATERIAL_YOU -> {
            val tonalFill = when {
                selected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.52f else 0.75f)
                else -> MaterialTheme.colorScheme.surfaceContainerHigh
            }
            this
                .clip(effectiveShape)
                .background(tonalFill, effectiveShape)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                    shape = effectiveShape,
                )
        }

        AppUiStyle.ONE_UI -> {
            val fill = when {
                isDark && selected -> lerp(Color(0xFF1A1A1E), accentColor, 0.14f)
                isDark -> Color(0xFF17171A)
                selected -> lerp(Color.White, accentColor, 0.08f)
                else -> Color.White
            }
            this
                .clip(effectiveShape)
                .background(fill, effectiveShape)
                .then(
                    if (selected) {
                        Modifier.border(1.5.dp, accentColor.copy(alpha = 0.72f), effectiveShape)
                    } else {
                        Modifier.border(
                            0.6.dp,
                            if (isDark) Color(0xFF26262B) else Color(0xFFE6E6EA),
                            effectiveShape,
                        )
                    },
                )
        }

        AppUiStyle.CARBON_DESIGN -> {
            val fill = if (isDark) Color(0xFF262626) else Color(0xFFFFFFFF)
            val gridStroke = if (isDark) Color(0xFF525252) else Color(0xFFC6C6C6)
            this
                .clip(effectiveShape)
                .background(fill, effectiveShape)
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    color = if (selected) accentColor else gridStroke,
                    shape = effectiveShape,
                )
                .then(
                    if (selected) {
                        Modifier.drawBehind {
                            drawRect(
                                color = accentColor,
                                topLeft = Offset.Zero,
                                size = Size(3.dp.toPx(), size.height),
                            )
                        }
                    } else {
                        Modifier
                    },
                )
        }
    }
}

@Composable
fun AkitCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    selected: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    elevation: Dp = 8.dp,
    styleOverride: AppUiStyle? = null,
    showAmbientGlow: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier = modifier.akitSurface(
                shape = shape,
                selected = selected,
                accentColor = accentColor,
                elevation = elevation,
                styleOverride = styleOverride,
                showAmbientGlow = showAmbientGlow,
            ),
            content = content,
        )
    }
}

@Composable
fun AkitCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(24.dp),
    selected: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    elevation: Dp = 8.dp,
    styleOverride: AppUiStyle? = null,
    showAmbientGlow: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier = modifier
                .akitSurface(
                    shape = shape,
                    selected = selected,
                    accentColor = accentColor,
                    elevation = elevation,
                    styleOverride = styleOverride,
                    showAmbientGlow = showAmbientGlow,
                )
                .clickable(
                    enabled = enabled,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, color = accentColor),
                    onClick = onClick,
                ),
            content = content,
        )
    }
}

@Composable
fun AkitPill(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    shape: Shape = RoundedCornerShape(50),
    styleOverride: AppUiStyle? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val pillModifier = modifier
        .akitSurface(
            shape = shape,
            selected = selected,
            accentColor = accentColor,
            elevation = if (selected) 6.dp else 2.dp,
            styleOverride = styleOverride,
            isPill = true,
            showAmbientGlow = false,
        )
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(bounded = true, color = accentColor),
                    onClick = onClick,
                )
            } else {
                Modifier
            },
        )
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Box(modifier = pillModifier) {
            content()
        }
    }
}

/**
 * Interactive miniature live preview card used inside Settings & Design Studio so users can see
 * each of the 11 UI design styles authentically before tapping to apply it app-wide.
 */
@Composable
fun UiStylePreviewCard(
    style: AppUiStyle,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isDark = isAkitDarkTheme()
    val cardShape = resolveStyleShape(style, RoundedCornerShape(20.dp))

    Surface(
        onClick = onClick,
        shape = cardShape,
        color = Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        ),
        modifier = modifier
            .width(142.dp)
            .testTag("ui_style_option_${style.storageKey}"),
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Miniature authentic backdrop for this exact style
            AkitStyleBackdrop(
                style = style,
                accentColor = accentColor,
                isDark = isDark,
                isAmoled = false,
                modifier = Modifier.matchParentSize(),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // Header row with badge + active check
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .akitSurface(
                                shape = CircleShape,
                                selected = selected,
                                accentColor = accentColor,
                                elevation = 0.dp,
                                styleOverride = style,
                                isPill = true,
                                showAmbientGlow = false,
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = style.shortBadge,
                            style = MonoLabelStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Bold),
                            color = if (selected) accentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = "Active style",
                            tint = accentColor,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }

                // Miniature UI tile wireframe rendered in THIS style
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .akitSurface(
                            shape = RoundedCornerShape(14.dp),
                            selected = selected,
                            accentColor = accentColor,
                            elevation = 4.dp,
                            styleOverride = style,
                            showAmbientGlow = true,
                        )
                        .padding(horizontal = 9.dp, vertical = 7.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(if (style == AppUiStyle.CARBON_DESIGN) RoundedCornerShape(1.dp) else CircleShape)
                                    .background(accentColor),
                            )
                            Box(
                                modifier = Modifier
                                    .width(42.dp)
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f)),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(if (style == AppUiStyle.CARBON_DESIGN) RoundedCornerShape(1.dp) else CircleShape)
                                    .background(accentColor.copy(alpha = 0.30f)),
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(if (style == AppUiStyle.CARBON_DESIGN) RoundedCornerShape(1.dp) else CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.20f)),
                            )
                        }
                    }
                }

                // Style label
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = style.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                        ),
                        color = if (selected) accentColor else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = style.subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
