package com.example.feature.drop.p2p

import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import com.example.ui.components.mouseDragToScroll
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.feature.drop.DropQrGenerator
import com.example.ui.components.LiquidGlassCard
import com.example.ui.theme.MonoLabelStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class P2pPickerCache(
    val apps: List<P2pSelectableItem> = emptyList(),
    val apkFiles: List<P2pSelectableItem> = emptyList(),
    val photos: List<P2pSelectableItem> = emptyList(),
    val videos: List<P2pSelectableItem> = emptyList(),
    val audio: List<P2pSelectableItem> = emptyList(),
    val files: List<P2pSelectableItem> = emptyList(),
    val recent: List<P2pSelectableItem> = emptyList(),
    val loadedCategories: Set<P2pCategory> = emptySet(),
    val isLoading: Boolean = false,
)

class FastP2pViewModel(application: Application) : AndroidViewModel(application) {
    private val _pickerCache = MutableStateFlow(P2pPickerCache())
    val pickerCache: StateFlow<P2pPickerCache> = _pickerCache.asStateFlow()

    val sessionState = P2pSessionManager.sessionState
    val history = P2pSessionManager.history

    init {
        P2pSessionManager.ensureHistoryLoaded(application)
        loadRecent()
    }

    fun loadRecent() {
        viewModelScope.launch(Dispatchers.IO) {
            val recent = P2pMediaRepository.loadRecentItems(getApplication())
            _pickerCache.update { it.copy(recent = recent) }
        }
    }

    fun ensureCategoryLoaded(category: P2pCategory, force: Boolean = false) {
        if (!force && _pickerCache.value.loadedCategories.contains(category)) return
        viewModelScope.launch(Dispatchers.IO) {
            _pickerCache.update { it.copy(isLoading = true) }
            val app = getApplication<Application>()
            when (category) {
                P2pCategory.APPS -> {
                    val installed = P2pMediaRepository.loadInstalledApps(app)
                    val apks = P2pMediaRepository.loadApkFiles(app)
                    _pickerCache.update {
                        it.copy(
                            apps = installed,
                            apkFiles = apks,
                            loadedCategories = it.loadedCategories + category,
                            isLoading = false,
                        )
                    }
                }
                P2pCategory.PHOTOS -> {
                    val list = P2pMediaRepository.loadPhotos(app)
                    _pickerCache.update {
                        it.copy(photos = list, loadedCategories = it.loadedCategories + category, isLoading = false)
                    }
                }
                P2pCategory.VIDEOS -> {
                    val list = P2pMediaRepository.loadVideos(app)
                    _pickerCache.update {
                        it.copy(videos = list, loadedCategories = it.loadedCategories + category, isLoading = false)
                    }
                }
                P2pCategory.AUDIO -> {
                    val list = P2pMediaRepository.loadAudio(app)
                    _pickerCache.update {
                        it.copy(audio = list, loadedCategories = it.loadedCategories + category, isLoading = false)
                    }
                }
                P2pCategory.FILES -> {
                    val list = P2pMediaRepository.loadFiles(app)
                    _pickerCache.update {
                        it.copy(files = list, loadedCategories = it.loadedCategories + category, isLoading = false)
                    }
                }
            }
        }
    }

    fun itemsFromSaf(uris: List<Uri>): List<P2pSelectableItem> {
        val app = getApplication<Application>()
        return uris.mapNotNull { P2pMediaRepository.itemFromSafUri(app, it) }
    }
}

