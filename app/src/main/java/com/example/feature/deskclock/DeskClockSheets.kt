package com.example.feature.deskclock

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppFontFamily
import com.example.feature.deskclock.widgets.FlipClockWidgetProvider
import com.example.feature.deskclock.widgets.MinimalClockWidgetProvider
import com.example.feature.deskclock.widgets.WorldClockWidgetProvider
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.resolveAppFontFamily

private val OverlayScrimBg = Color(0xF2090C11)
private val OverlayCardBg = Color(0xFF141820)
private val OverlayCardBorder = Color(0x1FFFFFFF)
private val OverlayTextPrimary = Color(0xFFF3F6FA)
private val OverlayTextSecondary = Color(0xFF98A4B5)

/**
 * Full-screen dark frosted in-screen overlay with two top tabs: `Theme` and `Font`.
 * Rendered directly inside the parent root `Box` (NOT a separate Dialog/Sheet window) so Android's
 * system status bar and navigation bar never flash when opening it in fullscreen standby mode.
 */
@Composable
fun DeskClockThemeFontOverlay(
    selectedTheme: DeskClockTheme,
    selectedFont: AppFontFamily,
    appAccentColor: Color,
    initialTabIndex: Int = 0,
    onSelectTheme: (DeskClockTheme) -> Unit,
    onSelectFont: (AppFontFamily) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    var activeTab by remember(initialTabIndex) { mutableIntStateOf(initialTabIndex.coerceIn(0, 1)) }
    val activeClockFont = remember(selectedFont) { resolveAppFontFamily(selectedFont) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OverlayScrimBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("desk_clock_theme_font_overlay"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 860.dp)
                .padding(horizontal = 20.dp),
        ) {
            // Top bar with centered `Theme | Font` segmented switcher & close button
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Spacer(modifier = Modifier.size(44.dp))

                Surface(
                    shape = CircleShape,
                    color = Color(0xFF171C26),
                    border = BorderStroke(1.dp, OverlayCardBorder),
                ) {
                    Row(
                        modifier = Modifier.padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        listOf("Theme", "Font").forEachIndexed { idx, title ->
                            val isSelected = activeTab == idx
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (isSelected) appAccentColor else Color.Transparent)
                                    .clickable { activeTab = idx }
                                    .padding(horizontal = 24.dp, vertical = 9.dp)
                                    .testTag("desk_clock_picker_tab_${title.lowercase()}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = title,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = if (isSelected) Color(0xFF070C10) else OverlayTextSecondary,
                                )
                            }
                        }
                    }
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF171C26))
                        .testTag("desk_clock_overlay_close"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = OverlayTextPrimary,
                    )
                }
            }

            if (activeTab == 0) {
                // 2-Column 16:10 Theme Showcase Grid (All 13 free offline themes)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("desk_clock_themes_grid"),
                ) {
                    items(DeskClockTheme.entries, key = { it.key }) { theme ->
                        DeskClockThemeThumbnail(
                            theme = theme,
                            selected = selectedTheme == theme,
                            appAccentColor = appAccentColor,
                            fontFamily = activeClockFont,
                            largeGridCard = true,
                            onClick = { onSelectTheme(theme) },
                        )
                    }
                }
            } else {
                // 2-Column Offline Font Showcase Grid (All 11 bundled offline fonts)
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    contentPadding = PaddingValues(top = 4.dp, bottom = 28.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("desk_clock_fonts_grid"),
                ) {
                    items(AppFontFamily.entries, key = { it.storageKey }) { font ->
                        val isSelected = selectedFont == font
                        val family = remember(font) { resolveAppFontFamily(font) }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(if (isSelected) appAccentColor.copy(alpha = 0.14f) else OverlayCardBg)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) appAccentColor else OverlayCardBorder,
                                    shape = RoundedCornerShape(20.dp),
                                )
                                .clickable { onSelectFont(font) }
                                .padding(horizontal = 14.dp, vertical = 16.dp)
                                .testTag("desk_clock_font_${font.storageKey}"),
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = "23:45",
                                    fontFamily = family,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 34.sp,
                                    letterSpacing = (-1.5).sp,
                                    color = if (isSelected) appAccentColor else OverlayTextPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                )
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = font.label,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = OverlayTextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = font.categoryTag,
                                        style = MonoLabelStyle.copy(fontSize = 9.5.sp),
                                        color = OverlayTextSecondary,
                                    )
                                }
                            }

                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .size(22.dp)
                                        .clip(CircleShape)
                                        .background(appAccentColor),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Selected font",
                                        tint = Color(0xFF070C10),
                                        modifier = Modifier.size(14.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * In-screen dark frosted Settings overlay for Desk Clock.
 * Stays inside the fullscreen Compose hierarchy so system bars never flash.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeskClockSettingsOverlay(
    prefs: DeskClockPreferences,
    appAccentColor: Color,
    onUpdate: ((DeskClockPreferences) -> DeskClockPreferences) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OverlayScrimBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("desk_clock_settings_overlay"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Clock Settings",
                        fontWeight = FontWeight.Bold,
                        fontSize = 22.sp,
                        color = OverlayTextPrimary,
                    )
                    Text(
                        text = "100% offline • instant live preview",
                        fontSize = 12.sp,
                        color = OverlayTextSecondary,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF171C26))
                        .testTag("desk_clock_settings_close"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close settings", tint = OverlayTextPrimary)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                OverlaySectionLabel("CLOCK FACE STYLE", appAccentColor)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    DeskClockStyle.entries.forEach { style ->
                        OverlayPillChip(
                            label = style.label,
                            selected = prefs.clockStyle == style,
                            accent = appAccentColor,
                            onClick = { onUpdate { it.copy(clockStyle = style) } },
                            testTag = "desk_clock_style_${style.key}",
                        )
                    }
                }

                HorizontalDivider(color = OverlayCardBorder)

                OverlaySectionLabel("TIME & FLIP MECHANICS", appAccentColor)
                OverlayToggleRow(
                    title = "24-Hour Format",
                    subtitle = "Display 00:00–23:59 instead of 12-hour AM/PM",
                    checked = prefs.use24HourFormat,
                    accent = appAccentColor,
                    onCheckedChange = { v -> onUpdate { it.copy(use24HourFormat = v) } },
                    testTag = "desk_clock_toggle_24h",
                )
                OverlayToggleRow(
                    title = "Show Leading Zero",
                    subtitle = "Format single-digit hours as 07 instead of 7",
                    checked = prefs.showLeadingZero,
                    accent = appAccentColor,
                    onCheckedChange = { v -> onUpdate { it.copy(showLeadingZero = v) } },
                )
                OverlayToggleRow(
                    title = "Show Seconds",
                    subtitle = "3-card flip layout in landscape & corner seconds in portrait",
                    checked = prefs.showSeconds,
                    accent = appAccentColor,
                    onCheckedChange = { v -> onUpdate { it.copy(showSeconds = v) } },
                    testTag = "desk_clock_toggle_seconds",
                )
                OverlayToggleRow(
                    title = "3D Mechanical Flip Animation",
                    subtitle = "Smooth 60fps center-hinge split-flap transition",
                    checked = prefs.flipAnimationEnabled,
                    accent = appAccentColor,
                    onCheckedChange = { v -> onUpdate { it.copy(flipAnimationEnabled = v) } },
                )
                OverlayToggleRow(
                    title = "Flip Axis Hinge Line",
                    subtitle = "Crisp center horizontal split gap & inner hinge ticks",
                    checked = prefs.showFlipAxisLine,
                    accent = appAccentColor,
                    onCheckedChange = { v -> onUpdate { it.copy(showFlipAxisLine = v) } },
                )
                OverlayToggleRow(
                    title = "Mechanical Flip Sound",
                    subtitle = "Subtle offline synthesized click when digits flip",
                    checked = prefs.mechanicalFlipSound,
                    accent = appAccentColor,
                    onCheckedChange = { v ->
                        onUpdate { it.copy(mechanicalFlipSound = v) }
                        if (v) DeskClockSoundEngine.playMechanicalFlipClick()
                    },
                )

                OverlaySectionLabel("DATE FORMAT", appAccentColor)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DeskClockDateFormat.entries.forEach { fmt ->
                        OverlayPillChip(
                            label = fmt.label,
                            selected = prefs.dateFormat == fmt,
                            accent = appAccentColor,
                            onClick = { onUpdate { it.copy(dateFormat = fmt) } },
                        )
                    }
                }

                HorizontalDivider(color = OverlayCardBorder)

                OverlaySectionLabel("STANDBY DISPLAY ELEMENTS", appAccentColor)
                OverlayToggleRow(
                    title = "Show Date",
                    subtitle = "Clean date line centered above the clock",
                    checked = prefs.showDate,
                    accent = appAccentColor,
                    onCheckedChange = { v -> onUpdate { it.copy(showDate = v) } },
                )
                OverlayToggleRow(
                    title = "Show Weekday",
                    subtitle = "Displays full weekday cleanly next to the date",
                    checked = prefs.showWeekday,
                    accent = appAccentColor,
                    onCheckedChange = { v -> onUpdate { it.copy(showWeekday = v) } },
                )
                OverlayToggleRow(
                    title = "Show Battery & Live Power",
                    subtitle = "Minimal %, charging wattage (W), and temperature footer",
                    checked = prefs.showBatteryAndPower,
                    accent = appAccentColor,
                    onCheckedChange = { v -> onUpdate { it.copy(showBatteryAndPower = v) } },
                )
                OverlayToggleRow(
                    title = "Show Upcoming Alarm",
                    subtitle = "Reads next Android system alarm offline",
                    checked = prefs.showUpcomingAlarm,
                    accent = appAccentColor,
                    onCheckedChange = { v -> onUpdate { it.copy(showUpcomingAlarm = v) } },
                )
                OverlayToggleRow(
                    title = "Show Custom Desk Tag",
                    subtitle = "Personal motto or status line in the minimal footer",
                    checked = prefs.showCustomTag,
                    accent = appAccentColor,
                    onCheckedChange = { v -> onUpdate { it.copy(showCustomTag = v) } },
                )
                if (prefs.showCustomTag) {
                    OutlinedTextField(
                        value = prefs.customTagText,
                        onValueChange = { text -> onUpdate { it.copy(customTagText = text.take(42)) } },
                        label = { Text("Desk Tag Text", color = OverlayTextSecondary) },
                        placeholder = { Text("Stay Focused", color = OverlayTextSecondary) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = OverlayTextPrimary,
                            unfocusedTextColor = OverlayTextPrimary,
                            focusedBorderColor = appAccentColor,
                            unfocusedBorderColor = OverlayCardBorder,
                            focusedContainerColor = OverlayCardBg,
                            unfocusedContainerColor = OverlayCardBg,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("desk_clock_custom_tag_input"),
                    )
                }

                HorizontalDivider(color = OverlayCardBorder)

                OverlaySectionLabel("OLED PROTECTION & SLEEP TIMER", appAccentColor)
                OverlayToggleRow(
                    title = "AMOLED Burn-In Pixel Shift",
                    subtitle = "Gently shifts clock ±6dp every 45 seconds in fullscreen",
                    checked = prefs.amoledBurnInShift,
                    accent = appAccentColor,
                    onCheckedChange = { v -> onUpdate { it.copy(amoledBurnInShift = v) } },
                )

                Text(
                    text = "Auto-Sleep Timer",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = OverlayTextPrimary,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DeskClockSleepTimer.entries.forEach { timer ->
                        OverlayPillChip(
                            label = timer.label,
                            selected = prefs.sleepTimer == timer,
                            accent = appAccentColor,
                            onClick = { onUpdate { it.copy(sleepTimer = timer) } },
                        )
                    }
                }
            }
        }
    }
}

