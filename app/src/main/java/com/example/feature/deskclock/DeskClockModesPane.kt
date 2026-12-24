package com.example.feature.deskclock

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import com.example.ui.components.mouseDragToScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.liquidGlassModalContainerColor
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.resolveAppFontFamily
import kotlinx.coroutines.delay
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.min

/**
 * 100% offline World Clock powered by Android's `java.time.ZoneId`.
 * Automatically switches into a balanced 2-pane split view on tablets and landscape screens.
 */
@Composable
fun WorldClockPane(
    now: ZonedDateTime,
    prefs: DeskClockPreferences,
    palette: DeskClockPalette,
    onAddCityClick: () -> Unit,
    onRemoveCity: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val clockFont = remember(prefs.clockFont) { resolveAppFontFamily(prefs.clockFont) }
    val localZone = remember { ZoneId.systemDefault() }
    val localCityName = remember(localZone) {
        localZone.id.substringAfterLast('/').replace('_', ' ').ifBlank { "Local Time" }
    }
    val localTimeText = remember(now, prefs.use24HourFormat) {
        if (prefs.use24HourFormat) {
            now.format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))
        } else {
            now.format(DateTimeFormatter.ofPattern("h:mm", Locale.US))
        }
    }
    val localAmPm = if (prefs.use24HourFormat) "" else now.format(DateTimeFormatter.ofPattern("a", Locale.US)).uppercase(Locale.US)
    val localDateLine = remember(now.toLocalDate(), prefs.dateFormat) {
        "${prefs.dateFormat.format(now)}  ·  ${now.format(DateTimeFormatter.ofPattern("EEEE", Locale.US))}"
    }

    val cities = remember(prefs.worldCityZoneIds) {
        prefs.worldCityZoneIds.map { WorldCityCatalog.resolveCity(it) }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isSplitLayout = maxWidth >= 600.dp || maxWidth > maxHeight

        if (isSplitLayout) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp, vertical = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.88f)
                        .padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = palette.accentColor,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "LOCAL · ${localCityName.uppercase(Locale.US)}",
                            style = MonoLabelStyle,
                            color = palette.accentColor,
                        )
                    }

                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = localTimeText,
                            fontFamily = clockFont,
                            fontWeight = FontWeight.Black,
                            fontSize = 86.sp,
                            letterSpacing = (-3).sp,
                            color = palette.digitColor,
                            maxLines = 1,
                        )
                        if (localAmPm.isNotBlank()) {
                            Text(
                                text = localAmPm,
                                fontFamily = clockFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                                color = palette.secondaryTextColor,
                                modifier = Modifier.padding(start = 8.dp, bottom = 14.dp),
                            )
                        }
                    }

                    Text(
                        text = localDateLine,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Medium,
                        color = palette.secondaryTextColor,
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    FilledTonalButton(
                        onClick = onAddCityClick,
                        shape = CircleShape,
                        modifier = Modifier.testTag("world_clock_add_city_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add World City", fontWeight = FontWeight.Bold)
                    }
                }

                val wideCitiesState = rememberLazyListState()
                LazyColumn(
                    state = wideCitiesState,
                    modifier = Modifier
                        .weight(1.12f)
                        .fillMaxHeight()
                        .mouseDragToScroll(wideCitiesState),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                ) {
                    items(cities, key = { it.zoneId }, contentType = { "world_city_row" }) { city ->
                        WorldCityRowCard(
                            city = city,
                            now = now,
                            use24Hour = prefs.use24HourFormat,
                            clockFont = clockFont,
                            palette = palette,
                            canRemove = cities.size > 1,
                            onRemove = { onRemoveCity(city.zoneId) },
                        )
                    }
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column {
                        Text(
                            text = "LOCAL · ${localCityName.uppercase(Locale.US)}",
                            style = MonoLabelStyle,
                            color = palette.accentColor,
                        )
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                text = localTimeText,
                                fontFamily = clockFont,
                                fontWeight = FontWeight.Black,
                                fontSize = 52.sp,
                                letterSpacing = (-2).sp,
                                color = palette.digitColor,
                            )
                            if (localAmPm.isNotBlank()) {
                                Text(
                                    text = localAmPm,
                                    fontFamily = clockFont,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = palette.secondaryTextColor,
                                    modifier = Modifier.padding(start = 6.dp, bottom = 10.dp),
                                )
                            }
                        }
                        Text(
                            text = localDateLine,
                            fontSize = 12.sp,
                            color = palette.secondaryTextColor,
                        )
                    }

                    FilledTonalButton(
                        onClick = onAddCityClick,
                        shape = CircleShape,
                        modifier = Modifier.testTag("world_clock_add_city_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("City", fontWeight = FontWeight.Bold)
                    }
                }

                val portraitCitiesState = rememberLazyListState()
                LazyColumn(
                    state = portraitCitiesState,
                    modifier = Modifier
                        .weight(1f)
                        .mouseDragToScroll(portraitCitiesState),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 84.dp),
                ) {
                    items(cities, key = { it.zoneId }, contentType = { "world_city_row" }) { city ->
                        WorldCityRowCard(
                            city = city,
                            now = now,
                            use24Hour = prefs.use24HourFormat,
                            clockFont = clockFont,
                            palette = palette,
                            canRemove = cities.size > 1,
                            onRemove = { onRemoveCity(city.zoneId) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldCityRowCard(
    city: WorldCityInfo,
    now: ZonedDateTime,
    use24Hour: Boolean,
    clockFont: androidx.compose.ui.text.font.FontFamily,
    palette: DeskClockPalette,
    canRemove: Boolean,
    onRemove: () -> Unit,
) {
    val (timeStr, amPm) = remember(now.minute, city.zoneId, use24Hour) {
        WorldCityCatalog.formatCityTime(city.zoneId, use24Hour, now)
    }
    val offsetLabel = remember(now.hour, city.zoneId) {
        WorldCityCatalog.formatRelativeOffset(city.zoneId, now)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = palette.cardTop.copy(alpha = if (palette.isLight) 0.92f else 0.86f),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = city.city,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = palette.digitColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${city.country} · $offsetLabel",
                    style = MonoLabelStyle.copy(fontSize = 11.sp),
                    color = palette.secondaryTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = timeStr,
                        fontFamily = clockFont,
                        fontWeight = FontWeight.Black,
                        fontSize = 30.sp,
                        letterSpacing = (-1).sp,
                        color = palette.digitColor,
                        maxLines = 1,
                    )
                    if (amPm.isNotBlank()) {
                        Text(
                            text = amPm,
                            fontFamily = clockFont,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = palette.accentColor,
                            modifier = Modifier.padding(start = 4.dp, bottom = 5.dp),
                        )
                    }
                }

                if (canRemove) {
                    IconButton(
                        onClick = onRemove,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Remove ${city.city}",
                            tint = palette.secondaryTextColor.copy(alpha = 0.7f),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

/**
 * In-screen dark frosted World City Picker overlay used in fullscreen standby mode
 * so Android system bars never flash.
 */
@Composable
fun WorldCityPickerOverlay(
    selectedZoneIds: List<String>,
    use24Hour: Boolean,
    appAccentColor: Color,
    onToggleCity: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val now = remember { ZonedDateTime.now() }
    val filtered = remember(query) { WorldCityCatalog.search(query) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEB0A0D12))
            .clickable(enabled = true, onClick = {})
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Offline World Cities",
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = Color(0xFFF3F6FA),
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Color(0xFFD6DEE8))
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search 60+ global cities or countries…", color = Color(0xFF8C97A6)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = Color(0xFF9AA6B5)) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = Color(0xFF9AA6B5))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color(0xFFF3F6FA),
                    unfocusedTextColor = Color(0xFFF3F6FA),
                    focusedBorderColor = appAccentColor,
                    unfocusedBorderColor = Color(0x33FFFFFF),
                    focusedContainerColor = Color(0xFF151922),
                    unfocusedContainerColor = Color(0xFF151922),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("world_city_search_field"),
            )

            val pickerCitiesState = rememberLazyListState()
            LazyColumn(
                state = pickerCitiesState,
                modifier = Modifier
                    .weight(1f)
                    .mouseDragToScroll(pickerCitiesState),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 20.dp),
            ) {
                items(filtered, key = { "${it.city}_${it.zoneId}" }, contentType = { "world_city_picker_row" }) { city ->
                    val isAdded = city.zoneId in selectedZoneIds
                    val (t, amPm) = WorldCityCatalog.formatCityTime(city.zoneId, use24Hour, now)
                    val offset = WorldCityCatalog.formatRelativeOffset(city.zoneId, now)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isAdded) appAccentColor.copy(alpha = 0.16f) else Color(0xFF161A22),
                        border = BorderStroke(1.dp, if (isAdded) appAccentColor else Color(0x22FFFFFF)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onToggleCity(city.zoneId) },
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
                                    text = city.city,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp,
                                    color = Color(0xFFF3F6FA),
                                )
                                Text(
                                    text = "${city.country} · $offset",
                                    fontSize = 12.sp,
                                    color = Color(0xFF9AA6B5),
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = if (amPm.isNotBlank()) "$t $amPm" else t,
                                    style = MonoLabelStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    color = Color(0xFFF3F6FA),
                                )
                                Icon(
                                    imageVector = if (isAdded) Icons.Rounded.Check else Icons.Rounded.Add,
                                    contentDescription = if (isAdded) "Added" else "Add city",
                                    tint = if (isAdded) appAccentColor else Color(0xFF9AA6B5),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorldCityPickerSheet(
    selectedZoneIds: List<String>,
    use24Hour: Boolean,
    onToggleCity: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by rememberSaveable { mutableStateOf("") }
    val now = remember { ZonedDateTime.now() }
    val filtered = remember(query) { WorldCityCatalog.search(query) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = liquidGlassModalContainerColor(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Add Offline World Cities",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search 60+ global cities or countries…") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("world_city_search_field"),
            )

            val sheetCitiesState = rememberLazyListState()
            LazyColumn(
                state = sheetCitiesState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(380.dp)
                    .mouseDragToScroll(sheetCitiesState),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filtered, key = { "${it.city}_${it.zoneId}" }, contentType = { "world_city_sheet_row" }) { city ->
                    val isAdded = city.zoneId in selectedZoneIds
                    val (t, amPm) = WorldCityCatalog.formatCityTime(city.zoneId, use24Hour, now)
                    val offset = WorldCityCatalog.formatRelativeOffset(city.zoneId, now)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isAdded) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isAdded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onToggleCity(city.zoneId) },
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
                                    text = city.city,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${city.country} · $offset",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    text = if (amPm.isNotBlank()) "$t $amPm" else t,
                                    style = MonoLabelStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Icon(
                                    imageVector = if (isAdded) Icons.Rounded.Check else Icons.Rounded.Add,
                                    contentDescription = if (isAdded) "Added" else "Add city",
                                    tint = if (isAdded) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Built-in Focus / Pomodoro Countdown Timer rendered with true center-sliced matte Flip Cards.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FocusTimerPane(
    prefs: DeskClockPreferences,
    palette: DeskClockPalette,
    modifier: Modifier = Modifier,
) {
    val clockFont = remember(prefs.clockFont) { resolveAppFontFamily(prefs.clockFont) }
    var presetMinutes by rememberSaveable { mutableIntStateOf(25) }
    var remainingSeconds by rememberSaveable { mutableIntStateOf(25 * 60) }
    var isRunning by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(isRunning) {
        while (isRunning && remainingSeconds > 0) {
            delay(1_000L)
            if (remainingSeconds > 0) {
                remainingSeconds -= 1
            }
            if (remainingSeconds <= 0) {
                isRunning = false
                if (prefs.mechanicalFlipSound) {
                    DeskClockSoundEngine.playMechanicalFlipClick()
                }
            }
        }
    }

    val mins = (remainingSeconds / 60).coerceAtLeast(0)
    val secs = (remainingSeconds % 60).coerceAtLeast(0)
    val minStr = String.format(Locale.US, "%02d", mins)
    val secStr = String.format(Locale.US, "%02d", secs)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        val cardH = min(maxWidth.value * 0.42f, maxHeight.value * 0.50f).coerceIn(124f, 270f).dp
        val cardW = (cardH.value * 1.04f).coerceAtMost((maxWidth.value - 24f) * 0.48f).dp
        val digitSp = min(cardH.value * 0.72f, cardW.value * 0.62f).coerceIn(54f, 178f).sp
        val radius = (min(cardW.value, cardH.value) * 0.135f).coerceIn(20f, 28f).dp

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
            modifier = Modifier.widthIn(max = 720.dp),
        ) {
            Text(
                text = if (remainingSeconds == 0) "SESSION COMPLETE" else "FOCUS POMODORO TIMER",
                style = MonoLabelStyle.copy(fontSize = 12.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold),
                color = palette.accentColor,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlipDigitCard(
                    value = minStr,
                    palette = palette,
                    fontFamily = clockFont,
                    digitFontSize = digitSp,
                    cornerRadius = radius,
                    flipAnimationEnabled = prefs.flipAnimationEnabled,
                    showAxisLine = prefs.showFlipAxisLine,
                    badgeBottomStart = "MIN",
                    playSoundOnFlip = prefs.mechanicalFlipSound && isRunning,
                    modifier = Modifier.size(width = cardW, height = cardH),
                )
                FlipDigitCard(
                    value = secStr,
                    palette = palette,
                    fontFamily = clockFont,
                    digitFontSize = digitSp,
                    cornerRadius = radius,
                    flipAnimationEnabled = prefs.flipAnimationEnabled,
                    showAxisLine = prefs.showFlipAxisLine,
                    badgeBottomStart = "SEC",
                    playSoundOnFlip = prefs.mechanicalFlipSound && isRunning,
                    modifier = Modifier.size(width = cardW, height = cardH),
                )
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                listOf(15, 25, 45, 60).forEach { m ->
                    val selected = presetMinutes == m
                    Surface(
                        onClick = {
                            isRunning = false
                            presetMinutes = m
                            remainingSeconds = m * 60
                        },
                        shape = CircleShape,
                        color = if (selected) palette.accentColor.copy(alpha = 0.24f) else palette.cardTop.copy(alpha = 0.78f),
                    ) {
                        Text(
                            text = "${m}m",
                            style = MonoLabelStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                            color = if (selected) palette.accentColor else palette.digitColor,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        )
                    }
                }
                Surface(
                    onClick = {
                        remainingSeconds = (remainingSeconds + 300).coerceAtMost(99 * 60)
                    },
                    shape = CircleShape,
                    color = palette.cardTop.copy(alpha = 0.78f),
                ) {
                    Text(
                        text = "+5m",
                        style = MonoLabelStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                        color = palette.secondaryTextColor,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = {
                        if (remainingSeconds == 0) remainingSeconds = presetMinutes * 60
                        isRunning = !isRunning
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accentColor,
                        contentColor = if (palette.isLight) Color.White else Color(0xFF070C10),
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("focus_timer_start_pause"),
                ) {
                    Icon(
                        imageVector = if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isRunning) "Pause" else "Start Focus",
                        fontWeight = FontWeight.Bold,
                    )
                }

                FilledTonalButton(
                    onClick = {
                        isRunning = false
                        remainingSeconds = presetMinutes * 60
                    },
                    shape = CircleShape,
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset timer")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * Built-in Flip-Card Stopwatch with lap recording.
 */
@Composable
fun StopwatchPane(
    prefs: DeskClockPreferences,
    palette: DeskClockPalette,
    modifier: Modifier = Modifier,
) {
    val clockFont = remember(prefs.clockFont) { resolveAppFontFamily(prefs.clockFont) }
    var elapsedMs by rememberSaveable { mutableLongStateOf(0L) }
    var isRunning by rememberSaveable { mutableStateOf(false) }
    var laps by remember { mutableStateOf<List<Long>>(emptyList()) }

    LaunchedEffect(isRunning) {
        var lastTick = android.os.SystemClock.elapsedRealtime()
        while (isRunning) {
            delay(50L)
            val nowTick = android.os.SystemClock.elapsedRealtime()
            elapsedMs += (nowTick - lastTick).coerceAtLeast(0L)
            lastTick = nowTick
        }
    }

    val totalSec = elapsedMs / 1000L
    val mins = ((totalSec / 60L) % 100L).toInt()
    val secs = (totalSec % 60L).toInt()
    val centis = ((elapsedMs % 1000L) / 10L).toInt()

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 24.dp, vertical = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        val cardW = min(maxWidth.value * 0.29f, maxHeight.value * 0.44f).coerceIn(92f, 224f).dp
        val cardH = (cardW.value * 1.04f).dp
        val digitSp = min(cardH.value * 0.70f, cardW.value * 0.60f).coerceIn(42f, 146f).sp
        val radius = (cardW.value * 0.135f).coerceIn(18f, 26f).dp

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.widthIn(max = 760.dp),
        ) {
            Text(
                text = "PRECISION STOPWATCH",
                style = MonoLabelStyle.copy(fontSize = 12.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold),
                color = palette.accentColor,
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FlipDigitCard(
                    value = String.format(Locale.US, "%02d", mins),
                    palette = palette,
                    fontFamily = clockFont,
                    digitFontSize = digitSp,
                    cornerRadius = radius,
                    flipAnimationEnabled = prefs.flipAnimationEnabled,
                    showAxisLine = prefs.showFlipAxisLine,
                    badgeBottomStart = "MIN",
                    modifier = Modifier.size(width = cardW, height = cardH),
                )
                FlipDigitCard(
                    value = String.format(Locale.US, "%02d", secs),
                    palette = palette,
                    fontFamily = clockFont,
                    digitFontSize = digitSp,
                    cornerRadius = radius,
                    flipAnimationEnabled = prefs.flipAnimationEnabled,
                    showAxisLine = prefs.showFlipAxisLine,
                    badgeBottomStart = "SEC",
                    modifier = Modifier.size(width = cardW, height = cardH),
                )
                FlipDigitCard(
                    value = String.format(Locale.US, "%02d", centis),
                    palette = palette,
                    fontFamily = clockFont,
                    digitFontSize = digitSp,
                    cornerRadius = radius,
                    flipAnimationEnabled = false,
                    showAxisLine = prefs.showFlipAxisLine,
                    badgeBottomStart = "CS",
                    modifier = Modifier.size(width = cardW, height = cardH),
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { isRunning = !isRunning },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.accentColor,
                        contentColor = if (palette.isLight) Color.White else Color(0xFF070C10),
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("stopwatch_start_pause"),
                ) {
                    Icon(if (isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isRunning) "Pause" else "Start", fontWeight = FontWeight.Bold)
                }

                if (isRunning) {
                    FilledTonalButton(
                        onClick = { laps = (listOf(elapsedMs) + laps).take(6) },
                        shape = CircleShape,
                        modifier = Modifier.height(48.dp),
                    ) {
                        Icon(Icons.Rounded.Flag, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Lap", fontWeight = FontWeight.SemiBold)
                    }
                }

                FilledTonalButton(
                    onClick = {
                        isRunning = false
                        elapsedMs = 0L
                        laps = emptyList()
                    },
                    shape = CircleShape,
                    modifier = Modifier.height(48.dp),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Reset stopwatch")
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Reset", fontWeight = FontWeight.SemiBold)
                }
            }

            if (laps.isNotEmpty()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    laps.take(3).forEachIndexed { idx, lapMs ->
                        val lSec = lapMs / 1000L
                        val formatted = String.format(Locale.US, "#%d %02d:%02d.%02d", laps.size - idx, lSec / 60, lSec % 60, (lapMs % 1000) / 10)
                        Surface(
                            shape = CircleShape,
                            color = palette.cardTop.copy(alpha = 0.78f),
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(
                                text = formatted,
                                style = MonoLabelStyle.copy(fontSize = 10.5.sp),
                                color = palette.secondaryTextColor,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}
