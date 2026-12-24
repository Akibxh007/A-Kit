package com.example.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsBrightness
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.BuildConfig
import com.example.R
import com.example.core.CrashLoopBreaker
import com.example.core.LocaleManagerHelper
import com.example.data.AppFontFamily
import com.example.data.AppPreferences
import com.example.data.AppUiStyle
import com.example.data.SettingsBackupManager
import com.example.data.ThemeMode
import com.example.data.ThemePreferencesRepository
import com.example.feature.update.AppUpdateState
import com.example.feature.update.UpdateCheckStatus
import com.example.ui.navigation.AKitDestination
import com.example.ui.theme.AmoledBrandBlack
import com.example.ui.theme.LocalAKitDesign
import com.example.ui.theme.MonoLabelStyle
import com.example.ui.theme.resolveAppFontFamily
import kotlinx.coroutines.launch

private data class InteractivePermissionStatus(
    val notificationsGranted: Boolean,
    val overlayGranted: Boolean,
    val mediaGranted: Boolean,
    val unrestrictedBattery: Boolean,
    val fullScreenIntentGranted: Boolean,
)

private fun readPermissionStatus(context: Context): InteractivePermissionStatus {
    val notif = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    val overlay = Settings.canDrawOverlays(context)
    val mediaPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val media = ContextCompat.checkSelfPermission(
        context,
        mediaPermission,
    ) == PackageManager.PERMISSION_GRANTED
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val unrestricted = pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    val fullScreenIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.canUseFullScreenIntent() == true
    } else {
        true
    }
    return InteractivePermissionStatus(
        notificationsGranted = notif,
        overlayGranted = overlay,
        mediaGranted = media,
        unrestrictedBattery = unrestricted,
        fullScreenIntentGranted = fullScreenIntent,
    )
}

