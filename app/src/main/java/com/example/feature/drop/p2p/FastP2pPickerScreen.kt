package com.example.feature.drop.p2p

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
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
import com.example.ui.components.mouseDragToScroll
import com.example.ui.theme.MonoLabelStyle
import java.util.Locale

/**
 * ShareMe-style Multi-Category Item Picker (`Select items`):
 * - Apps (Installed user apps + Split APK badge, and APK Packages on storage)
 * - Photos (Photos grid + Albums grouping)
 * - Videos (Thumbnail grid with duration & size badge)
 * - Audio (Title, artist/album, duration, size)
 * - Files (Downloads, Documents, Archives + SAF "Browse Storage" fallback)
 */
@Composable
fun FastP2pPickerView(
    activeCategory: P2pCategory,
    onCategoryChange: (P2pCategory) -> Unit,
    installedApps: List<P2pSelectableItem>,
    apkFiles: List<P2pSelectableItem>,
    photos: List<P2pSelectableItem>,
    videos: List<P2pSelectableItem>,
    audio: List<P2pSelectableItem>,
    files: List<P2pSelectableItem>,
    isLoadingCategory: Boolean,
    selectedMap: Map<String, P2pSelectableItem>,
    onToggleItem: (P2pSelectableItem) -> Unit,
    onClearSelection: () -> Unit,
    onBrowseStorageSaf: () -> Unit,
    onSendSelected: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var appsSubTab by rememberSaveable { mutableStateOf(P2pAppsSubTab.INSTALLED) }
    var photosSubTab by rememberSaveable { mutableStateOf(P2pPhotosSubTab.PHOTOS) }
    var selectedAlbum by rememberSaveable { mutableStateOf<String?>(null) }
    var filesFilter by rememberSaveable { mutableStateOf(P2pFilesSubFilter.ALL) }

    val q = searchQuery.trim().lowercase(Locale.US)

    val filteredApps by remember(installedApps, apkFiles, appsSubTab, q) {
        derivedStateOf {
            val base = if (appsSubTab == P2pAppsSubTab.INSTALLED) installedApps else apkFiles
            if (q.isEmpty()) base else base.filter { it.name.lowercase(Locale.US).contains(q) }
        }
    }

    val photoAlbums by remember(photos) {
        derivedStateOf {
            photos.groupBy { it.bucketName ?: "Gallery" }.entries.sortedByDescending { it.value.size }
        }
    }

    val filteredPhotos by remember(photos, selectedAlbum, q) {
        derivedStateOf {
            val scoped = if (selectedAlbum != null) photos.filter { (it.bucketName ?: "Gallery") == selectedAlbum } else photos
            if (q.isEmpty()) scoped else scoped.filter { it.name.lowercase(Locale.US).contains(q) }
        }
    }

    val filteredVideos by remember(videos, q) {
        derivedStateOf {
            if (q.isEmpty()) videos else videos.filter { it.name.lowercase(Locale.US).contains(q) }
        }
    }

    val filteredAudio by remember(audio, q) {
        derivedStateOf {
            if (q.isEmpty()) audio else audio.filter {
                it.name.lowercase(Locale.US).contains(q) || it.subtitle.orEmpty().lowercase(Locale.US).contains(q)
            }
        }
    }

    val filteredFiles by remember(files, filesFilter, q) {
        derivedStateOf {
            val scoped = when (filesFilter) {
                P2pFilesSubFilter.ALL -> files
                P2pFilesSubFilter.DOWNLOADS -> files.filter { it.bucketName == "Downloads" }
                P2pFilesSubFilter.DOCUMENTS -> files.filter { it.bucketName == "Documents" }
                P2pFilesSubFilter.ARCHIVES -> files.filter { it.bucketName == "Archives" }
            }
            if (q.isEmpty()) scoped else scoped.filter { it.name.lowercase(Locale.US).contains(q) }
        }
    }

    val totalSelectedBytes by remember(selectedMap) {
        derivedStateOf { selectedMap.values.sumOf { it.sizeBytes } }
    }

    Column(modifier = modifier.fillMaxSize()) {
        // Top header with back + search
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier.testTag("p2p_picker_back_button"),
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search ${activeCategory.label.lowercase(Locale.US)}…") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search", modifier = Modifier.size(18.dp))
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .testTag("p2p_picker_search_input"),
            )
        }

        // Scrollable category tabs
        ScrollableTabRow(
            selectedTabIndex = activeCategory.ordinal,
            edgePadding = 12.dp,
            containerColor = Color.Transparent,
        ) {
            P2pCategory.entries.forEach { cat ->
                Tab(
                    selected = activeCategory == cat,
                    onClick = {
                        selectedAlbum = null
                        onCategoryChange(cat)
                    },
                    text = {
                        Text(
                            text = cat.label,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            softWrap = false,
                        )
                    },
                    modifier = Modifier.testTag("p2p_cat_${cat.name.lowercase(Locale.US)}"),
                )
            }
        }

        // Sub-chips row per category
        when (activeCategory) {
            P2pCategory.APPS -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    P2pAppsSubTab.entries.forEach { sub ->
                        FilterChip(
                            selected = appsSubTab == sub,
                            onClick = { appsSubTab = sub },
                            label = { Text(sub.label) },
                        )
                    }
                }
            }
            P2pCategory.PHOTOS -> {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    P2pPhotosSubTab.entries.forEach { sub ->
                        FilterChip(
                            selected = photosSubTab == sub && selectedAlbum == null,
                            onClick = {
                                selectedAlbum = null
                                photosSubTab = sub
                            },
                            label = { Text(sub.label) },
                        )
                    }
                    if (selectedAlbum != null) {
                        FilterChip(
                            selected = true,
                            onClick = { selectedAlbum = null },
                            label = { Text("$selectedAlbum ×", maxLines = 1) },
                        )
                    }
                }
            }
            P2pCategory.FILES -> {
                val fileFiltersListState = rememberLazyListState()
                LazyRow(
                    state = fileFiltersListState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.mouseDragToScroll(fileFiltersListState, Orientation.Horizontal),
                ) {
                    items(
                        items = P2pFilesSubFilter.entries,
                        key = { it.name },
                        contentType = { "file_filter_chip" },
                    ) { filter ->
                        FilterChip(
                            selected = filesFilter == filter,
                            onClick = { filesFilter = filter },
                            label = { Text(filter.label) },
                        )
                    }
                    item(key = "saf_browse_chip", contentType = "saf_button") {
                        OutlinedButton(
                            onClick = onBrowseStorageSaf,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.testTag("p2p_browse_saf_button"),
                        ) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Browse Storage", maxLines = 1, softWrap = false)
                        }
                    }
                }
            }
            else -> Spacer(modifier = Modifier.height(6.dp))
        }

        // Main content area
        Box(modifier = Modifier.weight(1f)) {
            if (isLoadingCategory) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else {
                when (activeCategory) {
                    P2pCategory.APPS -> {
                        val appsListState = rememberLazyListState()
                        LazyColumn(
                            state = appsListState,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .mouseDragToScroll(appsListState),
                        ) {
                            items(
                                items = filteredApps,
                                key = { it.id },
                                contentType = { "p2p_app_row" },
                            ) { item ->
                                SelectableListRow(
                                    item = item,
                                    selected = selectedMap.containsKey(item.id),
                                    onClick = { onToggleItem(item) },
                                )
                            }
                        }
                    }
                    P2pCategory.PHOTOS -> {
                        if (photosSubTab == P2pPhotosSubTab.ALBUMS && selectedAlbum == null) {
                            val albumsListState = rememberLazyListState()
                            LazyColumn(
                                state = albumsListState,
                                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .mouseDragToScroll(albumsListState),
                            ) {
                                items(
                                    items = photoAlbums,
                                    key = { it.key },
                                    contentType = { "p2p_album_row" },
                                ) { (album, list) ->
                                    val preview = list.firstOrNull()
                                    Surface(
                                        onClick = { selectedAlbum = album },
                                        shape = RoundedCornerShape(18.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            if (preview != null) {
                                                P2pThumbnailImage(
                                                    item = preview,
                                                    modifier = Modifier
                                                        .size(54.dp)
                                                        .clip(RoundedCornerShape(12.dp)),
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = album,
                                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                )
                                                Text(
                                                    text = "${list.size} photo(s)",
                                                    style = MonoLabelStyle,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } else {
                            val photosGridState = rememberLazyGridState()
                            LazyVerticalGrid(
                                state = photosGridState,
                                columns = GridCells.Adaptive(minSize = 108.dp),
                                contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 14.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .mouseDragToScroll(photosGridState),
                            ) {
                                items(
                                    items = filteredPhotos,
                                    key = { it.id },
                                    contentType = { "p2p_photo_tile" },
                                ) { item ->
                                    SelectableMediaTile(
                                        item = item,
                                        selected = selectedMap.containsKey(item.id),
                                        showDuration = false,
                                        onClick = { onToggleItem(item) },
                                    )
                                }
                            }
                        }
                    }
                    P2pCategory.VIDEOS -> {
                        val videosGridState = rememberLazyGridState()
                        LazyVerticalGrid(
                            state = videosGridState,
                            columns = GridCells.Adaptive(minSize = 136.dp),
                            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 14.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .mouseDragToScroll(videosGridState),
                        ) {
                            items(
                                items = filteredVideos,
                                key = { it.id },
                                contentType = { "p2p_video_tile" },
                            ) { item ->
                                SelectableMediaTile(
                                    item = item,
                                    selected = selectedMap.containsKey(item.id),
                                    showDuration = true,
                                    onClick = { onToggleItem(item) },
                                )
                            }
                        }
                    }
                    P2pCategory.AUDIO -> {
                        val audioListState = rememberLazyListState()
                        LazyColumn(
                            state = audioListState,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .mouseDragToScroll(audioListState),
                        ) {
                            items(
                                items = filteredAudio,
                                key = { it.id },
                                contentType = { "p2p_audio_row" },
                            ) { item ->
                                SelectableListRow(
                                    item = item,
                                    selected = selectedMap.containsKey(item.id),
                                    onClick = { onToggleItem(item) },
                                )
                            }
                        }
                    }
                    P2pCategory.FILES -> {
                        val filesListState = rememberLazyListState()
                        LazyColumn(
                            state = filesListState,
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .mouseDragToScroll(filesListState),
                        ) {
                            items(
                                items = filteredFiles,
                                key = { it.id },
                                contentType = { "p2p_file_row" },
                            ) { item ->
                                SelectableListRow(
                                    item = item,
                                    selected = selectedMap.containsKey(item.id),
                                    onClick = { onToggleItem(item) },
                                )
                            }
                        }
                    }
                }
            }
        }

        // Persistent bottom selection bar
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (selectedMap.isEmpty()) {
                            "Select items to send"
                        } else {
                            "${selectedMap.size} item(s) • ${formatP2pBytes(totalSelectedBytes)}"
                        },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (selectedMap.isNotEmpty()) {
                        Text(
                            text = "Tap Clear to reset selection",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (selectedMap.isNotEmpty()) {
                    IconButton(
                        onClick = onClearSelection,
                        modifier = Modifier.testTag("p2p_picker_clear_button"),
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                    }
                }
                Button(
                    onClick = onSendSelected,
                    enabled = selectedMap.isNotEmpty(),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("p2p_picker_send_button"),
                ) {
                    Icon(Icons.Rounded.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("SEND", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold))
                }
            }
        }
    }
}

@Composable
private fun SelectableListRow(
    item: P2pSelectableItem,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f) else MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            1.dp,
            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            P2pThumbnailImage(
                item = item,
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp)),
            )
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (item.isSplitApk) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                        ) {
                            Text(
                                text = "SPLIT APK",
                                style = MonoLabelStyle,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                val durSuffix = if (item.durationMs > 0L) " • ${formatP2pDuration(item.durationMs)}" else ""
                Text(
                    text = "${item.displaySize}$durSuffix • ${item.subtitle.orEmpty().ifBlank { item.bucketName.orEmpty() }}",
                    style = MonoLabelStyle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (selected) "Selected" else "Select",
                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun SelectableMediaTile(
    item: P2pSelectableItem,
    selected: Boolean,
    showDuration: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        border = if (selected) BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(if (showDuration) 1.2f else 1f)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            P2pThumbnailImage(item = item, modifier = Modifier.fillMaxSize())
            if (selected) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)),
                )
            }
            Icon(
                imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                contentDescription = if (selected) "Selected" else "Select",
                tint = if (selected) MaterialTheme.colorScheme.primary else Color.White,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .size(22.dp)
                    .background(Color.Black.copy(alpha = 0.35f), CircleShape),
            )
            if (showDuration) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp),
                ) {
                    Text(
                        text = "${formatP2pDuration(item.durationMs)} • ${item.displaySize}",
                        style = MonoLabelStyle,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }
}
