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
import com.example.ui.components.LiquidGlassTokens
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
    val accentColor = MaterialTheme.colorScheme.primary
    val cyanTint = LiquidGlassTokens.CyanRefraction
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val currentSelectedIndexState by rememberUpdatedState(selectedIndex)
    val onSelectDestinationState by rememberUpdatedState(onSelectDestination)

    val pillShape = RoundedCornerShape(50)
    val glassBaseColor = if (isDarkTheme) {
        Color(0xC412161C)
    } else {
        Color(0xDCF4F8FC)
    }
    val topSpecularRim = if (isDarkTheme) {
        Color.White.copy(alpha = 0.28f)
    } else {
        Color.White.copy(alpha = 0.88f)
    }
    val bottomSpecularRim = if (isDarkTheme) {
        cyanTint.copy(alpha = 0.18f)
    } else {
        accentColor.copy(alpha = 0.22f)
    }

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
                .shadow(
                    elevation = 16.dp,
                    shape = pillShape,
                    ambientColor = Color.Black.copy(alpha = 0.48f),
                    spotColor = cyanTint.copy(alpha = 0.16f),
                )
                .clip(pillShape)
                .border(
                    width = 1.dp,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            topSpecularRim,
                            if (isDarkTheme) Color.White.copy(alpha = 0.08f) else accentColor.copy(alpha = 0.08f),
                            bottomSpecularRim,
                        ),
                    ),
                    shape = pillShape,
                )
                .testTag("akit_liquid_glass_bottom_nav_bar"),
        ) {
            // Layer 1: Translucent Liquid Glass backdrop (Android 12+ blur applied ONLY to static nav backdrop)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(glassBaseColor)
                    .then(
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            Modifier.blur(18.dp)
                        } else {
                            Modifier
                        },
                    )
                    .background(
                        brush = Brush.verticalGradient(
                            colors = if (isDarkTheme) {
                                listOf(
                                    Color.White.copy(alpha = 0.12f),
                                    Color(0x66121820),
                                    cyanTint.copy(alpha = 0.07f),
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.60f),
                                    Color(0x55E2EDF5),
                                    accentColor.copy(alpha = 0.07f),
                                )
                            },
                        ),
                    ),
            )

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
                    // Luminous Liquid Glass Magnifying Droplet / Lens Pill
                    val dropletOffsetX = (activeLensFraction * tabWidthPx).roundToInt()
                    val dropletScaleX = 1f + (0.09f * dragLiftProgress)
                    val dropletScaleY = 1f + (0.06f * dragLiftProgress)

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
                                elevation = (4f + 8f * dragLiftProgress).dp,
                                shape = pillShape,
                                ambientColor = cyanTint.copy(alpha = 0.28f),
                                spotColor = cyanTint.copy(alpha = 0.45f),
                            )
                            .clip(pillShape)
                            .background(
                                brush = Brush.verticalGradient(
                                    colors = if (isDarkTheme) {
                                        listOf(
                                            Color.White.copy(alpha = 0.14f + 0.10f * dragLiftProgress),
                                            cyanTint.copy(alpha = 0.24f + 0.12f * dragLiftProgress),
                                            accentColor.copy(alpha = 0.14f + 0.08f * dragLiftProgress),
                                        )
                                    } else {
                                        listOf(
                                            Color.White.copy(alpha = 0.85f),
                                            accentColor.copy(alpha = 0.22f + 0.10f * dragLiftProgress),
                                            cyanTint.copy(alpha = 0.14f + 0.08f * dragLiftProgress),
                                        )
                                    },
                                ),
                            )
                            .border(
                                width = (1f + 0.45f * dragLiftProgress).dp,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = if (isDarkTheme) (0.36f + 0.24f * dragLiftProgress) else 0.92f),
                                        cyanTint.copy(alpha = if (isDarkTheme) (0.38f + 0.28f * dragLiftProgress) else 0.45f),
                                    ),
                                ),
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