@SuppressLint("BatteryLife")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsModalSheet(
    preferences: AppPreferences,
    preferencesRepository: ThemePreferencesRepository,
    updateState: AppUpdateState,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onSelectUiStyle: (AppUiStyle) -> Unit,
    onSelectAppFont: (AppFontFamily) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onToggleAutoLaunchAod: (Boolean) -> Unit,
    onSelectStartupTab: (String) -> Unit,
    onCheckForUpdates: () -> Unit,
    onOpenUpdateSheet: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val supportsDynamicColor = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    var refreshTick by remember { mutableIntStateOf(0) }
    var showRestrictedOverlayGuide by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var showManualGuideSheet by remember { mutableStateOf(false) }
    var isBackupBusy by remember { mutableStateOf(false) }
    var crashLogText by remember(context, refreshTick) { mutableStateOf(CrashLoopBreaker.readLastCrashLog(context)) }
    val lastHealSummary = remember(context, refreshTick) { CrashLoopBreaker.getLastHealSummary(context) }
    val permStatus = remember(context, refreshTick) { readPermissionStatus(context) }

    // Automatically refresh permission badges when returning from Android System Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { refreshTick += 1 }

    val mediaPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { refreshTick += 1 }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            isBackupBusy = true
            coroutineScope.launch {
                val res = SettingsBackupManager.writeBackupToUri(context, uri, preferencesRepository)
                isBackupBusy = false
                val msgRes = if (res.isSuccess) R.string.backup_export_success else R.string.backup_export_failed
                Toast.makeText(context, context.getString(msgRes), Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            isBackupBusy = true
            coroutineScope.launch {
                when (val result = SettingsBackupManager.readAndRestoreFromUri(context, uri, preferencesRepository)) {
                    is SettingsBackupManager.ImportResult.Success -> {
                        isBackupBusy = false
                        refreshTick += 1
                        Toast.makeText(
                            context,
                            context.getString(R.string.backup_import_success),
                            Toast.LENGTH_SHORT,
                        ).show()
                        val restoredTag = result.restoredLanguageTag
                        val act = context as? Activity
                        if (restoredTag != null && act != null) {
                            val currentTag = LocaleManagerHelper.getCurrentLanguageTag(act)
                            if (!restoredTag.equals(currentTag, ignoreCase = true)) {
                                LocaleManagerHelper.applyLocale(act, restoredTag)
                            }
                        }
                    }
                    is SettingsBackupManager.ImportResult.Error -> {
                        isBackupBusy = false
                        Toast.makeText(
                            context,
                            context.getString(result.messageRes),
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = liquidGlassModalContainerColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("settings_modal_sheet"),
    ) {
        val settingsScrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .mouseDragToScroll(settingsScrollState)
                .verticalScroll(settingsScrollState)
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("sheet_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                    )
                }
            }

            // 1. Appearance Section
            SettingsSectionLabel(text = stringResource(R.string.settings_section_appearance))
            LiquidGlassCard(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = stringResource(R.string.sheet_theme_mode_label),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ThemeModeOptionChip(
                            label = stringResource(R.string.theme_mode_system),
                            icon = Icons.Rounded.SettingsBrightness,
                            selected = preferences.themeMode == ThemeMode.SYSTEM,
                            onClick = { onSelectThemeMode(ThemeMode.SYSTEM) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_option_system"),
                        )
                        ThemeModeOptionChip(
                            label = stringResource(R.string.theme_mode_light),
                            icon = Icons.Rounded.LightMode,
                            selected = preferences.themeMode == ThemeMode.LIGHT,
                            onClick = { onSelectThemeMode(ThemeMode.LIGHT) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_option_light"),
                        )
                        ThemeModeOptionChip(
                            label = stringResource(R.string.theme_mode_dark),
                            icon = Icons.Rounded.DarkMode,
                            selected = preferences.themeMode == ThemeMode.DARK,
                            onClick = { onSelectThemeMode(ThemeMode.DARK) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_option_dark"),
                        )
                        ThemeModeOptionChip(
                            label = stringResource(R.string.theme_mode_amoled),
                            icon = Icons.Rounded.Contrast,
                            selected = preferences.themeMode == ThemeMode.AMOLED,
                            onClick = { onSelectThemeMode(ThemeMode.AMOLED) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("theme_option_amoled"),
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // App UI Style Picker (11 Live Switchable Design Languages)
                    val styleAccent = LocalAKitDesign.current.chargingAccent
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_ui_style_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${preferences.uiStyle.label} • ${preferences.uiStyle.subtitle}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = styleAccent.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_ui_style_badge),
                                style = MonoLabelStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = styleAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }

                    val sheetUiStyleState = rememberLazyListState()
                    LazyRow(
                        state = sheetUiStyleState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .mouseDragToScroll(sheetUiStyleState, Orientation.Horizontal)
                            .testTag("settings_ui_style_picker_row"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(AppUiStyle.entries, key = { it.storageKey }, contentType = { "sheet_ui_style_card" }) { style ->
                            UiStylePreviewCard(
                                style = style,
                                selected = preferences.uiStyle == style,
                                accentColor = styleAccent,
                                onClick = { onSelectUiStyle(style) },
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    // App-Wide Offline Font Family Picker (11 Bundled Offline Fonts with Live Preview)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_font_family_title),
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.settings_font_family_subtitle, preferences.appFontFamily.label),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = styleAccent.copy(alpha = 0.14f),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_font_family_badge),
                                style = MonoLabelStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                color = styleAccent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }

                    val sheetFontState = rememberLazyListState()
                    LazyRow(
                        state = sheetFontState,
                        modifier = Modifier
                            .fillMaxWidth()
                            .mouseDragToScroll(sheetFontState, Orientation.Horizontal)
                            .testTag("settings_font_family_picker_row"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(AppFontFamily.entries, key = { it.storageKey }, contentType = { "sheet_font_card" }) { fontOption ->
                            val isSelected = preferences.appFontFamily == fontOption
                            val previewFamily = remember(fontOption) { resolveAppFontFamily(fontOption) }
                            LiquidGlassCard(
                                onClick = { onSelectAppFont(fontOption) },
                                shape = RoundedCornerShape(18.dp),
                                selected = isSelected,
                                accentColor = styleAccent,
                                elevation = if (isSelected) 6.dp else 2.dp,
                                modifier = Modifier
                                    .width(144.dp)
                                    .testTag("font_option_${fontOption.storageKey}"),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(11.dp),
                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (isSelected) {
                                                styleAccent.copy(alpha = 0.18f)
                                            } else {
                                                MaterialTheme.colorScheme.surfaceContainerHighest
                                            },
                                        ) {
                                            Text(
                                                text = fontOption.categoryTag,
                                                style = MonoLabelStyle.copy(fontSize = 8.5.sp, fontWeight = FontWeight.Bold),
                                                color = if (isSelected) styleAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                            )
                                        }
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Rounded.CheckCircle,
                                                contentDescription = "Active font",
                                                tint = styleAccent,
                                                modifier = Modifier.size(15.dp),
                                            )
                                        }
                                    }

                                    Text(
                                        text = "Aa 45.2W",
                                        fontFamily = previewFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp,
                                        color = if (isSelected) styleAccent else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false,
                                    )

                                    Text(
                                        text = fontOption.label,
                                        fontFamily = previewFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )

                                    Text(
                                        text = fontOption.sampleText,
                                        fontFamily = previewFamily,
                                        fontWeight = FontWeight.Normal,
                                        fontSize = 10.sp,
                                        lineHeight = 13.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.sheet_dynamic_color_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = if (supportsDynamicColor) {
                                        stringResource(R.string.settings_dynamic_color_off_hint)
                                    } else {
                                        stringResource(R.string.sheet_dynamic_color_unavailable)
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = preferences.dynamicColor && supportsDynamicColor,
                            onCheckedChange = onToggleDynamicColor,
                            enabled = supportsDynamicColor,
                            modifier = Modifier.testTag("dynamic_color_switch"),
                        )
                    }
                }
            }

            // 2. Interactive App Permissions Section
            SettingsSectionLabel(text = stringResource(R.string.settings_section_permissions))
            LiquidGlassCard(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                ) {
                    InteractivePermissionRow(
                        icon = Icons.Rounded.Notifications,
                        title = stringResource(R.string.settings_perm_notifications_title),
                        subtitle = stringResource(R.string.settings_perm_notifications_sub),
                        granted = permStatus.notificationsGranted,
                        onClick = {
                            if (!permStatus.notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                openAppNotificationSettings(context)
                            }
                        },
                        testTag = "perm_row_notifications",
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    InteractivePermissionRow(
                        icon = Icons.Rounded.Layers,
                        title = stringResource(R.string.settings_perm_overlay_title),
                        subtitle = if (!permStatus.overlayGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            stringResource(R.string.settings_perm_overlay_sub_guide)
                        } else {
                            stringResource(R.string.settings_perm_overlay_sub)
                        },
                        granted = permStatus.overlayGranted,
                        onClick = {
                            if (!permStatus.overlayGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                showRestrictedOverlayGuide = true
                            } else {
                                openOverlaySettings(context)
                            }
                        },
                        testTag = "perm_row_overlay",
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    InteractivePermissionRow(
                        icon = Icons.Rounded.PhotoLibrary,
                        title = stringResource(R.string.settings_perm_media_title),
                        subtitle = stringResource(R.string.settings_perm_media_sub),
                        granted = permStatus.mediaGranted,
                        onClick = {
                            if (!permStatus.mediaGranted) {
                                val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    Manifest.permission.READ_MEDIA_IMAGES
                                } else {
                                    Manifest.permission.READ_EXTERNAL_STORAGE
                                }
                                mediaPermLauncher.launch(perm)
                            } else {
                                openAppDetailsSettings(context)
                            }
                        },
                        testTag = "perm_row_media",
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    InteractivePermissionRow(
                        icon = Icons.Rounded.BatteryChargingFull,
                        title = stringResource(R.string.settings_perm_battery_title),
                        subtitle = stringResource(R.string.settings_perm_battery_sub),
                        granted = permStatus.unrestrictedBattery,
                        onClick = {
                            val reqIntent = Intent(
                                Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                Uri.parse("package:${context.packageName}"),
                            )
                            runCatching { context.startActivity(reqIntent) }
                                .onFailure {
                                    runCatching {
                                        context.startActivity(
                                            Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                                        )
                                    }
                                }
                        },
                        testTag = "perm_row_battery",
                    )
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        )
                        InteractivePermissionRow(
                            icon = Icons.Rounded.Bedtime,
                            title = stringResource(R.string.settings_perm_fsi_title),
                            subtitle = stringResource(R.string.settings_perm_fsi_sub),
                            granted = permStatus.fullScreenIntentGranted,
                            onClick = {
                                val fsiIntent = Intent(
                                    Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                                    Uri.parse("package:${context.packageName}"),
                                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                                runCatching { context.startActivity(fsiIntent) }
                                    .onFailure { openAppDetailsSettings(context) }
                            },
                            testTag = "perm_row_fullscreen_intent",
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    CommunityLinkRow(
                        icon = Icons.Rounded.VerifiedUser,
                        title = stringResource(R.string.settings_perm_app_info_title),
                        subtitle = stringResource(R.string.settings_perm_app_info_sub),
                        onClick = { openAppDetailsSettings(context) },
                        testTag = "perm_row_app_info_shortcut",
                    )
                }
            }

            // 3. Quick Preferences Section
            SettingsSectionLabel(text = stringResource(R.string.settings_quick_prefs))
            LiquidGlassCard(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_auto_launch_aod_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.settings_auto_launch_aod_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Switch(
                            checked = preferences.autoLaunchAodOnPlugIn,
                            onCheckedChange = onToggleAutoLaunchAod,
                            modifier = Modifier.testTag("pref_auto_launch_aod_switch"),
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.settings_default_startup_tab),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            AKitDestination.entries.forEach { dest ->
                                val selected = preferences.defaultStartupTab == dest.route
                                LiquidGlassPill(
                                    onClick = { onSelectStartupTab(dest.route) },
                                    selected = selected,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(42.dp)
                                        .testTag("startup_tab_${dest.route}"),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .height(42.dp)
                                            .padding(horizontal = 14.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = stringResource(dest.labelRes),
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

                    val currentLangTag = remember(context, refreshTick) {
                        com.example.core.LocaleManagerHelper.getCurrentLanguageTag(context)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp),
                            )
                            Column {
                                Text(
                                    text = stringResource(R.string.settings_language_label),
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(R.string.settings_language_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            com.example.core.LocaleManagerHelper.supportedLanguages.forEach { option ->
                                val selected = currentLangTag.equals(option.tag, ignoreCase = true)
                                val displayLabel = if (option.tag.isEmpty()) {
                                    stringResource(R.string.language_system_default)
                                } else {
                                    option.nativeName
                                }
                                LiquidGlassPill(
                                    onClick = {
                                        val act = context as? Activity
                                        if (act != null) {
                                            com.example.core.LocaleManagerHelper.applyLocale(act, option.tag)
                                            refreshTick += 1
                                        }
                                    },
                                    selected = selected,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .height(42.dp)
                                        .testTag("lang_option_${option.tag.ifEmpty { "system" }}"),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .height(42.dp)
                                            .padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = displayLabel,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            ),
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3b. User Manual & Permission Guide Section
            SettingsSectionLabel(text = stringResource(R.string.settings_section_help))
            LiquidGlassCard(
                onClick = { showManualGuideSheet = true },
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_open_manual_guide_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.settings_open_manual_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.settings_open_manual_sub),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // 3c. Backup & Restore Settings (JSON via SAF)
            SettingsSectionLabel(text = stringResource(R.string.settings_section_backup))
            LiquidGlassCard(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_backup_restore_card"),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = stringResource(R.string.backup_card_title),
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.backup_card_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilledTonalButton(
                            onClick = {
                                exportBackupLauncher.launch(SettingsBackupManager.defaultBackupFilename())
                            },
                            enabled = !isBackupBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_backup_export_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FileUpload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.backup_btn_export),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = {
                                importBackupLauncher.launch(arrayOf("application/json", "text/plain"))
                            },
                            enabled = !isBackupBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("settings_backup_import_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FileDownload,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.backup_btn_import),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }

            // 4. Community & Open Source Section (Separate Telegram & Facebook Cards + GitHub)
            SettingsSectionLabel(text = stringResource(R.string.settings_section_community))
            LiquidGlassCard(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                ) {
                    CommunityLinkRow(
                        icon = Icons.AutoMirrored.Rounded.Send,
                        title = stringResource(R.string.settings_community_telegram_title),
                        subtitle = stringResource(R.string.settings_community_telegram_sub),
                        onClick = { openExternalUrl(context, "https://t.me/akitofficial") },
                        testTag = "link_community_telegram",
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    CommunityLinkRow(
                        icon = Icons.Rounded.Groups,
                        title = stringResource(R.string.settings_community_facebook_title),
                        subtitle = stringResource(R.string.settings_community_facebook_sub),
                        onClick = { openExternalUrl(context, "https://www.facebook.com/share/g/1HR7V3uKUV/") },
                        testTag = "link_community_facebook",
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    CommunityLinkRow(
                        icon = Icons.Rounded.Code,
                        title = stringResource(R.string.settings_community_github_title),
                        subtitle = "github.com/Akibxh007/A-Kit",
                        onClick = { openExternalUrl(context, "https://github.com/Akibxh007/A-Kit") },
                        testTag = "link_github_repo",
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    )
                    CommunityLinkRow(
                        icon = Icons.Rounded.Favorite,
                        title = stringResource(R.string.settings_community_sponsors_title),
                        subtitle = "github.com/sponsors/Akibxh007",
                        onClick = { openExternalUrl(context, "https://github.com/sponsors/Akibxh007") },
                        testTag = "link_github_sponsors",
                    )
                }
            }

            // 5. Stability & Diagnostics Section
            SettingsSectionLabel(text = stringResource(R.string.settings_section_diagnostics))
            LiquidGlassCard(
                onClick = {
                    crashLogText = CrashLoopBreaker.readLastCrashLog(context)
                    showDiagnosticsDialog = true
                },
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_diagnostics_crash_log_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            tint = if (crashLogText != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = stringResource(R.string.settings_diagnostics_title),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = when {
                                    crashLogText != null -> stringResource(R.string.settings_diagnostics_has_crash)
                                    !lastHealSummary.isNullOrBlank() -> stringResource(R.string.settings_diagnostics_healed, lastHealSummary)
                                    else -> stringResource(R.string.settings_diagnostics_clean)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // About Footer Card
            LiquidGlassCard(
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(AmoledBrandBlack)
                                .padding(7.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_akit_logo_mark),
                                contentDescription = stringResource(R.string.cd_app_emblem),
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Text(
                                    text = stringResource(R.string.app_name),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME}",
                                        style = MonoLabelStyle,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(3.dp))
                            Surface(
                                onClick = { openExternalUrl(context, "https://akib.top") },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.10f),
                                modifier = Modifier.testTag("about_developer_link"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_developed_by),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        softWrap = false,
                                    )
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                        contentDescription = "Open akib.top",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp),
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = stringResource(R.string.sheet_privacy_guarantee),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                    // Manual "Check for Updates" Trigger (GitHub Releases Signed APK Updater)
                    val isChecking = updateState.status == UpdateCheckStatus.CHECKING
                    val hasUpdate = updateState.release != null &&
                        (updateState.status == UpdateCheckStatus.UPDATE_AVAILABLE ||
                            updateState.status == UpdateCheckStatus.DOWNLOADING ||
                            updateState.status == UpdateCheckStatus.READY_TO_INSTALL)

                    Surface(
                        onClick = {
                            if (hasUpdate) {
                                onOpenUpdateSheet()
                            } else if (!isChecking) {
                                onCheckForUpdates()
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = if (hasUpdate) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (hasUpdate) {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_check_updates_button"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 8.dp),
                            ) {
                                if (isChecking) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.SystemUpdate,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                                Column {
                                    Text(
                                        text = if (hasUpdate) {
                                            stringResource(R.string.settings_update_available, updateState.release?.tagName.orEmpty())
                                        } else {
                                            stringResource(R.string.settings_check_updates)
                                        },
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = updateState.statusMessage
                                            ?: stringResource(R.string.settings_update_default_sub),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            Surface(
                                shape = CircleShape,
                                color = if (hasUpdate) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                },
                            ) {
                                Text(
                                    text = when {
                                        isChecking -> stringResource(R.string.settings_update_badge_checking)
                                        updateState.status == UpdateCheckStatus.READY_TO_INSTALL -> stringResource(R.string.settings_update_badge_install)
                                        hasUpdate -> stringResource(R.string.settings_update_badge_update)
                                        else -> stringResource(R.string.settings_update_badge_check)
                                    },
                                    style = MonoLabelStyle,
                                    color = if (hasUpdate) {
                                        MaterialTheme.colorScheme.onPrimary
                                    } else {
                                        MaterialTheme.colorScheme.primary
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            FilledTonalButton(
                onClick = onDismiss,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("sheet_done_button"),
            ) {
                Text(
                    text = stringResource(R.string.action_close),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }

    if (showManualGuideSheet) {
        PermissionGuideManualSheet(
            isFirstLaunch = false,
            onDismiss = {
                showManualGuideSheet = false
                refreshTick += 1
            },
        )
    }

    // Android 13–15 Restricted Settings 2-Step Unlock Helper Dialog for Overlay Permission
    if (showRestrictedOverlayGuide) {
        AlertDialog(
            onDismissRequest = { showRestrictedOverlayGuide = false },
            containerColor = liquidGlassModalContainerColor(),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.settings_restricted_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = stringResource(R.string.settings_restricted_intro),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_restricted_step1),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.settings_restricted_step2),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRestrictedOverlayGuide = false
                        openOverlaySettings(context)
                    },
                    modifier = Modifier.testTag("restricted_guide_open_overlay_button"),
                ) {
                    Text(stringResource(R.string.settings_restricted_btn_overlay))
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            showRestrictedOverlayGuide = false
                            openAppDetailsSettings(context)
                        },
                        modifier = Modifier.testTag("restricted_guide_open_app_info_button"),
                    ) {
                        Text(stringResource(R.string.settings_restricted_btn_app_info))
                    }
                    TextButton(onClick = { showRestrictedOverlayGuide = false }) {
                        Text(stringResource(R.string.settings_restricted_btn_cancel))
                    }
                }
            },
        )
    }

    // Diagnostics / Last Crash Log Viewer Dialog
    if (showDiagnosticsDialog) {
        AlertDialog(
            onDismissRequest = { showDiagnosticsDialog = false },
            containerColor = liquidGlassModalContainerColor(),
            icon = {
                Icon(
                    imageVector = Icons.Rounded.BugReport,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = {
                Text(
                    text = stringResource(R.string.diagnostics_dialog_title),
                    style = MaterialTheme.typography.titleLarge,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!lastHealSummary.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        ) {
                            Text(
                                text = stringResource(R.string.settings_diagnostics_healed, lastHealSummary),
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 96.dp, max = 300.dp),
                    ) {
                        val crashScrollState = rememberScrollState()
                        Column(
                            modifier = Modifier
                                .mouseDragToScroll(crashScrollState)
                                .verticalScroll(crashScrollState)
                                .padding(12.dp),
                        ) {
                            Text(
                                text = crashLogText ?: stringResource(R.string.diagnostics_empty_log),
                                style = MonoLabelStyle.copy(
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    letterSpacing = 0.sp,
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (crashLogText != null) {
                        TextButton(
                            onClick = {
                                CrashLoopBreaker.clearLastCrashLog(context)
                                crashLogText = null
                                refreshTick += 1
                                Toast.makeText(context, context.getString(R.string.diagnostics_cleared_toast), Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.testTag("diagnostics_clear_log_button"),
                        ) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.diagnostics_btn_clear))
                        }
                        Button(
                            onClick = {
                                runCatching {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newPlainText("A-Kit Crash Log", crashLogText))
                                    Toast.makeText(context, context.getString(R.string.diagnostics_copied_toast), Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.testTag("diagnostics_copy_log_button"),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(stringResource(R.string.diagnostics_btn_copy))
                        }
                    } else {
                        Button(onClick = { showDiagnosticsDialog = false }) {
                            Text(stringResource(R.string.action_close))
                        }
                    }
                }
            },
            dismissButton = {
                if (crashLogText != null) {
                    TextButton(onClick = { showDiagnosticsDialog = false }) {
                        Text(stringResource(R.string.action_close))
                    }
                }
            },
        )
    }
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text = text,
        style = MonoLabelStyle,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun InteractivePermissionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (granted) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.tertiaryContainer
                    },
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (granted) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(12.dp),
                            )
                        }
                        Text(
                            text = if (granted) {
                                stringResource(R.string.settings_perm_badge_granted)
                            } else {
                                stringResource(R.string.settings_perm_badge_grant)
                            },
                            style = MonoLabelStyle,
                            color = if (granted) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            },
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun CommunityLinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f),
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column {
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                contentDescription = "Open link",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun ThemeModeOptionChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LiquidGlassPill(
        onClick = onClick,
        selected = selected,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier.height(66.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(66.dp)
                .padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false,
            )
        }
    }
}

private fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    runCatching { context.startActivity(intent) }
        .onFailure { openAppDetailsSettings(context) }
}

private fun openOverlaySettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}"),
    )
    runCatching { context.startActivity(intent) }
        .onFailure { openAppDetailsSettings(context) }
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
    )
    runCatching { context.startActivity(intent) }
}

private fun openExternalUrl(context: Context, url: String) {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    runCatching { context.startActivity(intent) }
}
