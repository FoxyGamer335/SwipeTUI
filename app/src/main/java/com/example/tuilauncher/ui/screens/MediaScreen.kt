package com.example.tuilauncher.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.example.tuilauncher.data.*
import com.example.tuilauncher.ui.components.rememberTuiSelectionState
import com.example.tuilauncher.ui.components.tuiSelectionGestures
import com.example.tuilauncher.ui.components.tuiVerticalCategorySwipe
import com.example.tuilauncher.ui.theme.TuiColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MediaScreen(
    mediaRepo: MediaRepository,
    mediaController: MediaPlaybackController,
    fileRepo: FileRepository,
    safRoots: List<SafRoot>,
    onPickSafFolder: () -> Unit,
    onRemoveSafRoot: (String) -> Unit,
    filesViewMode: AppViewMode,
    filesItemSize: AppItemSize,
    leftHandedMode: Boolean,
    invertCategorySwipe: Boolean,
    multiCategorySwipe: Boolean,
    categorySwipeStepDp: Float
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick += 1
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var hasPermission by remember(refreshTick) { mutableStateOf(mediaRepo.hasMediaPermission()) }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick += 1
    }

    var folders by remember { mutableStateOf(mediaRepo.loadFolders()) }
    var startupFolderId by remember { mutableStateOf(mediaRepo.loadStartupFolderId()) }
    var selectedFolderIdx by remember {
        val initialIdx = folders.indexOfFirst { it.id == startupFolderId }.coerceAtLeast(0)
        mutableIntStateOf(initialIdx)
    }
    if (selectedFolderIdx > folders.lastIndex && folders.isNotEmpty()) {
        selectedFolderIdx = 0
    }
    val activeFolder = folders.getOrNull(selectedFolderIdx) ?: MediaFolder("all", "Все")

    var searchQuery by remember { mutableStateOf("") }
    var searchInSystem by remember { mutableStateOf(false) }
    var durationMode by remember { mutableStateOf(DurationFilterMode.NONE) }
    var filterHours by remember { mutableStateOf("") }
    var filterMinutes by remember { mutableStateOf("") }
    var filterSeconds by remember { mutableStateOf("") }

    var showSearchDialog by remember { mutableStateOf(false) }
    var showFolderPicker by remember { mutableStateOf(false) }
    var actionMenuFolder by remember { mutableStateOf<MediaFolder?>(null) }
    var deletingFolder by remember { mutableStateOf<MediaFolder?>(null) }

    var rawTracks by remember { mutableStateOf<List<MediaTrack>>(emptyList()) }
    LaunchedEffect(activeFolder.id, searchInSystem, hasPermission, refreshTick) {
        rawTracks = if (!hasPermission && activeFolder.id == "all") {
            emptyList()
        } else {
            withContext(Dispatchers.IO) {
                if (searchInSystem && (searchQuery.isNotBlank() || durationMode != DurationFilterMode.NONE)) {
                    mediaRepo.loadAllSystemMedia()
                } else {
                    mediaRepo.loadTracksForFolder(activeFolder)
                }
            }
        }
    }

    val filterThresholdMs = remember(filterHours, filterMinutes, filterSeconds) {
        val h = filterHours.toLongOrNull() ?: 0L
        val m = filterMinutes.toLongOrNull() ?: 0L
        val s = filterSeconds.toLongOrNull() ?: 0L
        ((h * 3600L) + (m * 60L) + s) * 1000L
    }

    val filteredTracks = remember(rawTracks, searchQuery, durationMode, filterThresholdMs) {
        val q = searchQuery.trim()
        rawTracks.filter { track ->
            val nameOk = q.isEmpty() ||
                track.title.contains(q, ignoreCase = true) ||
                track.artist.contains(q, ignoreCase = true)
            val durOk = when (durationMode) {
                DurationFilterMode.NONE -> true
                DurationFilterMode.LONGER_THAN -> track.durationMs >= filterThresholdMs
                DurationFilterMode.SHORTER_THAN -> track.durationMs <= filterThresholdMs
            }
            nameOk && durOk
        }
    }

    LaunchedEffect(mediaController.isPlaying) {
        while (mediaController.isPlaying) {
            mediaController.syncProgress()
            delay(250L)
        }
    }

    val scope = rememberCoroutineScope()
    val foldersListState = rememberLazyListState()
    val tracksListState = rememberLazyListState()
    val tracksGridState = rememberLazyGridState()
    val columns = when (filesItemSize) {
        AppItemSize.SMALL -> 4
        AppItemSize.MEDIUM -> 3
        AppItemSize.LARGE -> 2
    }

    if (showFolderPicker) {
        TuiFolderPicker(
            title = "Выбор папки для медиаплеера",
            fileRepo = fileRepo,
            filesViewMode = filesViewMode,
            itemSize = filesItemSize,
            leftHandedMode = leftHandedMode,
            invertCategorySwipe = invertCategorySwipe,
            multiCategorySwipe = multiCategorySwipe,
            categorySwipeStepDp = categorySwipeStepDp,
            safRoots = safRoots,
            onPickSafFolder = onPickSafFolder,
            onRemoveSafRoot = onRemoveSafRoot,
            onConfirm = { loc ->
                folders = mediaRepo.addFolderFromLocation(loc)
                selectedFolderIdx = folders.lastIndex
                showFolderPicker = false
            },
            onCancel = { showFolderPicker = false }
        )
        return
    }
    val selection = rememberTuiSelectionState(
        itemCount = filteredTracks.size,
        viewMode = filesViewMode,
        listState = tracksListState,
        gridState = tracksGridState,
        resetKey = activeFolder.id
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "┌─[ МЕДИА : ${activeFolder.title} (${filteredTracks.size}) ]",
                color = TuiColors.TextAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "[ ↻ ]",
                color = TuiColors.TextAccent,
                modifier = Modifier
                    .clickable { refreshTick += 1 }
                    .padding(horizontal = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxSize()
                .border(1.dp, TuiColors.Border)
        ) {
            val foldersPane: @Composable RowScope.() -> Unit = {
                Column(
                    modifier = Modifier
                        .weight(0.35f)
                        .fillMaxHeight()
                ) {
                    Text(
                        text = "[ + ДОБАВИТЬ ]",
                        color = TuiColors.Accent,
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(6.dp)
                            .border(1.dp, TuiColors.Accent)
                            .clickable { showFolderPicker = true }
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                    )

                    LazyColumn(
                        state = foldersListState,
                        userScrollEnabled = false,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .tuiVerticalCategorySwipe(
                                itemCount = folders.size,
                                currentIndex = selectedFolderIdx,
                                invertSwipe = invertCategorySwipe,
                                multiSwipe = multiCategorySwipe,
                                stepDp = categorySwipeStepDp,
                                onSelectIndex = { nextIdx ->
                                    selectedFolderIdx = nextIdx
                                    scope.launch { foldersListState.animateScrollToItem(nextIdx) }
                                }
                            )
                            .padding(vertical = 4.dp)
                    ) {
                        itemsIndexed(folders, key = { _, item -> item.id }) { idx, folder ->
                            val isSel = idx == selectedFolderIdx
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isSel) TuiColors.Surface else Color.Transparent)
                                    .combinedClickable(
                                        onClick = { selectedFolderIdx = idx },
                                        onLongClick = { actionMenuFolder = folder }
                                    )
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isSel) "> " else "  ",
                                    color = TuiColors.TextAccent
                                )
                                Text(
                                    text = folder.title,
                                    color = if (isSel) TuiColors.TextAccent else TuiColors.TextMuted,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (folder.id == startupFolderId) {
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "⌂",
                                        color = TuiColors.Accent,
                                        fontSize = 11.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }

            val playerPane: @Composable RowScope.() -> Unit = {
                Column(
                    modifier = Modifier
                        .weight(0.65f)
                        .fillMaxHeight()
                        .padding(6.dp)
                ) {
                    val activeTrack = mediaController.currentTrack
                    // Media files list / grid
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .tuiSelectionGestures(
                                state = selection,
                                itemCount = filteredTracks.size,
                                viewMode = filesViewMode,
                                columns = columns,
                                listState = tracksListState,
                                gridState = tracksGridState,
                                onActivateSelected = { idx ->
                                    filteredTracks.getOrNull(idx)?.let { tr ->
                                        mediaController.playTrack(tr, filteredTracks)
                                    }
                                }
                            )
                    ) {
                        if (!hasPermission && activeFolder.id == "all") {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "Нужен доступ к медиафайлам",
                                    color = TuiColors.TextPrimary,
                                    fontSize = 13.sp
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "[ Выдать доступ ]",
                                    color = TuiColors.Accent,
                                    modifier = Modifier
                                        .border(1.dp, TuiColors.Accent)
                                        .clickable {
                                            val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                                arrayOf(
                                                    Manifest.permission.READ_MEDIA_AUDIO,
                                                    Manifest.permission.READ_MEDIA_VIDEO
                                                )
                                            } else {
                                                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                                            }
                                            permLauncher.launch(perms)
                                        }
                                        .padding(10.dp)
                                )
                            }
                        } else if (filteredTracks.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "Нет медиафайлов",
                                    color = TuiColors.TextMuted,
                                    fontSize = 13.sp
                                )
                            }
                        } else if (filesViewMode == AppViewMode.GRID) {
                            val tileHeight = when (filesItemSize) {
                                AppItemSize.SMALL -> 74.dp
                                AppItemSize.MEDIUM -> 90.dp
                                AppItemSize.LARGE -> 108.dp
                            }
                            val textSp = when (filesItemSize) {
                                AppItemSize.SMALL -> 10.sp
                                AppItemSize.MEDIUM -> 11.sp
                                AppItemSize.LARGE -> 13.sp
                            }
                            LazyVerticalGrid(
                                state = tracksGridState,
                                userScrollEnabled = !selection.isSelectionMode,
                                columns = GridCells.Fixed(columns),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(filteredTracks, key = { _, t -> t.id }) { index, track ->
                                    val isCurrent = activeTrack?.id == track.id
                                    val isHighlighted = selection.isSelectionMode && index == selection.selectedIndex
                                    val tileClick = if (!selection.isSelectionMode) {
                                        Modifier.clickable { mediaController.playTrack(track, filteredTracks) }
                                    } else {
                                        Modifier
                                    }
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(tileHeight)
                                            .background(if (isHighlighted || isCurrent) TuiColors.Background else TuiColors.Surface)
                                            .border(
                                                width = if (isHighlighted || isCurrent) 2.dp else 1.dp,
                                                color = if (isHighlighted || isCurrent) TuiColors.Accent else TuiColors.Border
                                            )
                                            .then(tileClick)
                                            .padding(6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = if (track.isVideo) "🎬" else "🎵",
                                            fontSize = 18.sp
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = track.title,
                                            color = if (isHighlighted || isCurrent) TuiColors.TextAccent else TuiColors.TextPrimary,
                                            fontSize = textSp,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (track.durationMs > 0L) {
                                            Text(
                                                text = formatDuration(track.durationMs),
                                                color = TuiColors.TextMuted,
                                                fontSize = 9.sp
                                            )
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                state = tracksListState,
                                userScrollEnabled = !selection.isSelectionMode,
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                itemsIndexed(filteredTracks, key = { _, t -> t.id }) { index, track ->
                                    val isCurrent = activeTrack?.id == track.id
                                    val isHighlighted = selection.isSelectionMode && index == selection.selectedIndex
                                    val rowClick = if (!selection.isSelectionMode) {
                                        Modifier.clickable { mediaController.playTrack(track, filteredTracks) }
                                    } else {
                                        Modifier
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (isHighlighted || isCurrent) TuiColors.Surface else Color.Transparent)
                                            .border(
                                                width = if (isHighlighted) 2.dp else 1.dp,
                                                color = if (isHighlighted || isCurrent) TuiColors.Accent else TuiColors.Border
                                            )
                                            .then(rowClick)
                                            .padding(horizontal = 8.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (track.isVideo) "🎬 " else "🎵 ",
                                            fontSize = 14.sp
                                        )
                                        Text(
                                            text = track.title,
                                            color = if (isHighlighted || isCurrent) TuiColors.TextAccent else TuiColors.TextPrimary,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (track.durationMs > 0L) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = formatDuration(track.durationMs),
                                                color = TuiColors.TextMuted,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Bottom Search & Filters Button
                    val hasActiveFilter = searchQuery.isNotBlank() || durationMode != DurationFilterMode.NONE || searchInSystem
                    val searchLabel = if (hasActiveFilter) {
                        val parts = buildList {
                            if (searchQuery.isNotBlank()) add("\"${searchQuery.trim()}\"")
                            if (searchInSystem) add("везде")
                            if (durationMode == DurationFilterMode.LONGER_THAN) add("> ${formatDuration(filterThresholdMs)}")
                            if (durationMode == DurationFilterMode.SHORTER_THAN) add("< ${formatDuration(filterThresholdMs)}")
                        }.joinToString(", ")
                        "[ 🔍 $parts ]"
                    } else {
                        "[ 🔍 Поиск и фильтры ]"
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TuiColors.Surface)
                            .border(1.dp, if (hasActiveFilter) TuiColors.Accent else TuiColors.Border)
                            .clickable { showSearchDialog = true }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = searchLabel,
                            color = if (hasActiveFilter) TuiColors.TextAccent else TuiColors.TextPrimary,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (hasActiveFilter) {
                            Text(
                                text = " ×",
                                color = TuiColors.Accent,
                                modifier = Modifier
                                    .clickable {
                                        searchQuery = ""
                                        searchInSystem = false
                                        durationMode = DurationFilterMode.NONE
                                        filterHours = ""
                                        filterMinutes = ""
                                        filterSeconds = ""
                                    }
                                    .padding(horizontal = 4.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))

                    TuiMediaPlayerPanel(
                        mediaController = mediaController,
                        fallbackTracks = filteredTracks,
                        showOuterBorder = true
                    )

                }
            }

            if (leftHandedMode) {
                foldersPane()
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TuiColors.Border))
                playerPane()
            } else {
                playerPane()
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TuiColors.Border))
                foldersPane()
            }
        }
    }

    if (showSearchDialog) {
        var tmpQuery by remember { mutableStateOf(searchQuery) }
        var tmpInSystem by remember { mutableStateOf(searchInSystem) }
        var tmpDurMode by remember { mutableStateOf(durationMode) }
        var tmpH by remember { mutableStateOf(filterHours) }
        var tmpM by remember { mutableStateOf(filterMinutes) }
        var tmpS by remember { mutableStateOf(filterSeconds) }

        Dialog(onDismissRequest = { showSearchDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(text = "[ ПОИСК И ФИЛЬТРЫ ]", color = TuiColors.Accent)
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = tmpQuery,
                    onValueChange = { tmpQuery = it },
                    label = { Text("Название трека / файла") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text(text = "Где искать:", color = TuiColors.TextMuted, fontSize = 12.sp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { tmpInSystem = false }
                        .padding(vertical = 6.dp)
                ) {
                    Text(
                        text = if (!tmpInSystem) "(*) " else "( ) ",
                        color = TuiColors.TextAccent
                    )
                    Text(
                        text = "В папке (${activeFolder.title})",
                        color = TuiColors.TextPrimary
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { tmpInSystem = true }
                        .padding(vertical = 6.dp)
                ) {
                    Text(
                        text = if (tmpInSystem) "(*) " else "( ) ",
                        color = TuiColors.TextAccent
                    )
                    Text(
                        text = "По всей системе",
                        color = TuiColors.TextPrimary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Text(text = "Длительность:", color = TuiColors.TextMuted, fontSize = 12.sp)
                listOf(
                    DurationFilterMode.NONE to "Без фильтра",
                    DurationFilterMode.LONGER_THAN to "Длиннее чем:",
                    DurationFilterMode.SHORTER_THAN to "Короче чем:"
                ).forEach { (mode, title) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { tmpDurMode = mode }
                            .padding(vertical = 5.dp)
                    ) {
                        Text(
                            text = if (tmpDurMode == mode) "(*) " else "( ) ",
                            color = TuiColors.TextAccent
                        )
                        Text(text = title, color = TuiColors.TextPrimary)
                    }
                }

                if (tmpDurMode != DurationFilterMode.NONE) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = tmpH,
                            onValueChange = { v -> tmpH = v.filter { it.isDigit() }.take(2) },
                            label = { Text("час") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        Text(":", color = TuiColors.TextAccent)
                        OutlinedTextField(
                            value = tmpM,
                            onValueChange = { v -> tmpM = v.filter { it.isDigit() }.take(2) },
                            label = { Text("мин") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        Text(":", color = TuiColors.TextAccent)
                        OutlinedTextField(
                            value = tmpS,
                            onValueChange = { v -> tmpS = v.filter { it.isDigit() }.take(2) },
                            label = { Text("сек") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "[ СБРОС ]",
                        color = TuiColors.TextMuted,
                        modifier = Modifier
                            .clickable {
                                searchQuery = ""
                                searchInSystem = false
                                durationMode = DurationFilterMode.NONE
                                filterHours = ""
                                filterMinutes = ""
                                filterSeconds = ""
                                showSearchDialog = false
                            }
                            .padding(8.dp)
                    )
                    Row {
                        Text(
                            text = "[ ОТМЕНА ]",
                            color = TuiColors.TextMuted,
                            modifier = Modifier
                                .clickable { showSearchDialog = false }
                                .padding(8.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "[ ПРИМЕНИТЬ ]",
                            color = TuiColors.Accent,
                            modifier = Modifier
                                .clickable {
                                    searchQuery = tmpQuery
                                    searchInSystem = tmpInSystem
                                    durationMode = tmpDurMode
                                    filterHours = tmpH
                                    filterMinutes = tmpM
                                    filterSeconds = tmpS
                                    showSearchDialog = false
                                }
                                .padding(8.dp)
                        )
                    }
                }
            }
        }
    }

    actionMenuFolder?.let { folder ->
        val isStartup = folder.id == startupFolderId
        Dialog(onDismissRequest = { actionMenuFolder = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(
                    text = "[ ${folder.title} ]",
                    color = TuiColors.Accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(TuiColors.Surface)
                        .border(1.dp, if (isStartup) TuiColors.Accent else TuiColors.Border)
                        .clickable {
                            mediaRepo.saveStartupFolderId(folder.id)
                            startupFolderId = folder.id
                            actionMenuFolder = null
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isStartup) "[ ⌂ ОТКРЫВАЕТСЯ ПРИ ЗАПУСКЕ ]" else "[ ⌂ ОТКРЫВАТЬ ПРИ ЗАПУСКЕ ]",
                        color = if (isStartup) TuiColors.TextAccent else TuiColors.TextPrimary
                    )
                }

                if (folder.id != "all") {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(TuiColors.Surface)
                            .border(1.dp, TuiColors.Border)
                            .clickable {
                                actionMenuFolder = null
                                deletingFolder = folder
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = "[ × УБРАТЬ ПАПКУ ]", color = TuiColors.Accent)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "[ ОТМЕНА ]",
                        color = TuiColors.TextMuted,
                        modifier = Modifier
                            .clickable { actionMenuFolder = null }
                            .padding(8.dp)
                    )
                }
            }
        }
    }

    deletingFolder?.let { folder ->
        Dialog(onDismissRequest = { deletingFolder = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(text = "[ УДАЛЕНИЕ ПАПКИ ]", color = TuiColors.Accent)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Убрать папку «${folder.title}» из медиаплеера?",
                    color = TuiColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "[ ОТМЕНА ]",
                        color = TuiColors.TextMuted,
                        modifier = Modifier
                            .clickable { deletingFolder = null }
                            .padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "[ УБРАТЬ ]",
                        color = TuiColors.Accent,
                        modifier = Modifier
                            .clickable {
                                folders = mediaRepo.removeFolder(folder.id)
                                startupFolderId = mediaRepo.loadStartupFolderId()
                                if (selectedFolderIdx > folders.lastIndex) selectedFolderIdx = 0
                                deletingFolder = null
                            }
                            .padding(8.dp)
                    )
                }
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format("%d:%02d:%02d", h, m, s)
    } else {
        String.format("%02d:%02d", m, s)
    }
}

@Composable
fun TuiMediaPlayerPanel(
    mediaController: MediaPlaybackController,
    fallbackTracks: List<MediaTrack> = emptyList(),
    showOuterBorder: Boolean = true,
    scalable: Boolean = false,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    val activeTrack = mediaController.currentTrack
    val durMs = mediaController.durationMs.coerceAtLeast(1L)
    val posMs = mediaController.positionMs.coerceIn(0L, durMs)
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }
    val sliderVal = if (isScrubbing) scrubFraction else (posMs.toFloat() / durMs.toFloat())

    LaunchedEffect(mediaController.isPlaying) {
        while (mediaController.isPlaying) {
            mediaController.syncProgress()
            delay(250L)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .then(if (showOuterBorder) Modifier.border(1.dp, TuiColors.Border) else Modifier)
            .padding(if (scalable) 4.dp else 8.dp)
    ) {
        val compactH = scalable && maxHeight < 130.dp
        val ultraCompactH = scalable && maxHeight < 92.dp
        val narrowW = maxWidth < 260.dp
        val veryNarrowW = maxWidth < 200.dp
        val showSeekButtons = !veryNarrowW
        val showRepeatRow = !scalable || maxHeight >= 150.dp

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = if (scalable) Arrangement.SpaceBetween else Arrangement.Top
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Surface)
                    .border(1.dp, TuiColors.Border)
                    .padding(
                        horizontal = if (veryNarrowW) 6.dp else 10.dp,
                        vertical = if (ultraCompactH) 3.dp else if (compactH) 5.dp else 10.dp
                    ),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = activeTrack?.title ?: "Выберите медиафайл",
                    color = if (activeTrack != null) TuiColors.TextAccent else TuiColors.TextMuted,
                    fontSize = if (ultraCompactH) 11.sp else if (compactH) 12.sp else 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                if (activeTrack != null && !ultraCompactH) {
                    Spacer(modifier = Modifier.height(if (compactH) 2.dp else 4.dp))
                    val sub = buildString {
                        if (!veryNarrowW && activeTrack.artist.isNotBlank()) {
                            append(activeTrack.artist)
                            append(" • ")
                        }
                        append(formatDuration(posMs))
                        append(" / ")
                        append(formatDuration(durMs))
                    }
                    Text(
                        text = sub,
                        color = TuiColors.TextMuted,
                        fontSize = if (compactH) 10.sp else 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Slider(
                value = sliderVal.coerceIn(0f, 1f),
                onValueChange = {
                    isScrubbing = true
                    scrubFraction = it
                },
                onValueChangeFinished = {
                    mediaController.seekTo((scrubFraction * durMs).toLong())
                    isScrubbing = false
                },
                colors = SliderDefaults.colors(
                    thumbColor = TuiColors.Accent,
                    activeTrackColor = TuiColors.Accent,
                    inactiveTrackColor = TuiColors.Border
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (ultraCompactH) 22.dp else if (compactH) 26.dp else 32.dp)
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val navFont = if (ultraCompactH || veryNarrowW) 12.sp else if (narrowW) 13.sp else 16.sp
                val seekFont = if (ultraCompactH || veryNarrowW) 11.sp else if (compactH || narrowW) 12.sp else 15.sp
                val navPadH = if (veryNarrowW) 4.dp else if (narrowW) 5.dp else 8.dp
                val seekPadH = if (narrowW) 4.dp else 8.dp
                val navPadV = if (ultraCompactH) 3.dp else if (compactH || narrowW) 4.dp else 6.dp

                Text(
                    text = "×",
                    color = if (activeTrack != null) TuiColors.Accent else TuiColors.TextMuted,
                    fontSize = navFont,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .border(1.dp, if (activeTrack != null) TuiColors.Accent else TuiColors.Border)
                        .clickable(enabled = activeTrack != null) { mediaController.closeAndUnload() }
                        .padding(horizontal = navPadH, vertical = navPadV)
                )

                Text(
                    text = "|◀",
                    color = TuiColors.TextPrimary,
                    fontSize = navFont,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .border(1.dp, TuiColors.Border)
                        .clickable { mediaController.playPrevious() }
                        .padding(horizontal = navPadH, vertical = navPadV)
                )

                if (showSeekButtons) {
                    Text(
                        text = "◀◀",
                        color = TuiColors.TextPrimary,
                        fontSize = seekFont,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        var held = false
                                        val job = scope.launch {
                                            delay(260L)
                                            held = true
                                            while (true) {
                                                mediaController.seekBy(-5000L)
                                                delay(180L)
                                            }
                                        }
                                        val released = tryAwaitRelease()
                                        job.cancel()
                                        if (released && !held) {
                                            mediaController.seekBy(-5000L)
                                        }
                                    }
                                )
                            }
                            .padding(horizontal = seekPadH, vertical = navPadV)
                    )
                }

                val playCircleSize = if (ultraCompactH || veryNarrowW) 28.dp else if (compactH || narrowW) 34.dp else 44.dp
                Box(
                    modifier = Modifier
                        .size(playCircleSize)
                        .clip(CircleShape)
                        .background(TuiColors.Surface)
                        .border(1.dp, TuiColors.Accent, CircleShape)
                        .clickable { mediaController.togglePlayPause(fallbackTracks) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (mediaController.isPlaying) "⏸" else "▶",
                        color = TuiColors.Accent,
                        fontSize = if (ultraCompactH || veryNarrowW) 12.sp else if (narrowW) 14.sp else 16.sp,
                        maxLines = 1,
                        softWrap = false
                    )
                }

                if (showSeekButtons) {
                    Text(
                        text = "▶▶",
                        color = TuiColors.TextPrimary,
                        fontSize = seekFont,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        var held = false
                                        val job = scope.launch {
                                            delay(260L)
                                            held = true
                                            while (true) {
                                                mediaController.seekBy(5000L)
                                                delay(180L)
                                            }
                                        }
                                        val released = tryAwaitRelease()
                                        job.cancel()
                                        if (released && !held) {
                                            mediaController.seekBy(5000L)
                                        }
                                    }
                                )
                            }
                            .padding(horizontal = seekPadH, vertical = navPadV)
                    )
                }

                Text(
                    text = "▶|",
                    color = TuiColors.TextPrimary,
                    fontSize = navFont,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .border(1.dp, TuiColors.Border)
                        .clickable { mediaController.playNext() }
                        .padding(horizontal = navPadH, vertical = navPadV)
                )
            }

            if (showRepeatRow) {
                Spacer(modifier = Modifier.height(if (compactH) 4.dp else 6.dp))
                val rep = mediaController.repeatMode
                val repActive = rep != RepeatMode.NONE
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "[ ↻ Повтор: ${rep.label} ]",
                        color = if (repActive) TuiColors.TextAccent else TuiColors.TextMuted,
                        fontSize = if (veryNarrowW) 10.sp else 11.sp,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .border(1.dp, if (repActive) TuiColors.Accent else TuiColors.Border)
                            .clickable { mediaController.cycleRepeatMode() }
                            .padding(horizontal = if (veryNarrowW) 6.dp else 10.dp, vertical = 4.dp)
                    )
                }
            }
        }
    }
}