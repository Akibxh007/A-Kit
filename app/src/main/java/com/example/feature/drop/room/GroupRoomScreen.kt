package com.example.feature.drop.room

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.feature.drop.DropQrGenerator
import com.example.feature.drop.DropQrScannerSheet
import com.example.ui.components.LiquidGlassCard
import com.example.ui.components.ModuleHeroCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.expressiveExpandableSize
import com.example.ui.components.expressivePressScale
import com.example.ui.components.mouseDragToScroll
import com.example.ui.components.rememberPressInteractionSource
import com.example.ui.theme.MonoLabelStyle

@Composable
fun GroupRoomScreen(
    viewModel: GroupRoomViewModel,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var showQrScanner by rememberSaveable { mutableStateOf(false) }
    var joinHostInput by rememberSaveable { mutableStateOf("") }
    var joinCodeInput by rememberSaveable { mutableStateOf("") }
    var snippetDraft by rememberSaveable { mutableStateOf("") }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = 20),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.sendFilesToAll(uris)
    }
    val docPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) viewModel.sendFilesToAll(uris)
    }

    val qrBitmap = remember(state.qrPayload, state.role) {
        val payload = state.qrPayload
        if (state.role == GroupRoomRole.HOST && !payload.isNullOrBlank()) {
            DropQrGenerator.generateQrBitmap(payload, pixelSize = 480)
        } else {
            null
        }
    }

    val listState = rememberLazyListState()
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .mouseDragToScroll(listState)
            .testTag("group_room_list"),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = maxOf(contentPadding.calculateBottomPadding(), 96.dp),
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state.statusMessage != null) {
            item(key = "room_status_banner") {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth().expressiveExpandableSize(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = state.statusMessage.orEmpty(),
                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = viewModel::clearStatus) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cd_dismiss),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    }
                }
            }
        }

        if (state.role == GroupRoomRole.IDLE) {
            item(key = "room_hero_idle") {
                val createInteraction = rememberPressInteractionSource()
                ModuleHeroCard(
                    moduleCode = "GROUP ROOM",
                    title = stringResource(R.string.room_hero_title),
                    subtitle = stringResource(R.string.room_hero_subtitle),
                    icon = Icons.Rounded.Groups,
                    accentColor = MaterialTheme.colorScheme.primary,
                    accentContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    onAccentContainerColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = viewModel::createRoom,
                            enabled = !state.isBusy,
                            interactionSource = createInteraction,
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .expressivePressScale(createInteraction)
                                .testTag("room_create_button"),
                        ) {
                            if (state.isBusy) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                            } else {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.room_create_btn),
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                            )
                        }

                        FilledTonalButton(
                            onClick = { showQrScanner = true },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("room_scan_qr_button"),
                        ) {
                            Icon(Icons.Rounded.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = stringResource(R.string.room_join_qr_btn),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }

            item(key = "room_join_manual_card") {
                LiquidGlassCard(shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        SectionHeader(title = stringResource(R.string.room_join_manual_title), badgeText = "LAN IP")
                        OutlinedTextField(
                            value = joinHostInput,
                            onValueChange = { joinHostInput = it },
                            label = { Text(stringResource(R.string.room_host_ip_label)) },
                            placeholder = { Text("192.168.1.5:8088") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("room_host_ip_input"),
                        )
                        OutlinedTextField(
                            value = joinCodeInput,
                            onValueChange = { joinCodeInput = it.uppercase() },
                            label = { Text(stringResource(R.string.room_code_label)) },
                            placeholder = { Text("ABC123") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("room_code_input"),
                        )
                        OutlinedButton(
                            onClick = { viewModel.joinRoom(joinHostInput, joinCodeInput) },
                            enabled = joinHostInput.isNotBlank() && !state.isBusy,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("room_join_submit_button"),
                        ) {
                            Text(
                                text = stringResource(R.string.room_join_btn),
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
        } else {
            // ACTIVE HOST OR PEER ROOM VIEW
            item(key = "room_active_header") {
                LiquidGlassCard(
                    shape = RoundedCornerShape(24.dp),
                    accentColor = MaterialTheme.colorScheme.primary,
                    selected = true,
                    modifier = Modifier.fillMaxWidth().expressiveExpandableSize(),
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.roomName.ifBlank { stringResource(R.string.room_tab_label) },
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (state.role == GroupRoomRole.HOST) {
                                        stringResource(R.string.room_devices_count, state.deviceCount)
                                    } else {
                                        stringResource(R.string.room_joined_host, state.hostName, state.deviceCount)
                                    },
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (state.roomCode.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = state.roomCode,
                                        style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }

                        if (state.role == GroupRoomRole.HOST && qrBitmap != null) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = Color.White,
                                shadowElevation = 3.dp,
                            ) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = stringResource(R.string.room_qr_cd),
                                    filterQuality = FilterQuality.None,
                                    modifier = Modifier.size(180.dp).padding(10.dp),
                                )
                            }
                        }

                        if (!state.hostUrl.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = state.hostUrl.orEmpty(),
                                        style = MonoLabelStyle.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    IconButton(
                                        onClick = { copyText(context, "Room URL", state.hostUrl.orEmpty()) },
                                    ) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy room URL", modifier = Modifier.size(18.dp))
                                    }
                                    if (state.role == GroupRoomRole.HOST) {
                                        IconButton(onClick = viewModel::refreshHostNetwork) {
                                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh IP", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }

                        if (state.role == GroupRoomRole.HOST) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.room_allow_members_title),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    )
                                    Text(
                                        text = stringResource(R.string.room_allow_members_sub),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = state.allowMembersToSend,
                                    onCheckedChange = viewModel::setAllowMembersToSend,
                                    modifier = Modifier.testTag("room_allow_members_switch"),
                                )
                            }
                        }

                        val canSend = state.role == GroupRoomRole.HOST || state.allowMembersToSend
                        if (canSend) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = {
                                        photoPicker.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo),
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("room_send_photos_button"),
                                ) {
                                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.room_send_to_all), maxLines = 1, softWrap = false)
                                }
                                FilledTonalButton(
                                    onClick = { docPicker.launch(arrayOf("*/*")) },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f).height(48.dp).testTag("room_send_files_button"),
                                ) {
                                    Icon(Icons.Rounded.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(stringResource(R.string.room_add_files), maxLines = 1, softWrap = false)
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = viewModel::closeRoom,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("room_close_button"),
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.role == GroupRoomRole.HOST) {
                                    stringResource(R.string.room_close_btn)
                                } else {
                                    stringResource(R.string.room_leave_btn)
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }

            if (state.activeTransfers.isNotEmpty()) {
                item(key = "room_active_transfers") {
                    LiquidGlassCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            SectionHeader(title = stringResource(R.string.room_live_transfers), badgeText = "${state.activeTransfers.size}")
                            state.activeTransfers.forEach { tx ->
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Text(
                                            text = tx.fileName,
                                            style = MaterialTheme.typography.labelLarge,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = tx.speedLabel,
                                            style = MonoLabelStyle,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { tx.progressFraction },
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Clipboard quick sync inside Group Room
            item(key = "room_snippet_card") {
                LiquidGlassCard(shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SectionHeader(title = stringResource(R.string.room_clipboard_title), badgeText = "${state.snippets.size}")
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                value = snippetDraft,
                                onValueChange = { snippetDraft = it },
                                placeholder = { Text(stringResource(R.string.room_clipboard_hint)) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = {
                                    viewModel.sendSnippet(snippetDraft)
                                    snippetDraft = ""
                                },
                                enabled = snippetDraft.isNotBlank(),
                                modifier = Modifier.height(52.dp),
                            ) {
                                Icon(Icons.Rounded.Send, contentDescription = "Send note", modifier = Modifier.size(18.dp))
                            }
                        }
                        state.snippets.take(5).forEach { snip ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${snip.sender} • ${snip.time}",
                                            style = MonoLabelStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(text = snip.text, style = MaterialTheme.typography.bodySmall)
                                    }
                                    IconButton(onClick = { copyText(context, "Room note", snip.text) }) {
                                        Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "room_files_header") {
                SectionHeader(title = stringResource(R.string.room_shared_files), badgeText = "${state.files.size}")
            }

            if (state.files.isEmpty()) {
                item(key = "room_files_empty") {
                    LiquidGlassCard(shape = RoundedCornerShape(18.dp), modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(R.string.room_no_files_yet),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            } else {
                items(state.files, key = { it.id }) { file ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.fileName,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = "${file.sizeLabel} • ${file.senderLabel}",
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            if (state.role == GroupRoomRole.PEER) {
                                FilledTonalButton(
                                    onClick = { viewModel.downloadRoomFile(file) },
                                    enabled = state.downloadingFileId != file.id,
                                    shape = RoundedCornerShape(12.dp),
                                ) {
                                    if (state.downloadingFileId == file.id) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(stringResource(R.string.room_download_btn), maxLines = 1, softWrap = false)
                                }
                            } else {
                                Text(
                                    text = "${file.downloads} dl",
                                    style = MonoLabelStyle,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showQrScanner) {
        DropQrScannerSheet(
            onScannedPayload = { payload ->
                showQrScanner = false
                val target = payload.serverUrl
                if (!target.isNullOrBlank()) {
                    viewModel.joinRoom(target, "")
                }
            },
            onDismiss = { showQrScanner = false },
        )
    }
}

private fun copyText(context: Context, label: String, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    cm?.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "Copied $label", Toast.LENGTH_SHORT).show()
}
