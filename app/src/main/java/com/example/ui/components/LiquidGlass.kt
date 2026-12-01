package com.example.ui.components

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Shared surface helpers delegating directly to A-Kit's reactive 11-Style UI Design Engine
 * ([AkitStyleEngine]), so every card, pill, tile, and modal sheet across the app automatically
 * transforms when the user switches styles in Settings or Design Studio.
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
fun liquidGlassModalContainerColor(): Color = akitModalContainerColor()

fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(24.dp),
    selected: Boolean = false,
    accentColor: Color = LiquidGlassTokens.CyanRefraction,
    elevation: Dp = 8.dp,
    darkGlassColor: Color = LiquidGlassTokens.DarkGlassFill,
    showAmbientGlow: Boolean = true,
): Modifier = akitSurface(
    shape = shape,
    selected = selected,
    accentColor = accentColor,
    elevation = elevation,
    showAmbientGlow = showAmbientGlow,
)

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
    AkitCard(
        modifier = modifier,
        shape = shape,
        selected = selected,
        accentColor = accentColor,
        elevation = elevation,
        showAmbientGlow = showAmbientGlow,
        content = content,
    )
}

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
    AkitCard(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        shape = shape,
        selected = selected,
        accentColor = accentColor,
        elevation = elevation,
        showAmbientGlow = showAmbientGlow,
        content = content,
    )
}

@Composable
fun LiquidGlassPill(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    shape: Shape = RoundedCornerShape(50),
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    AkitPill(
        modifier = modifier,
        selected = selected,
        accentColor = accentColor,
        shape = shape,
        onClick = onClick,
        content = content,
    )
}
