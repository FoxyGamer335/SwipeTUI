package com.example.tuilauncher.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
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
import com.example.tuilauncher.ui.theme.TuiColors
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs

private data class ParentDirEntry(
    val id: String,
    val label: String,
    val isActive: Boolean,
    val safUriToRemove: String? = null,
    val onSelect: () -> Unit
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FileManagerScreen(
    fileRepo: FileRepository,
    filesViewMode: AppViewMode,
    itemSize: AppItemSize,
    leftHandedMode: Boolean,
    invertCategorySwipe: Boolean,
    multiCategorySwipe: Boolean,
    categorySwipeStepDp: Float,
    safRoots: List<SafRoot>,
    onPickSafFolder: () -> Unit,
    onRemoveSafRoot: (String) -> Unit,
    pickerModeTitle: String? = null,
    onPickFolderConfirm: ((FileLocation) -> Unit)? = null,
    onPickFolderCancel: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var refreshTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshTick += 1
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val localRoot = remember { fileRepo.localRootPath() }
    var location by remember { mutableStateOf<FileLocation>(FileLocation.Local(localRoot)) }
    var navDirection by remember { mutableIntStateOf(1) }

    var multiSelectedNodes by remember { mutableStateOf<Map<String, FileNode>>(emptyMap()) }
    var showMultiMenu by remember { mutableStateOf(false) }
    var deletingMultiNodes by remember { mutableStateOf<List<FileNode>>(emptyList()) }
    var movingMultiNodes by remember { mutableStateOf<List<FileNode>>(emptyList()) }
    var confirmingSafRemove by remember { mutableStateOf<Pair<String, String>?>(null) }

    val nodeKey: (FileNode) -> String = { node ->
        node.localPath ?: node.safDocId ?: node.name
    }

    val navigateTo: (FileLocation, Int) -> Unit = { target, dir ->
        navDirection = dir
        location = target
        multiSelectedNodes = emptyMap()
    }

    var menuNode by remember { mutableStateOf<FileNode?>(null) }
    var renamingNode by remember { mutableStateOf<FileNode?>(null) }
    var deletingNode by remember { mutableStateOf<FileNode?>(null) }
    var movingNode by remember { mutableStateOf<FileNode?>(null) }
    var showHidden by remember { mutableStateOf(fileRepo.loadShowHidden()) }
    var showEmptyMenu by remember { mutableStateOf(false) }
    var creatingIsDir by remember { mutableStateOf<Boolean?>(null) }



    val hasAllFiles = remember(location, refreshTick) { fileRepo.hasAllFilesAccess() }
    var wasAllFiles by remember { mutableStateOf(hasAllFiles) }
    LaunchedEffect(hasAllFiles) {
        if (!wasAllFiles && hasAllFiles) {
            val restartIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
            }
            if (restartIntent != null) {
                context.startActivity(restartIntent)
                android.os.Process.killProcess(android.os.Process.myPid())
            }
        }
        wasAllFiles = hasAllFiles
    }
    var permissionDismissed by remember { mutableStateOf(false) }
    val legacyPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick += 1
    }
    val mediaPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionDismissed = true
        refreshTick += 1
    }
    val requestAllFilesAccess: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val pkgIntent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val fallbackIntent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(pkgIntent) }
                .onFailure { runCatching { context.startActivity(fallbackIntent) } }
        } else {
            legacyPermLauncher.launch(
                arrayOf(
                    Manifest.permission.READ_EXTERNAL_STORAGE,
                    Manifest.permission.WRITE_EXTERNAL_STORAGE
                )
            )
        }
    }

    val scope = rememberCoroutineScope()
    val leftListState = rememberLazyListState()
    val filesListState = rememberLazyListState()
    val filesGridState = rememberLazyGridState()

    val columns = when (itemSize) {
        AppItemSize.SMALL -> 4
        AppItemSize.MEDIUM -> 3
        AppItemSize.LARGE -> 2
    }

    val parentEntries: List<ParentDirEntry> = remember(location, safRoots, refreshTick, showHidden) {
        when (val loc = location) {
            is FileLocation.Local -> {
                if (loc.path == localRoot) {
                    buildList {
                        add(
                            ParentDirEntry(
                                id = "local_root",
                                label = "📱 Память",
                                isActive = true,
                                onSelect = { navigateTo(FileLocation.Local(localRoot), 0) }
                            )
                        )
                        safRoots.forEach { root ->
                            add(
                                ParentDirEntry(
                                    id = root.uriString,
                                    label = "📦 ${root.title}",
                                    isActive = false,
                                    safUriToRemove = root.uriString,
                                    onSelect = {
                                        val uri = Uri.parse(root.uriString)
                                        val docId = DocumentsContract.getTreeDocumentId(uri)
                                        navigateTo(FileLocation.Saf(uri, docId, root.title, listOf(docId to root.title)), 0)
                                    }
                                )
                            )
                        }
                    }
                } else {
                    val parent = File(loc.path).parent ?: localRoot
                    buildList {
                        add(
                            ParentDirEntry(
                                id = "up_$parent",
                                label = ".. (наверх)",
                                isActive = false,
                                onSelect = { navigateTo(FileLocation.Local(parent), -1) }
                            )
                        )
                        fileRepo.listLocalChildren(parent, onlyDirs = true, showHidden = showHidden).forEach { dirNode ->
                            val p = dirNode.localPath ?: return@forEach
                            add(
                                ParentDirEntry(
                                    id = p,
                                    label = "📁 ${dirNode.name}",
                                    isActive = p == loc.path,
                                    onSelect = { navigateTo(FileLocation.Local(p), 0) }
                                )
                            )
                        }
                    }
                }
            }

            is FileLocation.Saf -> {
                if (loc.stack.size <= 1) {
                    buildList {
                        add(
                            ParentDirEntry(
                                id = "local_root",
                                label = "📱 Память",
                                isActive = false,
                                onSelect = { navigateTo(FileLocation.Local(localRoot), 0) }
                            )
                        )
                        safRoots.forEach { root ->
                            val isAct = root.uriString == loc.treeUri.toString()
                            add(
                                ParentDirEntry(
                                    id = root.uriString,
                                    label = "📦 ${root.title}",
                                    isActive = isAct,
                                    safUriToRemove = root.uriString,
                                    onSelect = {
                                        val uri = Uri.parse(root.uriString)
                                        val docId = DocumentsContract.getTreeDocumentId(uri)
                                        navigateTo(FileLocation.Saf(uri, docId, root.title, listOf(docId to root.title)), 0)
                                    }
                                )
                            )
                        }
                    }
                } else {
                    val parentStack = loc.stack.dropLast(1)
                    val parentDocId = parentStack.last().first
                    buildList {
                        add(
                            ParentDirEntry(
                                id = "up_$parentDocId",
                                label = ".. (наверх)",
                                isActive = false,
                                onSelect = {
                                    navigateTo(
                                        loc.copy(
                                            docId = parentDocId,
                                            title = parentStack.last().second,
                                            stack = parentStack
                                        ),
                                        -1
                                    )
                                }
                            )
                        )
                        fileRepo.listSafChildren(loc.treeUri, parentDocId, onlyDirs = true, showHidden = showHidden).forEach { dirNode ->
                            val dId = dirNode.safDocId ?: return@forEach
                            add(
                                ParentDirEntry(
                                    id = dId,
                                    label = "📁 ${dirNode.name}",
                                    isActive = dId == loc.docId,
                                    onSelect = {
                                        navigateTo(
                                            loc.copy(
                                                docId = dId,
                                                title = dirNode.name,
                                                stack = parentStack + (dId to dirNode.name)
                                            ),
                                            0
                                        )
                                    }
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    val currentItems: List<FileNode> = remember(location, refreshTick, showHidden) {
        when (val loc = location) {
            is FileLocation.Local -> fileRepo.listLocalChildren(loc.path, onlyDirs = false, showHidden = showHidden)
            is FileLocation.Saf -> fileRepo.listSafChildren(loc.treeUri, loc.docId, onlyDirs = false, showHidden = showHidden)
        }
    }

    val selection = rememberTuiSelectionState(
        itemCount = currentItems.size,
        viewMode = filesViewMode,
        listState = filesListState,
        gridState = filesGridState,
        resetKey = location
    )

    val canGoBack = when (val loc = location) {
        is FileLocation.Local -> loc.path != localRoot
        is FileLocation.Saf -> loc.stack.size > 1
    }

    val goBack: () -> Unit = {
        when (val loc = location) {
            is FileLocation.Local -> {
                if (loc.path != localRoot) {
                    val parent = File(loc.path).parent
                    if (parent != null) navigateTo(FileLocation.Local(parent), -1)
                }
            }
            is FileLocation.Saf -> {
                if (loc.stack.size > 1) {
                    val parentStack = loc.stack.dropLast(1)
                    navigateTo(
                        loc.copy(
                            docId = parentStack.last().first,
                            title = parentStack.last().second,
                            stack = parentStack
                        ),
                        -1
                    )
                }
            }
        }
    }

    BackHandler(
        enabled = selection.isSelectionMode ||
            multiSelectedNodes.isNotEmpty() ||
            movingMultiNodes.isNotEmpty() ||
            movingNode != null ||
            canGoBack
    ) {
        when {
            selection.isSelectionMode -> selection.exit()
            multiSelectedNodes.isNotEmpty() -> multiSelectedNodes = emptyMap()
            movingMultiNodes.isNotEmpty() -> movingMultiNodes = emptyList()
            movingNode != null -> movingNode = null
            else -> goBack()
        }
    }

    val currentName = when (val loc = location) {
        is FileLocation.Local -> if (loc.path == localRoot) "Память" else File(loc.path).name
        is FileLocation.Saf -> loc.title
    }

    val openNode: (FileNode) -> Unit = { node ->
        if (node.isDirectory) {
            when (val loc = location) {
                is FileLocation.Local -> node.localPath?.let { navigateTo(FileLocation.Local(it), 1) }
                is FileLocation.Saf -> node.safDocId?.let { dId ->
                    navigateTo(
                        loc.copy(
                            docId = dId,
                            title = node.name,
                            stack = loc.stack + (dId to node.name)
                        ),
                        1
                    )
                }
            }
        } else if (movingNode == null && pickerModeTitle == null) {
            if (pickerModeTitle == null) fileRepo.openFile(node)
        }
    }

    val curLocation by rememberUpdatedState(location)
    val curParentEntries by rememberUpdatedState(parentEntries)
    val curInvert by rememberUpdatedState(invertCategorySwipe)
    val curMulti by rememberUpdatedState(multiCategorySwipe)
    val curStepDp by rememberUpdatedState(categorySwipeStepDp)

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
                text = "┌─[ $currentName : ${currentItems.size} ]",
                color = TuiColors.TextAccent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (multiSelectedNodes.isNotEmpty()) {
                Text(
                    text = "[ ВЫБРАНО: ${multiSelectedNodes.size} × ]",
                    color = TuiColors.Accent,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .clickable { multiSelectedNodes = emptyMap() }
                        .padding(horizontal = 6.dp)
                )
            }
            Text(
                text = "[ + ПАПКА ПРИЛОЖ. ]",
                color = TuiColors.TextAccent,
                fontSize = 12.sp,
                modifier = Modifier
                    .clickable { onPickSafFolder() }
                    .padding(horizontal = 4.dp)
            )
        }

        if (!hasAllFiles && location is FileLocation.Local) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "[ Выдать доступ ко всем файлам ]",
                color = TuiColors.Accent,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, TuiColors.Accent)
                    .clickable { requestAllFilesAccess() }
                    .padding(8.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxSize()
                .border(1.dp, TuiColors.Border)
        ) {
            val parentsPane: @Composable RowScope.() -> Unit = {
                val parentLevelKey = when (val loc = location) {
                is FileLocation.Local -> if (loc.path == localRoot) "root" else (File(loc.path).parent ?: localRoot)
                is FileLocation.Saf -> if (loc.stack.size <= 1) "root" else loc.stack.dropLast(1).last().first
            }
                AnimatedContent(
                    targetState = parentLevelKey,
                    transitionSpec = {
                        when {
                            navDirection > 0 -> {
                                (slideInHorizontally { -it } + fadeIn()) togetherWith
                                    (slideOutHorizontally { it } + fadeOut())
                            }
                            navDirection < 0 -> {
                                (slideInHorizontally { it } + fadeIn()) togetherWith
                                    (slideOutHorizontally { -it } + fadeOut())
                            }
                            else -> fadeIn() togetherWith fadeOut()
                        }
                    },
                    modifier = Modifier
                        .weight(0.35f)
                        .fillMaxHeight(),
                    label = "parents_slide"
                ) { _ ->
                LazyColumn(
                    state = leftListState,
                    userScrollEnabled = false,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            var horizSum = 0f
                            var triggered = false
                            detectHorizontalDragGestures(
                                onDragStart = {
                                    horizSum = 0f
                                    triggered = false
                                },
                                onHorizontalDrag = { _, dragAmount ->
                                    if (triggered) return@detectHorizontalDragGestures
                                    horizSum += dragAmount
                                    if (horizSum < -45f) {
                                        goBack()
                                        triggered = true
                                    }
                                }
                            )
                        }
                        .pointerInput(Unit) {
                            var dragSum = 0f
                            var stepped = false
                            detectVerticalDragGestures(
                                onDragStart = {
                                    dragSum = 0f
                                    stepped = false
                                },
                                onVerticalDrag = { _, dragAmount ->
                                    if (!curMulti && stepped) return@detectVerticalDragGestures
                                    val thresholdPx = curStepDp.dp.toPx()
                                    dragSum += dragAmount
                                    val list = curParentEntries.filterNot { it.id.startsWith("up_") }
                                    val idx = list.indexOfFirst { it.isActive }.coerceAtLeast(0)
                                    if (list.isNotEmpty()) {
                                        val goDown = if (curInvert) dragSum < -thresholdPx else dragSum > thresholdPx
                                        val goUp = if (curInvert) dragSum > thresholdPx else dragSum < -thresholdPx
                                        if (goDown) {
                                            val nextIdx = if (idx < list.lastIndex) idx + 1 else 0
                                            list[nextIdx].onSelect()
                                            dragSum = 0f
                                            stepped = true
                                            scope.launch { leftListState.animateScrollToItem(nextIdx) }
                                        } else if (goUp) {
                                            val prevIdx = if (idx > 0) idx - 1 else list.lastIndex
                                            list[prevIdx].onSelect()
                                            dragSum = 0f
                                            stepped = true
                                            scope.launch { leftListState.animateScrollToItem(prevIdx) }
                                        }
                                    }
                                }
                            )
                        }
                        .padding(vertical = 6.dp)
                ) {
                    itemsIndexed(parentEntries, key = { _, item -> item.id }) { _, entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (entry.isActive) TuiColors.Surface else Color.Transparent)
                                .combinedClickable(
                                    onClick = { entry.onSelect() },
                                    onLongClick = {
                                        if (movingNode == null && movingMultiNodes.isEmpty() && entry.safUriToRemove != null) {
                                            confirmingSafRemove = entry.label to entry.safUriToRemove
                                        }
                                    }
                                )
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (entry.isActive) "> " else "  ",
                                color = TuiColors.TextAccent
                            )
                            Text(
                                text = entry.label,
                                color = if (entry.isActive) TuiColors.TextAccent else TuiColors.TextMuted,
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                }
            }

            val contentPane: @Composable RowScope.() -> Unit = {
                val filesGestureModifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .tuiSelectionGestures(
                        state = selection,
                        itemCount = currentItems.size,
                        viewMode = filesViewMode,
                        columns = columns,
                        listState = filesListState,
                        gridState = filesGridState,
                        onActivateSelected = { idx ->
                            currentItems.getOrNull(idx)?.let(openNode)
                        },
                        onEmptyLongPress = {
                            if (movingNode == null && pickerModeTitle == null) showEmptyMenu = true
                        }
                    )

                Column(
                    modifier = Modifier
                        .weight(0.65f)
                        .fillMaxHeight()
                ) {
                    Box(modifier = filesGestureModifier) {
                        AnimatedContent(
                            targetState = location to refreshTick,
                            transitionSpec = {
                                when {
                                    navDirection > 0 -> {
                                        (slideInHorizontally { -it } + fadeIn()) togetherWith
                                            (slideOutHorizontally { it } + fadeOut())
                                    }
                                    navDirection < 0 -> {
                                        (slideInHorizontally { it } + fadeIn()) togetherWith
                                            (slideOutHorizontally { -it } + fadeOut())
                                    }
                                    else -> fadeIn() togetherWith fadeOut()
                                }
                            },
                            label = "dir_slide"
                        ) { (animLoc, animTick) ->
                            val animItems = remember(animLoc, animTick, showHidden) {
                                when (animLoc) {
                                    is FileLocation.Local -> fileRepo.listLocalChildren(animLoc.path, onlyDirs = false, showHidden = showHidden)
                                    is FileLocation.Saf -> fileRepo.listSafChildren(animLoc.treeUri, animLoc.docId, onlyDirs = false, showHidden = showHidden)
                                }
                            }

                            if (filesViewMode == AppViewMode.LIST) {
                                LazyColumn(
                                    state = filesListState,
                                    userScrollEnabled = !selection.isSelectionMode,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(vertical = 6.dp)
                                ) {
                                    itemsIndexed(animItems) { index, node ->
                                        val key = nodeKey(node)
                                        val isMultiSelected = multiSelectedNodes.containsKey(key)
                                        val isHighlighted = (selection.isSelectionMode && index == selection.selectedIndex) || isMultiSelected
                                        val icon = fileIconFor(node)
                                        val rowMod = if (!selection.isSelectionMode) {
                                            Modifier.combinedClickable(
                                                onClick = {
                                                    if (multiSelectedNodes.isNotEmpty()) {
                                                        multiSelectedNodes = if (isMultiSelected) {
                                                            multiSelectedNodes - key
                                                        } else {
                                                            multiSelectedNodes + (key to node)
                                                        }
                                                    } else {
                                                        openNode(node)
                                                    }
                                                },
                                                onLongClick = {
                                                    if (movingNode == null && movingMultiNodes.isEmpty() && pickerModeTitle == null) {
                                                        if (multiSelectedNodes.isNotEmpty()) {
                                                            if (!isMultiSelected) {
                                                                multiSelectedNodes = multiSelectedNodes + (key to node)
                                                            }
                                                            showMultiMenu = true
                                                        } else {
                                                            menuNode = node
                                                        }
                                                    }
                                                }
                                            )
                                        } else {
                                            Modifier
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .background(if (isHighlighted) TuiColors.Surface else Color.Transparent)
                                                .then(
                                                    if (isHighlighted) Modifier.border(1.dp, TuiColors.Accent)
                                                    else Modifier
                                                )
                                                .then(rowMod)
                                                .padding(horizontal = 10.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(text = "$icon ", color = TuiColors.TextAccent)
                                            Text(
                                                text = node.name,
                                                color = if (isHighlighted || node.isDirectory) TuiColors.TextAccent else TuiColors.TextPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            } else {
                                val tileHeight = when (itemSize) {
                                    AppItemSize.SMALL -> 76.dp
                                    AppItemSize.MEDIUM -> 90.dp
                                    AppItemSize.LARGE -> 108.dp
                                }
                                val iconSp = when (itemSize) {
                                    AppItemSize.SMALL -> 20.sp
                                    AppItemSize.MEDIUM -> 26.sp
                                    AppItemSize.LARGE -> 32.sp
                                }
                                val textSp = when (itemSize) {
                                    AppItemSize.SMALL -> 10.sp
                                    AppItemSize.MEDIUM -> 11.sp
                                    AppItemSize.LARGE -> 13.sp
                                }

                                LazyVerticalGrid(
                                    state = filesGridState,
                                    userScrollEnabled = !selection.isSelectionMode,
                                    columns = GridCells.Fixed(columns),
                                    contentPadding = PaddingValues(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    itemsIndexed(animItems) { index, node ->
                                        val key = nodeKey(node)
                                        val isMultiSelected = multiSelectedNodes.containsKey(key)
                                        val isHighlighted = (selection.isSelectionMode && index == selection.selectedIndex) || isMultiSelected
                                        val icon = fileIconFor(node)
                                        val tileMod = if (!selection.isSelectionMode) {
                                            Modifier.combinedClickable(
                                                onClick = {
                                                    if (multiSelectedNodes.isNotEmpty()) {
                                                        multiSelectedNodes = if (isMultiSelected) {
                                                            multiSelectedNodes - key
                                                        } else {
                                                            multiSelectedNodes + (key to node)
                                                        }
                                                    } else {
                                                        openNode(node)
                                                    }
                                                },
                                                onLongClick = {
                                                    if (movingNode == null && movingMultiNodes.isEmpty() && pickerModeTitle == null) {
                                                        if (multiSelectedNodes.isNotEmpty()) {
                                                            if (!isMultiSelected) {
                                                                multiSelectedNodes = multiSelectedNodes + (key to node)
                                                            }
                                                            showMultiMenu = true
                                                        } else {
                                                            menuNode = node
                                                        }
                                                    }
                                                }
                                            )
                                        } else {
                                            Modifier
                                        }

                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(tileHeight)
                                                .background(if (isHighlighted) TuiColors.Background else TuiColors.Surface)
                                                .border(
                                                    width = if (isHighlighted) 2.dp else 1.dp,
                                                    color = if (isHighlighted) TuiColors.Accent else TuiColors.Border
                                                )
                                                .then(tileMod)
                                                .padding(horizontal = 4.dp, vertical = 6.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Text(text = icon, fontSize = iconSp)
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                text = node.name,
                                                color = if (isHighlighted || node.isDirectory) TuiColors.TextAccent else TuiColors.TextPrimary,
                                                fontSize = textSp,
                                                lineHeight = (textSp.value + 2).sp,
                                                textAlign = TextAlign.Center,
                                                minLines = 2,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    movingNode?.let { mv ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(TuiColors.Surface)
                                .border(1.dp, TuiColors.Accent)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = "Перемещение: ${mv.name}",
                                color = TuiColors.TextAccent,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "[ ОТМЕНА ]",
                                    color = TuiColors.TextMuted,
                                    modifier = Modifier
                                        .clickable { movingNode = null }
                                        .padding(6.dp)
                                )
                                Text(
                                    text = "[ ПОДТВЕРДИТЬ ]",
                                    color = TuiColors.Accent,
                                    modifier = Modifier
                                        .clickable {
                                            if (fileRepo.moveNode(mv, curLocation)) {
                                                refreshTick += 1
                                            }
                                            movingNode = null
                                        }
                                        .padding(6.dp)
                                )
                            }
                        }
                    }

                    if (movingMultiNodes.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(TuiColors.Surface)
                                .border(1.dp, TuiColors.Accent)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = "Перемещение: ${movingMultiNodes.size} шт.",
                                color = TuiColors.TextAccent,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "[ ОТМЕНА ]",
                                    color = TuiColors.TextMuted,
                                    modifier = Modifier
                                        .clickable { movingMultiNodes = emptyList() }
                                        .padding(6.dp)
                                )
                                Text(
                                    text = "[ ПОДТВЕРДИТЬ ]",
                                    color = TuiColors.Accent,
                                    modifier = Modifier
                                        .clickable {
                                            var movedAny = false
                                            movingMultiNodes.forEach { mv ->
                                                if (fileRepo.moveNode(mv, curLocation)) {
                                                    movedAny = true
                                                }
                                            }
                                            if (movedAny) {
                                                refreshTick += 1
                                            }
                                            movingMultiNodes = emptyList()
                                        }
                                        .padding(6.dp)
                                )
                            }
                        }
                    }

                    if (pickerModeTitle != null && movingNode == null && movingMultiNodes.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(TuiColors.Surface)
                                .border(1.dp, TuiColors.Accent)
                                .padding(8.dp)
                        ) {
                            Text(
                                text = pickerModeTitle,
                                color = TuiColors.TextAccent,
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "[ ОТМЕНА ]",
                                    color = TuiColors.TextMuted,
                                    modifier = Modifier
                                        .clickable { onPickFolderCancel?.invoke() }
                                        .padding(6.dp)
                                )
                                Text(
                                    text = "[ ПОДТВЕРДИТЬ ]",
                                    color = TuiColors.Accent,
                                    modifier = Modifier
                                        .clickable { onPickFolderConfirm?.invoke(curLocation) }
                                        .padding(6.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (leftHandedMode) {
                parentsPane()
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TuiColors.Border))
                contentPane()
            } else {
                contentPane()
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TuiColors.Border))
                parentsPane()
            }
        }
    }

    menuNode?.let { node ->
        Dialog(onDismissRequest = { menuNode = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(
                    text = "[ ${node.name} ]",
                    color = TuiColors.Accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "> Открыть",
                    color = TuiColors.TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            menuNode = null
                            openNode(node)
                        }
                        .padding(vertical = 10.dp)
                )
                Text(
                    text = "> Переименовать",
                    color = TuiColors.TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            menuNode = null
                            renamingNode = node
                        }
                        .padding(vertical = 10.dp)
                )
                Text(
                    text = "> Переместить",
                    color = TuiColors.TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            menuNode = null
                            movingNode = node
                        }
                        .padding(vertical = 10.dp)
                )
                Text(
                    text = "> Выбрать",
                    color = TuiColors.TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            menuNode = null
                            multiSelectedNodes = mapOf(nodeKey(node) to node)
                        }
                        .padding(vertical = 10.dp)
                )
                Text(
                    text = "> Удалить",
                    color = TuiColors.TextMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            menuNode = null
                            deletingNode = node
                        }
                        .padding(vertical = 10.dp)
                )
            }
        }
    }

    if (showMultiMenu && multiSelectedNodes.isNotEmpty()) {
        Dialog(onDismissRequest = { showMultiMenu = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(
                    text = "[ ВЫБРАНО: ${multiSelectedNodes.size} ]",
                    color = TuiColors.Accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "> Переместить (${multiSelectedNodes.size})",
                    color = TuiColors.TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showMultiMenu = false
                            movingMultiNodes = multiSelectedNodes.values.toList()
                            multiSelectedNodes = emptyMap()
                        }
                        .padding(vertical = 10.dp)
                )
                Text(
                    text = "> Удалить (${multiSelectedNodes.size})",
                    color = TuiColors.TextMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showMultiMenu = false
                            deletingMultiNodes = multiSelectedNodes.values.toList()
                        }
                        .padding(vertical = 10.dp)
                )
                Text(
                    text = "> Снять выделение",
                    color = TuiColors.TextMuted,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showMultiMenu = false
                            multiSelectedNodes = emptyMap()
                        }
                        .padding(vertical = 10.dp)
                )
            }
        }
    }

    if (deletingMultiNodes.isNotEmpty()) {
        Dialog(onDismissRequest = { deletingMultiNodes = emptyList() }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(text = "[ УДАЛЕНИЕ ]", color = TuiColors.Accent)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Удалить выбранные (${deletingMultiNodes.size})?",
                    color = TuiColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "[ ОТМЕНА ]",
                        color = TuiColors.TextMuted,
                        modifier = Modifier
                            .clickable { deletingMultiNodes = emptyList() }
                            .padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "[ УДАЛИТЬ ]",
                        color = TuiColors.Accent,
                        modifier = Modifier
                            .clickable {
                                var deletedAny = false
                                deletingMultiNodes.forEach { node ->
                                    if (fileRepo.deleteNode(node)) {
                                        deletedAny = true
                                    }
                                }
                                if (deletedAny) {
                                    refreshTick += 1
                                }
                                deletingMultiNodes = emptyList()
                                multiSelectedNodes = emptyMap()
                            }
                            .padding(8.dp)
                    )
                }
            }
        }
    }

    confirmingSafRemove?.let { (label, uri) ->
        Dialog(onDismissRequest = { confirmingSafRemove = null }) {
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
                    text = "Убрать папку «$label» из панели?",
                    color = TuiColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "[ ОТМЕНА ]",
                        color = TuiColors.TextMuted,
                        modifier = Modifier
                            .clickable { confirmingSafRemove = null }
                            .padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "[ УБРАТЬ ]",
                        color = TuiColors.Accent,
                        modifier = Modifier
                            .clickable {
                                onRemoveSafRoot(uri)
                                confirmingSafRemove = null
                            }
                            .padding(8.dp)
                    )
                }
            }
        }
    }

    renamingNode?.let { node ->
        var nameInput by remember(node) { mutableStateOf(node.name) }
        Dialog(onDismissRequest = { renamingNode = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(text = "[ ПЕРЕИМЕНОВАТЬ ]", color = TuiColors.Accent)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "[ ОТМЕНА ]",
                        color = TuiColors.TextMuted,
                        modifier = Modifier
                            .clickable { renamingNode = null }
                            .padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "[ ОК ]",
                        color = TuiColors.Accent,
                        modifier = Modifier
                            .clickable {
                                if (fileRepo.renameNode(node, nameInput)) {
                                    refreshTick += 1
                                }
                                renamingNode = null
                            }
                            .padding(8.dp)
                    )
                }
            }
        }
    }

    deletingNode?.let { node ->
        Dialog(onDismissRequest = { deletingNode = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(text = "[ УДАЛЕНИЕ ]", color = TuiColors.Accent)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Удалить «${node.name}»?",
                    color = TuiColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "[ ОТМЕНА ]",
                        color = TuiColors.TextMuted,
                        modifier = Modifier
                            .clickable { deletingNode = null }
                            .padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "[ УДАЛИТЬ ]",
                        color = TuiColors.Accent,
                        modifier = Modifier
                            .clickable {
                                if (fileRepo.deleteNode(node)) {
                                    refreshTick += 1
                                }
                                deletingNode = null
                            }
                            .padding(8.dp)
                    )
                }
            }
        }
    }

    if (!hasAllFiles && !permissionDismissed) {
        Dialog(onDismissRequest = { permissionDismissed = true }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(text = "[ ДОСТУП К ФАЙЛАМ ]", color = TuiColors.Accent)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Нужен доступ ко всем файлам, чтобы отображать и редактировать содержимое памяти устройства.",
                    color = TuiColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Text(
                        text = "[ ТОЛЬКО МЕДИА (без ограничений) ]",
                        color = TuiColors.TextAccent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, TuiColors.Border)
                            .clickable {
                                mediaPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.READ_MEDIA_IMAGES,
                                        Manifest.permission.READ_MEDIA_VIDEO,
                                        Manifest.permission.READ_MEDIA_AUDIO
                                    )
                                )
                            }
                            .padding(8.dp)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "[ ПОЗЖЕ ]",
                        color = TuiColors.TextMuted,
                        modifier = Modifier
                            .clickable { permissionDismissed = true }
                            .padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "[ ВСЕ ФАЙЛЫ ]",
                        color = TuiColors.Accent,
                        modifier = Modifier
                            .clickable { requestAllFilesAccess() }
                            .padding(8.dp)
                    )
                }
            }
        }
    }
    if (showEmptyMenu) {
        Dialog(onDismissRequest = { showEmptyMenu = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(text = "[ ПАПКА: $currentName ]", color = TuiColors.Accent)
                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "> Создать файл",
                    color = TuiColors.TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showEmptyMenu = false
                            creatingIsDir = false
                        }
                        .padding(vertical = 10.dp)
                )
                Text(
                    text = "> Создать папку",
                    color = TuiColors.TextPrimary,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showEmptyMenu = false
                            creatingIsDir = true
                        }
                        .padding(vertical = 10.dp)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showHidden = !showHidden
                            fileRepo.saveShowHidden(showHidden)
                            refreshTick += 1
                            showEmptyMenu = false
                        }
                        .padding(vertical = 10.dp)
                ) {
                    Text(
                        text = if (showHidden) "[x] " else "[ ] ",
                        color = TuiColors.Accent
                    )
                    Text(
                        text = "Скрытые файлы (.*)",
                        color = TuiColors.TextPrimary
                    )
                }
            }
        }
    }

    creatingIsDir?.let { isDir ->
        var newName by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { creatingIsDir = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(
                    text = if (isDir) "[ НОВАЯ ПАПКА ]" else "[ НОВЫЙ ФАЙЛ ]",
                    color = TuiColors.Accent
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text("Имя") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "[ ОТМЕНА ]",
                        color = TuiColors.TextMuted,
                        modifier = Modifier
                            .clickable { creatingIsDir = null }
                            .padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "[ СОЗДАТЬ ]",
                        color = TuiColors.Accent,
                        modifier = Modifier
                            .clickable {
                                if (fileRepo.createNode(location, newName, isDir)) {
                                    refreshTick += 1
                                }
                                creatingIsDir = null
                            }
                            .padding(8.dp)
                    )
                }
            }
        }
    }
}

