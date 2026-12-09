package com.example.tuilauncher.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.tuilauncher.data.*
import com.example.tuilauncher.ui.theme.TuiColors
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppsSplitScreen(
    apps: List<AppInfo>,
    categories: List<AppCategory>,
    startupCategoryId: String,
    appCategoriesMap: Map<String, Set<String>>,
    autoSortEnabled: Boolean,
    viewMode: AppViewMode,
    itemSize: AppItemSize,
    leftHandedMode: Boolean,
    invertCategorySwipe: Boolean,
    multiCategorySwipe: Boolean,
    categorySwipeStepDp: Float,
    onAppClick: (AppInfo) -> Unit,
                    onUpdateAppCategories: (packageName: String, Set<String>?) -> Unit,
                    onSaveCategories: (List<AppCategory>, String) -> Unit
) {
    var selectedCategoryId by remember { mutableStateOf(startupCategoryId) }
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var actionMenuApp by remember { mutableStateOf<AppInfo?>(null) }
    var uninstallConfirmApp by remember { mutableStateOf<AppInfo?>(null) }
    var editingApp by remember { mutableStateOf<AppInfo?>(null) }
    var showCategoryManager by remember { mutableStateOf(false) }

    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIndex by remember { mutableIntStateOf(0) }

    if (categories.none { it.id == selectedCategoryId } && categories.isNotEmpty()) {
        selectedCategoryId = categories.first().id
    }

    val filteredApps = remember(apps, selectedCategoryId, searchQuery, appCategoriesMap, autoSortEnabled) {
        val byCategory = if (selectedCategoryId == "all") {
            apps
        } else {
            apps.filter { app ->
                selectedCategoryId in CategoryStore.effectiveCategoriesFor(
                    app = app,
                    manualMap = appCategoriesMap,
                    autoSortEnabled = autoSortEnabled
                )
            }
        }
        val q = searchQuery.trim()
        if (selectedCategoryId == "all" && q.isNotEmpty()) {
            byCategory.filter {
                it.label.contains(q, ignoreCase = true) ||
                it.packageName.contains(q, ignoreCase = true)
            }
        } else {
            byCategory
        }
    }

    LaunchedEffect(selectedCategoryId, filteredApps.size) {
        if (filteredApps.isEmpty()) {
            isSelectionMode = false
            selectedIndex = 0
        } else if (selectedIndex > filteredApps.lastIndex) {
            selectedIndex = filteredApps.lastIndex
        }
    }

    BackHandler(enabled = isSelectionMode) {
        isSelectionMode = false
    }

    val catListState = rememberLazyListState()
    val appListState = rememberLazyListState()
    val appGridState = rememberLazyGridState()
    val scope = rememberCoroutineScope()

    val columns = when (itemSize) {
        AppItemSize.SMALL -> 4
        AppItemSize.MEDIUM -> 3
        AppItemSize.LARGE -> 2
    }

    LaunchedEffect(isSelectionMode, selectedIndex, viewMode) {
        if (isSelectionMode && filteredApps.isNotEmpty()) {
            val idx = selectedIndex.coerceIn(0, filteredApps.lastIndex)
            if (viewMode == AppViewMode.GRID) {
                appGridState.animateScrollToItem(idx)
            } else {
                appListState.animateScrollToItem(idx)
            }
        }
    }

    Column(
        modifier = Modifier
        .fillMaxSize()
        .padding(10.dp)
    ) {
        val activeCategory = categories.firstOrNull { it.id == selectedCategoryId }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "┌─[ ${activeCategory?.title ?: "APPS"} : ${filteredApps.size} ]",
                 color = TuiColors.TextAccent,
                 maxLines = 1,
                 overflow = TextOverflow.Ellipsis,
                 modifier = Modifier.weight(1f)
            )
            Text(
                text = "[ ✎ КАТЕГ. ]",
                 color = TuiColors.TextAccent,
                 modifier = Modifier
                 .clickable { showCategoryManager = true }
                 .padding(horizontal = 4.dp)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
            .fillMaxSize()
            .border(1.dp, TuiColors.Border)
        ) {
            val categoriesPane: @Composable RowScope.() -> Unit = {
                val curCategories by rememberUpdatedState(categories)
                val curSelectedId by rememberUpdatedState(selectedCategoryId)
                val curInvert by rememberUpdatedState(invertCategorySwipe)
                val curMulti by rememberUpdatedState(multiCategorySwipe)
                val curStepDp by rememberUpdatedState(categorySwipeStepDp)

                LazyColumn(
                    state = catListState,
                    userScrollEnabled = false,
                    modifier = Modifier
                    .weight(0.35f)
                    .fillMaxHeight()
                    .pointerInput(Unit) {
                        var catDragSum = 0f
                        var catStepped = false
                        detectVerticalDragGestures(
                            onDragStart = {
                                catDragSum = 0f
                                catStepped = false
                            },
                            onVerticalDrag = { _, dragAmount ->
                                if (!curMulti && catStepped) return@detectVerticalDragGestures
                                    val thresholdPx = curStepDp.dp.toPx()
                                    catDragSum += dragAmount
                                    val list = curCategories
                                    val idx = list.indexOfFirst { it.id == curSelectedId }
                                    if (idx >= 0 && list.isNotEmpty()) {
                                        val goDown = if (curInvert) catDragSum < -thresholdPx else catDragSum > thresholdPx
                                        val goUp = if (curInvert) catDragSum > thresholdPx else catDragSum < -thresholdPx
                                        if (goDown) {
                                            val nextIdx = if (idx < list.lastIndex) idx + 1 else 0
                                            selectedCategoryId = list[nextIdx].id
                                            catDragSum = 0f
                                            catStepped = true
                                            scope.launch { catListState.animateScrollToItem(nextIdx) }
                                        } else if (goUp) {
                                            val prevIdx = if (idx > 0) idx - 1 else list.lastIndex
                                            selectedCategoryId = list[prevIdx].id
                                            catDragSum = 0f
                                            catStepped = true
                                            scope.launch { catListState.animateScrollToItem(prevIdx) }
                                        }
                                    }
                            }
                        )
                    }
                    .padding(vertical = 6.dp)
                ) {
                    items(categories, key = { it.id }) { category ->
                        val isSelected = category.id == selectedCategoryId
                        Row(
                            modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isSelected) TuiColors.Surface else Color.Transparent)
                            .clickable { selectedCategoryId = category.id }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isSelected) "> " else "  ",
                                 color = TuiColors.TextAccent
                            )
                            Text(
                                text = "${category.emoji} ${category.title}",
                                 color = if (isSelected) TuiColors.TextAccent else TuiColors.TextMuted,
                                 maxLines = 1,
                                 overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            val contentPane: @Composable RowScope.() -> Unit = {
                val appsGestureModifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(isSelectionMode, viewMode, filteredApps) {
                    if (!isSelectionMode) {
                        var horizSum = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { horizSum = 0f },
                            onHorizontalDrag = { _, dragAmount ->
                                horizSum += dragAmount
                                if (abs(horizSum) > 45f && filteredApps.isNotEmpty()) {
                                    selectedIndex = if (viewMode == AppViewMode.GRID) {
                                        val base = appGridState.firstVisibleItemIndex
                                        val offset = appGridState.firstVisibleItemScrollOffset
                                        val idx = if (offset > 20) base + columns else base
                                        idx.coerceIn(0, filteredApps.lastIndex)
                                    } else {
                                        val base = appListState.firstVisibleItemIndex
                                        val offset = appListState.firstVisibleItemScrollOffset
                                        val idx = if (offset > 20) base + 1 else base
                                        idx.coerceIn(0, filteredApps.lastIndex)
                                    }
                                    isSelectionMode = true
                                }
                            }
                        )
                    }
                }
                .pointerInput(isSelectionMode, viewMode, columns, filteredApps) {
                    if (isSelectionMode) {
                        detectTapGestures(
                            onTap = { isSelectionMode = false },
                            onDoubleTap = {
                                filteredApps.getOrNull(selectedIndex)?.let(onAppClick)
                            }
                        )
                    }
                }
                .pointerInput(isSelectionMode, viewMode, columns, filteredApps) {
                    if (isSelectionMode && filteredApps.isNotEmpty()) {
                        var totalDx = 0f
                        var totalDy = 0f
                        var stepped = false
                        val thresholdPx = 42f
                        detectDragGestures(
                            onDragStart = {
                                totalDx = 0f
                                totalDy = 0f
                                stepped = false
                            },
                            onDrag = { _, dragAmount ->
                                if (stepped) return@detectDragGestures
                                    totalDx += dragAmount.x
                                    totalDy += dragAmount.y
                                    val last = filteredApps.lastIndex

                                    if (viewMode == AppViewMode.GRID) {
                                        if (abs(totalDx) > thresholdPx || abs(totalDy) > thresholdPx) {
                                            if (abs(totalDx) >= abs(totalDy)) {
                                                selectedIndex = if (totalDx > 0f) {
                                                    (selectedIndex + 1).coerceAtMost(last)
                                                } else {
                                                    (selectedIndex - 1).coerceAtLeast(0)
                                                }
                                            } else {
                                                selectedIndex = if (totalDy > 0f) {
                                                    (selectedIndex + columns).coerceAtMost(last)
                                                } else {
                                                    (selectedIndex - columns).coerceAtLeast(0)
                                                }
                                            }
                                            stepped = true
                                        }
                                    } else {
                                        if (abs(totalDy) > thresholdPx) {
                                            selectedIndex = if (totalDy > 0f) {
                                                (selectedIndex + 1).coerceAtMost(last)
                                            } else {
                                                (selectedIndex - 1).coerceAtLeast(0)
                                            }
                                            stepped = true
                                        }
                                    }
                            }
                        )
                    }
                }

                Column(
                    modifier = Modifier
                    .weight(0.65f)
                    .fillMaxHeight()
                ) {
                    if (selectedCategoryId == "all") {
                        Row(
                            modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 6.dp, vertical = 6.dp)
                            .background(TuiColors.Surface)
                            .border(1.dp, TuiColors.Border)
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = "> ", color = TuiColors.TextAccent)
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "поиск...",
                                         color = TuiColors.TextMuted,
                                         fontSize = 14.sp
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = { searchQuery = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontFamily = TuiThemeState.fontFamily,
                                        fontSize = 14.sp,
                                        color = TuiColors.TextPrimary
                                    ),
                                    cursorBrush = SolidColor(TuiColors.Accent),
                                               modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                Text(
                                    text = " ×",
                                     color = TuiColors.TextAccent,
                                     modifier = Modifier.clickable { searchQuery = "" }
                                )
                            }
                        }
                    }

                    Box(modifier = appsGestureModifier) {
                        if (viewMode == AppViewMode.LIST) {
                            val iconDp = when (itemSize) {
                                AppItemSize.SMALL -> 16.dp
                                AppItemSize.MEDIUM -> 20.dp
                                AppItemSize.LARGE -> 26.dp
                            }
                            val padV = when (itemSize) {
                                AppItemSize.SMALL -> 6.dp
                                AppItemSize.MEDIUM -> 9.dp
                                AppItemSize.LARGE -> 13.dp
                            }
                            val textSp = when (itemSize) {
                                AppItemSize.SMALL -> 13.sp
                                AppItemSize.MEDIUM -> 15.sp
                                AppItemSize.LARGE -> 17.sp
                            }

                            LazyColumn(
                                state = appListState,
                                userScrollEnabled = !isSelectionMode,
                                modifier = Modifier
                                .fillMaxSize()
                                .padding(vertical = 6.dp)
                            ) {
                                itemsIndexed(
                                    items = filteredApps,
                                    key = { _, app -> app.packageName },
                                    contentType = { _, _ -> "app_row" }
                                ) { index, app ->
                                    val isHighlighted = isSelectionMode && index == selectedIndex
                                    val painter = remember(app.packageName) { app.icon?.let(::BitmapPainter) }
                                    val rowMod = if (!isSelectionMode) {
                                        Modifier.combinedClickable(
                                            onClick = { onAppClick(app) },
                                                                   onLongClick = { actionMenuApp = app }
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
                                        .padding(horizontal = 10.dp, vertical = padV),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (painter != null) {
                                            Image(
                                                painter = painter,
                                                contentDescription = null,
                                                modifier = Modifier.size(iconDp)
                                            )
                                        } else {
                                            Text(text = "▪", color = TuiColors.Accent)
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = app.label,
                                             color = if (isHighlighted) TuiColors.TextAccent else TuiColors.TextPrimary,
                                             fontSize = textSp,
                                             maxLines = 1,
                                             overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        } else {
                            val tileHeight = when (itemSize) {
                                AppItemSize.SMALL -> 78.dp
                                AppItemSize.MEDIUM -> 94.dp
                                AppItemSize.LARGE -> 114.dp
                            }
                            val iconDp = when (itemSize) {
                                AppItemSize.SMALL -> 28.dp
                                AppItemSize.MEDIUM -> 36.dp
                                AppItemSize.LARGE -> 46.dp
                            }
                            val textSp = when (itemSize) {
                                AppItemSize.SMALL -> 10.sp
                                AppItemSize.MEDIUM -> 11.sp
                                AppItemSize.LARGE -> 13.sp
                            }

                            LazyVerticalGrid(
                                state = appGridState,
                                userScrollEnabled = !isSelectionMode,
                                columns = GridCells.Fixed(columns),
                                             contentPadding = PaddingValues(6.dp),
                                             verticalArrangement = Arrangement.spacedBy(6.dp),
                                             horizontalArrangement = Arrangement.spacedBy(6.dp),
                                             modifier = Modifier.fillMaxSize()
                            ) {
                                itemsIndexed(
                                    items = filteredApps,
                                    key = { _, app -> app.packageName },
                                    contentType = { _, _ -> "app_tile" }
                                ) { index, app ->
                                    val isHighlighted = isSelectionMode && index == selectedIndex
                                    val painter = remember(app.packageName) { app.icon?.let(::BitmapPainter) }
                                    val tileMod = if (!isSelectionMode) {
                                        Modifier.combinedClickable(
                                            onClick = { onAppClick(app) },
                                                                   onLongClick = { actionMenuApp = app }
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
                                        .padding(vertical = 8.dp, horizontal = 4.dp),
                                           horizontalAlignment = Alignment.CenterHorizontally,
                                           verticalArrangement = Arrangement.Center
                                    ) {
                                        if (painter != null) {
                                            Image(
                                                painter = painter,
                                                contentDescription = null,
                                                modifier = Modifier.size(iconDp)
                                            )
                                        } else {
                                            Text(text = "▪", color = TuiColors.Accent, fontSize = 20.sp)
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = app.label,
                                             color = if (isHighlighted) TuiColors.TextAccent else TuiColors.TextPrimary,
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
            }

            if (leftHandedMode) {
                categoriesPane()
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TuiColors.Border))
                contentPane()
            } else {
                contentPane()
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TuiColors.Border))
                categoriesPane()
            }
        }
    }

    actionMenuApp?.let { app ->
        AppActionMenuDialog(
            app = app,
            onDismiss = { actionMenuApp = null },
            onMove = {
                actionMenuApp = null
                editingApp = app
            },
            onUninstall = {
                actionMenuApp = null
                uninstallConfirmApp = app
            }
        )
    }

    uninstallConfirmApp?.let { app ->
        AppUninstallConfirmDialog(
            app = app,
            onDismiss = { uninstallConfirmApp = null },
            onConfirm = {
                uninstallConfirmApp = null
                val intent = Intent(
                    Intent.ACTION_DELETE,
                    Uri.fromParts("package", app.packageName, null)
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(intent) }
            }
        )
    }

    editingApp?.let { app ->
        val currentEffective = CategoryStore.effectiveCategoriesFor(
            app = app,
            manualMap = appCategoriesMap,
            autoSortEnabled = autoSortEnabled
        )
        AppCategoryDialog(
            app = app,
            categories = categories.filter { it.id != "all" },
            currentCategoryIds = currentEffective,
            hasManualOverride = app.packageName in appCategoriesMap,
            onDismiss = { editingApp = null },
            onResetAuto = {
                onUpdateAppCategories(app.packageName, null)
                editingApp = null
            },
            onSave = { updated ->
                onUpdateAppCategories(app.packageName, updated)
                editingApp = null
            }
        )
    }

    if (showCategoryManager) {
        CategoryManagerDialog(
            categories = categories,
            startupCategoryId = startupCategoryId,
            onDismiss = { showCategoryManager = false },
            onSave = { updatedList, newStartupId ->
                onSaveCategories(updatedList, newStartupId)
                showCategoryManager = false
            }
        )
    }
}

@Composable
fun CategoryManagerDialog(
    categories: List<AppCategory>,
    startupCategoryId: String,
    onDismiss: () -> Unit,
                          onSave: (List<AppCategory>, String) -> Unit
) {
    var list by remember { mutableStateOf(categories) }
    var currentStartup by remember { mutableStateOf(startupCategoryId) }
    var editingCat by remember { mutableStateOf<AppCategory?>(null) }
    var isCreating by remember { mutableStateOf(false) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.8f)
            .background(TuiColors.Background)
            .border(1.dp, TuiColors.Accent)
            .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(text = "[ КАТЕГОРИИ ]", color = TuiColors.Accent)
                Text(
                    text = "[ + НОВАЯ ]",
                     color = TuiColors.Accent,
                     modifier = Modifier.clickable { isCreating = true }
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(text = "⌂ — открывать при старте", color = TuiColors.TextMuted, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(8.dp))

            LazyColumn(
                modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .border(1.dp, TuiColors.Border)
                .padding(6.dp)
            ) {
                itemsIndexed(list, key = { _, item -> item.id }) { index, cat ->
                    val isAll = cat.id == "all"
                    val isStartup = cat.id == currentStartup
                    Row(
                        modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "⌂ ",
                             color = if (isStartup) TuiColors.Accent else TuiColors.Border,
                             modifier = Modifier.clickable { currentStartup = cat.id }
                        )
                        Text(
                            text = "${cat.emoji} ${cat.title}",
                             color = if (isStartup) TuiColors.TextAccent else TuiColors.TextPrimary,
                             maxLines = 1,
                             overflow = TextOverflow.Ellipsis,
                             modifier = Modifier
                             .weight(1f)
                             .clickable { editingCat = cat }
                        )

                        Text(
                            text = " ↑ ",
                             color = if (index > 0) TuiColors.Accent else TuiColors.Border,
                             modifier = Modifier.clickable(enabled = index > 0) {
                                 val mutable = list.toMutableList()
                                 val tmp = mutable[index - 1]
                                 mutable[index - 1] = mutable[index]
                                 mutable[index] = tmp
                                 list = mutable
                             }
                        )
                        Text(
                            text = " ↓ ",
                             color = if (index < list.lastIndex) TuiColors.Accent else TuiColors.Border,
                             modifier = Modifier.clickable(enabled = index < list.lastIndex) {
                                 val mutable = list.toMutableList()
                                 val tmp = mutable[index + 1]
                                 mutable[index + 1] = mutable[index]
                                 mutable[index] = tmp
                                 list = mutable
                             }
                        )
                        Text(
                            text = " ✎ ",
                             color = TuiColors.Accent,
                             modifier = Modifier.clickable { editingCat = cat }
                        )
                        if (!isAll) {
                            Text(
                                text = " ×",
                                 color = TuiColors.TextMuted,
                                 modifier = Modifier.clickable {
                                     list = list.filterNot { it.id == cat.id }
                                     if (currentStartup == cat.id) currentStartup = "all"
                                 }
                            )
                        }
                    }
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
                     .clickable { onDismiss() }
                     .padding(8.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "[ СОХРАНИТЬ ]",
                     color = TuiColors.Accent,
                     modifier = Modifier
                     .clickable { onSave(list, currentStartup) }
                     .padding(8.dp)
                )
            }
        }
    }

    if (isCreating || editingCat != null) {
        val target = editingCat
        var titleInput by remember { mutableStateOf(target?.title.orEmpty()) }
        var emojiInput by remember { mutableStateOf(target?.emoji ?: "📁") }

        Dialog(onDismissRequest = {
            isCreating = false
            editingCat = null
        }) {
            Column(
                modifier = Modifier
                .fillMaxWidth()
                .background(TuiColors.Background)
                .border(1.dp, TuiColors.Accent)
                .padding(14.dp)
            ) {
                Text(
                    text = if (target == null) "[ НОВАЯ КАТЕГОРИЯ ]" else "[ ПЕРЕИМЕНОВАТЬ ]",
                     color = TuiColors.Accent
                )
                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = emojiInput,
                    onValueChange = { emojiInput = it.take(4) },
                                  label = { Text("Символ / эмодзи") },
                                  singleLine = true,
                                  modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = titleInput,
                    onValueChange = { titleInput = it.take(20) },
                                  label = { Text("Название") },
                                  singleLine = true,
                                  modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "[ ОТМЕНА ]",
                         color = TuiColors.TextMuted,
                         modifier = Modifier
                         .clickable {
                             isCreating = false
                             editingCat = null
                         }
                         .padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "[ ОК ]",
                         color = TuiColors.Accent,
                         modifier = Modifier
                         .clickable {
                             val cleanTitle = titleInput.trim()
                             val cleanEmoji = emojiInput.trim().ifEmpty { "•" }
                             if (cleanTitle.isNotEmpty()) {
                                 list = if (target == null) {
                                     list + AppCategory(
                                         id = "cat_${UUID.randomUUID().toString().take(8)}",
                                                        title = cleanTitle,
                                                        emoji = cleanEmoji
                                     )
                                 } else {
                                     list.map {
                                         if (it.id == target.id) it.copy(title = cleanTitle, emoji = cleanEmoji)
                                             else it
                                     }
                                 }
                             }
                             isCreating = false
                             editingCat = null
                         }
                         .padding(8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AppCategoryDialog(
    app: AppInfo,
    categories: List<AppCategory>,
    currentCategoryIds: Set<String>,
    hasManualOverride: Boolean,
    onDismiss: () -> Unit,
                              onResetAuto: () -> Unit,
                              onSave: (Set<String>) -> Unit
) {
    var selectedIds by remember { mutableStateOf(currentCategoryIds) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
            .fillMaxWidth()
            .background(TuiColors.Background)
            .border(1.dp, TuiColors.Accent)
            .padding(14.dp)
        ) {
            Text(
                text = "[ ${app.label} ]",
                 color = TuiColors.Accent,
                 maxLines = 1,
                 overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(10.dp))
            Text("Категории:", color = TuiColors.TextMuted)
            Spacer(modifier = Modifier.height(6.dp))

            categories.forEach { cat ->
                val checked = cat.id in selectedIds
                Row(
                    modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        selectedIds = if (checked) selectedIds - cat.id else selectedIds + cat.id
                    }
                    .padding(vertical = 7.dp)
                ) {
                    Text(
                        text = if (checked) "[x] " else "[ ] ",
                         color = TuiColors.Accent
                    )
                    Text(
                        text = "${cat.emoji} ${cat.title}",
                         color = TuiColors.TextPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                if (hasManualOverride) {
                    Text(
                        text = "[ АВТО ]",
                         color = TuiColors.TextMuted,
                         modifier = Modifier
                         .clickable { onResetAuto() }
                         .padding(8.dp)
                    )
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                Row {
                    Text(
                        text = "[ ОТМЕНА ]",
                         color = TuiColors.TextMuted,
                         modifier = Modifier
                         .clickable { onDismiss() }
                         .padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "[ СОХРАНИТЬ ]",
                         color = TuiColors.Accent,
                         modifier = Modifier
                         .clickable { onSave(selectedIds) }
                         .padding(8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun AppActionMenuDialog(
    app: AppInfo,
    onDismiss: () -> Unit,
                                onMove: () -> Unit,
                                onUninstall: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
            .fillMaxWidth()
            .background(TuiColors.Background)
            .border(1.dp, TuiColors.Accent)
            .padding(14.dp)
        ) {
            Text(
                text = "[ ${app.label} ]",
                 color = TuiColors.Accent,
                 maxLines = 1,
                 overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = app.packageName,
                 color = TuiColors.TextMuted,
                 fontSize = 11.sp,
                 maxLines = 1,
                 overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier
                .fillMaxWidth()
                .background(TuiColors.Surface)
                .border(1.dp, TuiColors.Border)
                .clickable { onMove() }
                .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "[ ⇄ ПЕРЕМЕСТИТЬ ]", color = TuiColors.TextPrimary)
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier
                .fillMaxWidth()
                .background(TuiColors.Surface)
                .border(1.dp, TuiColors.Border)
                .clickable { onUninstall() }
                .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = "[ × УДАЛИТЬ ]", color = TuiColors.Accent)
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
                     .clickable { onDismiss() }
                     .padding(8.dp)
                )
            }
        }
    }
}

@Composable
private fun AppUninstallConfirmDialog(
    app: AppInfo,
    onDismiss: () -> Unit,
                                      onConfirm: () -> Unit
) {
    Dialog(onDismissRequest = onDismiss) {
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
                text = "Удалить «${app.label}»?",
                 color = TuiColors.TextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = app.packageName,
                 color = TuiColors.TextMuted,
                 fontSize = 11.sp,
                 maxLines = 1,
                 overflow = TextOverflow.Ellipsis
            )

            Spacer(modifier = Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Text(
                    text = "[ ОТМЕНА ]",
                     color = TuiColors.TextMuted,
                     modifier = Modifier
                     .clickable { onDismiss() }
                     .padding(8.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "[ УДАЛИТЬ ]",
                     color = TuiColors.Accent,
                     modifier = Modifier
                     .clickable { onConfirm() }
                     .padding(8.dp)
                )
            }
        }
    }
}
