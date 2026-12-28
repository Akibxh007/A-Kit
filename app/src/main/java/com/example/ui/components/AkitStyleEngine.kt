package com.example.ui.components

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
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
        AppUiStyle.LIQUID_GLASS -> RoundedCornerShape(26.dp)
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
        AppUiStyle.LIQUID_GLASS -> 26.dp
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
    val teal = Color(0xFF14B8A6)
    val violet = Color(0xFF8B5CF6)
    val indigo = Color(0xFF4F46E5)

    // Apply real GPU RenderEffect blur strictly to the ambient background layer on Android 12+
    // so foreground text and icons stay razor-sharp while glass/aurora surfaces gain true optical depth.
    val backdropBlurModifier = if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
        (style == AppUiStyle.LIQUID_GLASS || style == AppUiStyle.GLASSMORPHISM || style == AppUiStyle.AURORA_UI)
    ) {
        val blurPx = when (style) {
            AppUiStyle.LIQUID_GLASS -> 54f
            AppUiStyle.GLASSMORPHISM -> 68f
            else -> 60f
        }
        Modifier.graphicsLayer {
            renderEffect = RenderEffect.createBlurEffect(
                blurPx,
                blurPx,
                Shader.TileMode.CLAMP,
            ).asComposeRenderEffect()
        }
    } else {
        Modifier
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Solid base fill (never blurred so edge pixels never bleed transparent)
        Canvas(modifier = Modifier.fillMaxSize()) {
            when (style) {
                AppUiStyle.LIQUID_GLASS -> {
                    val baseTop = when {
                        isAmoled -> Color(0xFF02060B)
                        isDark -> Color(0xFF07111C)
                        else -> Color(0xFFE3EEF9)
                    }
                    val baseMid = when {
                        isAmoled -> Color(0xFF04080F)
                        isDark -> Color(0xFF0C1827)
                        else -> Color(0xFFF0F6FC)
                    }
                    val baseBot = when {
                        isAmoled -> Color(0xFF000000)
                        isDark -> Color(0xFF060C14)
                        else -> Color(0xFFDCE8F6)
                    }
                    drawRect(Brush.verticalGradient(listOf(baseTop, baseMid, baseBot)))
                }

                AppUiStyle.GLASSMORPHISM -> {
                    val colors = if (isDark) {
                        listOf(Color(0xFF0D1522), Color(0xFF162436), Color(0xFF0F1C2A))
                    } else {
                        listOf(Color(0xFFD8E7F6), Color(0xFFEBF3FB), Color(0xFFDCE9F5))
                    }
                    drawRect(Brush.linearGradient(colors, start = Offset.Zero, end = Offset(size.width, size.height)))
                }

                AppUiStyle.NEUMORPHISM -> drawRect(color = if (isDark) Color(0xFF1E222A) else Color(0xFFE8ECF2))
                AppUiStyle.CLAYMORPHISM -> drawRect(color = if (isDark) Color(0xFF181725) else Color(0xFFEEE8F9))
                AppUiStyle.AURORA_UI -> drawRect(color = if (isDark) Color(0xFF050814) else Color(0xFFEAF0FB))
                AppUiStyle.FLUENT_DESIGN -> drawRect(color = if (isDark) Color(0xFF1A1E24) else Color(0xFFF3F5F8))
                AppUiStyle.MATERIAL_UI -> drawRect(color = if (isDark) Color(0xFF121214) else Color(0xFFFAFAFA))
                AppUiStyle.APPLE_HIG -> drawRect(color = if (isDark) Color(0xFF000000) else Color(0xFFF2F2F7))
                AppUiStyle.MATERIAL_YOU -> drawRect(color = materialBg)
                AppUiStyle.ONE_UI -> drawRect(color = if (isDark) Color(0xFF000000) else Color(0xFFF2F2F2))
                AppUiStyle.CARBON_DESIGN -> drawRect(color = if (isDark) Color(0xFF161616) else Color(0xFFF4F4F4))
            }
        }

        // Optical ambient mesh layer (GPU-blurred on API 31+, smooth radial gradients on API 26–30)
        Canvas(modifier = Modifier.fillMaxSize().then(backdropBlurModifier)) {
            val w = size.width
            val h = size.height
            if (w <= 1f || h <= 1f) return@Canvas

            when (style) {
                AppUiStyle.LIQUID_GLASS -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = if (isDark) 0.34f else 0.30f),
                                Color.Transparent,
                            ),
                            center = Offset(w * 0.86f, h * 0.14f),
                            radius = w * 0.66f,
                        ),
                        radius = w * 0.66f,
                        center = Offset(w * 0.86f, h * 0.14f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                cyan.copy(alpha = if (isDark) 0.24f else 0.22f),
                                Color.Transparent,
                            ),
                            center = Offset(w * 0.12f, h * 0.44f),
                            radius = w * 0.64f,
                        ),
                        radius = w * 0.64f,
                        center = Offset(w * 0.12f, h * 0.44f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                violet.copy(alpha = if (isDark) 0.20f else 0.18f),
                                Color.Transparent,
                            ),
                            center = Offset(w * 0.80f, h * 0.82f),
                            radius = w * 0.62f,
                        ),
                        radius = w * 0.62f,
                        center = Offset(w * 0.80f, h * 0.82f),
                    )
                }

                AppUiStyle.GLASSMORPHISM -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentColor.copy(alpha = if (isDark) 0.26f else 0.24f), Color.Transparent),
                            center = Offset(w * 0.20f, h * 0.20f),
                            radius = w * 0.66f,
                        ),
                        radius = w * 0.66f,
                        center = Offset(w * 0.20f, h * 0.20f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(teal.copy(alpha = if (isDark) 0.22f else 0.18f), Color.Transparent),
                            center = Offset(w * 0.82f, h * 0.74f),
                            radius = w * 0.64f,
                        ),
                        radius = w * 0.64f,
                        center = Offset(w * 0.82f, h * 0.74f),
                    )
                }

                AppUiStyle.CLAYMORPHISM -> {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentColor.copy(alpha = if (isDark) 0.14f else 0.16f), Color.Transparent),
                            center = Offset(w * 0.86f, h * 0.16f),
                            radius = w * 0.68f,
                        ),
                        radius = w * 0.68f,
                        center = Offset(w * 0.86f, h * 0.16f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(violet.copy(alpha = if (isDark) 0.10f else 0.12f), Color.Transparent),
                            center = Offset(w * 0.14f, h * 0.82f),
                            radius = w * 0.62f,
                        ),
                        radius = w * 0.62f,
                        center = Offset(w * 0.14f, h * 0.82f),
                    )
                }

                AppUiStyle.AURORA_UI -> {
                    // Multi-stop mesh-like radial ambient glows blending accent + teal + violet + indigo
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(accentColor.copy(alpha = if (isDark) 0.38f else 0.28f), Color.Transparent),
                            center = Offset(w * 0.18f, h * 0.14f),
                            radius = w * 0.74f,
                        ),
                        radius = w * 0.74f,
                        center = Offset(w * 0.18f, h * 0.14f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(violet.copy(alpha = if (isDark) 0.34f else 0.24f), Color.Transparent),
                            center = Offset(w * 0.90f, h * 0.30f),
                            radius = w * 0.72f,
                        ),
                        radius = w * 0.72f,
                        center = Offset(w * 0.90f, h * 0.30f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(teal.copy(alpha = if (isDark) 0.28f else 0.22f), Color.Transparent),
                            center = Offset(w * 0.24f, h * 0.76f),
                            radius = w * 0.72f,
                        ),
                        radius = w * 0.72f,
                        center = Offset(w * 0.24f, h * 0.76f),
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(indigo.copy(alpha = if (isDark) 0.30f else 0.20f), Color.Transparent),
                            center = Offset(w * 0.78f, h * 0.88f),
                            radius = w * 0.68f,
                        ),
                        radius = w * 0.68f,
                        center = Offset(w * 0.78f, h * 0.88f),
                    )
                }

                else -> Unit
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
            // Optical iOS 26 Liquid Glass: translucent refractive body + diagonal glint sheen +
            // crisp top-edge inner light catch + multi-stop directional specular bevel + deep shadow.
            val baseFill = when {
                isDark && selected -> Color(0x8E142638)
                isDark -> Color(0x6E0E1722)
                selected -> Color(0xCCE6F4FF)
                else -> Color(0xAEFFFFFF)
            }
            val sheenBrush = Brush.linearGradient(
                colors = if (isDark) {
                    listOf(
                        Color.White.copy(alpha = if (selected) 0.24f else 0.16f),
                        Color.White.copy(alpha = 0.04f),
                        Color.Transparent,
                        accentColor.copy(alpha = if (selected) 0.18f else 0.07f),
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 0.90f),
                        Color.White.copy(alpha = 0.26f),
                        Color.White.copy(alpha = 0.08f),
                        accentColor.copy(alpha = if (selected) 0.16f else 0.08f),
                    )
                },
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
            )
            val bevelBrush = Brush.linearGradient(
                colors = if (isDark) {
                    listOf(
                        Color.White.copy(alpha = if (selected) 0.62f else 0.46f),
                        Color.White.copy(alpha = 0.12f),
                        cyan.copy(alpha = if (selected) 0.28f else 0.16f),
                        if (selected) accentColor.copy(alpha = 0.56f) else Color.White.copy(alpha = 0.22f),
                    )
                } else {
                    listOf(
                        Color.White.copy(alpha = 1.0f),
                        Color.White.copy(alpha = 0.50f),
                        accentColor.copy(alpha = if (selected) 0.28f else 0.16f),
                        if (selected) accentColor.copy(alpha = 0.52f) else Color(0xFF9AC0E2).copy(alpha = 0.45f),
                    )
                },
                start = Offset.Zero,
                end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
            )
            this
                .then(
                    if (elevation > 0.dp) {
                        Modifier.shadow(
                            elevation = elevation + 4.dp,
                            shape = effectiveShape,
                            ambientColor = Color.Black.copy(alpha = if (isDark) 0.58f else 0.18f),
                            spotColor = accentColor.copy(alpha = if (isDark) 0.26f else 0.16f),
                        )
                    } else {
                        Modifier
                    },
                )
                .clip(effectiveShape)
                .background(baseFill, effectiveShape)
                .background(sheenBrush, effectiveShape)
                .drawWithContent {
                    if (showAmbientGlow) {
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    accentColor.copy(alpha = if (selected) 0.22f else if (isDark) 0.11f else 0.08f),
                                    Color.Transparent,
                                ),
                                center = Offset(size.width * 0.88f, size.height * 0.10f),
                                radius = size.maxDimension.coerceAtLeast(10f) * 0.62f,
                            ),
                            radius = size.maxDimension.coerceAtLeast(10f) * 0.62f,
                            center = Offset(size.width * 0.88f, size.height * 0.10f),
                        )
                    }
                    // Subtle diagonal glass glint band (cards only so small pills stay uncluttered)
                    if (!isPill && size.width > 80f && size.height > 48f) {
                        val glint = Path().apply {
                            moveTo(size.width * 0.08f, 0f)
                            lineTo(size.width * 0.36f, 0f)
                            lineTo(size.width * 0.14f, size.height)
                            lineTo(0f, size.height)
                            close()
                        }
                        drawPath(
                            path = glint,
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isDark) 0.08f else 0.26f),
                                    Color.Transparent,
                                ),
                                start = Offset(0f, 0f),
                                end = Offset(size.width * 0.38f, size.height * 0.72f),
                            ),
                        )
                    }
                    drawContent()
                    // Crisp inner top-edge optical light catch
                    val inset = cornerRadiusDp.toPx().coerceAtMost(size.minDimension * 0.45f)
                    if (size.width > inset * 2f) {
                        drawLine(
                            brush = Brush.horizontalGradient(
                                listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = if (isDark) 0.52f else 0.95f),
                                    Color.Transparent,
                                ),
                            ),
                            start = Offset(inset * 0.65f, 1.dp.toPx()),
                            end = Offset(size.width - inset * 0.65f, 1.dp.toPx()),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }
                }
                .border(
                    width = if (selected) 1.45.dp else 1.15.dp,
                    brush = bevelBrush,
                    shape = effectiveShape,
                )
        }

        AppUiStyle.GLASSMORPHISM -> {
            // Distinct matte frosted pane: evenly diffused translucency, uniform 1.dp light frost rim,
            // soft diffused drop shadow, NO sharp diagonal specular glint (keeps clear separation from Liquid Glass).
            val matteFill = when {
                isDark && selected -> Color(0xCC243040)
                isDark -> Color(0xB8192433)
                selected -> Color(0xC8F0F6FC)
                else -> Color(0xB4EBF3FA)
            }
            val uniformFrostRim = when {
                selected -> accentColor.copy(alpha = 0.68f)
                isDark -> Color.White.copy(alpha = 0.22f)
                else -> Color.White.copy(alpha = 0.84f)
            }
            this
                .then(
                    if (elevation > 0.dp) {
                        Modifier.shadow(
                            elevation = (elevation * 0.65f).coerceAtLeast(2.dp),
                            shape = effectiveShape,
                            ambientColor = Color.Black.copy(alpha = if (isDark) 0.34f else 0.12f),
                            spotColor = Color.Black.copy(alpha = if (isDark) 0.28f else 0.08f),
                        )
                    } else {
                        Modifier
                    },
                )
                .clip(effectiveShape)
                .background(matteFill, effectiveShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = if (isDark) 0.08f else 0.32f),
                            Color.White.copy(alpha = if (isDark) 0.03f else 0.12f),
                        ),
                    ),
                    effectiveShape,
                )
                .border(width = 1.dp, color = uniformFrostRim, shape = effectiveShape)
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
            // Plush 3D sculpted clay: NO thin sharp stroke! Generous 28dp rounded geometry,
            // chunky soft outer shadow, inner top-left puff highlight + inner bottom-right soft shade.
            val clayFill = when {
                isDark && selected -> lerp(Color(0xFF282540), accentColor, 0.20f)
                isDark -> Color(0xFF26243A)
                selected -> lerp(Color(0xFFFCFAFF), accentColor, 0.15f)
                else -> Color(0xFFFAF6FF)
            }
            val outerDrop = if (isDark) Color.Black.copy(alpha = 0.62f) else accentColor.copy(alpha = 0.24f)
            val ambientTint = if (isDark) Color(0xFF0A0914).copy(alpha = 0.55f) else Color(0xFFCBBDE4).copy(alpha = 0.45f)
            val innerTopHighlight = if (isDark) Color.White.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.96f)
            val innerBottomShade = if (isDark) Color(0xFF0D0B17).copy(alpha = 0.72f) else Color(0xFFD0C4E7).copy(alpha = 0.85f)

            this
                .then(
                    if (elevation > 0.dp) {
                        Modifier.shadow(
                            elevation = (elevation + 6.dp).coerceAtMost(18.dp),
                            shape = effectiveShape,
                            ambientColor = ambientTint,
                            spotColor = outerDrop,
                        )
                    } else {
                        Modifier
                    },
                )
                .clip(effectiveShape)
                .background(clayFill, effectiveShape)
                .drawWithContent {
                    val cr = CornerRadius(cornerRadiusDp.toPx(), cornerRadiusDp.toPx())
                    // Soft radial cushion highlight at top-left
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(innerTopHighlight.copy(alpha = if (isDark) 0.14f else 0.70f), Color.Transparent),
                            center = Offset(size.width * 0.16f, size.height * 0.14f),
                            radius = size.maxDimension.coerceAtLeast(10f) * 0.55f,
                        ),
                        radius = size.maxDimension.coerceAtLeast(10f) * 0.55f,
                        center = Offset(size.width * 0.16f, size.height * 0.14f),
                    )
                    // Inner bottom-right sculpted clay shade
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.Transparent, innerBottomShade),
                            startY = size.height * 0.56f,
                            endY = size.height,
                        ),
                        cornerRadius = cr,
                    )
                    drawContent()
                    // Plush inset bevel rim (drawn soft & thick inside clipped shape — zero harsh hairline!)
                    val strokePx = if (isPill) 2.5.dp.toPx() else 4.dp.toPx()
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(
                                innerTopHighlight.copy(alpha = if (isDark) 0.24f else 0.88f),
                                Color.Transparent,
                                if (selected) accentColor.copy(alpha = 0.42f) else innerBottomShade.copy(alpha = 0.65f),
                            ),
                            start = Offset.Zero,
                            end = Offset(size.width, size.height),
                        ),
                        cornerRadius = cr,
                        style = Stroke(width = strokePx),
                    )
                }
        }

        AppUiStyle.AURORA_UI -> {
            val fill = if (isDark) Color(0xBA0C1222) else Color(0xD8FFFFFF)
            val teal = Color(0xFF14B8A6)
            val violet = Color(0xFF8B5CF6)
            val indigo = Color(0xFF4F46E5)
            this
                .then(
                    if (elevation > 0.dp) {
                        Modifier.shadow(
                            elevation = elevation + 1.dp,
                            shape = effectiveShape,
                            ambientColor = violet.copy(alpha = if (isDark) 0.36f else 0.16f),
                            spotColor = accentColor.copy(alpha = if (isDark) 0.30f else 0.18f),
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
                            accentColor.copy(alpha = if (selected) 0.24f else 0.12f),
                            teal.copy(alpha = if (isDark) 0.10f else 0.06f),
                            violet.copy(alpha = if (isDark) 0.11f else 0.07f),
                            indigo.copy(alpha = if (isDark) 0.10f else 0.05f),
                        ),
                    ),
                    effectiveShape,
                )
                .border(
                    width = if (selected) 1.5.dp else 1.dp,
                    brush = Brush.linearGradient(
                        listOf(
                            accentColor.copy(alpha = if (selected) 0.85f else 0.46f),
                            teal.copy(alpha = 0.40f),
                            violet.copy(alpha = 0.46f),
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
            // Pure authentic M3 tonal surface elevation hierarchy — zero fake glass, zero fake glow.
            val tonalFill = when {
                selected -> MaterialTheme.colorScheme.secondaryContainer
                isPill -> MaterialTheme.colorScheme.surfaceContainerHigh
                else -> MaterialTheme.colorScheme.surfaceContainer
            }
            this
                .clip(effectiveShape)
                .background(tonalFill, effectiveShape)
                .then(
                    if (selected) {
                        Modifier.border(1.25.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), effectiveShape)
                    } else {
                        Modifier
                    },
                )
        }

        AppUiStyle.ONE_UI -> {
            // Crisp Samsung One UI monochrome solid cards (26dp corners), generous breathability, zero glow.
            val fill = when {
                isDark && selected -> lerp(Color(0xFF1F1F23), accentColor, 0.14f)
                isDark -> Color(0xFF1B1B1F)
                selected -> lerp(Color.White, accentColor, 0.08f)
                else -> Color.White
            }
            this
                .clip(effectiveShape)
                .background(fill, effectiveShape)
                .then(
                    if (selected) {
                        Modifier.border(1.4.dp, accentColor.copy(alpha = 0.78f), effectiveShape)
                    } else {
                        Modifier.border(
                            0.5.dp,
                            if (isDark) Color(0xFF2A2A30) else Color(0xFFE5E5EA),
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
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val interactionSource = rememberPressInteractionSource()
    val cardShape = resolveStyleShape(style, RoundedCornerShape(20.dp))
    val readableAccent = remember(accentColor, isDark) {
        ensureReadableAccent(accentColor, isDark)
    }

    Surface(
        onClick = {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove)
            onClick()
        },
        interactionSource = interactionSource,
        shape = cardShape,
        color = Color.Transparent,
        border = androidx.compose.foundation.BorderStroke(
            width = if (selected) 2.2.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f),
        ),
        modifier = modifier
            .width(148.dp)
            .expressivePressScale(interactionSource)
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
                            color = if (selected) readableAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }

                    if (selected) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = "ACTIVE",
                                style = MonoLabelStyle.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
                                color = readableAccent,
                                maxLines = 1,
                                softWrap = false,
                            )
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Active style",
                                tint = readableAccent,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                    }
                }

                // Miniature UI tile wireframe rendered in THIS style
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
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
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)),
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.75f)
                                .height(4.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(if (style == AppUiStyle.CARBON_DESIGN) RoundedCornerShape(1.dp) else CircleShape)
                                    .background(accentColor.copy(alpha = 0.36f)),
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(7.dp)
                                    .clip(if (style == AppUiStyle.CARBON_DESIGN) RoundedCornerShape(1.dp) else CircleShape)
                                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.24f)),
                            )
                        }
                    }
                }

                // Style label with guaranteed contrast
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        text = style.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.5.sp,
                        ),
                        color = if (selected) readableAccent else MaterialTheme.colorScheme.onSurface,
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

/**
 * Guarantees legible contrast for custom accent colors on dark or light style preview surfaces.
 */
private fun ensureReadableAccent(accent: Color, isDark: Boolean): Color {
    val lum = accent.luminance()
    return when {
        isDark && lum < 0.22f -> lerp(accent, Color.White, 0.45f)
        !isDark && lum > 0.68f -> lerp(accent, Color(0xFF0F172A), 0.42f)
        else -> accent
    }
}