/**
 * In-screen dark frosted Home Screen Widgets overlay.
 */
@Composable
fun DeskClockWidgetsOverlay(
    prefs: DeskClockPreferences,
    appAccentColor: Color,
    onUpdateWidgetDarkStyle: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    var fallbackTip by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OverlayScrimBg)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .statusBarsPadding()
            .navigationBarsPadding()
            .testTag("desk_clock_widgets_overlay"),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 20.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Widgets,
                        contentDescription = null,
                        tint = appAccentColor,
                    )
                    Column {
                        Text(
                            text = "Home Screen Widgets",
                            fontWeight = FontWeight.Bold,
                            fontSize = 21.sp,
                            color = OverlayTextPrimary,
                        )
                        Text(
                            text = "Zero-drain native Android TextClock widgets",
                            fontSize = 12.sp,
                            color = OverlayTextSecondary,
                        )
                    }
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF171C26))
                        .testTag("desk_clock_widgets_close"),
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close widgets", tint = OverlayTextPrimary)
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = OverlayCardBg,
                    border = BorderStroke(1.dp, OverlayCardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dark Slate Widget Theme",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = OverlayTextPrimary,
                            )
                            Text(
                                text = if (prefs.widgetDarkStyle) "Dark charcoal matte tiles" else "Clean minimal light cards",
                                fontSize = 12.sp,
                                color = OverlayTextSecondary,
                            )
                        }
                        Switch(
                            checked = prefs.widgetDarkStyle,
                            onCheckedChange = onUpdateWidgetDarkStyle,
                            colors = SwitchDefaults.colors(checkedTrackColor = appAccentColor),
                        )
                    }
                }

                if (fallbackTip != null) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = appAccentColor.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, appAccentColor.copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = appAccentColor,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = fallbackTip.orEmpty(),
                                fontSize = 12.5.sp,
                                color = OverlayTextPrimary,
                            )
                        }
                    }
                }

                val dark = prefs.widgetDarkStyle
                val cardBg = if (dark) Color(0xFF0D1015) else Color(0xFFF2F4F8)
                val tileBg = if (dark) Color(0xFF1D222B) else Color(0xFFFFFFFF)
                val digitColor = if (dark) Color(0xFFE8ECF2) else Color(0xFF1A1D21)
                val subColor = if (dark) Color(0xFF8F9AA9) else Color(0xFF5F6B7A)

                WidgetPreviewActionCard(
                    title = "Flip Clock Widget (4×2)",
                    subtitle = "Matte split-flap hour & minute tiles with date readout",
                    buttonTag = "pin_widget_flip_clock",
                    accentColor = appAccentColor,
                    previewContent = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(cardBg)
                                .padding(vertical = 14.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                listOf("23", "45").forEach { d ->
                                    Box(
                                        modifier = Modifier
                                            .size(width = 64.dp, height = 56.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(tileBg),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = d,
                                            fontWeight = FontWeight.Black,
                                            fontSize = 30.sp,
                                            color = digitColor,
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(1.8.dp)
                                                .background(cardBg.copy(alpha = 0.85f)),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "2026/12/07  MONDAY",
                                style = MonoLabelStyle.copy(fontSize = 10.sp),
                                color = subColor,
                            )
                        }
                    },
                    onAddClick = {
                        pinWidgetOrShowTip(
                            context = context,
                            providerClass = FlipClockWidgetProvider::class.java,
                            widgetLabel = "A-Kit Flip Clock",
                            onFallback = { fallbackTip = it },
                        )
                    },
                )

                WidgetPreviewActionCard(
                    title = "Minimal Digital + Date (4×2)",
                    subtitle = "Ultra-clean typographic clock that opens Desk Clock on tap",
                    buttonTag = "pin_widget_minimal_clock",
                    accentColor = appAccentColor,
                    previewContent = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(cardBg)
                                .padding(vertical = 16.dp, horizontal = 16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = "23:45",
                                fontWeight = FontWeight.Light,
                                fontSize = 40.sp,
                                letterSpacing = (-1).sp,
                                color = digitColor,
                            )
                            Text(
                                text = "2026/12/07 · Monday",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = subColor,
                            )
                        }
                    },
                    onAddClick = {
                        pinWidgetOrShowTip(
                            context = context,
                            providerClass = MinimalClockWidgetProvider::class.java,
                            widgetLabel = "A-Kit Minimal Clock",
                            onFallback = { fallbackTip = it },
                        )
                    },
                )

                val sampleCities = remember(prefs.worldCityZoneIds) {
                    prefs.worldCityZoneIds.take(3).map { WorldCityCatalog.resolveCity(it) }
                }
                WidgetPreviewActionCard(
                    title = "World Clock Widget (4×2)",
                    subtitle = "Live offline times for your top 3 selected World Clock cities",
                    buttonTag = "pin_widget_world_clock",
                    accentColor = appAccentColor,
                    previewContent = {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(cardBg)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            sampleCities.forEach { city ->
                                val (t, ap) = WorldCityCatalog.formatCityTime(city.zoneId, prefs.use24HourFormat)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Public,
                                            contentDescription = null,
                                            tint = subColor,
                                            modifier = Modifier.size(13.dp),
                                        )
                                        Text(
                                            text = city.city,
                                            color = digitColor,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp,
                                        )
                                    }
                                    Text(
                                        text = if (ap.isNotBlank()) "$t $ap" else t,
                                        style = MonoLabelStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                        color = digitColor,
                                    )
                                }
                            }
                        }
                    },
                    onAddClick = {
                        pinWidgetOrShowTip(
                            context = context,
                            providerClass = WorldClockWidgetProvider::class.java,
                            widgetLabel = "A-Kit World Clock",
                            onFallback = { fallbackTip = it },
                        )
                    },
                )
            }
        }
    }
}

