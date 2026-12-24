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
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Settings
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
import com.example.ui.components.mouseDragToScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.AppFontFamily
import com.example.feature.deskclock.widgets.FlipClockWidgetProvider
import com.example.feature.deskclock.widgets.MinimalClockWidgetProvider
import com.example.feature.deskclock.widgets.TransparentTypoClockWidgetProvider
import com.example.feature.deskclock.widgets.TransparentTypoWidgetConfig
import com.example.feature.deskclock.widgets.TransparentTypoWidgetPrefs
import com.example.feature.deskclock.widgets.TypoDateStyle
import com.example.feature.deskclock.widgets.TypoGreetingPrefix
import com.example.feature.deskclock.widgets.TypoTimeStyle
import com.example.feature.deskclock.widgets.WorldClockWidgetProvider
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.resolveAppFontFamily
import kotlinx.coroutines.delay
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class DeskClockOverlayType {
    NONE,
    THEME_FONT,
    SETTINGS,
    WIDGETS,
    CITY_PICKER,
}

private val OverlayScrimBg = Color(0xFA090C11)
private val OverlayCardBg = Color(0xFF141820)
private val OverlayCardBorder = Color(0x22FFFFFF)
private val OverlayTextPrimary = Color(0xFFF3F6FA)
private val OverlayTextSecondary = Color(0xFF98A4B5)

/**
 * Full-screen root-level `Theme | Font` picker overlay.
 *
 * - Mounted ABOVE `Scaffold` in `AKitApp` (and directly inside `DeskClockActivity`), so neither the
 *   top `A-Kit` header nor the bottom 5-tab navigation bar ever overlaps it.
 * - Clean top bar: left `<` Back icon + centered sleek segmented pill toggle `Theme | Font`.
 * - Dense 2-column `16:10` preview grid displaying the **actual live current time (`HH MM`)**
 *   filling ~75% of each preview card with zero wasted text-label gutters.
 */