private fun fileIconFor(node: FileNode): String {
    if (node.isDirectory) return "📁"
    return when (node.name.substringAfterLast(".", "").lowercase()) {
        "png", "jpg", "jpeg", "webp", "gif", "bmp", "svg", "heic", "avif" -> "🖼"
        "mp4", "mkv", "avi", "mov", "webm", "3gp", "flv", "m4v" -> "🎬"
        "mp3", "wav", "ogg", "flac", "m4a", "aac", "opus", "wma" -> "🎵"
        "zip", "rar", "7z", "tar", "gz", "xz", "bz2", "zst" -> "🗜"
        "apk", "xapk", "apkm", "aab" -> "📦"
        "pdf", "doc", "docx", "odt", "rtf", "xls", "xlsx", "csv", "ppt", "pptx", "epub", "fb2" -> "📑"
        "txt", "md", "log", "json", "xml", "yaml", "yml", "toml", "ini", "conf",
        "sh", "fish", "bash", "py", "kt", "kts", "java", "rs", "c", "cpp", "h", "js", "ts", "html", "css" -> "📝"
        else -> "📄"
    }
}

@Composable
fun TuiFolderPicker(
    title: String,
    fileRepo: FileRepository,
    filesViewMode: AppViewMode,
    itemSize: AppItemSize,
    leftHandedMode: Boolean,
    invertCategorySwipe: Boolean,
    multiCategorySwipe: Boolean,
    categorySwipeStepDp: Float,
    safRoots: List<SafRoot>,
    onPickSafFolder: () -> Unit,
    onRemoveSafRoot: (String) -> Unit,
    onConfirm: (FileLocation) -> Unit,
    onCancel: () -> Unit
) {
    BackHandler(enabled = true) { onCancel() }
    FileManagerScreen(
        fileRepo = fileRepo,
        filesViewMode = filesViewMode,
        itemSize = itemSize,
        leftHandedMode = leftHandedMode,
        invertCategorySwipe = invertCategorySwipe,
        multiCategorySwipe = multiCategorySwipe,
        categorySwipeStepDp = categorySwipeStepDp,
        safRoots = safRoots,
        onPickSafFolder = onPickSafFolder,
        onRemoveSafRoot = onRemoveSafRoot,
        pickerModeTitle = title,
        onPickFolderConfirm = onConfirm,
        onPickFolderCancel = onCancel
    )
}