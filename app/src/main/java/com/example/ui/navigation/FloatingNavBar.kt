package com.example.ui.navigation

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppUiStyle
import com.example.ui.components.LiquidGlassTokens
import com.example.ui.components.akitSurface
import com.example.ui.theme.LocalAKitDesign
import com.example.ui.theme.RobotoCondensedFontFamily
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * RedotPay / iOS 26-inspired Interactive Sliding Liquid Glass floating bottom navigation bar.
 *
 * Supports both instant tap-to-switch AND continuous horizontal finger dragging across tabs:
 * - A luminous translucent Liquid Glass Magnifying Droplet/Lens smoothly tracks the finger X position
 *   with a bright specular top white rim, subtle cyan refraction glow, and lift depth.
 * - The tab icon & label underneath dynamically magnify (~1.18x) and brighten smoothly based on
 *   proximity to the droplet center via GPU-accelerated `graphicsLayer` (zero relayout).
 * - Fires subtle haptic ticks (`HapticFeedbackType.TextHandleMove`) across tab boundaries and
 *   spring-snaps cleanly onto the target destination on release.
 */
@Composable
fun AKitBottomNavigationBar(
    currentDestination: AKitDestination,
    onSelectDestination: (AKitDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    val destinations = AKitDestination.entries
    val selectedIndex = destinations.indexOf(currentDestination).coerceAtLeast(0)
    val isDarkTheme = MaterialTheme.colorScheme.background.luminance() < 0.45f
    val uiStyle = LocalAKitDesign.current.uiStyle
    val accentColor = MaterialTheme.colorScheme.primary
    val cyanTint = LiquidGlassTokens.CyanRefraction
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val currentSelectedIndexState by rememberUpdatedState(selectedIndex)
    val onSelectDestinationState by rememberUpdatedState(onSelectDestination)

    val navContainerShape = when (uiStyle) {
        AppUiStyle.CARBON_DESIGN -> RoundedCornerShape(3.dp)
        AppUiStyle.FLUENT_DESIGN -> RoundedCornerShape(14.dp)
        AppUiStyle.MATERIAL_UI -> RoundedCornerShape(16.dp)
        AppUiStyle.APPLE_HIG -> RoundedCornerShape(22.dp)
        else -> RoundedCornerShape(50)
    }
    val pillShape = when (uiStyle) {
        AppUiStyle.CARBON_DESIGN -> RoundedCornerShape(2.dp)
        AppUiStyle.FLUENT_DESIGN -> RoundedCornerShape(10.dp)
        AppUiStyle.MATERIAL_UI -> RoundedCornerShape(12.dp)
        AppUiStyle.APPLE_HIG -> RoundedCornerShape(16.dp)
        else -> RoundedCornerShape(50)
    }
    val useRefractiveBlur = uiStyle == AppUiStyle.LIQUID_GLASS ||
        uiStyle == AppUiStyle.GLASSMORPHISM ||
        uiStyle == AppUiStyle.AURORA_UI

    Box(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
                .height(68.dp)
                .then(
                    if (uiStyle == AppUiStyle.LIQUID_GLASS) {
                        Modifier
                            .shadow(
                                elevation = 18.dp,
                                shape = navContainerShape,
                                ambientColor = Color.Black.copy(alpha = if (isDarkTheme) 0.54f else 0.18f),
                                spotColor = accentColor.copy(alpha = if (isDarkTheme) 0.24f else 0.14f),
                            )
                            .clip(navContainerShape)
                            .border(
                                width = 1.25.dp,
                                brush = Brush.verticalGradient(
                                    colors = if (isDarkTheme) {
                                        listOf(
                                            Color.White.copy(alpha = 0.44f),
                                            Color.White.copy(alpha = 0.09f),
                                            cyanTint.copy(alpha = 0.26f),
                                        )
                                    } else {
                                        listOf(
                                            Color.White.copy(alpha = 0.96f),
                                            accentColor.copy(alpha = 0.14f),
                                            accentColor.copy(alpha = 0.28f),
                                        )
                                    },
                                ),
                                shape = navContainerShape,
                            )
                    } else {
                        Modifier.akitSurface(
                            shape = navContainerShape,
                            selected = false,
                            accentColor = accentColor,
                            elevation = 10.dp,
                            styleOverride = uiStyle,
                            isPill = true,
                            showAmbientGlow = uiStyle == AppUiStyle.AURORA_UI,
                        )
                    },
                )
                .testTag("akit_liquid_glass_bottom_nav_bar"),
        ) {
            // Layer 1: Style-aware translucent backdrop (Android 12+ blur ONLY for glass/aurora nav bar)
            if (useRefractiveBlur) {
                val glassBaseColor = when (uiStyle) {
                    AppUiStyle.LIQUID_GLASS -> if (isDarkTheme) Color(0x9E0E1722) else Color(0xCCF6FAFF)
                    AppUiStyle.GLASSMORPHISM -> if (isDarkTheme) Color(0x88142130) else Color(0xB8FFFFFF)
                    else -> if (isDarkTheme) Color(0xB4101628) else Color(0xD2F5F4FF)
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(glassBaseColor)
                        .then(
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                Modifier.blur(if (uiStyle == AppUiStyle.GLASSMORPHISM) 22.dp else 18.dp)
                            } else {
                                Modifier
                            },
                        )
                        .background(
                            brush = Brush.verticalGradient(
                                colors = if (isDarkTheme) {
                                    listOf(
                                        Color.White.copy(alpha = if (uiStyle == AppUiStyle.LIQUID_GLASS) 0.18f else 0.11f),
                                        Color(0x44121820),
                                        accentColor.copy(alpha = 0.09f),
                                    )
                                } else {
                                    listOf(
                                        Color.White.copy(alpha = 0.72f),
                                        Color(0x40E2EDF5),
                                        accentColor.copy(alpha = 0.08f),
                                    )
                                },
                            ),
                        ),
                )
            }

            // Layer 2: Interactive Gesture Surface + Luminous Magnifying Droplet + Tab Icons
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
            ) {
                val tabCount = destinations.size
                val tabWidthDp = maxWidth / tabCount
                val totalWidthPx = with(density) { maxWidth.toPx() }.coerceAtLeast(1f)
                val tabWidthPx = totalWidthPx / tabCount

                var isDragging by remember { mutableStateOf(false) }
                var hoveredIndex by remember { mutableIntStateOf(selectedIndex) }
                var dropletFraction by remember { mutableFloatStateOf(selectedIndex.toFloat()) }
                val animatedFraction = remember { Animatable(selectedIndex.toFloat()) }

                // Sync spring when destination changes externally or via tap
                LaunchedEffect(selectedIndex, isDragging) {
                    if (!isDragging) {
                        hoveredIndex = selectedIndex
                        animatedFraction.animateTo(
                            targetValue = selectedIndex.toFloat(),
                            animationSpec = spring(
                                dampingRatio = 0.72f,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        )
                        dropletFraction = animatedFraction.value
                    }
                }

                val activeLensFraction = if (isDragging) dropletFraction else animatedFraction.value
                val dragLiftProgress by animateFloatAsState(
                    targetValue = if (isDragging) 1f else 0f,
                    animationSpec = spring(
                        dampingRatio = 0.70f,
                        stiffness = Spring.StiffnessMedium,
                    ),
                    label = "droplet_lift_progress",
                )

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(tabCount, totalWidthPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val downX = down.position.x
                                var movedPastSlop = false
                                val touchSlop = viewConfiguration.touchSlop
                                var lastTickIndex = currentSelectedIndexState

                                fun xToClampedFraction(x: Float): Float =
                                    ((x / tabWidthPx) - 0.5f).coerceIn(0f, (tabCount - 1).toFloat())

                                fun xToIndex(x: Float): Int =
                                    (x / tabWidthPx).toInt().coerceIn(0, tabCount - 1)

                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                        ?: break

                                    if (!change.pressed) {
                                        val releaseIdx = xToIndex(change.position.x)
                                        if (movedPastSlop) {
                                            isDragging = false
                                            hoveredIndex = releaseIdx
                                            scope.launch {
                                                animatedFraction.snapTo(dropletFraction)
                                                animatedFraction.animateTo(
                                                    targetValue = releaseIdx.toFloat(),
                                                    animationSpec = spring(
                                                        dampingRatio = 0.68f,
                                                        stiffness = Spring.StiffnessMediumLow,
                                                    ),
                                                )
                                                dropletFraction = animatedFraction.value
                                            }
                                            if (releaseIdx != currentSelectedIndexState) {
                                                onSelectDestinationState(destinations[releaseIdx])
                                            }
                                        } else {
                                            // Standard crisp tap
                                            val tapIdx = xToIndex(change.position.x)
                                            if (tapIdx != currentSelectedIndexState) {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                onSelectDestinationState(destinations[tapIdx])
                                            }
                                        }
                                        change.consume()
                                        break
                                    }

                                    val totalDeltaX = abs(change.position.x - downX)
                                    if (!movedPastSlop && totalDeltaX > touchSlop) {
                                        movedPastSlop = true
                                        isDragging = true
                                        val initialIdx = xToIndex(change.position.x)
                                        lastTickIndex = initialIdx
                                        hoveredIndex = initialIdx
                                        dropletFraction = xToClampedFraction(change.position.x)
                                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }

                                    if (movedPastSlop && change.positionChange().x != 0f) {
                                        change.consume()
                                        val clampedFrac = xToClampedFraction(change.position.x)
                                        dropletFraction = clampedFrac
                                        val newHoverIdx = clampedFrac.roundToInt().coerceIn(0, tabCount - 1)
                                        if (newHoverIdx != lastTickIndex) {
                                            lastTickIndex = newHoverIdx
                                            hoveredIndex = newHoverIdx
                                            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        }
                                    }
                                }
                            }
                        },
                ) {
                    // Style-adapted Sliding Active Indicator / Liquid Glass Magnifying Droplet
                    val dropletOffsetX = (activeLensFraction * tabWidthPx).roundToInt()
                    val dropletScaleX = 1f + (0.09f * dragLiftProgress)
                    val dropletScaleY = 1f + (0.06f * dragLiftProgress)
                    val indicatorFillBrush = when (uiStyle) {
                        AppUiStyle.LIQUID_GLASS, AppUiStyle.GLASSMORPHISM, AppUiStyle.AURORA_UI -> Brush.verticalGradient(
                            colors = if (isDarkTheme) {
                                listOf(
                                    Color.White.copy(alpha = 0.18f + 0.10f * dragLiftProgress),
                                    accentColor.copy(alpha = 0.26f + 0.12f * dragLiftProgress),
                                    cyanTint.copy(alpha = 0.14f + 0.08f * dragLiftProgress),
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.90f),
                                    accentColor.copy(alpha = 0.24f + 0.10f * dragLiftProgress),
                                    cyanTint.copy(alpha = 0.14f + 0.08f * dragLiftProgress),
                                )
                            },
                        )
                        AppUiStyle.CARBON_DESIGN -> Brush.verticalGradient(
                            listOf(
                                accentColor.copy(alpha = if (isDarkTheme) 0.24f else 0.16f),
                                accentColor.copy(alpha = if (isDarkTheme) 0.24f else 0.16f),
                            ),
                        )
                        else -> Brush.verticalGradient(
                            listOf(
                                accentColor.copy(alpha = if (isDarkTheme) 0.22f + 0.08f * dragLiftProgress else 0.18f),
                                accentColor.copy(alpha = if (isDarkTheme) 0.14f else 0.12f),
                            ),
                        )
                    }
                    val indicatorRimBrush = when (uiStyle) {
                        AppUiStyle.LIQUID_GLASS, AppUiStyle.GLASSMORPHISM, AppUiStyle.AURORA_UI -> Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (isDarkTheme) (0.42f + 0.24f * dragLiftProgress) else 0.96f),
                                accentColor.copy(alpha = if (isDarkTheme) (0.42f + 0.26f * dragLiftProgress) else 0.48f),
                            ),
                        )
                        else -> Brush.verticalGradient(
                            listOf(
                                accentColor.copy(alpha = if (isDarkTheme) 0.55f else 0.45f),
                                accentColor.copy(alpha = if (isDarkTheme) 0.35f else 0.30f),
                            ),
                        )
                    }

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(x = dropletOffsetX, y = 0) }
                            .width(tabWidthDp)
                            .fillMaxHeight()
                            .padding(horizontal = 2.dp)
                            .graphicsLayer {
                                scaleX = dropletScaleX
                                scaleY = dropletScaleY
                            }
                            .shadow(
                                elevation = if (uiStyle == AppUiStyle.CARBON_DESIGN || uiStyle == AppUiStyle.APPLE_HIG) {
                                    0.dp
                                } else {
                                    (4f + 8f * dragLiftProgress).dp
                                },
                                shape = pillShape,
                                ambientColor = accentColor.copy(alpha = 0.28f),
                                spotColor = accentColor.copy(alpha = 0.42f),
                            )
                            .clip(pillShape)
                            .background(brush = indicatorFillBrush)
                            .border(
                                width = (1f + 0.45f * dragLiftProgress).dp,
                                brush = indicatorRimBrush,
                                shape = pillShape,
                            ),
                    )

                    // Interactive Tab Items with Proximity-Driven Droplet Magnification
                    Row(
                        modifier = Modifier.fillMaxSize(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        destinations.forEachIndexed { index, destination ->
                            val isActiveVisual = if (isDragging) {
                                index == hoveredIndex
                            } else {
                                destination == currentDestination
                            }
                            val isSelected = destination == currentDestination
                            val label = stringResource(destination.labelRes)

                            // Smooth continuous magnification when the liquid droplet glides over this tab
                            val distanceToLens = abs(activeLensFraction - index.toFloat())
                            val proximity = (1f - distanceToLens).coerceIn(0f, 1f)
                            val targetScale = if (isDragging) {
                                1f + (0.18f * proximity)
                            } else if (isSelected) {
                                1.04f
                            } else {
                                1.0f
                            }
                            val itemScale by animateFloatAsState(
                                targetValue = targetScale,
                                animationSpec = spring(
                                    dampingRatio = 0.72f,
                                    stiffness = Spring.StiffnessMedium,
                                ),
                                label = "nav_tab_lens_scale",
                            )
                            val itemLiftPx = if (isDragging) -3.5f * proximity else 0f

                            val contentColor by animateColorAsState(
                                targetValue = when {
                                    isActiveVisual && isDarkTheme -> Color(0xFF9DF2FF)
                                    isActiveVisual -> accentColor
                                    isDarkTheme -> Color(0xFFA6B6C6)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                animationSpec = tween(170),
                                label = "nav_item_color",
                            )

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(pillShape)
                                    .semantics(mergeDescendants = true) {
                                        role = Role.Tab
                                        selected = isSelected
                                        onClick(label = label) {
                                            onSelectDestination(destination)
                                            true
                                        }
                                    }
                                    .graphicsLayer {
                                        scaleX = itemScale
                                        scaleY = itemScale
                                        translationY = itemLiftPx
                                    }
                                    .testTag(destination.testTag),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                            ) {
                                Icon(
                                    imageVector = if (isActiveVisual) {
                                        destination.selectedIcon
                                    } else {
                                        destination.unselectedIcon
                                    },
                                    contentDescription = label,
                                    tint = contentColor,
                                    modifier = Modifier.size(21.dp),
                                )
                                Text(
                                    text = label,
                                    fontFamily = RobotoCondensedFontFamily,
                                    fontWeight = if (isActiveVisual) FontWeight.Bold else FontWeight.Medium,
                                    fontSize = 11.5.sp,
                                    letterSpacing = 0.35.sp,
                                    color = contentColor,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AKitNavigationRail(
    currentDestination: AKitDestination,
    onSelectDestination: (AKitDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationRail(
        modifier = modifier.testTag("akit_navigation_rail"),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AKitDestination.entries.forEach { destination ->
                val isSelected = destination == currentDestination
                val label = stringResource(destination.labelRes)
                NavigationRailItem(
                    selected = isSelected,
                    onClick = { onSelectDestination(destination) },
                    icon = {
                        Icon(
                            imageVector = if (isSelected) destination.selectedIcon else destination.unselectedIcon,
                            contentDescription = label,
                        )
                    },
                    label = {
                        Text(
                            text = label,
                            fontFamily = RobotoCondensedFontFamily,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                    colors = NavigationRailItemDefaults.colors(
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                    modifier = Modifier.testTag("${destination.testTag}_rail"),
                )
            }
        }
    }
}
