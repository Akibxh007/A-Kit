package com.example.ui.components

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.feature.drop.DropOfflineWifiManager
import com.example.ui.theme.MonoLabelStyle

private data class GuidePermissionSnapshot(
    val storageGranted: Boolean,
    val notificationsGranted: Boolean,
    val overlayGranted: Boolean,
    val fullScreenIntentGranted: Boolean,
    val nearbyGranted: Boolean,
    val unrestrictedBattery: Boolean,
)

private fun readGuidePermissionSnapshot(context: Context): GuidePermissionSnapshot {
    val mediaPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_IMAGES
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    val storage = ContextCompat.checkSelfPermission(context, mediaPerm) == PackageManager.PERMISSION_GRANTED
    val notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    val overlay = Settings.canDrawOverlays(context)
    val fullScreenIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.canUseFullScreenIntent() == true
    } else {
        true
    }
    val nearby = DropOfflineWifiManager.hasHotspotPermission(context)
    val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    val unrestricted = pm?.isIgnoringBatteryOptimizations(context.packageName) == true

    return GuidePermissionSnapshot(
        storageGranted = storage,
        notificationsGranted = notifications,
        overlayGranted = overlay,
        fullScreenIntentGranted = fullScreenIntent,
        nearbyGranted = nearby,
        unrestrictedBattery = unrestricted,
    )
}

