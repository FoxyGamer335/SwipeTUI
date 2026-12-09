package com.example.tuilauncher.ui.screens

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.zIndex
import com.example.tuilauncher.data.MediaPlaybackController
import com.example.tuilauncher.data.MediaRepository
import com.example.tuilauncher.data.MediaTrack
import com.example.tuilauncher.data.TuiWidgetType
import com.example.tuilauncher.data.WidgetEntry
import com.example.tuilauncher.data.WidgetStore
import com.example.tuilauncher.ui.theme.TuiColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun WidgetsScreen(
    widgets: List<WidgetEntry>,
    tileSizeDp: Float,
    noteText: String,
    appWidgetHost: AppWidgetHost,
    appWidgetManager: AppWidgetManager,
    mediaRepo: MediaRepository,
    mediaController: MediaPlaybackController,
    onAddBuiltInWidget: (type: TuiWidgetType, x: Int, y: Int, w: Int, h: Int) -> Unit,
    onSelectAppWidgetProvider: (info: AppWidgetProviderInfo, x: Int, y: Int, w: Int, h: Int) -> Unit,
    onUpdateWidgetLayout: (uid: String, x: Int, y: Int, colSpan: Int, rowSpan: Int) -> Unit,
    onRemoveWidget: (WidgetEntry) -> Unit,
    onSaveNote: (String) -> Unit
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var showAppWidgetPicker by remember { mutableStateOf(false) }
    var showNoteDialog by remember { mutableStateOf(false) }
    var editingUid by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current

    BackHandler(enabled = editingUid != null) {
        editingUid = null
    }

    var currentGridCols by remember { mutableIntStateOf(4) }
    var currentGridRows by remember { mutableIntStateOf(6) }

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
                text = if (editingUid != null) "┌─[ РЕДАКТ. СЕТКИ ]" else "┌─[ ВИДЖЕТЫ : ${widgets.size} ]",
                color = TuiColors.TextAccent
            )
            if (editingUid != null) {
                Text(
                    text = "[ ГОТОВО ]",
                    color = TuiColors.TextAccent,
                    modifier = Modifier.clickable { editingUid = null }
                )
            } else {
                Text(
                    text = "[ + ДОБАВИТЬ ]",
                    color = TuiColors.TextAccent,
                    modifier = Modifier.clickable { showAddDialog = true }
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(editingUid) {
                    if (editingUid != null) {
                        detectTapGestures(onTap = { editingUid = null })
                    }
                }
        ) {
            val cols = (maxWidth.value / tileSizeDp).toInt().coerceIn(2, 8)
            val rows = (maxHeight.value / tileSizeDp).toInt().coerceIn(3, 14)
            currentGridCols = cols
            currentGridRows = rows

            val cellW = maxWidth / cols
            val cellH = maxHeight / rows
            val density = LocalDensity.current
            val cellWPx = with(density) { cellW.toPx() }
            val cellHPx = with(density) { cellH.toPx() }

            if (editingUid != null) {
                for (r in 0 until rows) {
                    for (c in 0 until cols) {
                        Box(
                            modifier = Modifier
                                .offset(x = cellW * c, y = cellH * r)
                                .size(cellW, cellH)
                                .padding(2.dp)
                                .border(1.dp, TuiColors.Border.copy(alpha = 0.55f))
                        )
                    }
                }
            }

            widgets.forEach { entry ->
                val isEditing = entry.uid == editingUid
                val clampedW = entry.colSpan.coerceIn(1, cols)
                val clampedH = entry.rowSpan.coerceIn(1, rows)
                val clampedX = entry.gridX.coerceIn(0, (cols - clampedW).coerceAtLeast(0))
                val clampedY = entry.gridY.coerceIn(0, (rows - clampedH).coerceAtLeast(0))

                val boxWidth = cellW * clampedW
                val boxHeight = cellH * clampedH

                key(entry.uid) {
                    WidgetGridItem(
                        entry = entry,
                        x = clampedX,
                        y = clampedY,
                        w = clampedW,
                        h = clampedH,
                        boxWidth = boxWidth,
                        boxHeight = boxHeight,
                        cellWPx = cellWPx,
                        cellHPx = cellHPx,
                        maxCols = cols,
                        maxRows = rows,
                        allWidgets = widgets,
                        isEditing = isEditing,
                        noteText = noteText,
                        appWidgetHost = appWidgetHost,
                        appWidgetManager = appWidgetManager,
                        mediaRepo = mediaRepo,
                        mediaController = mediaController,
                        onLongPress = { editingUid = entry.uid },
                        onOpenNote = { showNoteDialog = true },
                        onUpdateLayout = { nx, ny, nw, nh ->
                            onUpdateWidgetLayout(entry.uid, nx, ny, nw, nh)
                        },
                        onRemove = {
                            if (editingUid == entry.uid) editingUid = null
                            onRemoveWidget(entry)
                        }
                    )
                }
            }
        }
    }

    if (showAddDialog) {
        Dialog(onDismissRequest = { showAddDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(text = "[ ДОБАВИТЬ ВИДЖЕТ ]", color = TuiColors.Accent)
                Spacer(modifier = Modifier.height(10.dp))

                TuiWidgetType.entries.forEach { type ->
                    Text(
                        text = "+ TUI: ${type.title}",
                        color = TuiColors.TextPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val prefW = if (type == TuiWidgetType.MEDIA_PLAYER) minOf(4, currentGridCols) else 2
                                val prefH = if (type == TuiWidgetType.MEDIA_PLAYER) 2 else 1
                                val slot = WidgetStore.findFreeSlot(widgets, prefW, prefH, currentGridCols, currentGridRows)
                                if (slot != null) {
                                    var w = prefW
                                    var h = prefH
                                    if (!WidgetStore.canPlace(widgets, null, slot.first, slot.second, w, h, currentGridCols, currentGridRows)) {
                                        w = if (WidgetStore.canPlace(widgets, null, slot.first, slot.second, 2, 1, currentGridCols, currentGridRows)) 2 else 1
                                        h = 1
                                    }
                                    onAddBuiltInWidget(type, slot.first, slot.second, w, h)
                                }
                                showAddDialog = false
                            }
                            .padding(vertical = 10.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(TuiColors.Border)
                )

                Text(
                    text = "+ Виджет приложения (Android)",
                    color = TuiColors.Accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            showAddDialog = false
                            showAppWidgetPicker = true
                        }
                        .padding(vertical = 12.dp)
                )

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "[ ЗАКРЫТЬ ]",
                        color = TuiColors.TextMuted,
                        modifier = Modifier
                            .clickable { showAddDialog = false }
                            .padding(6.dp)
                    )
                }
            }
        }
    }

    if (showAppWidgetPicker) {
        val providers = remember {
            val pm = context.packageManager
            appWidgetManager.installedProviders
                .map { info ->
                    val appName = runCatching {
                        pm.getApplicationLabel(
                            pm.getApplicationInfo(info.provider.packageName, 0)
                        ).toString()
                    }.getOrElse { info.provider.packageName }
                    val widgetLabel = info.loadLabel(pm)
                    Triple(appName, widgetLabel, info)
                }
                .sortedBy { it.first.lowercase() }
        }

        Dialog(onDismissRequest = { showAppWidgetPicker = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.75f)
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(
                    text = "[ ВИДЖЕТЫ ПРИЛОЖЕНИЙ : ${providers.size} ]",
                    color = TuiColors.Accent
                )
                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .border(1.dp, TuiColors.Border)
                        .padding(6.dp)
                ) {
                    items(providers, key = { it.third.provider.flattenToString() }) { (appName, label, info) ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showAppWidgetPicker = false
                                    val slot = WidgetStore.findFreeSlot(widgets, 2, 2, currentGridCols, currentGridRows)
                                    if (slot != null) {
                                        val fit2x2 = WidgetStore.canPlace(widgets, null, slot.first, slot.second, 2, 2, currentGridCols, currentGridRows)
                                        val w = if (fit2x2) 2 else 1
                                        val h = if (fit2x2) 2 else 1
                                        onSelectAppWidgetProvider(info, slot.first, slot.second, w, h)
                                    }
                                }
                                .padding(horizontal = 8.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = appName,
                                color = TuiColors.Accent,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "  └ $label",
                                color = TuiColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "[ ЗАКРЫТЬ ]",
                        color = TuiColors.TextMuted,
                        modifier = Modifier
                            .clickable { showAppWidgetPicker = false }
                            .padding(6.dp)
                    )
                }
            }
        }
    }

    if (showNoteDialog) {
        var draft by remember { mutableStateOf(noteText) }
        Dialog(onDismissRequest = { showNoteDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(text = "[ ЗАМЕТКА ]", color = TuiColors.Accent)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 6
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "[ ОТМЕНА ]",
                        color = TuiColors.TextMuted,
                        modifier = Modifier
                            .clickable { showNoteDialog = false }
                            .padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "[ СОХРАНИТЬ ]",
                        color = TuiColors.Accent,
                        modifier = Modifier
                            .clickable {
                                onSaveNote(draft)
                                showNoteDialog = false
                            }
                            .padding(8.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WidgetGridItem(
    entry: WidgetEntry,
    x: Int,
    y: Int,
    w: Int,
    h: Int,
    boxWidth: Dp,
    boxHeight: Dp,
    cellWPx: Float,
    cellHPx: Float,
    maxCols: Int,
    maxRows: Int,
    allWidgets: List<WidgetEntry>,
    isEditing: Boolean,
    noteText: String,
    appWidgetHost: AppWidgetHost,
    appWidgetManager: AppWidgetManager,
    mediaRepo: MediaRepository,
    mediaController: MediaPlaybackController,
    onLongPress: () -> Unit,
    onOpenNote: () -> Unit,
    onUpdateLayout: (x: Int, y: Int, w: Int, h: Int) -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val curX by rememberUpdatedState(x)
    val curY by rememberUpdatedState(y)
    val curW by rememberUpdatedState(w)
    val curH by rememberUpdatedState(h)
    val curAll by rememberUpdatedState(allWidgets)

    val offsetX = (x * cellWPx).roundToInt()
    val offsetY = (y * cellHPx).roundToInt()

    Box(
        modifier = Modifier
            .offset { IntOffset(offsetX, offsetY) }
            .size(boxWidth, boxHeight)
            .zIndex(if (isEditing) 5f else 1f)
            .padding(2.dp)
    ) {
        val frameBorderColor = if (isEditing) TuiColors.Accent else TuiColors.Border
        val frameBorderWidth = if (isEditing) 2.dp else 1.dp

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(TuiColors.Surface)
                .border(frameBorderWidth, frameBorderColor)
                .then(
                    if (isEditing) {
                        Modifier.pointerInput(entry.uid) {
                            var totalDx = 0f
                            var totalDy = 0f
                            var startX = 0
                            var startY = 0
                            detectDragGestures(
                                onDragStart = {
                                    totalDx = 0f
                                    totalDy = 0f
                                    startX = curX
                                    startY = curY
                                },
                                onDrag = { _, dragAmount ->
                                    totalDx += dragAmount.x
                                    totalDy += dragAmount.y
                                    val targetX = (startX + (totalDx / cellWPx).roundToInt())
                                        .coerceIn(0, (maxCols - curW).coerceAtLeast(0))
                                    val targetY = (startY + (totalDy / cellHPx).roundToInt())
                                        .coerceIn(0, (maxRows - curH).coerceAtLeast(0))
                                    if ((targetX != curX || targetY != curY) &&
                                        WidgetStore.canPlace(curAll, entry.uid, targetX, targetY, curW, curH, maxCols, maxRows)
                                    ) {
                                        onUpdateLayout(targetX, targetY, curW, curH)
                                    }
                                }
                            )
                        }
                    } else {
                        Modifier.combinedClickable(
                            onClick = {
                                if (entry is WidgetEntry.BuiltIn && entry.type == TuiWidgetType.NOTE) {
                                    onOpenNote()
                                }
                            },
                            onLongClick = { onLongPress() }
                        )
                    }
                )
                .padding(5.dp)
        ) {
            val title = when (entry) {
                is WidgetEntry.BuiltIn -> entry.type.title
                is WidgetEntry.AppWidget -> remember(entry.appWidgetId) {
                    appWidgetManager.getAppWidgetInfo(entry.appWidgetId)?.loadLabel(context.packageManager) ?: "Виджет"
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .combinedClickable(
                        onClick = {},
                        onLongClick = { onLongPress() }
                    ),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[$title]",
                    color = TuiColors.TextAccent,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (isEditing) {
                    Text(
                        text = "[x]",
                        color = TuiColors.TextAccent,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .clickable { onRemove() }
                            .padding(horizontal = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(3.dp))

            Box(modifier = Modifier.fillMaxSize()) {
                when (entry) {
                    is WidgetEntry.BuiltIn -> Column(modifier = Modifier.fillMaxSize()) {
                        when (entry.type) {
                            TuiWidgetType.CLOCK -> ClockTuiWidget()
                            TuiWidgetType.BATTERY -> BatteryTuiWidget()
                            TuiWidgetType.NOTE -> Text(
                                text = noteText.ifBlank { "Нажми, чтобы написать..." },
                                color = TuiColors.TextPrimary,
                                fontSize = 12.sp,
                                overflow = TextOverflow.Ellipsis
                            )
                            TuiWidgetType.MEDIA_PLAYER -> {
                                var fallbackTracks by remember { mutableStateOf<List<MediaTrack>>(emptyList()) }
                                LaunchedEffect(Unit) {
                                    if (mediaController.playlist.isEmpty()) {
                                        fallbackTracks = withContext(Dispatchers.IO) {
                                            val startupId = mediaRepo.loadStartupFolderId()
                                            val folder = mediaRepo.loadFolders().firstOrNull { it.id == startupId }
                                                ?: mediaRepo.loadFolders().first()
                                            mediaRepo.loadTracksForFolder(folder)
                                        }
                                    }
                                }
                                TuiMediaPlayerPanel(
                                    mediaController = mediaController,
                                    fallbackTracks = fallbackTracks,
                                    showOuterBorder = false,
                                    scalable = true,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }

                    is WidgetEntry.AppWidget -> {
                        val info = remember(entry.appWidgetId) {
                            appWidgetManager.getAppWidgetInfo(entry.appWidgetId)
                        }
                        if (info != null) {
                            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                                val wDp = maxWidth.value.roundToInt().coerceAtLeast(32)
                                val hDp = maxHeight.value.roundToInt().coerceAtLeast(32)
                                AndroidView(
                                    factory = { ctx ->
                                        appWidgetHost.createView(ctx, entry.appWidgetId, info).apply {
                                            setAppWidget(entry.appWidgetId, info)
                                            setPadding(0, 0, 0, 0)
                                        }
                                    },
                                    update = { view: AppWidgetHostView ->
                                        view.updateAppWidgetSize(null, wDp, hDp, wDp, hDp)
                                    },
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        } else {
                            Text("Виджет недоступен", color = TuiColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        if (isEditing) {
            // Правый круг (ширина вправо)
            ResizeCircleHandle(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .offset(x = 7.dp),
                onDragDelta = { dx, _ ->
                    val step = (dx / cellWPx).roundToInt()
                    val nw = (curW + step).coerceIn(1, maxCols - curX)
                    if (nw != curW && WidgetStore.canPlace(curAll, entry.uid, curX, curY, nw, curH, maxCols, maxRows)) {
                        onUpdateLayout(curX, curY, nw, curH)
                        true
                    } else false
                }
            )
            // Левый круг (ширина влево)
            ResizeCircleHandle(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = (-7).dp),
                onDragDelta = { dx, _ ->
                    val step = (dx / cellWPx).roundToInt()
                    if (step != 0) {
                        val nx = (curX + step).coerceIn(0, curX + curW - 1)
                        val nw = curW - (nx - curX)
                        if (nw >= 1 && nx != curX && WidgetStore.canPlace(curAll, entry.uid, nx, curY, nw, curH, maxCols, maxRows)) {
                            onUpdateLayout(nx, curY, nw, curH)
                            true
                        } else false
                    } else false
                }
            )
            // Нижний круг (высота вниз)
            ResizeCircleHandle(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset(y = 7.dp),
                onDragDelta = { _, dy ->
                    val step = (dy / cellHPx).roundToInt()
                    val nh = (curH + step).coerceIn(1, maxRows - curY)
                    if (nh != curH && WidgetStore.canPlace(curAll, entry.uid, curX, curY, curW, nh, maxCols, maxRows)) {
                        onUpdateLayout(curX, curY, curW, nh)
                        true
                    } else false
                }
            )
            // Верхний круг (высота вверх)
            ResizeCircleHandle(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .offset(y = (-7).dp),
                onDragDelta = { _, dy ->
                    val step = (dy / cellHPx).roundToInt()
                    if (step != 0) {
                        val ny = (curY + step).coerceIn(0, curY + curH - 1)
                        val nh = curH - (ny - curY)
                        if (nh >= 1 && ny != curY && WidgetStore.canPlace(curAll, entry.uid, curX, ny, curW, nh, maxCols, maxRows)) {
                            onUpdateLayout(curX, ny, curW, nh)
                            true
                        } else false
                    } else false
                }
            )
        }
    }
}

@Composable
private fun ResizeCircleHandle(
    modifier: Modifier,
    onDragDelta: (totalDx: Float, totalDy: Float) -> Boolean
) {
    val curCallback by rememberUpdatedState(onDragDelta)
    Box(
        modifier = modifier
            .size(22.dp)
            .zIndex(10f)
            .pointerInput(Unit) {
                var sumX = 0f
                var sumY = 0f
                detectDragGestures(
                    onDragStart = {
                        sumX = 0f
                        sumY = 0f
                    },
                    onDrag = { _, dragAmount ->
                        sumX += dragAmount.x
                        sumY += dragAmount.y
                        if (curCallback(sumX, sumY)) {
                            sumX = 0f
                            sumY = 0f
                        }
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .clip(CircleShape)
                .background(TuiColors.Accent)
                .border(1.dp, TuiColors.Background, CircleShape)
        )
    }
}

@Composable
private fun ClockTuiWidget() {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalDateTime.now()
            delay(1000L)
        }
    }
    val timeStr = remember(now) { now.format(DateTimeFormatter.ofPattern("HH:mm:ss")) }
    val dateStr = remember(now) {
        now.format(DateTimeFormatter.ofPattern("EEE, dd MMM", Locale.getDefault()))
    }
    Text(
        text = timeStr,
        color = TuiColors.TextPrimary,
        fontSize = 20.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
    Text(
        text = dateStr,
        color = TuiColors.TextMuted,
        fontSize = 11.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun BatteryTuiWidget() {
    val context = LocalContext.current
    var level by remember { mutableIntStateOf(0) }
    var isCharging by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val rawLevel = status?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = status?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val plugged = status?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
            if (rawLevel >= 0 && scale > 0) {
                level = (rawLevel * 100) / scale
            }
            isCharging = plugged != 0
            delay(15_000L)
        }
    }

    val filled = (level / 10).coerceIn(0, 10)
    val bar = "█".repeat(filled) + "░".repeat(10 - filled)
    val stateLabel = if (isCharging) " ⚡" else ""

    Text(
        text = "[$bar] $level%$stateLabel",
        color = TuiColors.TextPrimary,
        fontSize = 12.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}