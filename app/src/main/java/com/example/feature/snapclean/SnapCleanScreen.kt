package com.example.feature.snapclean

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoDelete
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkRemove
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.FolderSpecial
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.LiquidGlassPill
import com.example.ui.components.ModuleHeroCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.mouseDragToScroll
import com.example.ui.theme.MonoLabelStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

@Composable
fun SnapCleanScreen(
    viewModel: SnapCleanViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var vaultExpanded by rememberSaveable { mutableStateOf(false) }
    var customTimerTarget by remember { mutableStateOf<TrackedScreenshot?>(null) }
    var previewTarget by remember { mutableStateOf<Pair<TrackedScreenshot, Boolean>?>(null) }
    var pendingSystemConsentItems by remember { mutableStateOf<List<TrackedScreenshot>>(emptyList()) }

    // Periodic tick so countdown badges ("Deletes in 2d 14h") stay live on screen
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            nowMs = System.currentTimeMillis()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshPermissions()
                nowMs = System.currentTimeMillis()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        viewModel.refreshPermissions()
    }

    val systemDeleteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult(),
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK && pendingSystemConsentItems.isNotEmpty()) {
            viewModel.onSystemDeleteConsentGranted(pendingSystemConsentItems)
        }
        pendingSystemConsentItems = emptyList()
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isWideLayout = maxWidth >= 600.dp
        val contentMaxWidth = if (isWideLayout) 1040.dp else 640.dp
        val layoutDirection = LocalLayoutDirection.current
        val resolvedContentPadding = PaddingValues(
            start = contentPadding.calculateStartPadding(layoutDirection),
            end = contentPadding.calculateEndPadding(layoutDirection),
            top = contentPadding.calculateTopPadding(),
            bottom = maxOf(contentPadding.calculateBottomPadding(), 112.dp),
        )

        val snapListState = rememberLazyListState()
        LazyColumn(
            state = snapListState,
            modifier = Modifier
                .fillMaxSize()
                .mouseDragToScroll(snapListState)
                .testTag("snapclean_screen_list"),
            contentPadding = resolvedContentPadding,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
        // Optional Status Toast Banner
        if (state.statusBanner != null) {
            item(key = "snapclean_status_banner") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxWidth()
                        .testTag("snapclean_status_banner"),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = state.statusBanner.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = viewModel::dismissBanner) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss message",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        // 1. Hero Card with Master Auto-Watch ON/OFF + Test Detection Button
        item(key = "snapclean_hero") {
            ModuleHeroCard(
                moduleCode = stringResource(R.string.snapclean_module_code),
                title = stringResource(R.string.snapclean_hero_title),
                subtitle = stringResource(R.string.snapclean_hero_subtitle),
                icon = Icons.Rounded.AutoDelete,
                accentColor = MaterialTheme.colorScheme.secondary,
                accentContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                onAccentContainerColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .widthIn(max = contentMaxWidth)
                    .testTag("snapclean_hero_card"),
            ) {
                // Master Auto-Watch Switch Strip
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.88f),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (state.settings.autoWatchEnabled) {
                            MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant
                        },
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val watcherMissingPerms = state.settings.autoWatchEnabled &&
                            (!state.mediaPermissionGranted || !state.notificationPermissionGranted)
                        val watcherInactive = state.settings.autoWatchEnabled &&
                            state.mediaPermissionGranted && !state.isWatcherServiceRunning
                        val watcherActive = state.settings.autoWatchEnabled &&
                            state.mediaPermissionGranted && state.isWatcherServiceRunning

                        val statusBadgeLabel = when {
                            watcherMissingPerms -> stringResource(R.string.snapclean_status_perm_needed)
                            watcherInactive -> stringResource(R.string.snapclean_status_inactive)
                            watcherActive -> stringResource(R.string.snapclean_status_live)
                            else -> stringResource(R.string.snapclean_status_off)
                        }
                        val statusBadgeBg = when {
                            watcherMissingPerms || watcherInactive -> MaterialTheme.colorScheme.errorContainer
                            watcherActive -> MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.surfaceContainerHighest
                        }
                        val statusBadgeFg = when {
                            watcherMissingPerms || watcherInactive -> MaterialTheme.colorScheme.onErrorContainer
                            watcherActive -> MaterialTheme.colorScheme.onSecondaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val statusDescription = when {
                            watcherMissingPerms -> stringResource(R.string.snapclean_watcher_missing_perms)
                            watcherInactive -> stringResource(R.string.snapclean_watcher_inactive_hint)
                            watcherActive -> stringResource(R.string.snapclean_auto_watch_on)
                            else -> stringResource(R.string.snapclean_auto_watch_off)
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(R.string.snapclean_auto_watch_title),
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Surface(
                                        shape = CircleShape,
                                        color = statusBadgeBg,
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(
                                                        if (watcherActive) MaterialTheme.colorScheme.secondary else statusBadgeFg,
                                                    ),
                                            )
                                            Text(
                                                text = statusBadgeLabel,
                                                style = MonoLabelStyle,
                                                color = statusBadgeFg,
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                    }
                                }
                                Text(
                                    text = statusDescription,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (watcherMissingPerms || watcherInactive) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }

                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = state.settings.autoWatchEnabled,
                                onCheckedChange = viewModel::setAutoWatchEnabled,
                                modifier = Modifier.testTag("snapclean_auto_watch_switch"),
                            )
                        }

                        if (watcherInactive) {
                            OutlinedButton(
                                onClick = viewModel::restartWatcher,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("snapclean_restart_watcher_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.snapclean_watcher_restart_btn),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                        }

                        // Compact Telemetry Summary + Test Detection Action
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Button(
                                onClick = viewModel::triggerTestDetection,
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1.25f)
                                    .height(50.dp)
                                    .testTag("snapclean_test_detection_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.NotificationsActive,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.snapclean_btn_test_detection),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }

                            FilledTonalButton(
                                onClick = viewModel::scanExistingScreenshots,
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                                    .testTag("snapclean_scan_device_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ImageSearch,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = stringResource(R.string.snapclean_btn_scan_folder),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Permission Helper Card (Media, Notifications & One-Tap All Files Access for Zero-Confirmation Silent Auto-Delete)
        if (!state.allRequiredPermissionsReady) {
            item(key = "snapclean_permission_helper") {
                LiquidGlassCard(
                    shape = RoundedCornerShape(24.dp),
                    selected = true,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxWidth()
                        .testTag("snapclean_permission_helper_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Security,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.snapclean_perm_helper_title),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Media: ${if (state.mediaPermissionGranted) "OK" else "Needed"} • Alerts: ${if (state.notificationPermissionGranted) "OK" else "Needed"} • Files: ${if (state.allFilesAccessGranted) "OK" else "Opt"} • Battery: ${if (state.batteryOptimizationIgnored) "OK" else "Restricted"}",
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }

                        if (!state.mediaPermissionGranted || !state.notificationPermissionGranted) {
                            FilledTonalButton(
                                onClick = {
                                    val perms = viewModel.requiredRuntimePermissions()
                                    if (perms.isNotEmpty()) {
                                        permissionLauncher.launch(perms)
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                                    .testTag("snapclean_grant_permissions_button"),
                            ) {
                                Text(stringResource(R.string.snapclean_perm_grant_media_notif))
                            }
                        }

                        if (!state.allFilesAccessGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            Button(
                                onClick = { openAllFilesAccessSettings(context) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("snapclean_grant_all_files_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = stringResource(R.string.snapclean_perm_grant_all_files),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                )
                            }
                            Text(
                                text = stringResource(R.string.snapclean_perm_all_files_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (!state.batteryOptimizationIgnored) {
                            OutlinedButton(
                                onClick = { openBatteryOptimizationSettings(context) },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("snapclean_battery_unrestricted_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.snapclean_perm_battery_btn),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                )
                            }
                            Text(
                                text = stringResource(R.string.snapclean_perm_battery_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // 3. Default Retention Policy + WorkManager Auto-Sweeper Card
        item(key = "snapclean_policy_header") {
            SectionHeader(
                title = stringResource(R.string.snapclean_section_policy),
                badgeText = "${state.settings.totalDeletedCount} CLEANED • ${state.settings.formatReclaimedStorage()}",
                modifier = Modifier.widthIn(max = contentMaxWidth),
            )
        }

        item(key = "snapclean_policy_card") {
            LiquidGlassCard(
                modifier = Modifier
                    .widthIn(max = contentMaxWidth)
                    .fillMaxWidth()
                    .testTag("snapclean_retention_card"),
                shape = RoundedCornerShape(24.dp),
                accentColor = MaterialTheme.colorScheme.secondary,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        RetentionPolicyOption.entries.forEach { option ->
                            val isSelected = option == state.settings.selectedRetention
                            LiquidGlassPill(
                                onClick = { viewModel.selectRetentionPolicy(option) },
                                selected = isSelected,
                                accentColor = MaterialTheme.colorScheme.secondary,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("retention_chip_${option.shortLabel}"),
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = option.shortLabel,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        ),
                                        color = if (isSelected) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = if (state.allFilesAccessGranted) {
                                    "${state.settings.selectedRetention.description} • Silent background auto-delete active."
                                } else {
                                    "${state.settings.selectedRetention.description} • WorkManager sweeps hourly."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        LiquidGlassPill(
                            onClick = viewModel::runSweepNow,
                            shape = CircleShape,
                            accentColor = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.testTag("snapclean_sweep_now_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CleaningServices,
                                    contentDescription = "Sweep expired now",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(14.dp),
                                )
                                Text(
                                    text = stringResource(R.string.snapclean_btn_sweep),
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Optional Android 11+ MediaStore Batch Consent Card (completely hidden when All Files Access is granted)
        if (state.showBatchConsentBanner) {
            item(key = "snapclean_batch_consent") {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.75f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer,
                            )
                            Text(
                                text = "${state.needsConsentItems.size} expired screenshot(s) require Android system confirmation to delete.",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = {
                                viewModel.requestBatchConsentDelete(state.needsConsentItems) { pi, list ->
                                    pendingSystemConsentItems = list
                                    systemDeleteLauncher.launch(
                                        IntentSenderRequest.Builder(pi.intentSender).build(),
                                    )
                                }
                            },
                            shape = CircleShape,
                        ) {
                            Text("Confirm")
                        }
                    }
                }
            }
        }

        // 4. Pending Auto-Delete Queue Section
        item(key = "snapclean_queue_header") {
            Spacer(modifier = Modifier.height(2.dp))
            SectionHeader(
                title = stringResource(R.string.snapclean_queue_title),
                badgeText = "${state.pendingQueue.size} ACTIVE",
                modifier = Modifier.widthIn(max = contentMaxWidth),
            )
        }

        if (state.pendingQueue.isEmpty()) {
            item(key = "snapclean_queue_empty") {
                LiquidGlassCard(
                    shape = RoundedCornerShape(24.dp),
                    accentColor = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier
                        .widthIn(max = contentMaxWidth)
                        .fillMaxWidth()
                        .testTag("snapclean_queue_empty_card"),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(32.dp),
                        )
                        Text(
                            text = stringResource(R.string.snapclean_queue_empty_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.snapclean_queue_empty_sub),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        } else {
            items(
                items = state.pendingQueue,
                key = { it.id },
                contentType = { "snapclean_pending_card" },
            ) { screenshot ->
                PendingScreenshotCard(
                    screenshot = screenshot,
                    nowMs = nowMs,
                    onOpenPreview = { previewTarget = screenshot to false },
                    onKeepForever = { viewModel.keepForever(screenshot.id) },
                    onCustomTime = { customTimerTarget = screenshot },
                    onDeleteNow = {
                        viewModel.deleteNow(screenshot) { pi, list ->
                            pendingSystemConsentItems = list
                            systemDeleteLauncher.launch(
                                IntentSenderRequest.Builder(pi.intentSender).build(),
                            )
                        }
                    },
                    modifier = Modifier.widthIn(max = contentMaxWidth),
                )
            }
        }

        // 5. Protected Vault (Expandable Section)
        item(key = "snapclean_vault_section") {
            Spacer(modifier = Modifier.height(2.dp))
            LiquidGlassCard(
                shape = RoundedCornerShape(24.dp),
                accentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .widthIn(max = contentMaxWidth)
                    .fillMaxWidth()
                    .testTag("snapclean_protected_vault_card"),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = { vaultExpanded = !vaultExpanded },
                        color = Color.Transparent,
                        shape = RoundedCornerShape(24.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("snapclean_vault_toggle"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Box(
                                        modifier = Modifier.size(42.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.FolderSpecial,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    }
                                }
                                Column {
                                    Text(
                                        text = "Protected Vault",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "${state.protectedVault.size} pinned • Exempt from auto-deletion",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Icon(
                                imageVector = if (vaultExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = "Toggle Protected Vault",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    AnimatedVisibility(visible = vaultExpanded) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 16.dp, end = 16.dp, bottom = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                            if (state.protectedVault.isEmpty()) {
                                Text(
                                    text = "Screenshots marked \"Keep Forever\" from notifications or the queue appear safely pinned here.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = 4.dp),
                                )
                            } else {
                                state.protectedVault.forEach { item ->
                                    VaultScreenshotRow(
                                        screenshot = item,
                                        onOpenPreview = { previewTarget = item to true },
                                        onUnpin = { viewModel.unpinFromVault(item.id) },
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

    // Inline Custom Time Picker Bottom Sheet (for editing any queued item's timer)
    val timerItem = customTimerTarget
    if (timerItem != null) {
        CustomRetentionTimeSheet(
            screenshotName = timerItem.displayName,
            onConfirmDurationMs = { durationMs, label ->
                viewModel.scheduleCustomDurationMs(timerItem.id, durationMs, label)
                customTimerTarget = null
            },
            onKeepForever = {
                viewModel.keepForever(timerItem.id)
                customTimerTarget = null
            },
            onDismiss = { customTimerTarget = null },
        )
    }

    // Full-screen in-app screenshot preview viewer (pinch-to-zoom, pan, Keep Forever / Delete Now)
    val preview = previewTarget
    if (preview != null) {
        val (previewItem, isVaultItem) = preview
        SnapCleanPreviewDialog(
            screenshot = previewItem,
            isProtectedVaultItem = isVaultItem,
            onKeepForever = {
                viewModel.keepForever(previewItem.id)
                previewTarget = null
            },
            onDeleteNow = {
                previewTarget = null
                viewModel.deleteNow(previewItem) { pi, list ->
                    pendingSystemConsentItems = list
                    systemDeleteLauncher.launch(
                        IntentSenderRequest.Builder(pi.intentSender).build(),
                    )
                }
            },
            onDismiss = { previewTarget = null },
        )
    }
}

@Composable
private fun PendingScreenshotCard(
    screenshot: TrackedScreenshot,
    nowMs: Long,
    onOpenPreview: () -> Unit,
    onKeepForever: () -> Unit,
    onCustomTime: () -> Unit,
    onDeleteNow: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val countdownText = screenshot.formatRemainingCountdown(nowMs)
    val isUrgent = screenshot.status == ScreenshotStatus.NEEDS_USER_CONFIRMATION ||
        (screenshot.expiresAtMs - nowMs) <= 24L * 3_600_000L

    LiquidGlassCard(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenPreview)
            .testTag("pending_screenshot_${screenshot.id}"),
        shape = RoundedCornerShape(24.dp),
        selected = screenshot.status == ScreenshotStatus.NEEDS_USER_CONFIRMATION,
        accentColor = if (screenshot.status == ScreenshotStatus.NEEDS_USER_CONFIRMATION) {
            MaterialTheme.colorScheme.error
        } else {
            MaterialTheme.colorScheme.secondary
        },
        elevation = 6.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenPreview),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ScreenshotThumbnailBox(
                    screenshot = screenshot,
                    modifier = Modifier.clickable(onClick = onOpenPreview),
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = screenshot.displayName,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${screenshot.formatSize()} • ${if (screenshot.isTestEntry) "Test Capture" else screenshot.relativePath}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        shape = CircleShape,
                        color = if (isUrgent) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = if (isUrgent) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = countdownText,
                                style = MonoLabelStyle,
                                color = if (isUrgent) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onCustomTime,
                    modifier = Modifier.testTag("queue_custom_time_${screenshot.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = "Set custom time",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = onKeepForever,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .testTag("queue_keep_forever_${screenshot.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bookmark,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Keep Forever",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }

                FilledTonalButton(
                    onClick = onDeleteNow,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp)
                        .testTag("queue_delete_now_${screenshot.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Delete Now",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun VaultScreenshotRow(
    screenshot: TrackedScreenshot,
    onOpenPreview: () -> Unit,
    onUnpin: () -> Unit,
) {
    Surface(
        onClick = onOpenPreview,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.7f),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vault_screenshot_${screenshot.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            ScreenshotThumbnailBox(
                screenshot = screenshot,
                sizeDp = 44,
                modifier = Modifier.clickable(onClick = onOpenPreview),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = screenshot.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${screenshot.formatSize()} • Protected Forever",
                    style = MonoLabelStyle,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            FilledTonalButton(
                onClick = onUnpin,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.testTag("vault_unpin_${screenshot.id}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.BookmarkRemove,
                    contentDescription = "Unpin screenshot",
                    modifier = Modifier.size(15.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text("Unpin", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun ScreenshotThumbnailBox(
    screenshot: TrackedScreenshot,
    sizeDp: Int = 56,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, key1 = screenshot.uriString) {
        value = if (screenshot.isTestEntry) {
            null
        } else {
            withContext(Dispatchers.IO) {
                SnapCleanNotifications.loadThumbnailSafely(context, screenshot.uriString, 180, 180)
            }
        }
    }

    Box(
        modifier = modifier
            .size(sizeDp.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center,
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded.asImageBitmap(),
                contentDescription = screenshot.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                imageVector = Icons.Rounded.Screenshot,
                contentDescription = screenshot.displayName,
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size((sizeDp * 0.48f).dp),
            )
        }
    }
}

private fun openAllFilesAccessSettings(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
    val appSpecificIntent = Intent(
        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
        Uri.parse("package:${context.packageName}"),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val launched = runCatching {
        context.startActivity(appSpecificIntent)
        true
    }.getOrDefault(false)
    if (!launched) {
        val fallbackIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallbackIntent) }
    }
}

private fun openBatteryOptimizationSettings(context: Context) {
    val requestIntent = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}"),
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val launched = runCatching {
        context.startActivity(requestIntent)
        true
    }.getOrDefault(false)
    if (!launched) {
        val fallback = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(fallback) }
    }
}