@SuppressLint("BatteryLife")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PermissionGuideManualSheet(
    isFirstLaunch: Boolean,
    initialTab: Int = 0,
    onDismiss: () -> Unit,
    onCompleteFirstLaunch: () -> Unit = onDismiss,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var selectedTab by rememberSaveable { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var expandedManualIndex by rememberSaveable { mutableIntStateOf(0) }

    val snapshot = remember(context, refreshTick) { readGuidePermissionSnapshot(context) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val mediaLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { refreshTick += 1 }

    val notifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { refreshTick += 1 }

    val nearbyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { refreshTick += 1 }

    ModalBottomSheet(
        onDismissRequest = {
            if (isFirstLaunch) onCompleteFirstLaunch() else onDismiss()
        },
        sheetState = sheetState,
        containerColor = liquidGlassModalContainerColor(),
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("permission_guide_manual_sheet"),
    ) {
        val scrollState = rememberScrollState()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .mouseDragToScroll(scrollState)
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                    ) {
                        Box(
                            modifier = Modifier.size(44.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (isFirstLaunch) {
                                    Icons.Rounded.VerifiedUser
                                } else {
                                    Icons.AutoMirrored.Rounded.MenuBook
                                },
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(
                                if (isFirstLaunch) R.string.guide_first_launch_title else R.string.guide_sheet_title,
                            ),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isFirstLaunch) {
                            Text(
                                text = stringResource(R.string.guide_first_launch_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                IconButton(
                    onClick = { if (isFirstLaunch) onCompleteFirstLaunch() else onDismiss() },
                    modifier = Modifier.testTag("guide_sheet_close_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                    )
                }
            }

            // Tab Switcher
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("guide_tab_row"),
            ) {
                SegmentedButton(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { SegmentedButtonDefaults.Icon(active = selectedTab == 0) },
                    modifier = Modifier.testTag("guide_tab_permissions"),
                ) {
                    Text(
                        text = stringResource(R.string.guide_tab_permissions),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                SegmentedButton(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { SegmentedButtonDefaults.Icon(active = selectedTab == 1) },
                    modifier = Modifier.testTag("guide_tab_manual"),
                ) {
                    Text(
                        text = stringResource(R.string.guide_tab_manual),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (selectedTab == 0) {
                // 1. Storage / Media Access
                PermissionGuideCard(
                    icon = Icons.Rounded.PhotoLibrary,
                    title = stringResource(R.string.guide_perm_storage_title),
                    featureLabel = stringResource(R.string.guide_perm_storage_feature),
                    description = stringResource(R.string.guide_perm_storage_desc),
                    granted = snapshot.storageGranted,
                    testTag = "guide_perm_storage",
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (!snapshot.storageGranted) {
                                val perm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    Manifest.permission.READ_MEDIA_IMAGES
                                } else {
                                    Manifest.permission.READ_EXTERNAL_STORAGE
                                }
                                mediaLauncher.launch(perm)
                            } else {
                                safeOpenAppDetails(context)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("guide_btn_storage"),
                    ) {
                        Text(
                            text = stringResource(
                                if (snapshot.storageGranted) R.string.guide_action_open_settings
                                else R.string.guide_action_grant,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // 2. Notifications
                PermissionGuideCard(
                    icon = Icons.Rounded.Notifications,
                    title = stringResource(R.string.guide_perm_notif_title),
                    featureLabel = stringResource(R.string.guide_perm_notif_feature),
                    description = stringResource(R.string.guide_perm_notif_desc),
                    granted = snapshot.notificationsGranted,
                    testTag = "guide_perm_notifications",
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (!snapshot.notificationsGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                safeOpenNotificationSettings(context)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("guide_btn_notifications"),
                    ) {
                        Text(
                            text = stringResource(
                                if (snapshot.notificationsGranted) R.string.guide_action_open_settings
                                else R.string.guide_action_grant,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // 3. Lockscreen Wake / Display Settings (Charging AOD + Overlay HUD)
                PermissionGuideCard(
                    icon = Icons.Rounded.Bedtime,
                    title = stringResource(R.string.guide_perm_aod_title),
                    featureLabel = stringResource(R.string.guide_perm_aod_feature),
                    description = stringResource(R.string.guide_perm_aod_desc),
                    granted = snapshot.overlayGranted && snapshot.fullScreenIntentGranted,
                    testTag = "guide_perm_aod",
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { safeOpenOverlaySettings(context) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("guide_btn_overlay"),
                        ) {
                            Text(
                                text = stringResource(R.string.guide_action_overlay_settings),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            OutlinedButton(
                                onClick = { safeOpenFullScreenIntentSettings(context) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.testTag("guide_btn_lockscreen"),
                            ) {
                                Text(
                                    text = stringResource(R.string.guide_action_lockscreen_settings),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }

                // 4. Wi-Fi / Nearby Devices / Location
                PermissionGuideCard(
                    icon = Icons.Rounded.WifiTethering,
                    title = stringResource(R.string.guide_perm_nearby_title),
                    featureLabel = stringResource(R.string.guide_perm_nearby_feature),
                    description = stringResource(R.string.guide_perm_nearby_desc),
                    granted = snapshot.nearbyGranted,
                    testTag = "guide_perm_nearby",
                ) {
                    FilledTonalButton(
                        onClick = {
                            if (!snapshot.nearbyGranted) {
                                nearbyLauncher.launch(DropOfflineWifiManager.requiredHotspotPermissions())
                            } else {
                                safeOpenAppDetails(context)
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("guide_btn_nearby"),
                    ) {
                        Text(
                            text = stringResource(
                                if (snapshot.nearbyGranted) R.string.guide_action_open_settings
                                else R.string.guide_action_grant,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                // 5. Autostart, Battery Optimization & Restricted Settings (HyperOS / Android 15+)
                PermissionGuideCard(
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = stringResource(R.string.guide_perm_oem_title),
                    featureLabel = stringResource(R.string.guide_perm_oem_feature),
                    description = stringResource(R.string.guide_perm_oem_desc),
                    granted = snapshot.unrestrictedBattery,
                    testTag = "guide_perm_oem",
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilledTonalButton(
                            onClick = { safeRequestBatteryUnrestricted(context) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("guide_btn_battery"),
                        ) {
                            Text(
                                text = stringResource(R.string.guide_action_battery_settings),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        OutlinedButton(
                            onClick = { safeOpenAppDetails(context) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("guide_btn_app_info"),
                        ) {
                            Text(
                                text = stringResource(R.string.guide_action_open_app_info),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            } else {
                // User Manual Tab
                Text(
                    text = stringResource(R.string.manual_section_intro),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )

                val topics = listOf(
                    Triple(Icons.Rounded.Bolt, R.string.manual_power_title, R.string.manual_power_body),
                    Triple(Icons.Rounded.Schedule, R.string.manual_clock_title, R.string.manual_clock_body),
                    Triple(Icons.Rounded.Palette, R.string.manual_design_title, R.string.manual_design_body),
                    Triple(Icons.Rounded.CleaningServices, R.string.manual_snapclean_title, R.string.manual_snapclean_body),
                    Triple(Icons.Rounded.WifiTethering, R.string.manual_drop_title, R.string.manual_drop_body),
                )

                topics.forEachIndexed { index, (icon, titleRes, bodyRes) ->
                    ExpandableManualCard(
                        icon = icon,
                        title = stringResource(titleRes),
                        body = stringResource(bodyRes),
                        expanded = expandedManualIndex == index,
                        onToggle = {
                            expandedManualIndex = if (expandedManualIndex == index) -1 else index
                        },
                        testTag = "manual_topic_$index",
                    )
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            // Footer Actions
            if (isFirstLaunch) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onCompleteFirstLaunch,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("guide_skip_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.guide_action_skip),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Button(
                        onClick = onCompleteFirstLaunch,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1.4f)
                            .height(48.dp)
                            .testTag("guide_get_started_button"),
                    ) {
                        Text(
                            text = stringResource(R.string.guide_action_get_started),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                FilledTonalButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("guide_done_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_close),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionGuideCard(
    icon: ImageVector,
    title: String,
    featureLabel: String,
    description: String,
    granted: Boolean,
    testTag: String,
    actions: @Composable () -> Unit,
) {
    LiquidGlassCard(
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (granted) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    },
                ) {
                    Box(
                        modifier = Modifier.size(40.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = if (granted) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            },
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 8.dp),
                        )
                        Surface(
                            shape = CircleShape,
                            color = if (granted) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerHighest
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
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
                                    text = stringResource(
                                        if (granted) R.string.guide_badge_granted else R.string.guide_badge_missing,
                                    ),
                                    style = MonoLabelStyle,
                                    color = if (granted) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    maxLines = 1,
                                    softWrap = false,
                                )
                            }
                        }
                    }

                    Text(
                        text = featureLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            actions()
        }
    }
}

@Composable
private fun ExpandableManualCard(
    icon: ImageVector,
    title: String,
    body: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    testTag: String,
) {
    LiquidGlassCard(
        shape = RoundedCornerShape(20.dp),
        selected = expanded,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                ) {
                    Box(
                        modifier = Modifier.size(38.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                    )
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }
    }
}

private fun safeOpenNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    }
    runCatching { context.startActivity(intent) }
        .onFailure { safeOpenAppDetails(context) }
}

private fun safeOpenOverlaySettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}"),
    )
    runCatching { context.startActivity(intent) }
        .onFailure { safeOpenAppDetails(context) }
}

private fun safeOpenFullScreenIntentSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
        val intent = Intent(
            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
            Uri.parse("package:${context.packageName}"),
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        runCatching { context.startActivity(intent) }
            .onFailure { safeOpenAppDetails(context) }
    } else {
        safeOpenAppDetails(context)
    }
}

@SuppressLint("BatteryLife")
private fun safeRequestBatteryUnrestricted(context: Context) {
    val reqIntent = Intent(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}"),
    )
    runCatching { context.startActivity(reqIntent) }
        .onFailure {
            runCatching {
                context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }.onFailure { safeOpenAppDetails(context) }
        }
}

private fun safeOpenAppDetails(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}"),
    )
    runCatching { context.startActivity(intent) }
}
