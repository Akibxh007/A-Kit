package com.example.feature.drop.p2p

import android.graphics.Bitmap
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.AudioFile
import androidx.compose.material.icons.rounded.CallReceived
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.WifiTethering
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.mouseDragToScroll
import com.example.ui.theme.MonoLabelStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Loads and caches app icons / media thumbnails asynchronously on `Dispatchers.IO`.
 */
@Composable
fun P2pThumbnailImage(
    item: P2pSelectableItem,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var bitmap by remember(item.id) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.id) {
        if (item.category == P2pCategory.APPS && !item.packageName.isNullOrBlank() ||
            item.category == P2pCategory.PHOTOS ||
            item.category == P2pCategory.VIDEOS
        ) {
            bitmap = P2pMediaRepository.loadThumbnail(context, item)
        }
    }

    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = item.name,
            contentScale = if (item.category == P2pCategory.APPS) ContentScale.Fit else ContentScale.Crop,
            modifier = modifier,
        )
    } else {
        Box(
            modifier = modifier.background(MaterialTheme.colorScheme.surfaceContainerHighest),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = categoryIcon(item.category, item.isApkPackage || !item.packageName.isNullOrBlank()),
                contentDescription = item.name,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

fun categoryIcon(category: P2pCategory, isApk: Boolean = false): ImageVector {
    return when {
        isApk || category == P2pCategory.APPS -> Icons.Rounded.Android
        category == P2pCategory.PHOTOS -> Icons.Rounded.Image
        category == P2pCategory.VIDEOS -> Icons.Rounded.PlayArrow
        category == P2pCategory.AUDIO -> Icons.Rounded.AudioFile
        else -> Icons.Rounded.Description
    }
}

/**
 * Animated Nearby Radar Canvas displayed in the bottom half of Sender Connect Screen.
 */
@Composable
fun P2pRadarCanvas(
    peers: List<P2pDiscoveredPeer>,
    onPeerTap: (P2pDiscoveredPeer) -> Unit,
    modifier: Modifier = Modifier,
) {
    val transition = rememberInfiniteTransition(label = "p2p_radar")
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "pulse",
    )
    val ringColor = MaterialTheme.colorScheme.primary

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension * 0.46f
            listOf(0.32f, 0.64f, 0.96f).forEach { frac ->
                drawCircle(
                    color = ringColor.copy(alpha = 0.14f),
                    radius = maxR * frac,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
            }
            val wave1 = (pulse % 1f)
            val wave2 = ((pulse + 0.5f) % 1f)
            listOf(wave1, wave2).forEach { w ->
                drawCircle(
                    color = ringColor.copy(alpha = (1f - w) * 0.35f),
                    radius = maxR * w,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
            drawCircle(color = ringColor, radius = 6.dp.toPx(), center = center)
        }

        if (peers.isEmpty()) {
            Text(
                text = stringResource(R.string.p2p_radar_scanning),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 8.dp),
            )
        } else {
            val radarListState = rememberLazyListState()
            LazyRow(
                state = radarListState,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .mouseDragToScroll(radarListState, Orientation.Horizontal),
            ) {
                items(
                    items = peers,
                    key = { it.id },
                    contentType = { "radar_peer" },
                ) { peer ->
                    Surface(
                        onClick = { onPeerTap(peer) },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                        modifier = Modifier.testTag("p2p_peer_${peer.id}"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Smartphone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                            Column {
                                Text(
                                    text = peer.name,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (peer.source == P2pDiscoverySource.NSD) {
                                        stringResource(R.string.p2p_tap_to_connect)
                                    } else {
                                        stringResource(R.string.p2p_wifi_direct)
                                    },
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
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
 * First-run ShareMe-style guided permission checklist modal sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FastP2pPermissionSheet(
    status: P2pPermissionStatus,
    onGrantWifi: () -> Unit,
    onGrantCamera: () -> Unit,
    onGrantMedia: () -> Unit,
    onGrantNotifications: () -> Unit,
    onContinue: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        modifier = Modifier.testTag("p2p_permission_sheet"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "Quick Offline Setup",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = "Fast P2P works 100% offline with zero internet or cloud. Grant what you need for direct Wi-Fi speed.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            PermissionChecklistRow(
                icon = Icons.Rounded.WifiTethering,
                title = "Nearby Wi-Fi & Hotspot",
                subtitle = "Create & auto-join high-speed local Wi-Fi links",
                granted = status.wifiGranted,
                onGrant = onGrantWifi,
                tag = "p2p_perm_wifi",
            )
            PermissionChecklistRow(
                icon = Icons.Rounded.CameraAlt,
                title = "Camera (QR Scanner)",
                subtitle = "Instant pairing with the receiver's QR code",
                granted = status.cameraGranted,
                onGrant = onGrantCamera,
                tag = "p2p_perm_camera",
            )
            PermissionChecklistRow(
                icon = Icons.Rounded.PermMedia,
                title = "Photos, Videos & Audio",
                subtitle = "Browse media fast inside the multi-category picker",
                granted = status.mediaGranted,
                onGrant = onGrantMedia,
                tag = "p2p_perm_media",
            )
            PermissionChecklistRow(
                icon = Icons.Rounded.Notifications,
                title = "Transfer Notifications",
                subtitle = "Show live speed & progress when screen is locked",
                granted = status.notificationsGranted,
                onGrant = onGrantNotifications,
                tag = "p2p_perm_notif",
            )

            Spacer(modifier = Modifier.height(4.dp))
            Button(
                onClick = onContinue,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("p2p_perm_continue_button"),
            ) {
                Text(
                    text = if (status.allCoreGranted) "All Set — Continue" else "Continue Anyway",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                )
            }
        }
    }
}

@Composable
private fun PermissionChecklistRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    granted: Boolean,
    onGrant: () -> Unit,
    tag: String,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (granted) MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        if (granted) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.primaryContainer,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (granted) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                )
            }
            if (granted) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Granted",
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(24.dp),
                )
            } else {
                FilledTonalButton(
                    onClick = onGrant,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.testTag(tag),
                ) {
                    Text("Allow", maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/**
 * ShareMe-style P2P Home Screen with SHARE | HISTORY sub-tabs, hero Send / Receive cards,
 * and Recent quick-select strip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FastP2pHomeView(
    homeTab: P2pHomeTab,
    onHomeTabChange: (P2pHomeTab) -> Unit,
    recentItems: List<P2pSelectableItem>,
    history: List<P2pHistoryRecord>,
    isSessionConnected: Boolean,
    peerName: String,
    onOpenActiveSession: () -> Unit,
    onSendClick: () -> Unit,
    onReceiveClick: () -> Unit,
    onRecentItemClick: (P2pSelectableItem) -> Unit,
    onOpenHistoryItem: (P2pHistoryRecord) -> Unit,
    onInstallHistoryApk: (P2pHistoryRecord) -> Unit,
    onOpenHistoryWithChooser: (P2pHistoryRecord) -> Unit = {},
    onCopyHistorySnippet: (String) -> Unit = {},
    onDeleteHistoryItem: (String) -> Unit,
    onClearHistory: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val dateFmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.US) }

    Column(modifier = modifier.fillMaxSize()) {
        PrimaryTabRow(
            selectedTabIndex = homeTab.ordinal,
            containerColor = Color.Transparent,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        ) {
            P2pHomeTab.entries.forEach { tab ->
                Tab(
                    selected = homeTab == tab,
                    onClick = { onHomeTabChange(tab) },
                    text = {
                        Text(
                            text = tab.name,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                    },
                    modifier = Modifier.testTag("p2p_home_tab_${tab.name.lowercase(Locale.US)}"),
                )
            }
        }

        if (homeTab == P2pHomeTab.SHARE) {
            val shareListState = rememberLazyListState()
            LazyColumn(
                state = shareListState,
                modifier = Modifier
                    .fillMaxSize()
                    .mouseDragToScroll(shareListState),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 14.dp,
                    bottom = maxOf(contentPadding.calculateBottomPadding(), 96.dp),
                ),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (isSessionConnected) {
                    item(key = "active_session_banner", contentType = "banner") {
                        Surface(
                            onClick = onOpenActiveSession,
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Active Link • $peerName",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                    Text(
                                        text = "Tap to return to live transfer session",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                                    )
                                }
                                Text(
                                    text = "OPEN",
                                    style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }
                }

                // Hero Send & Receive Tactile Cards (full-width responsive, no maxWidth caps)
                item(key = "hero_actions", contentType = "hero") {
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val isWide = maxWidth >= 560.dp
                        val cardHeight = if (isWide) 196.dp else 176.dp
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            HeroActionTile(
                                title = stringResource(R.string.p2p_send_title),
                                subtitle = stringResource(R.string.p2p_send_subtitle),
                                actionPill = stringResource(R.string.p2p_send_action_pill),
                                icon = Icons.AutoMirrored.Rounded.Send,
                                watermarkIcon = Icons.AutoMirrored.Rounded.Send,
                                isReceiveRadar = false,
                                accentColor = MaterialTheme.colorScheme.primary,
                                onAccentColor = MaterialTheme.colorScheme.onPrimary,
                                isWide = isWide,
                                onClick = onSendClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(cardHeight)
                                    .testTag("p2p_send_hero_button"),
                            )
                            HeroActionTile(
                                title = stringResource(R.string.p2p_receive_title),
                                subtitle = stringResource(R.string.p2p_receive_subtitle),
                                actionPill = stringResource(R.string.p2p_receive_action_pill),
                                icon = Icons.Rounded.CallReceived,
                                watermarkIcon = Icons.Rounded.QrCodeScanner,
                                isReceiveRadar = true,
                                accentColor = MaterialTheme.colorScheme.tertiary,
                                onAccentColor = MaterialTheme.colorScheme.onTertiary,
                                isWide = isWide,
                                onClick = onReceiveClick,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(cardHeight)
                                    .testTag("p2p_receive_hero_button"),
                            )
                        }
                    }
                }

                // Feature highlights pill strip
                item(key = "speed_badge", contentType = "info") {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.p2p_speed_badge),
                                style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = stringResource(R.string.p2p_zero_internet),
                                style = MonoLabelStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Recent items strip
                item(key = "recent_header", contentType = "header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.p2p_recent_title),
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.p2p_recent_subtitle),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (recentItems.isEmpty()) {
                    item(key = "recent_empty", contentType = "empty") {
                        LiquidGlassCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.p2p_recent_empty),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    item(key = "recent_grid", contentType = "recent_grid") {
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val columns = when {
                                maxWidth >= 960.dp -> 6
                                maxWidth >= 680.dp -> 5
                                maxWidth >= 480.dp -> 4
                                else -> 3
                            }
                            val chunkedRows = remember(recentItems, columns) {
                                recentItems.chunked(columns)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("p2p_recent_vertical_grid"),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                chunkedRows.forEach { rowItems ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        rowItems.forEach { item ->
                                            Surface(
                                                onClick = { onRecentItemClick(item) },
                                                shape = RoundedCornerShape(16.dp),
                                                color = MaterialTheme.colorScheme.surfaceContainer,
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("p2p_recent_item_${item.id}"),
                                            ) {
                                                Column(modifier = Modifier.padding(6.dp)) {
                                                    P2pThumbnailImage(
                                                        item = item,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(82.dp)
                                                            .clip(RoundedCornerShape(12.dp)),
                                                    )
                                                    Spacer(modifier = Modifier.height(5.dp))
                                                    Text(
                                                        text = item.name,
                                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = MaterialTheme.colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = item.displaySize,
                                                        style = MonoLabelStyle,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                    )
                                                }
                                            }
                                        }
                                        repeat(columns - rowItems.size) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            // HISTORY SUB-TAB
            val historyListState = rememberLazyListState()
            LazyColumn(
                state = historyListState,
                modifier = Modifier
                    .fillMaxSize()
                    .mouseDragToScroll(historyListState),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 14.dp,
                    bottom = maxOf(contentPadding.calculateBottomPadding(), 96.dp),
                ),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (history.isNotEmpty()) {
                    item(key = "history_clear_row", contentType = "header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "${history.size} transfer(s)",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = onClearHistory,
                                modifier = Modifier.testTag("p2p_clear_history_button"),
                            ) {
                                Text("Clear History")
                            }
                        }
                    }
                }

                if (history.isEmpty()) {
                    item(key = "history_empty", contentType = "empty") {
                        LiquidGlassCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiTethering,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(34.dp),
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "No Fast P2P transfers yet",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                )
                                Text(
                                    text = "Sent and received files appear here with quick Open & Install actions.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                } else {
                    items(
                        items = history,
                        key = { it.id },
                        contentType = { if (it.isTextSnippet) "history_text_row" else "history_row" },
                    ) { rec ->
                        val dirLabel = if (rec.direction == P2pDirection.SENT) "SENT" else "RECEIVED"
                        val timeStr = remember(rec.timestampMs) { dateFmt.format(Date(rec.timestampMs)) }
                        if (rec.isTextSnippet) {
                            val fullText = rec.textContent ?: rec.name
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = if (rec.direction == P2pDirection.RECEIVED) {
                                    MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
                                },
                                border = BorderStroke(
                                    1.dp,
                                    if (rec.direction == P2pDirection.RECEIVED) {
                                        MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                                    } else {
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.4f)
                                    },
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("p2p_history_snippet_${rec.id}"),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Forum,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Surface(
                                            shape = CircleShape,
                                            color = if (rec.direction == P2pDirection.RECEIVED) {
                                                MaterialTheme.colorScheme.secondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.primaryContainer
                                            },
                                        ) {
                                            Text(
                                                text = "$dirLabel • TEXT",
                                                style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                                color = if (rec.direction == P2pDirection.RECEIVED) {
                                                    MaterialTheme.colorScheme.onSecondaryContainer
                                                } else {
                                                    MaterialTheme.colorScheme.onPrimaryContainer
                                                },
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                            )
                                        }
                                        Text(
                                            text = timeStr,
                                            style = MonoLabelStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(onClick = { onDeleteHistoryItem(rec.id) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.DeleteOutline,
                                                contentDescription = "Delete text snippet",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                    Text(
                                        text = fullText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    FilledTonalButton(
                                        onClick = { onCopyHistorySnippet(fullText) },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.align(Alignment.End),
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("COPY", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                    }
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenHistoryItem(rec) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(42.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(MaterialTheme.colorScheme.primaryContainer),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = categoryIcon(rec.category, rec.isApk),
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = rec.name,
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "$dirLabel • ${formatP2pBytes(rec.sizeBytes)} • $timeStr",
                                            style = MonoLabelStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                    if (rec.direction == P2pDirection.RECEIVED && rec.isApk) {
                                        FilledTonalButton(
                                            onClick = { onInstallHistoryApk(rec) },
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            modifier = Modifier.testTag("p2p_history_install_${rec.id}"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.InstallMobile,
                                                contentDescription = "Install app",
                                                modifier = Modifier.size(16.dp),
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "INSTALL",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                maxLines = 1,
                                                softWrap = false,
                                            )
                                        }
                                        if (rec.isSplitApks) {
                                            IconButton(onClick = { onOpenHistoryWithChooser(rec) }) {
                                                Icon(
                                                    imageVector = Icons.Rounded.OpenInNew,
                                                    contentDescription = "Open with another installer",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(18.dp),
                                                )
                                            }
                                        }
                                    } else {
                                        IconButton(onClick = { onOpenHistoryItem(rec) }) {
                                            Icon(
                                                imageVector = Icons.Rounded.OpenInNew,
                                                contentDescription = "Open file",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(20.dp),
                                            )
                                        }
                                    }
                                    IconButton(onClick = { onDeleteHistoryItem(rec.id) }) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete history item",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp),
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
}

@Composable
private fun HeroActionTile(
    title: String,
    subtitle: String,
    actionPill: String,
    icon: ImageVector,
    watermarkIcon: ImageVector,
    isReceiveRadar: Boolean,
    accentColor: Color,
    onAccentColor: Color,
    isWide: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = 500f),
        label = "hero_tile_scale",
    )

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(26.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            width = 1.dp,
            color = accentColor.copy(alpha = if (isPressed) 0.68f else 0.36f),
        ),
        modifier = modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    val glowCenter = Offset(x = size.width * 0.86f, y = size.height * 0.24f)
                    val glowRadius = maxOf(size.width, size.height) * 0.92f
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = if (isPressed) 0.20f else 0.13f),
                                accentColor.copy(alpha = 0.04f),
                                Color.Transparent,
                            ),
                            center = glowCenter,
                            radius = glowRadius,
                        ),
                    )
                    // Subtle ambient concentric rings for Receive radar or diagonal signal arcs for Send
                    val ringCenter = if (isReceiveRadar) {
                        Offset(x = size.width * 0.90f, y = size.height * 0.56f)
                    } else {
                        Offset(x = size.width * 0.84f, y = size.height * 0.48f)
                    }
                    val baseR = minOf(size.width, size.height) * 0.36f
                    val strokeW = 1.2.dp.toPx()
                    drawCircle(
                        color = accentColor.copy(alpha = 0.09f),
                        radius = baseR,
                        center = ringCenter,
                        style = Stroke(width = strokeW),
                    )
                    drawCircle(
                        color = accentColor.copy(alpha = 0.06f),
                        radius = baseR * 1.48f,
                        center = ringCenter,
                        style = Stroke(width = strokeW),
                    )
                    if (isWide) {
                        drawCircle(
                            color = accentColor.copy(alpha = 0.035f),
                            radius = baseR * 1.96f,
                            center = ringCenter,
                            style = Stroke(width = strokeW),
                        )
                    }
                },
        ) {
            // Decorative large low-opacity watermark icon anchored right
            Icon(
                imageVector = watermarkIcon,
                contentDescription = null,
                tint = accentColor.copy(alpha = 0.10f),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = if (isWide) (-12).dp else 10.dp, y = 4.dp)
                    .size(if (isWide) 136.dp else 108.dp)
                    .graphicsLayer {
                        rotationZ = if (isReceiveRadar) -6f else -18f
                    },
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = if (isWide) 24.dp else 16.dp, vertical = if (isWide) 22.dp else 16.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.Start,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = accentColor,
                        shadowElevation = 2.dp,
                        modifier = Modifier.size(if (isWide) 54.dp else 48.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = title,
                                tint = onAccentColor,
                                modifier = Modifier.size(if (isWide) 26.dp else 23.dp),
                            )
                        }
                    }

                    if (isWide) {
                        HeroActionPill(
                            label = actionPill,
                            accentColor = accentColor,
                        )
                    }
                }

                Column(
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = title,
                        style = (if (isWide) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.headlineSmall)
                            .copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (!isWide) {
                        Spacer(modifier = Modifier.height(2.dp))
                        HeroActionPill(
                            label = actionPill,
                            accentColor = accentColor,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroActionPill(
    label: String,
    accentColor: Color,
) {
    Surface(
        shape = CircleShape,
        color = accentColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = accentColor,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(13.dp),
            )
        }
    }
}