@Composable
fun DeskClockThemeFontOverlay(
    selectedTheme: DeskClockTheme,
    selectedFont: AppFontFamily,
    appAccentColor: Color,
    use24HourFormat: Boolean = true,
    showLeadingZero: Boolean = true,
    initialTabIndex: Int = 0,
    onSelectTheme: (DeskClockTheme) -> Unit,
    onSelectFont: (AppFontFamily) -> Unit,
    onDismiss: () -> Unit,
) {
    BackHandler(onBack = onDismiss)
    var activeTab by remember(initialTabIndex) { mutableIntStateOf(initialTabIndex.coerceIn(0, 1)) }
    val activeClockFont = remember(selectedFont) { resolveAppFontFamily(selectedFont) }

    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            val ms = System.currentTimeMillis() % 1_000L
            delay((1_000L - ms).coerceIn(120L, 1_000L))
        }
    }

    val rawHour = if (use24HourFormat) {
        now.hour
    } else {
        val h12 = now.hour % 12
        if (h12 == 0) 12 else h12
    }
    val liveHourText = if (showLeadingZero) String.format(Locale.US, "%02d", rawHour) else rawHour.toString()
    val liveMinuteText = String.format(Locale.US, "%02d", now.minute)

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
                .widthIn(max = 880.dp)
                .padding(horizontal = 16.dp),
        ) {
            // Ultra-clean top bar: left `<` Back icon + centered segmented pill toggle `Theme | Font`
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF171C26))
                        .testTag("desk_clock_overlay_close"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = OverlayTextPrimary,
                    )
                }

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

                Spacer(modifier = Modifier.size(44.dp))
            }

            if (activeTab == 0) {
                // Dense full-bleed 2-Column 16:10 Theme Showcase Grid split into Live & Classic/Scenic
                val themesGridState = rememberLazyGridState()
                LazyVerticalGrid(
                    state = themesGridState,
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 28.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .mouseDragToScroll(themesGridState)
                        .testTag("desk_clock_themes_grid"),
                ) {
                    item(
                        key = "header_live_themes",
                        span = { GridItemSpan(2) },
                        contentType = "section_header",
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    text = "Live Themes",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = OverlayTextPrimary,
                                )
                                Text(
                                    text = "Smooth offline Canvas ambient motion • Pauses automatically in background",
                                    fontSize = 11.5.sp,
                                    color = OverlayTextSecondary,
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = appAccentColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, appAccentColor.copy(alpha = 0.45f)),
                            ) {
                                Text(
                                    text = "${DeskClockTheme.liveThemes.size} LIVE",
                                    style = MonoLabelStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                                    color = appAccentColor,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    items(
                        items = DeskClockTheme.liveThemes,
                        key = { it.key },
                        contentType = { "theme_live_card" },
                    ) { theme ->
                        DeskClockThemeThumbnail(
                            theme = theme,
                            selected = selectedTheme == theme,
                            appAccentColor = appAccentColor,
                            fontFamily = activeClockFont,
                            hourText = liveHourText,
                            minuteText = liveMinuteText,
                            largeGridCard = true,
                            onClick = { onSelectTheme(theme) },
                        )
                    }

                    item(
                        key = "header_classic_themes",
                        span = { GridItemSpan(2) },
                        contentType = "section_header",
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, bottom = 2.dp),
                        ) {
                            Text(
                                text = "Classic & Scenic Themes",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = OverlayTextPrimary,
                            )
                            Text(
                                text = "${DeskClockTheme.staticThemes.size} timeless matte, paper, AMOLED & scenic designs",
                                fontSize = 11.5.sp,
                                color = OverlayTextSecondary,
                            )
                        }
                    }

                    items(
                        items = DeskClockTheme.staticThemes,
                        key = { it.key },
                        contentType = { "theme_static_card" },
                    ) { theme ->
                        DeskClockThemeThumbnail(
                            theme = theme,
                            selected = selectedTheme == theme,
                            appAccentColor = appAccentColor,
                            fontFamily = activeClockFont,
                            hourText = liveHourText,
                            minuteText = liveMinuteText,
                            largeGridCard = true,
                            onClick = { onSelectTheme(theme) },
                        )
                    }
                }
            } else {
                // 2-Column Offline Font Showcase Grid with live current time
                val fontsGridState = rememberLazyGridState()
                LazyVerticalGrid(
                    state = fontsGridState,
                    columns = GridCells.Fixed(2),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(top = 2.dp, bottom = 28.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .mouseDragToScroll(fontsGridState)
                        .testTag("desk_clock_fonts_grid"),
                ) {
                    items(
                        items = AppFontFamily.entries,
                        key = { it.storageKey },
                        contentType = { "font_card" },
                    ) { font ->
                        val isSelected = selectedFont == font
                        val family = remember(font) { resolveAppFontFamily(font) }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(if (isSelected) appAccentColor.copy(alpha = 0.14f) else OverlayCardBg)
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) appAccentColor else OverlayCardBorder,
                                    shape = RoundedCornerShape(18.dp),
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
                                    text = "$liveHourText:$liveMinuteText",
                                    fontFamily = family,
                                    fontWeight = FontWeight.Black,
                                    fontSize = 38.sp,
                                    letterSpacing = (-2).sp,
                                    color = if (isSelected) appAccentColor else OverlayTextPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                    modifier = Modifier.graphicsLayer {
                                        scaleX = 0.84f
                                        scaleY = 1.06f
                                    },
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
                                        .align(Alignment.BottomEnd)
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(7.dp))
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
 * Full-screen root-level Clock Settings overlay.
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
                .widthIn(max = 760.dp)
                .padding(horizontal = 18.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF171C26))
                        .testTag("desk_clock_settings_close"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = OverlayTextPrimary,
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Clock Settings",
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp,
                        color = OverlayTextPrimary,
                    )
                    Text(
                        text = "100% offline • instant live preview",
                        fontSize = 12.sp,
                        color = OverlayTextSecondary,
                    )
                }
            }

            val stylePaneScroll = rememberScrollState()
            Column(
                modifier = Modifier
                    .weight(1f)
                    .mouseDragToScroll(stylePaneScroll)
                    .verticalScroll(stylePaneScroll)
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
                    subtitle = "Crisp contrasting center split line & inner hinge ticks",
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
 * Full-screen root-level Home Screen Widgets Gallery overlay.
 *
 * - Mounted ABOVE `Scaffold` so there is ZERO `A-Kit` top header or bottom nav bar overlap.
 * - Responsive 2-column gallery on wide screens / clean vertical gallery on phones.
 * - Shows realistic soft wallpaper backdrops behind every widget so transparent widgets stand out.
 * - Features the new Xiaomi-style Transparent Typographic Clock Widget (`4×2`) with interactive
 *   quick-preview chips (`Time Style`, `Time Color`, `Date Style`, `Accent Color`) and compact
 *   `Add to Home Screen` pill buttons.
 */
@OptIn(ExperimentalLayoutApi::class)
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

    var now by remember { mutableStateOf(ZonedDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now()
            val ms = System.currentTimeMillis() % 1_000L
            delay((1_000L - ms).coerceIn(120L, 1_000L))
        }
    }

    var typoConfig by remember { mutableStateOf(TransparentTypoWidgetPrefs.readDefaultConfig(context)) }
    fun updateTypoConfig(transform: (TransparentTypoWidgetConfig) -> TransparentTypoWidgetConfig) {
        val updated = transform(typoConfig)
        typoConfig = updated
        TransparentTypoWidgetPrefs.writeDefaultConfig(context, updated)
    }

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
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 980.dp)
                .padding(horizontal = 16.dp),
        ) {
            val isWide = maxWidth >= 600.dp

            Column(modifier = Modifier.fillMaxSize()) {
                // Ultra-clean top bar: left `<` Back + title + compact Dark/Light toggle
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF171C26))
                            .testTag("desk_clock_widgets_close"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = OverlayTextPrimary,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Home Screen Widgets",
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = OverlayTextPrimary,
                        )
                        Text(
                            text = "4×2 resizable • 100% offline & free",
                            fontSize = 12.sp,
                            color = OverlayTextSecondary,
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = OverlayCardBg,
                        border = BorderStroke(1.dp, OverlayCardBorder),
                    ) {
                        Row(
                            modifier = Modifier
                                .clickable { onUpdateWidgetDarkStyle(!prefs.widgetDarkStyle) }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = if (prefs.widgetDarkStyle) "Dark Tiles" else "Light Tiles",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = OverlayTextPrimary,
                            )
                        }
                    }
                }

                val widgetPaneScroll = rememberScrollState()
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .mouseDragToScroll(widgetPaneScroll)
                        .verticalScroll(widgetPaneScroll)
                        .padding(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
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
                    val tileBg = if (dark) Color(0xFF1E232D) else Color(0xFFE6EBF2)
                    val hingeColor = if (dark) Color(0xFF3C465A) else Color(0xFFB8C4D4)
                    val digitColor = if (dark) Color(0xFFEEF2F7) else Color(0xFF171B22)
                    val subColor = if (dark) Color(0xFF8F9AA9) else Color(0xFF5F6B7A)

                    val rawHour = if (prefs.use24HourFormat) now.hour else {
                        val h12 = now.hour % 12
                        if (h12 == 0) 12 else h12
                    }
                    val hhText = String.format(Locale.US, "%02d", rawHour)
                    val mmText = String.format(Locale.US, "%02d", now.minute)
                    val dateStamp = now.format(DateTimeFormatter.ofPattern("yyyy/MM/dd  EEEE", Locale.US)).uppercase(Locale.US)
                    val sampleCities = remember(prefs.worldCityZoneIds) {
                        prefs.worldCityZoneIds.take(3).map { WorldCityCatalog.resolveCity(it) }
                    }

                    val typoWidgetCard: @Composable (Modifier) -> Unit = { mod ->
                        TransparentTypoWidgetGalleryCard(
                            now = now,
                            use24Hour = prefs.use24HourFormat,
                            config = typoConfig,
                            appAccentColor = appAccentColor,
                            onCycleTimeStyle = {
                                updateTypoConfig { it.copy(timeStyle = TypoTimeStyle.fromIndex(it.timeStyle.index + 1)) }
                            },
                            onCycleTimeColor = {
                                updateTypoConfig {
                                    it.copy(timeColorIndex = (it.timeColorIndex + 1) % TransparentTypoWidgetPrefs.PRIMARY_COLOR_PRESETS.size)
                                }
                            },
                            onCycleDateStyle = {
                                updateTypoConfig { it.copy(dateStyle = TypoDateStyle.fromIndex(it.dateStyle.index + 1)) }
                            },
                            onCycleSecondaryPreset = {
                                updateTypoConfig {
                                    it.copy(secondaryPresetIndex = (it.secondaryPresetIndex + 1) % TransparentTypoWidgetPrefs.SECONDARY_PRESETS.size)
                                }
                            },
                            onUpdatePersonalGreeting = { prefix, text ->
                                updateTypoConfig {
                                    it.copy(
                                        prefixMode = prefix,
                                        customText = text.take(TransparentTypoWidgetPrefs.MAX_CUSTOM_TEXT_LENGTH),
                                    )
                                }
                            },
                            onAddClick = {
                                pinWidgetOrShowTip(
                                    context = context,
                                    providerClass = TransparentTypoClockWidgetProvider::class.java,
                                    widgetLabel = "A-Kit Transparent Clock",
                                    onFallback = { fallbackTip = it },
                                )
                            },
                            modifier = mod,
                        )
                    }

                    val flipWidgetCard: @Composable (Modifier) -> Unit = { mod ->
                        WidgetGalleryCard(
                            title = "Flip Clock (4×2)",
                            subtitle = "Matte split-flap tiles with date bar",
                            buttonTag = "pin_widget_flip_clock",
                            accentColor = appAccentColor,
                            wallpaperBrush = Brush.linearGradient(
                                listOf(Color(0xFF1A2844), Color(0xFF283A5E), Color(0xFF1B2438)),
                            ),
                            previewContent = {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(cardBg)
                                        .padding(vertical = 14.dp, horizontal = 12.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(hhText, mmText).forEach { d ->
                                            Box(
                                                modifier = Modifier
                                                    .size(width = 62.dp, height = 58.dp)
                                                    .clip(RoundedCornerShape(11.dp))
                                                    .background(tileBg),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    text = d,
                                                    fontWeight = FontWeight.Black,
                                                    fontSize = 32.sp,
                                                    letterSpacing = 1.sp,
                                                    color = digitColor,
                                                    style = TextStyle(
                                                        fontFeatureSettings = "tnum",
                                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                                    ),
                                                    modifier = Modifier.graphicsLayer {
                                                        scaleX = 0.84f
                                                        scaleY = 1.06f
                                                    },
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(2.dp)
                                                        .background(hingeColor),
                                                )
                                            }
                                        }
                                    }
                                    Text(
                                        text = dateStamp,
                                        style = MonoLabelStyle.copy(fontSize = 9.5.sp),
                                        color = subColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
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
                            modifier = mod,
                        )
                    }

                    val minimalWidgetCard: @Composable (Modifier) -> Unit = { mod ->
                        WidgetGalleryCard(
                            title = "Minimal Digital (4×2)",
                            subtitle = "Ultra-clean typographic readout",
                            buttonTag = "pin_widget_minimal_clock",
                            accentColor = appAccentColor,
                            wallpaperBrush = Brush.linearGradient(
                                listOf(Color(0xFF2B213D), Color(0xFF422D59), Color(0xFF1F192E)),
                            ),
                            previewContent = {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(cardBg)
                                        .padding(vertical = 16.dp, horizontal = 14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = "$hhText:$mmText",
                                        fontWeight = FontWeight.Light,
                                        fontSize = 40.sp,
                                        letterSpacing = (-1).sp,
                                        color = digitColor,
                                    )
                                    Text(
                                        text = now.format(DateTimeFormatter.ofPattern("yyyy/MM/dd · EEEE", Locale.US)),
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = subColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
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
                            modifier = mod,
                        )
                    }

                    val worldWidgetCard: @Composable (Modifier) -> Unit = { mod ->
                        WidgetGalleryCard(
                            title = "World Clock (4×2)",
                            subtitle = "Live offline times for top 3 cities",
                            buttonTag = "pin_widget_world_clock",
                            accentColor = appAccentColor,
                            wallpaperBrush = Brush.linearGradient(
                                listOf(Color(0xFF143038), Color(0xFF1D4854), Color(0xFF0E232B)),
                            ),
                            previewContent = {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(cardBg)
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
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
                                                    fontSize = 12.5.sp,
                                                )
                                            }
                                            Text(
                                                text = if (ap.isNotBlank()) "$t $ap" else t,
                                                style = MonoLabelStyle.copy(fontSize = 12.5.sp, fontWeight = FontWeight.Bold),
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
                            modifier = mod,
                        )
                    }

                    if (isWide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            typoWidgetCard(Modifier.weight(1f))
                            flipWidgetCard(Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            minimalWidgetCard(Modifier.weight(1f))
                            worldWidgetCard(Modifier.weight(1f))
                        }
                    } else {
                        typoWidgetCard(Modifier.fillMaxWidth())
                        flipWidgetCard(Modifier.fillMaxWidth())
                        minimalWidgetCard(Modifier.fillMaxWidth())
                        worldWidgetCard(Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

/**
 * Interactive preview card for the Xiaomi-style Transparent Typographic Clock Widget (`4×2` resizable).
 * Mirrors the exact native `TextClock` tight left-aligned compact poster block:
 * - Row 1: Greeting (`Morning`) + Gear icon
 * - Row 2: Massive bold `HH` + `4.dp` + `mm` (`COLOR` ONLY) + `10.dp` + cap-height-aligned `EEE`,
 *   vibrant live ticking `ss`, and thick `3.5.dp` solid accent underline (`color` preset)
 * - Row 3: Large bold `MM/dd` + `10.dp` + 2-line stacked `yyyy.` & personal greeting (`Hello, ...`)
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TransparentTypoWidgetGalleryCard(
    now: ZonedDateTime,
    use24Hour: Boolean,
    config: TransparentTypoWidgetConfig,
    appAccentColor: Color,
    onCycleTimeStyle: () -> Unit,
    onCycleTimeColor: () -> Unit,
    onCycleDateStyle: () -> Unit,
    onCycleSecondaryPreset: () -> Unit,
    onUpdatePersonalGreeting: (TypoGreetingPrefix, String) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val appAccentArgb = appAccentColor.toArgb()
    val primaryArgb = TransparentTypoWidgetPrefs.resolvePrimaryColorArgb(config.timeColorIndex, appAccentArgb)
    val secondaryPreset = TransparentTypoWidgetPrefs.resolveSecondaryPreset(config.secondaryPresetIndex)
    val primaryDigitColor = Color(primaryArgb)
    val secondaryTextColor = Color(secondaryPreset.secondaryTextArgb)
    val secondsAccentColor = Color(secondaryPreset.secondsAccentArgb)
    val cutBarColor = Color(
        TransparentTypoWidgetPrefs.computeContrastingCutBarArgb(primaryArgb, secondaryPreset.secondsAccentArgb),
    )

    val montserratFont = remember { FontFamily(Font(R.font.montserrat, FontWeight.Bold)) }
    val condensedFont = remember { FontFamily(Font(R.font.roboto_condensed, FontWeight.Bold)) }
    val orbitronFont = remember { FontFamily(Font(R.font.orbitron, FontWeight.Bold)) }
    val stencilFont = remember { FontFamily(Font(R.font.stardos_stencil, FontWeight.Bold)) }
    val monoFont = remember { FontFamily(Font(R.font.jetbrains_mono, FontWeight.Bold)) }

    val rawHour = if (use24Hour) {
        now.hour
    } else {
        val h12 = now.hour % 12
        if (h12 == 0) 12 else h12
    }
    val hhText = String.format(Locale.US, "%02d", rawHour)
    val mmText = String.format(Locale.US, "%02d", now.minute)
    val greeting = TransparentTypoWidgetPrefs.greetingForHour(now.hour)
    val weekday = now.format(DateTimeFormatter.ofPattern("EEE", Locale.US)).uppercase(Locale.US)
    val secondsStr = String.format(Locale.US, "%02d", now.second)
    val dateStr = now.format(DateTimeFormatter.ofPattern("MM/dd", Locale.US))
    val yearStr = "${now.year}."
    val personalGreeting = TransparentTypoWidgetPrefs.formatPersonalGreeting(config.prefixMode, config.customText)

    // Pick a contrasting realistic wallpaper backdrop matching the selected secondary text tone
    val useDarkBackdrop = secondaryPreset.secondaryTextArgb != 0xFF121212.toInt()
    val wallpaperBrush = if (useDarkBackdrop) {
        Brush.linearGradient(
            listOf(Color(0xFF121E33), Color(0xFF213454), Color(0xFF162135)),
        )
    } else {
        Brush.linearGradient(
            listOf(Color(0xFFDCE7F7), Color(0xFFECE4F6), Color(0xFFF7E7E0)),
        )
    }

    val timeFont = when (config.timeStyle) {
        TypoTimeStyle.ULTRA_BOLD_SOLID -> montserratFont
        TypoTimeStyle.HORIZONTAL_CUT -> montserratFont
        TypoTimeStyle.TALL_CONDENSED -> condensedFont
        TypoTimeStyle.GEOMETRIC_DISPLAY -> orbitronFont
    }
    val timeSize = when (config.timeStyle) {
        TypoTimeStyle.TALL_CONDENSED -> 64.sp
        TypoTimeStyle.GEOMETRIC_DISPLAY -> 48.sp
        else -> 58.sp
    }

    val dateFont = when (config.dateStyle) {
        TypoDateStyle.HEAVY_POSTER -> montserratFont
        TypoDateStyle.STENCIL_SPLIT -> stencilFont
        TypoDateStyle.EDITORIAL_MONO -> monoFont
    }
    val dateSize = when (config.dateStyle) {
        TypoDateStyle.STENCIL_SPLIT -> 32.sp
        TypoDateStyle.EDITORIAL_MONO -> 27.sp
        TypoDateStyle.HEAVY_POSTER -> 31.sp
    }

    var previewToolbarOpen by remember { mutableStateOf(false) }
    var textEditorOpen by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = OverlayCardBg,
        border = BorderStroke(1.dp, appAccentColor.copy(alpha = 0.35f)),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Transparent Typographic (4×2)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.5.sp,
                        color = OverlayTextPrimary,
                    )
                    Text(
                        text = "100% native TextClock • tap ⚙ or personal text on home screen",
                        fontSize = 11.5.sp,
                        color = OverlayTextSecondary,
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = appAccentColor.copy(alpha = 0.16f),
                ) {
                    Text(
                        text = "LIVE",
                        style = MonoLabelStyle.copy(fontSize = 9.5.sp, fontWeight = FontWeight.Bold),
                        color = appAccentColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }

            // Realistic wallpaper backdrop with tight left-aligned compact poster block
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(wallpaperBrush)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        horizontalAlignment = Alignment.Start,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        // Row 1: Greeting + Subtle Gear Icon (Secondary Color)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = greeting,
                                fontFamily = montserratFont,
                                color = secondaryTextColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.5.sp,
                                style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                            )
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Toggle inline widget toolbar preview",
                                tint = secondaryTextColor.copy(alpha = 0.85f),
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .clickable { previewToolbarOpen = !previewToolbarOpen },
                            )
                        }

                        // Row 2: Massive HH + 4.dp + mm (Primary COLOR ONLY) | 10.dp | Cap-Aligned EEE + Seconds + 3.5.dp Bar
                        Row(
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = hhText,
                                        fontFamily = timeFont,
                                        color = primaryDigitColor,
                                        fontWeight = FontWeight.Black,
                                        fontSize = timeSize,
                                        letterSpacing = 0.05.em,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = TextStyle(
                                            fontFeatureSettings = "tnum",
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        ),
                                    )
                                    Text(
                                        text = mmText,
                                        fontFamily = timeFont,
                                        color = primaryDigitColor,
                                        fontWeight = FontWeight.Black,
                                        fontSize = timeSize,
                                        letterSpacing = 0.05.em,
                                        maxLines = 1,
                                        softWrap = false,
                                        style = TextStyle(
                                            fontFeatureSettings = "tnum",
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                        ),
                                    )
                                }
                                if (config.timeStyle == TypoTimeStyle.HORIZONTAL_CUT) {
                                    Box(
                                        modifier = Modifier.matchParentSize(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(3.dp)
                                                .background(cutBarColor),
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(10.dp))

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier.padding(top = 4.dp),
                            ) {
                                Text(
                                    text = weekday,
                                    fontFamily = montserratFont,
                                    color = secondaryTextColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    letterSpacing = 0.05.em,
                                    style = TextStyle(platformStyle = PlatformTextStyle(includeFontPadding = false)),
                                )
                                Text(
                                    text = secondsStr,
                                    fontFamily = montserratFont,
                                    color = secondsAccentColor,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 26.sp,
                                    style = TextStyle(
                                        fontFeatureSettings = "tnum",
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    ),
                                )
                                Box(
                                    modifier = Modifier
                                        .width(34.dp)
                                        .height(3.5.dp)
                                        .background(secondsAccentColor),
                                )
                            }
                        }

                        // Row 3: Large Bold MM/dd | 10.dp | Stacked yyyy. & Personal Greeting (Secondary Color)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 2.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = dateStr,
                                    fontFamily = dateFont,
                                    color = secondaryTextColor,
                                    fontWeight = FontWeight.Black,
                                    fontSize = dateSize,
                                    letterSpacing = 0.04.em,
                                    maxLines = 1,
                                    softWrap = false,
                                    style = TextStyle(
                                        fontFeatureSettings = "tnum",
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    ),
                                )
                                if (config.dateStyle == TypoDateStyle.STENCIL_SPLIT) {
                                    Box(
                                        modifier = Modifier.matchParentSize(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(2.5.dp)
                                                .background(secondsAccentColor),
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(
                                horizontalAlignment = Alignment.Start,
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = yearStr,
                                    fontFamily = montserratFont,
                                    color = secondaryTextColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.5.sp,
                                    style = TextStyle(
                                        fontFeatureSettings = "tnum",
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    ),
                                )
                                Text(
                                    text = personalGreeting,
                                    fontFamily = montserratFont,
                                    color = secondaryTextColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    style = TextStyle(
                                        platformStyle = PlatformTextStyle(includeFontPadding = false),
                                    ),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(4.dp))
                                        .clickable { textEditorOpen = !textEditorOpen },
                                )
                            }
                        }
                    }

                    // Inline 5-button vertical customization toolbar tightly right of the compact block
                    if (previewToolbarOpen) {
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0xD914161A))
                                .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(14.dp))
                                .padding(horizontal = 7.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            InlineToolbarPreviewButton("time style", onCycleTimeStyle)
                            InlineToolbarPreviewButton("COLOR", onCycleTimeColor)
                            InlineToolbarPreviewButton("date style", onCycleDateStyle)
                            InlineToolbarPreviewButton("color", onCycleSecondaryPreset)
                            InlineToolbarPreviewButton("text") { textEditorOpen = !textEditorOpen }
                        }
                    }
                }
            }

            // Compact inline personal greeting editor (prefix chips + name/motto input)
            if (textEditorOpen) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(0xFF141820),
                    border = BorderStroke(1.dp, appAccentColor.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TypoGreetingPrefix.entries.forEach { prefix ->
                                val selected = config.prefixMode == prefix
                                Surface(
                                    onClick = { onUpdatePersonalGreeting(prefix, config.customText) },
                                    shape = CircleShape,
                                    color = if (selected) appAccentColor else Color(0xFF202632),
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) appAccentColor else OverlayCardBorder,
                                    ),
                                ) {
                                    Text(
                                        text = prefix.chipLabel,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) Color(0xFF070C10) else OverlayTextPrimary,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                        OutlinedTextField(
                            value = config.customText,
                            onValueChange = { raw ->
                                val cleaned = raw.replace("\n", " ").take(TransparentTypoWidgetPrefs.MAX_CUSTOM_TEXT_LENGTH)
                                onUpdatePersonalGreeting(config.prefixMode, cleaned)
                            },
                            singleLine = true,
                            placeholder = {
                                Text("Enter your name or motto", color = OverlayTextSecondary, fontSize = 13.sp)
                            },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = appAccentColor,
                                unfocusedBorderColor = OverlayCardBorder,
                                focusedTextColor = OverlayTextPrimary,
                                unfocusedTextColor = OverlayTextPrimary,
                                cursorColor = appAccentColor,
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("typo_preview_personal_text_input"),
                        )
                    }
                }
            }

            // 5 Interactive Quick-Preview Chips
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                WidgetQuickChip(
                    label = "Time: ${config.timeStyle.label}",
                    onClick = onCycleTimeStyle,
                    testTag = "typo_preview_time_style",
                )
                WidgetQuickChip(
                    label = "COLOR: ${TransparentTypoWidgetPrefs.primaryColorLabel(config.timeColorIndex)}",
                    swatchColor = primaryDigitColor,
                    onClick = onCycleTimeColor,
                    testTag = "typo_preview_time_color",
                )
                WidgetQuickChip(
                    label = "Date: ${config.dateStyle.label}",
                    onClick = onCycleDateStyle,
                    testTag = "typo_preview_date_style",
                )
                WidgetQuickChip(
                    label = "color: ${secondaryPreset.label}",
                    swatchColor = secondsAccentColor,
                    onClick = onCycleSecondaryPreset,
                    testTag = "typo_preview_secondary_color",
                )
                WidgetQuickChip(
                    label = if (textEditorOpen) "Done Text" else "Edit Text",
                    onClick = { textEditorOpen = !textEditorOpen },
                    testTag = "typo_preview_edit_text",
                )
            }

            // Compact neat Add to Home Screen pill button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(
                    onClick = onAddClick,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = appAccentColor,
                        contentColor = Color(0xFF070C10),
                    ),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag("pin_widget_transparent_typo_clock"),
                ) {
                    Icon(Icons.Rounded.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add to Home Screen", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
            }
        }
    }
}

@Composable
private fun InlineToolbarPreviewButton(
    text: String,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .widthIn(min = 76.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = Color(0xFFF4F7FA),
            fontSize = 10.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun WidgetQuickChip(
    label: String,
    swatchColor: Color? = null,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color(0xFF1B212C),
        border = BorderStroke(1.dp, OverlayCardBorder),
        modifier = Modifier.testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            if (swatchColor != null) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(swatchColor)
                        .border(0.8.dp, Color.White.copy(alpha = 0.55f), CircleShape),
                )
            }
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                color = OverlayTextPrimary,
                maxLines = 1,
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
        onFallback("If your launcher did not open a prompt, long-press an empty area of your Home Screen → Widgets → A-Kit → $widgetLabel.")
    } else {
        onFallback("Your launcher manages widgets manually: long-press your Home Screen → Widgets → A-Kit → select \"$widgetLabel\".")
    }
}

@Composable
private fun WidgetGalleryCard(
    title: String,
    subtitle: String,
    buttonTag: String,
    accentColor: Color,
    wallpaperBrush: Brush,
    previewContent: @Composable () -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = OverlayCardBg,
        border = BorderStroke(1.dp, OverlayCardBorder),
        modifier = modifier,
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
                    fontSize = 11.5.sp,
                    color = OverlayTextSecondary,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(wallpaperBrush)
                    .padding(10.dp),
            ) {
                previewContent()
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                Button(
                    onClick = onAddClick,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentColor,
                        contentColor = Color(0xFF070C10),
                    ),
                    modifier = Modifier
                        .height(40.dp)
                        .testTag(buttonTag),
                ) {
                    Icon(Icons.Rounded.AddToHomeScreen, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add to Home Screen", fontWeight = FontWeight.Bold, fontSize = 12.5.sp)
                }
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
