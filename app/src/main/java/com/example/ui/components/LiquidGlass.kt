package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared Liquid Glass tokens tuned for smooth 60fps rendering on mid-range GPUs
 * (zero per-card RenderEffect blur in LazyColumn lists; GPU-light gradient sheen + specular rim).
 */
object LiquidGlassTokens {
    val CyanRefraction = Color(0xFF00E5FF)
    val DarkGlassFill = Color(0xA614191F)
    val DarkGlassSelectedFill = Color(0xC217222D)
    val DarkModalGlassFill = Color(0xEB10151B)
    val LightGlassFill = Color(0xD6F4F8FC)
    val LightGlassSelectedFill = Color(0xE8E8F4FA)
    val LightModalGlassFill = Color(0xF5F6FAFD)
}

@Composable
fun isLiquidDarkTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.45f

@Composable
fun liquidGlassModalContainerColor(): Color =
    if (isLiquidDarkTheme()) LiquidGlassTokens.DarkModalGlassFill else LiquidGlassTokens.LightModalGlassFill

/**
 * Unified Liquid Glass modifier applying frosted dark-glass translucency (`Color(0xA614191F)`),
 * subtle ambient top sheen / corner refraction glow, vertical specular glass rim border
 * (`Color.White.copy(0.24f)` -> `Color(0xFF00E5FF).copy(0.10f)`), and soft depth shadow.
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(24.dp),
    selected: Boolean = false,
    accentColor: Color = LiquidGlassTokens.CyanRefraction,
    elevation: Dp = 8.dp,
    darkGlassColor: Color = LiquidGlassTokens.DarkGlassFill,
    showAmbientGlow: Boolean = true,
): Modifier = composed {
    val isDark = isLiquidDarkTheme()
    val baseFill = when {
        isDark && selected -> LiquidGlassTokens.DarkGlassSelectedFill
        isDark -> darkGlassColor
        selected -> LiquidGlassTokens.LightGlassSelectedFill
        else -> LiquidGlassTokens.LightGlassFill
    }
    val topRimColor = when {
        isDark && selected -> Color.White.copy(alpha = 0.34f)
        isDark -> Color.White.copy(alpha = 0.24f)
        selected -> Color.White.copy(alpha = 0.95f)
        else -> Color.White.copy(alpha = 0.80f)
    }
    val midRimColor = when {
        isDark && selected -> accentColor.copy(alpha = 0.22f)
        isDark -> Color.White.copy(alpha = 0.06f)
        else -> accentColor.copy(alpha = 0.10f)
    }
    val bottomRimColor = when {
        isDark && selected -> accentColor.copy(alpha = 0.32f)
        isDark -> LiquidGlassTokens.CyanRefraction.copy(alpha = 0.12f)
        selected -> accentColor.copy(alpha = 0.38f)
        else -> accentColor.copy(alpha = 0.16f)
    }
    val sheenBrush = Brush.verticalGradient(
        colors = if (isDark) {
            listOf(
                Color.White.copy(alpha = if (selected) 0.11f else 0.075f),
                Color.Transparent,
                accentColor.copy(alpha = if (selected) 0.09f else 0.035f),
            )
        } else {
            listOf(
                Color.White.copy(alpha = 0.65f),
                Color.Transparent,
                accentColor.copy(alpha = if (selected) 0.10f else 0.04f),
            )
        },
    )

    this
        .then(
            if (elevation > 0.dp) {
                Modifier.shadow(
                    elevation = elevation,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = if (isDark) 0.42f else 0.14f),
                    spotColor = accentColor.copy(alpha = if (isDark) 0.14f else 0.10f),
                )
            } else {
                Modifier
            },
        )
        .clip(shape)
        .background(baseFill, shape)
        .background(sheenBrush, shape)
        .then(
            if (showAmbientGlow) {
                Modifier.drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = if (selected) 0.16f else if (isDark) 0.08f else 0.06f),
                                Color.Transparent,
                            ),
                            center = Offset(size.width * 0.88f, size.height * 0.12f),
                            radius = size.maxDimension * 0.62f,
                        ),
                        radius = size.maxDimension * 0.62f,
                        center = Offset(size.width * 0.88f, size.height * 0.12f),
                    )
                }
            } else {
                Modifier
            },
        )
        .border(
            width = if (selected) 1.25.dp else 1.dp,
            brush = Brush.verticalGradient(
                colors = listOf(topRimColor, midRimColor, bottomRimColor),
            ),
            shape = shape,
        )
}

/**
 * Non-interactive Liquid Glass card container.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    selected: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    elevation: Dp = 8.dp,
    darkGlassColor: Color = LiquidGlassTokens.DarkGlassFill,
    showAmbientGlow: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier = modifier.liquidGlass(
                shape = shape,
                selected = selected,
                accentColor = accentColor,
                elevation = elevation,
                darkGlassColor = darkGlassColor,
                showAmbientGlow = showAmbientGlow,
            ),
            content = content,
        )
    }
}

/**
 * Interactive Liquid Glass card container with Material ripple feedback.
 */
@Composable
fun LiquidGlassCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = RoundedCornerShape(24.dp),
    selected: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    elevation: Dp = 8.dp,
    darkGlassColor: Color = LiquidGlassTokens.DarkGlassFill,
    showAmbientGlow: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) {
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Column(
            modifier = modifier
                .liquidGlass(
                    shape = shape,
                    selected = selected,
                    accentColor = accentColor,
                    elevation = elevation,
                    darkGlassColor = darkGlassColor,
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

/**
 * Compact pill/chip Liquid Glass container for retention chips, quick toggles, and badges.
 */
@Composable
fun LiquidGlassPill(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    shape: Shape = RoundedCornerShape(50),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val pillModifier = modifier
        .liquidGlass(
            shape = shape,
            selected = selected,
            accentColor = accentColor,
            elevation = if (selected) 6.dp else 2.dp,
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