private fun pinWidgetOrShowTip(
    context: Context,
    providerClass: Class<*>,
    widgetLabel: String,
    onFallback: (String) -> Unit,
) {
    val result = runCatching {
        val manager = AppWidgetManager.getInstance(context)
        if (manager != null && manager.isRequestPinAppWidgetSupported) {
            val component = ComponentName(context, providerClass)
            manager.requestPinAppWidget(component, null, null)
        } else {
            false
        }
    }.getOrDefault(false)

    if (result) {
        Toast.makeText(context, "Confirm on your Home Screen to place $widgetLabel.", Toast.LENGTH_SHORT).show()
        onFallback("If your launcher did not open a prompt, long-press an empty area of your Home Screen → Widgets → A-Kit → $widgetLabel.")
    } else {
        onFallback("Your launcher manages widgets manually: long-press your Home Screen → Widgets → A-Kit → select \"$widgetLabel\".")
    }
}

@Composable
private fun WidgetPreviewActionCard(
    title: String,
    subtitle: String,
    buttonTag: String,
    accentColor: Color,
    previewContent: @Composable () -> Unit,
    onAddClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = OverlayCardBg,
        border = BorderStroke(1.dp, OverlayCardBorder),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.5.sp,
                    color = OverlayTextPrimary,
                )
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = OverlayTextSecondary,
                )
            }
            previewContent()
            Button(
                onClick = onAddClick,
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = Color(0xFF070C10),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag(buttonTag),
            ) {
                Icon(Icons.Rounded.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Add to Home Screen", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun OverlaySectionLabel(text: String, accent: Color) {
    Text(
        text = text,
        style = MonoLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp),
        color = accent,
    )
}

@Composable
private fun OverlayToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
            .let { if (testTag != null) it.testTag(testTag) else it },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.5.sp,
                color = OverlayTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = OverlayTextSecondary,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = accent),
        )
    }
}

@Composable
private fun OverlayPillChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) accent.copy(alpha = 0.20f) else OverlayCardBg,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else OverlayCardBorder,
        ),
        modifier = Modifier.let { if (testTag != null) it.testTag(testTag) else it },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                color = if (selected) accent else OverlayTextPrimary,
            )
        }
    }
}
