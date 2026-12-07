package com.example.feature.deskclock

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.AppFontFamily
import com.example.feature.deskclock.widgets.FlipClockWidgetProvider
import com.example.feature.deskclock.widgets.MinimalClockWidgetProvider
import com.example.feature.deskclock.widgets.WorldClockWidgetProvider
import com.example.ui.components.liquidGlassModalContainerColor
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.resolveAppFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeskClockThemesSheet(
    selectedTheme: DeskClockTheme,
    appAccentColor: Color,
    onSelectTheme: (DeskClockTheme) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val classicThemes = remember { DeskClockTheme.entries.filter { !it.isScenic } }
    val scenicThemes = remember { DeskClockTheme.entries.filter { it.isScenic } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = liquidGlassModalContainerColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Desk Clock Themes",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "14 handcrafted offline themes • 100% free & unlocked",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                ) {
                    Text(
                        text = "14 FREE",
                        style = MonoLabelStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }

            Text(
                text = "CLASSIC & MINIMAL PALETTES",
                style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                classicThemes.forEach { theme ->
                    DeskClockThemeThumbnail(
                        theme = theme,
                        selected = selectedTheme == theme,
                        appAccentColor = appAccentColor,
                        onClick = { onSelectTheme(theme) },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

            Text(
                text = "AMBIENT SCENIC ARTWORK (OFFLINE CANVAS)",
                style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                scenicThemes.forEach { theme ->
                    DeskClockThemeThumbnail(
                        theme = theme,
                        selected = selectedTheme == theme,
                        appAccentColor = appAccentColor,
                        onClick = { onSelectTheme(theme) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeskClockSettingsSheet(
    prefs: DeskClockPreferences,
    onUpdate: ((DeskClockPreferences) -> DeskClockPreferences) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = liquidGlassModalContainerColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Desk Clock Settings",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "All styles, fonts, telemetry, and standby controls stay 100% offline.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // 1. Clock Face Style
            SettingsSectionLabel("CLOCK FACE STYLE")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                DeskClockStyle.entries.forEach { style ->
                    val selected = prefs.clockStyle == style
                    SelectablePillChip(
                        label = style.label,
                        selected = selected,
                        onClick = { onUpdate { it.copy(clockStyle = style) } },
                        testTag = "desk_clock_style_${style.key}",
                    )
                }
            }

            // 2. Independent Clock Typography Selector
            SettingsSectionLabel("INDEPENDENT CLOCK FONT")
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(vertical = 2.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(AppFontFamily.entries, key = { it.storageKey }) { font ->
                    val selected = prefs.clockFont == font
                    val family = remember(font) { resolveAppFontFamily(font) }
                    Surface(
                        onClick = { onUpdate { it.copy(clockFont = font) } },
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier.testTag("desk_clock_font_${font.storageKey}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "09:41",
                                fontFamily = family,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = font.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // 3. Time & Flip Mechanics
            SettingsSectionLabel("TIME & FLIP MECHANICS")
            SettingsToggleRow(
                title = "24-Hour Format",
                subtitle = "Display 00:00–23:59 instead of 12-hour AM/PM",
                checked = prefs.use24HourFormat,
                onCheckedChange = { v -> onUpdate { it.copy(use24HourFormat = v) } },
                testTag = "desk_clock_toggle_24h",
            )
            SettingsToggleRow(
                title = "Show Leading Zero",
                subtitle = "Format single-digit hours as 07 instead of 7",
                checked = prefs.showLeadingZero,
                onCheckedChange = { v -> onUpdate { it.copy(showLeadingZero = v) } },
            )
            SettingsToggleRow(
                title = "Show Seconds",
                subtitle = "Render live ticking seconds card (3-card flip layout)",
                checked = prefs.showSeconds,
                onCheckedChange = { v -> onUpdate { it.copy(showSeconds = v) } },
                testTag = "desk_clock_toggle_seconds",
            )
            SettingsToggleRow(
                title = "3D Flip Animation",
                subtitle = "Smooth mechanical top-to-bottom split-flap transition",
                checked = prefs.flipAnimationEnabled,
                onCheckedChange = { v -> onUpdate { it.copy(flipAnimationEnabled = v) } },
            )
            SettingsToggleRow(
                title = "Flip Axis Hinge Line",
                subtitle = "Classic mechanical center seam & side hinge notches",
                checked = prefs.showFlipAxisLine,
                onCheckedChange = { v -> onUpdate { it.copy(showFlipAxisLine = v) } },
            )
            SettingsToggleRow(
                title = "Mechanical Flip Sound",
                subtitle = "Subtle offline synthesized click when digits flip",
                checked = prefs.mechanicalFlipSound,
                onCheckedChange = { v ->
                    onUpdate { it.copy(mechanicalFlipSound = v) }
                    if (v) DeskClockSoundEngine.playMechanicalFlipClick()
                },
            )

            // 4. Date Format
            SettingsSectionLabel("DATE FORMAT")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DeskClockDateFormat.entries.forEach { fmt ->
                    SelectablePillChip(
                        label = fmt.label,
                        selected = prefs.dateFormat == fmt,
                        onClick = { onUpdate { it.copy(dateFormat = fmt) } },
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // 5. Display Information Overlays
            SettingsSectionLabel("STANDBY DISPLAY OVERLAYS")
            SettingsToggleRow(
                title = "Show Weekday",
                subtitle = "Display full weekday label above the clock",
                checked = prefs.showWeekday,
                onCheckedChange = { v -> onUpdate { it.copy(showWeekday = v) } },
            )
            SettingsToggleRow(
                title = "Show Date",
                subtitle = "Display formatted date alongside weekday",
                checked = prefs.showDate,
                onCheckedChange = { v -> onUpdate { it.copy(showDate = v) } },
            )
            SettingsToggleRow(
                title = "Show Battery & Live Power",
                subtitle = "Show live %, charging wattage (W), and battery temperature",
                checked = prefs.showBatteryAndPower,
                onCheckedChange = { v -> onUpdate { it.copy(showBatteryAndPower = v) } },
            )
            SettingsToggleRow(
                title = "Show Upcoming Alarm",
                subtitle = "Read next Android system alarm badge offline",
                checked = prefs.showUpcomingAlarm,
                onCheckedChange = { v -> onUpdate { it.copy(showUpcomingAlarm = v) } },
            )
            SettingsToggleRow(
                title = "Show Custom Desk Tag",
                subtitle = "Personal motto or status line under the clock",
                checked = prefs.showCustomTag,
                onCheckedChange = { v -> onUpdate { it.copy(showCustomTag = v) } },
            )
            if (prefs.showCustomTag) {
                OutlinedTextField(
                    value = prefs.customTagText,
                    onValueChange = { text -> onUpdate { it.copy(customTagText = text.take(42)) } },
                    label = { Text("Desk Tag Text") },
                    placeholder = { Text("Stay Focused") },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("desk_clock_custom_tag_input"),
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // 6. Standby Protection & Sleep Timer
            SettingsSectionLabel("STANDBY & OLED PROTECTION")
            SettingsToggleRow(
                title = "AMOLED Burn-In Pixel Shift",
                subtitle = "Gently shifts clock ±6dp every 45 seconds in fullscreen",
                checked = prefs.amoledBurnInShift,
                onCheckedChange = { v -> onUpdate { it.copy(amoledBurnInShift = v) } },
            )

            Text(
                text = "Auto-Sleep Timer (Fullscreen Standby)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DeskClockSleepTimer.entries.forEach { timer ->
                    SelectablePillChip(
                        label = timer.label,
                        selected = prefs.sleepTimer == timer,
                        onClick = { onUpdate { it.copy(sleepTimer = timer) } },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeskClockWidgetsSheet(
    prefs: DeskClockPreferences,
    onUpdateWidgetDarkStyle: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var fallbackTip by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = liquidGlassModalContainerColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Widgets,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Column {
                    Text(
                        text = "Home Screen Clock Widgets",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Zero-drain native Android TextClock widgets",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Dark / Light Widget Style Switch
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (prefs.widgetDarkStyle) "Dark charcoal tiles (high contrast)" else "Clean light frosted cards",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = prefs.widgetDarkStyle,
                        onCheckedChange = onUpdateWidgetDarkStyle,
                    )
                }
            }

            if (fallbackTip != null) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)),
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
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = fallbackTip.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }

            val dark = prefs.widgetDarkStyle
            val cardBg = if (dark) Color(0xFF14181F) else Color(0xFFF4F6FA)
            val tileBg = if (dark) Color(0xFF232933) else Color(0xFFFFFFFF)
            val digitColor = if (dark) Color(0xFFF3F6FA) else Color(0xFF161D26)
            val subColor = if (dark) Color(0xFF98A4B3) else Color(0xFF5D6A7B)

            // Widget 1: Flip Clock Widget
            WidgetPreviewActionCard(
                title = "Flip Clock Widget (4×2)",
                subtitle = "Classic split-flap hour & minute tiles with date readout",
                buttonTag = "pin_widget_flip_clock",
                previewContent = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBg)
                            .border(1.dp, subColor.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                            .padding(vertical = 14.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            listOf("09", "41").forEach { d ->
                                Box(
                                    modifier = Modifier
                                        .size(width = 64.dp, height = 56.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(tileBg)
                                        .border(1.dp, subColor.copy(alpha = 0.22f), RoundedCornerShape(12.dp)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = d,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 30.sp,
                                        color = digitColor,
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(1.5.dp)
                                            .background(cardBg.copy(alpha = 0.75f)),
                                    )
                                }
                            }
                        }
                        Text(
                            text = "MON, DEC 07",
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

            // Widget 2: Minimal Digital + Date Widget
            WidgetPreviewActionCard(
                title = "Minimal Digital + Date (4×2)",
                subtitle = "Ultra-clean typographic clock that opens Desk Clock on tap",
                buttonTag = "pin_widget_minimal_clock",
                previewContent = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBg)
                            .border(1.dp, subColor.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                            .padding(vertical = 16.dp, horizontal = 16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = "09:41",
                            fontWeight = FontWeight.Light,
                            fontSize = 40.sp,
                            letterSpacing = (-1).sp,
                            color = digitColor,
                        )
                        Text(
                            text = "Monday • Dec 07",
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

            // Widget 3: World Clock Widget
            val sampleCities = remember(prefs.worldCityZoneIds) {
                prefs.worldCityZoneIds.take(3).map { WorldCityCatalog.resolveCity(it) }
            }
            WidgetPreviewActionCard(
                title = "World Clock Widget (4×2)",
                subtitle = "Live offline times for your top 3 selected World Clock cities",
                buttonTag = "pin_widget_world_clock",
                previewContent = {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(cardBg)
                            .border(1.dp, subColor.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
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
        onFallback("If your launcher did not open a confirmation prompt, long-press an empty area of your Home Screen → Widgets → A-Kit → $widgetLabel.")
    } else {
        onFallback("Your launcher manages widgets manually: long-press your Home Screen → Widgets → A-Kit → select \"$widgetLabel\".")
    }
}

@Composable
private fun WidgetPreviewActionCard(
    title: String,
    subtitle: String,
    buttonTag: String,
    previewContent: @Composable () -> Unit,
    onAddClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            previewContent()
            Button(
                onClick = onAddClick,
                shape = CircleShape,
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
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        style = MonoLabelStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp),
        color = MaterialTheme.colorScheme.primary,
    )
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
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
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SelectablePillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String? = null,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.let { if (testTag != null) it.testTag(testTag) else it },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
