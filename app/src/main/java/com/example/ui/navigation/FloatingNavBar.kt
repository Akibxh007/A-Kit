package com.example.ui.navigation

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.RobotoCondensedFontFamily

/**
 * Floating pill-shaped Liquid Glass bottom navigation bar inset from screen edges and system
 * navigation bar so scrolled screen content passes visibly underneath with frosted translucency,
 * a 1dp vertical specular glass rim, and a spring-animated luminous cyan-tinted active capsule.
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
    val cyanTint = Color(0xFF00E5FF)

    val pillShape = RoundedCornerShape(50)
    val glassBaseColor = if (isDarkTheme) {
        Color(0xC012161A)
    } else {
        Color(0xD6F4F8FB)
    }
    val topSpecularRim = if (isDarkTheme) {
        Color.White.copy(alpha = 0.26f)
    } else {
        Color.White.copy(alpha = 0.85f)
    }
    val bottomSpecularRim = if (isDarkTheme) {
        cyanTint.copy(alpha = 0.16f)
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
                .height(66.dp)
                .shadow(
                    elevation = 14.dp,
                    shape = pillShape,
                    ambientColor = Color.Black.copy(alpha = 0.45f),
                    spotColor = cyanTint.copy(alpha = 0.14f),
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
            // Layer 1: Translucent Liquid Glass backdrop (Android 12+ blur applied ONLY to backdrop layer)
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
                                    Color.White.copy(alpha = 0.11f),
                                    Color(0x66121820),
                                    cyanTint.copy(alpha = 0.06f),
                                )
                            } else {
                                listOf(
                                    Color.White.copy(alpha = 0.55f),
                                    Color(0x55E2EDF5),
                                    accentColor.copy(alpha = 0.06f),
                                )
                            },
                        ),
                    ),
            )

            // Layer 2: Crisp Foreground Tabs + Spring-Animated Active Liquid Capsule
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp, vertical = 5.dp),
            ) {
                val tabWidth = maxWidth / destinations.size
                val indicatorOffset by animateDpAsState(
                    targetValue = tabWidth * selectedIndex,
                    animationSpec = spring(
                        dampingRatio = 0.74f,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                    label = "liquid_nav_pill_offset",
                )

                // Luminous Frosted Cyan-Tinted Active Glass Pill
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(tabWidth)
                        .fillMaxHeight()
                        .padding(horizontal = 2.dp)
                        .clip(pillShape)
                        .background(
                            brush = Brush.verticalGradient(
                                colors = if (isDarkTheme) {
                                    listOf(
                                        cyanTint.copy(alpha = 0.24f),
                                        accentColor.copy(alpha = 0.14f),
                                    )
                                } else {
                                    listOf(
                                        accentColor.copy(alpha = 0.22f),
                                        cyanTint.copy(alpha = 0.12f),
                                    )
                                },
                            ),
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    Color.White.copy(alpha = if (isDarkTheme) 0.28f else 0.7f),
                                    cyanTint.copy(alpha = if (isDarkTheme) 0.34f else 0.28f),
                                ),
                            ),
                            shape = pillShape,
                        ),
                )

                // Interactive Tab Items (each >= 56dp height for comfortable accessibility touch target)
                Row(
                    modifier = Modifier.fillMaxSize(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    destinations.forEach { destination ->
                        val isSelected = destination == currentDestination
                        val label = stringResource(destination.labelRes)
                        val contentColor by animateColorAsState(
                            targetValue = when {
                                isSelected && isDarkTheme -> Color(0xFF7CEEFF)
                                isSelected -> accentColor
                                isDarkTheme -> Color(0xFFA6B6C6)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            animationSpec = tween(220),
                            label = "nav_item_color",
                        )

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(pillShape)
                                .semantics { selected = isSelected }
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = ripple(bounded = true, color = cyanTint),
                                    role = Role.Tab,
                                    onClick = { onSelectDestination(destination) },
                                )
                                .testTag(destination.testTag),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                        ) {
                            Icon(
                                imageVector = if (isSelected) {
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
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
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