@Composable
fun FastP2pScreen(
    viewModel: FastP2pViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    onFullScreenSubscreenChanged: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()
    val session by viewModel.sessionState.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val cache by viewModel.pickerCache.collectAsStateWithLifecycle()
    val pendingShare by P2pPendingShareStore.pending.collectAsStateWithLifecycle()

    var route by remember { mutableStateOf(P2pScreenRoute.HOME) }
    var homeTab by remember { mutableStateOf(P2pHomeTab.SHARE) }
    var activeCategory by remember { mutableStateOf(P2pCategory.APPS) }
    var selectedMap by remember { mutableStateOf<Map<String, P2pSelectableItem>>(emptyMap()) }
    var scannerResetKey by remember { mutableIntStateOf(0) }

    var permStatus by remember { mutableStateOf(FastP2pPermissions.checkStatus(context)) }
    var showPermissionSheet by remember { mutableStateOf(false) }
    var pendingAfterPermRoute by remember { mutableStateOf<P2pScreenRoute?>(null) }
    var showManualIpDialog by remember { mutableStateOf(false) }
    var showTextSnippetDialog by remember { mutableStateOf(false) }

    // Hide the main app's floating bottom navigation bar whenever inside full-screen P2P sub-screens
    LaunchedEffect(route) {
        onFullScreenSubscreenChanged(route != P2pScreenRoute.HOME)
    }
    DisposableEffect(Unit) {
        onDispose { onFullScreenSubscreenChanged(false) }
    }

    // Consume Android System Share Sheet payloads directly into Fast P2P
    LaunchedEffect(pendingShare?.id) {
        val incoming = pendingShare ?: return@LaunchedEffect
        val consumed = P2pPendingShareStore.consume(incoming.id) ?: return@LaunchedEffect
        if (consumed.items.isNotEmpty()) {
            selectedMap = consumed.items.associateBy { it.id }
        }
        if (session.isConnected) {
            if (!consumed.text.isNullOrBlank()) {
                P2pSessionManager.sendTextSnippet(context, consumed.text)
            }
            if (consumed.items.isNotEmpty()) {
                P2pSessionManager.sendBatch(context, consumed.items)
                selectedMap = emptyMap()
            }
            route = P2pScreenRoute.TRANSFER
        } else {
            P2pSessionManager.startSenderRadar(
                context = context,
                itemsToSend = consumed.items,
                pendingText = consumed.text,
            )
            route = P2pScreenRoute.CONNECT_SENDER
        }
    }

    val installAnyApk: (String?, String?, String, Boolean) -> Unit = { uriStr, localPath, name, isSplit ->
        if (isSplit) {
            coroutineScope.launch {
                SplitApkInstaller.installSplitApks(context, uriStr, localPath, name)
            }
        } else {
            FastP2pPermissions.installApk(context, uriStr, localPath, name)
        }
    }

    // Auto-navigate to Transfer screen when connected!
    LaunchedEffect(session.isConnected, session.isTransferInProgress) {
        if ((session.isConnected || session.isTransferInProgress) &&
            (route == P2pScreenRoute.CONNECT_RECEIVER || route == P2pScreenRoute.CONNECT_SENDER)
        ) {
            route = P2pScreenRoute.TRANSFER
        }
    }

    // Resume retry when returning from Wi-Fi Settings fallback
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permStatus = FastP2pPermissions.checkStatus(context)
                if (session.showWifiFallback && !session.isConnected) {
                    P2pSessionManager.retryManualWifiConnection(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val refreshPermsAndReload: () -> Unit = {
        permStatus = FastP2pPermissions.checkStatus(context)
        if (permStatus.mediaGranted) {
            viewModel.loadRecent()
            viewModel.ensureCategoryLoaded(activeCategory, force = true)
        }
    }

    val wifiPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { refreshPermsAndReload() }
    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { refreshPermsAndReload() }
    val mediaPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { refreshPermsAndReload() }
    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { refreshPermsAndReload() }

    val safPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            val picked = viewModel.itemsFromSaf(uris)
            selectedMap = selectedMap + picked.associateBy { it.id }
        }
    }

    BackHandler(enabled = route != P2pScreenRoute.HOME) {
        route = when (route) {
            P2pScreenRoute.PICKER -> P2pScreenRoute.HOME
            P2pScreenRoute.CONNECT_SENDER -> P2pScreenRoute.PICKER
            P2pScreenRoute.CONNECT_RECEIVER -> {
                P2pSessionManager.disconnect(context)
                P2pScreenRoute.HOME
            }
            P2pScreenRoute.TRANSFER -> P2pScreenRoute.HOME
            P2pScreenRoute.HOME -> P2pScreenRoute.HOME
        }
    }

    val proceedWithPermissionCheck: (P2pScreenRoute) -> Unit = { target ->
        permStatus = FastP2pPermissions.checkStatus(context)
        val needsPrompt = when (target) {
            P2pScreenRoute.CONNECT_RECEIVER -> !permStatus.wifiGranted
            P2pScreenRoute.PICKER -> !permStatus.mediaGranted
            else -> false
        }
        if (needsPrompt) {
            pendingAfterPermRoute = target
            showPermissionSheet = true
        } else {
            if (target == P2pScreenRoute.CONNECT_RECEIVER) {
                P2pSessionManager.startReceiverMode(context)
            } else if (target == P2pScreenRoute.PICKER) {
                viewModel.ensureCategoryLoaded(activeCategory)
            }
            route = target
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        when (route) {
            P2pScreenRoute.HOME -> {
                FastP2pHomeView(
                    homeTab = homeTab,
                    onHomeTabChange = { homeTab = it },
                    recentItems = cache.recent,
                    history = history,
                    isSessionConnected = session.isConnected,
                    peerName = session.peerName,
                    onOpenActiveSession = { route = P2pScreenRoute.TRANSFER },
                    onSendClick = { proceedWithPermissionCheck(P2pScreenRoute.PICKER) },
                    onReceiveClick = { proceedWithPermissionCheck(P2pScreenRoute.CONNECT_RECEIVER) },
                    onRecentItemClick = { item ->
                        selectedMap = mapOf(item.id to item)
                        if (session.isConnected) {
                            P2pSessionManager.sendBatch(context, listOf(item))
                            route = P2pScreenRoute.TRANSFER
                        } else {
                            P2pSessionManager.startSenderRadar(context, listOf(item))
                            route = P2pScreenRoute.CONNECT_SENDER
                        }
                    },
                    onOpenHistoryItem = { rec ->
                        FastP2pPermissions.openFile(context, rec.uriString, rec.localPath, rec.name, rec.mimeType)
                    },
                    onInstallHistoryApk = { rec ->
                        installAnyApk(rec.uriString, rec.localPath, rec.name, rec.isSplitApks)
                    },
                    onOpenHistoryWithChooser = { rec ->
                        FastP2pPermissions.openWithChooser(context, rec.uriString, rec.localPath, rec.name, rec.mimeType)
                    },
                    onCopyHistorySnippet = { text ->
                        copyP2pText(context, "Text snippet", text)
                    },
                    onDeleteHistoryItem = { P2pSessionManager.deleteHistoryItem(context, it) },
                    onClearHistory = { P2pSessionManager.clearHistory(context) },
                    contentPadding = contentPadding,
                )
            }

            P2pScreenRoute.PICKER -> {
                FastP2pPickerView(
                    activeCategory = activeCategory,
                    onCategoryChange = {
                        activeCategory = it
                        viewModel.ensureCategoryLoaded(it)
                    },
                    installedApps = cache.apps,
                    apkFiles = cache.apkFiles,
                    photos = cache.photos,
                    videos = cache.videos,
                    audio = cache.audio,
                    files = cache.files,
                    isLoadingCategory = cache.isLoading,
                    selectedMap = selectedMap,
                    onToggleItem = { item ->
                        selectedMap = if (selectedMap.containsKey(item.id)) {
                            selectedMap - item.id
                        } else {
                            selectedMap + (item.id to item)
                        }
                    },
                    onClearSelection = { selectedMap = emptyMap() },
                    onBrowseStorageSaf = { safPickerLauncher.launch(arrayOf("*/*")) },
                    onSendSelected = {
                        val batch = selectedMap.values.toList()
                        if (batch.isNotEmpty()) {
                            if (session.isConnected) {
                                P2pSessionManager.sendBatch(context, batch)
                                selectedMap = emptyMap()
                                route = P2pScreenRoute.TRANSFER
                            } else {
                                P2pSessionManager.startSenderRadar(context, batch)
                                route = P2pScreenRoute.CONNECT_SENDER
                            }
                        }
                    },
                    onBack = { route = P2pScreenRoute.HOME },
                )
            }

            P2pScreenRoute.CONNECT_RECEIVER -> {
                ReceiverConnectView(
                    session = session,
                    onBack = {
                        P2pSessionManager.disconnect(context)
                        route = P2pScreenRoute.HOME
                    },
                    onCopyText = { label, text ->
                        copyP2pText(context, label, text)
                    },
                    contentPadding = contentPadding,
                )
            }

            P2pScreenRoute.CONNECT_SENDER -> {
                SenderConnectView(
                    session = session,
                    scannerResetKey = scannerResetKey,
                    hasCameraPermission = permStatus.cameraGranted,
                    onRequestCamera = { cameraPermLauncher.launch(android.Manifest.permission.CAMERA) },
                    onQrScanned = { payload ->
                        P2pSessionManager.connectFromQr(context, payload)
                    },
                    onRetryAutoConnect = {
                        scannerResetKey++
                        P2pSessionManager.retryAutoConnect(context)
                    },
                    onPeerTap = { peer ->
                        P2pSessionManager.connectToDiscoveredPeer(context, peer)
                    },
                    onManualFallbackClick = { showManualIpDialog = true },
                    onOpenWifiSettingsFallback = {
                        val pass = session.fallbackWifiPassword
                        if (!pass.isNullOrBlank()) copyP2pText(context, "Hotspot Password", pass)
                        runCatching { context.startActivity(Intent(Settings.ACTION_WIFI_SETTINGS)) }
                    },
                    onBack = {
                        P2pNetworkManager.stopDiscovery()
                        route = P2pScreenRoute.PICKER
                    },
                )
            }

            P2pScreenRoute.TRANSFER -> {
                TransferProgressView(
                    session = session,
                    onCancelFile = { P2pSessionManager.cancelFile(it) },
                    onShareMore = {
                        viewModel.ensureCategoryLoaded(activeCategory)
                        route = P2pScreenRoute.PICKER
                    },
                    onSendTextClick = { showTextSnippetDialog = true },
                    onCopySnippet = { text -> copyP2pText(context, "Text snippet", text) },
                    onDisconnect = {
                        P2pSessionManager.disconnect(context)
                        selectedMap = emptyMap()
                        route = P2pScreenRoute.HOME
                    },
                    onOpenItem = { item ->
                        FastP2pPermissions.openFile(context, item.savedUriString, item.savedPath, item.name, item.mimeType)
                    },
                    onInstallApk = { item ->
                        installAnyApk(item.savedUriString, item.savedPath, item.name, item.isSplitApks)
                    },
                    onOpenWithChooser = { item ->
                        FastP2pPermissions.openWithChooser(context, item.savedUriString, item.savedPath, item.name, item.mimeType)
                    },
                    onBackHome = { route = P2pScreenRoute.HOME },
                )
            }
        }
    }

    if (showPermissionSheet) {
        FastP2pPermissionSheet(
            status = permStatus,
            onGrantWifi = { wifiPermLauncher.launch(FastP2pPermissions.wifiPermissions()) },
            onGrantCamera = { cameraPermLauncher.launch(android.Manifest.permission.CAMERA) },
            onGrantMedia = { mediaPermLauncher.launch(FastP2pPermissions.mediaPermissions()) },
            onGrantNotifications = {
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    notifPermLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                }
            },
            onContinue = {
                showPermissionSheet = false
                val target = pendingAfterPermRoute
                pendingAfterPermRoute = null
                if (target == P2pScreenRoute.CONNECT_RECEIVER) {
                    P2pSessionManager.startReceiverMode(context)
                    route = P2pScreenRoute.CONNECT_RECEIVER
                } else if (target == P2pScreenRoute.PICKER) {
                    viewModel.ensureCategoryLoaded(activeCategory)
                    route = P2pScreenRoute.PICKER
                }
            },
            onDismiss = {
                showPermissionSheet = false
                pendingAfterPermRoute = null
            },
        )
    }

    if (showManualIpDialog) {
        var ipInput by remember { mutableStateOf("192.168.43.1:${P2pQrPayload.DEFAULT_P2P_PORT}") }
        AlertDialog(
            onDismissRequest = { showManualIpDialog = false },
            title = { Text("Manual Peer Connect") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter the receiver's IP:port shown under their QR code if discovery is blocked on this network.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        value = ipInput,
                        onValueChange = { ipInput = it },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val parsed = P2pQrPayload.decode(ipInput)
                        if (parsed != null) {
                            showManualIpDialog = false
                            P2pSessionManager.connectFromQr(context, parsed)
                        } else {
                            Toast.makeText(context, "Enter valid IPv4:port", Toast.LENGTH_SHORT).show()
                        }
                    },
                ) { Text("Connect") }
            },
            dismissButton = {
                TextButton(onClick = { showManualIpDialog = false }) { Text("Cancel") }
            },
        )
    }

    if (showTextSnippetDialog) {
        var snippetDraft by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTextSnippetDialog = false },
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.Forum,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = { Text("Send Live Text Snippet") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Send a URL, note, or password instantly over your direct offline link.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = snippetDraft,
                        onValueChange = { snippetDraft = it },
                        placeholder = { Text("Paste or type text here…") },
                        minLines = 3,
                        maxLines = 6,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("p2p_text_snippet_input"),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = snippetDraft.isNotBlank(),
                    onClick = {
                        P2pSessionManager.sendTextSnippet(context, snippetDraft)
                        showTextSnippetDialog = false
                    },
                    modifier = Modifier.testTag("p2p_text_snippet_send_button"),
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Send")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTextSnippetDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun ReceiverConnectView(
    session: P2pSessionSnapshot,
    onBack: () -> Unit,
    onCopyText: (String, String) -> Unit,
    contentPadding: PaddingValues,
) {
    val qrPayloadJson = session.qrPayload?.encodeCompactJson()
    val qrBitmap: Bitmap? = remember(qrPayloadJson) {
        if (!qrPayloadJson.isNullOrBlank()) {
            DropQrGenerator.generateQrBitmap(qrPayloadJson, pixelSize = 560)
        } else {
            null
        }
    }

    val receiverListState = rememberLazyListState()
    LazyColumn(
        state = receiverListState,
        modifier = Modifier
            .fillMaxSize()
            .mouseDragToScroll(receiverListState)
            .navigationBarsPadding(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 6.dp,
            bottom = 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        item(key = "recv_header", contentType = "header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Receive Files",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = session.connectionModeLabel,
                        style = MonoLabelStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        item(key = "recv_qr_card", contentType = "qr_card") {
            LiquidGlassCard(
                shape = RoundedCornerShape(26.dp),
                accentColor = MaterialTheme.colorScheme.secondary,
                selected = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = session.deviceName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (qrBitmap != null) {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = Color.White,
                            shadowElevation = 4.dp,
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "Fast P2P receiver QR code",
                                filterQuality = FilterQuality.None,
                                modifier = Modifier
                                    .size(230.dp)
                                    .padding(10.dp)
                                    .testTag("p2p_receiver_qr_image"),
                            )
                        }
                    } else {
                        Box(modifier = Modifier.size(210.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator()
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = session.statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        if (!session.hotspotSsid.isNullOrBlank() || !session.localIp.isNullOrBlank()) {
            item(key = "recv_creds", contentType = "credentials") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "Manual Fallback Credentials",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        )
                        if (!session.hotspotSsid.isNullOrBlank()) {
                            CredCopyRow("Hotspot", session.hotspotSsid, onCopyText)
                        }
                        if (!session.hotspotPassword.isNullOrBlank()) {
                            CredCopyRow("Password", session.hotspotPassword, onCopyText)
                        }
                        if (!session.localIp.isNullOrBlank()) {
                            CredCopyRow("Address", "${session.localIp}:${session.serverPort}", onCopyText)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CredCopyRow(label: String, value: String, onCopy: (String, String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = label, style = MonoLabelStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = { onCopy(label, value) }) {
            Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy $label", modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun SenderConnectView(
    session: P2pSessionSnapshot,
    scannerResetKey: Int,
    hasCameraPermission: Boolean,
    onRequestCamera: () -> Unit,
    onQrScanned: (P2pQrPayload) -> Unit,
    onRetryAutoConnect: () -> Unit,
    onPeerTap: (P2pDiscoveredPeer) -> Unit,
    onManualFallbackClick: () -> Unit,
    onOpenWifiSettingsFallback: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Scan or Select Receiver",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = session.statusText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onManualFallbackClick) {
                Text("Manual")
            }
        }

        if (session.errorBanner != null) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = session.errorBanner,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    Button(
                        onClick = onRetryAutoConnect,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("p2p_retry_autoconnect_button"),
                    ) {
                        Icon(Icons.Rounded.Wifi, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry Auto-Connect")
                    }
                    if (session.showWifiFallback) {
                        OutlinedButton(
                            onClick = onOpenWifiSettingsFallback,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy Password & Open Wi-Fi Settings")
                        }
                    }
                }
            }
        }

        // Top Half: Live CameraX + ZXing QR Scanner
        key(scannerResetKey) {
            FastP2pQrScannerView(
                hasCameraPermission = hasCameraPermission,
                onRequestCameraPermission = onRequestCamera,
                onQrScanned = onQrScanned,
                resetKey = scannerResetKey,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1.05f),
            )
        }

        // Bottom Half: Animated Nearby Radar
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .weight(0.95f),
        ) {
            P2pRadarCanvas(
                peers = session.discoveredPeers,
                onPeerTap = onPeerTap,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@Composable
private fun TransferProgressView(
    session: P2pSessionSnapshot,
    onCancelFile: (String) -> Unit,
    onShareMore: () -> Unit,
    onSendTextClick: () -> Unit,
    onCopySnippet: (String) -> Unit,
    onDisconnect: () -> Unit,
    onOpenItem: (P2pTransferItemState) -> Unit,
    onInstallApk: (P2pTransferItemState) -> Unit,
    onOpenWithChooser: (P2pTransferItemState) -> Unit,
    onBackHome: () -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(session.prependNonce) {
        if (session.prependNonce > 0 && session.transferItems.isNotEmpty()) {
            listState.animateScrollToItem(0)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(onClick = onBackHome) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Column {
                    Text(
                        text = session.peerName,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = if (session.isConnected) "Connected • Bi-directional session" else "Session ended",
                        style = MonoLabelStyle,
                        color = if (session.isConnected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            OutlinedButton(
                onClick = onDisconnect,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.testTag("p2p_disconnect_button"),
            ) {
                Text("Disconnect", maxLines = 1, softWrap = false)
            }
        }

        // Overall speed + ETA + separated status line (zero overlap)
        LiquidGlassCard(
            shape = RoundedCornerShape(22.dp),
            accentColor = MaterialTheme.colorScheme.primary,
            selected = true,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = formatP2pSpeed(session.speedBytesPerSec),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        softWrap = false,
                    )
                    if (session.isTransferInProgress) {
                        Text(
                            text = formatP2pEta(session.etaSeconds),
                            style = MonoLabelStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
                Text(
                    text = session.statusText,
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                LinearProgressIndicator(
                    progress = { session.overallProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(8.dp)),
                )
                Text(
                    text = "${formatP2pBytes(session.overallTransferredBytes)} / ${formatP2pBytes(session.overallTotalBytes)} • ${(session.overallProgress * 100f).toInt()}%",
                    style = MonoLabelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Scrollable cumulative per-item transfer list (newest batches prepended at top)
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .mouseDragToScroll(listState),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(
                items = session.transferItems,
                key = { it.sessionItemId },
                contentType = { if (it.isTextSnippet) "p2p_snippet_row" else "p2p_transfer_row" },
            ) { item ->
                if (item.isTextSnippet) {
                    val fullText = item.textContent ?: item.name
                    val isReceived = item.direction == P2pDirection.RECEIVED
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = if (isReceived) {
                            MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
                        } else {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isReceived) {
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
                            } else {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            },
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("p2p_transfer_snippet_${item.sessionItemId}"),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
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
                                    color = if (isReceived) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    },
                                ) {
                                    Text(
                                        text = if (isReceived) "RECEIVED" else "SENT",
                                        style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                        color = if (isReceived) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                    )
                                }
                                Text(
                                    text = "Text Snippet",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f),
                                )
                                FilledTonalButton(
                                    onClick = { onCopySnippet(fullText) },
                                    shape = RoundedCornerShape(10.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("COPY", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                }
                            }
                            Text(
                                text = fullText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = categoryIcon(item.category, item.isApk),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(22.dp),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${formatP2pBytes(item.transferredBytes)} / ${formatP2pBytes(item.totalBytes)}",
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            when (item.status) {
                                P2pItemStatus.COMPLETED -> {
                                    if (item.direction == P2pDirection.RECEIVED) {
                                        if (item.isApk) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                FilledTonalButton(
                                                    onClick = { onInstallApk(item) },
                                                    shape = RoundedCornerShape(10.dp),
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    modifier = Modifier.testTag("p2p_transfer_install_${item.id}"),
                                                ) {
                                                    Icon(Icons.Rounded.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text("INSTALL", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                                }
                                                if (item.isSplitApks) {
                                                    IconButton(onClick = { onOpenWithChooser(item) }) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.OpenInNew,
                                                            contentDescription = "Open with another installer",
                                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                }
                                            }
                                        } else {
                                            FilledTonalButton(
                                                onClick = { onOpenItem(item) },
                                                shape = RoundedCornerShape(10.dp),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                            ) {
                                                Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("OPEN", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                            }
                                        }
                                    } else {
                                        Icon(
                                            Icons.Rounded.CheckCircle,
                                            contentDescription = "Sent",
                                            tint = MaterialTheme.colorScheme.secondary,
                                        )
                                    }
                                }
                                P2pItemStatus.FAILED, P2pItemStatus.CANCELLED -> {
                                    Icon(
                                        Icons.Rounded.ErrorOutline,
                                        contentDescription = item.error ?: "Failed",
                                        tint = MaterialTheme.colorScheme.error,
                                    )
                                }
                                P2pItemStatus.TRANSFERRING, P2pItemStatus.QUEUED -> {
                                    IconButton(onClick = { onCancelFile(item.id) }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Cancel file")
                                    }
                                }
                            }
                        }
                        if (item.status == P2pItemStatus.TRANSFERRING || item.status == P2pItemStatus.QUEUED) {
                            LinearProgressIndicator(
                                progress = { item.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(RoundedCornerShape(4.dp)),
                            )
                        }
                    }
                }
                }
            }
        }

        // Bottom actions: "+ Share more files" + live "Text" snippet button
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onShareMore,
                enabled = session.isConnected,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .height(52.dp)
                    .testTag("p2p_share_more_button"),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Share more files",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    softWrap = false,
                )
            }
            FilledTonalButton(
                onClick = onSendTextClick,
                enabled = session.isConnected,
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                modifier = Modifier
                    .height(52.dp)
                    .testTag("p2p_send_text_button"),
            ) {
                Icon(Icons.Rounded.Forum, contentDescription = "Send text snippet", modifier = Modifier.size(19.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Text",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

private fun copyP2pText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "$label copied", Toast.LENGTH_SHORT).show()
}
