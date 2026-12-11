package com.example.tuilauncher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.tuilauncher.data.*
import com.example.tuilauncher.ui.theme.TuiColors
import kotlin.math.roundToInt

private enum class SettingsTab(val title: String, val symbol: String) {
    PANEL("Панель", "▦"),
    APPEARANCE("Вид", "⌘"),
    WALLPAPER("Обои", "🖼"),
    THEME("Тема", "🎨"),
    GESTURES("Жесты", "⚡")
}

@Composable
fun SettingsScreen(
    enabledSections: Set<MainSection>,
    builtinsGlobalEnabled: Boolean,
    enabledBuiltins: Set<BuiltinApp>,
    autoSortEnabled: Boolean,
    viewMode: AppViewMode,
    filesViewMode: AppViewMode,
    itemSize: AppItemSize,
    filesItemSize: AppItemSize,
    widgetTileSizeDp: Float,
    leftHandedMode: Boolean,
    invertCategorySwipe: Boolean,
    multiCategorySwipe: Boolean,
    categorySwipeStepDp: Float,
    categories: List<AppCategory>,
    startupCategoryId: String,
    themePresets: List<ThemePreset>,
    onToggleSection: (MainSection) -> Unit,
    onToggleBuiltinsGlobal: () -> Unit,
    onToggleBuiltinApp: (BuiltinApp) -> Unit,
    onToggleLeftHanded: () -> Unit,
    onToggleInvertSwipe: () -> Unit,
    onToggleMultiSwipe: () -> Unit,
    onSetSwipeStepDp: (Float) -> Unit,
    onSetViewMode: (AppViewMode) -> Unit,
    onSetFilesViewMode: (AppViewMode) -> Unit,
    onSetItemSize: (AppItemSize) -> Unit,
    onSetFilesItemSize: (AppItemSize) -> Unit,
    onSetWidgetTileSizeDp: (Float) -> Unit,
    onToggleAutoSort: () -> Unit,
    onForceAutoSort: () -> Unit,
    onSaveCategories: (List<AppCategory>, String) -> Unit,
    onPickWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
    onUpdateThemeConfig: (ThemeConfig) -> Unit,
    onPickFont: () -> Unit,
    onClearFont: () -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (Int) -> Unit,
    onExportTheme: () -> Unit,
    onImportTheme: () -> Unit
) {
    var activeTab by remember { mutableStateOf(SettingsTab.PANEL) }
    var forceFeedback by remember { mutableStateOf(false) }
    var showCategoryManager by remember { mutableStateOf(false) }
    var builtinsDropdownOpen by remember { mutableStateOf(false) }
    var appViewOpen by remember { mutableStateOf(false) }
    var filesViewOpen by remember { mutableStateOf(false) }
    var widgetsViewOpen by remember { mutableStateOf(false) }

    val curActiveTab by rememberUpdatedState(activeTab)
    val curInvert by rememberUpdatedState(invertCategorySwipe)
    val curMulti by rememberUpdatedState(multiCategorySwipe)
    val curStepDp by rememberUpdatedState(categorySwipeStepDp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(10.dp)
    ) {
        Text(
            text = "┌─[ НАСТРОЙКИ : ${activeTab.title} ]──────",
            color = TuiColors.TextAccent,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier
                .fillMaxSize()
                .border(1.dp, TuiColors.Border)
        ) {
            val tabsPane: @Composable RowScope.() -> Unit = {
                LazyColumn(
                    userScrollEnabled = false,
                    modifier = Modifier
                        .weight(0.35f)
                        .fillMaxHeight()
                        .pointerInput(Unit) {
                            var tabDragSum = 0f
                            var tabStepped = false
                            detectVerticalDragGestures(
                                onDragStart = {
                                    tabDragSum = 0f
                                    tabStepped = false
                                },
                                onVerticalDrag = { _, dragAmount ->
                                    if (!curMulti && tabStepped) return@detectVerticalDragGestures
                                    val thresholdPx = curStepDp.dp.toPx()
                                    tabDragSum += dragAmount
                                    val tabs = SettingsTab.entries
                                    val idx = tabs.indexOf(curActiveTab)
                                    val goDown = if (curInvert) tabDragSum < -thresholdPx else tabDragSum > thresholdPx
                                    val goUp = if (curInvert) tabDragSum > thresholdPx else tabDragSum < -thresholdPx
                                    if (goDown) {
                                        val nextIdx = if (idx < tabs.lastIndex) idx + 1 else 0
                                        activeTab = tabs[nextIdx]
                                        tabDragSum = 0f
                                        tabStepped = true
                                    } else if (goUp) {
                                        val prevIdx = if (idx > 0) idx - 1 else tabs.lastIndex
                                        activeTab = tabs[prevIdx]
                                        tabDragSum = 0f
                                        tabStepped = true
                                    }
                                }
                            )
                        }
                        .padding(vertical = 6.dp)
                ) {
                    items(SettingsTab.entries) { tab ->
                        val selected = tab == activeTab
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (selected) TuiColors.Surface else Color.Transparent)
                                .clickable { activeTab = tab }
                                .padding(horizontal = 8.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (selected) "> " else "  ",
                                color = TuiColors.TextAccent
                            )
                            Text(
                                text = "${tab.symbol} ${tab.title}",
                                color = if (selected) TuiColors.TextAccent else TuiColors.TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            val contentPane: @Composable RowScope.() -> Unit = {
                Column(
                    modifier = Modifier
                        .weight(0.65f)
                        .fillMaxHeight()
                        .padding(12.dp)
                ) {
                    when (activeTab) {
                        SettingsTab.PANEL -> {
                            Text("Категории панели:", color = TuiColors.TextMuted)
                            Spacer(modifier = Modifier.height(6.dp))
                            MainSection.entries.filter { it != MainSection.SETTINGS && it != MainSection.FILES && it != MainSection.SMS && it != MainSection.MEDIA }.forEach { section ->
                                val enabled = section in enabledSections
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onToggleSection(section) }
                                        .padding(vertical = 8.dp)
                                ) {
                                    Text(
                                        text = if (enabled) "[x] " else "[ ] ",
                                        color = TuiColors.TextAccent
                                    )
                                    Text(
                                        text = "${section.symbol} ${section.title}",
                                        color = TuiColors.TextPrimary
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = (if (builtinsDropdownOpen) "▼ " else "▶ ") + "🧰 Встроенные",
                                color = TuiColors.TextAccent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, TuiColors.Border)
                                    .clickable { builtinsDropdownOpen = !builtinsDropdownOpen }
                                    .padding(8.dp)
                            )
                            if (builtinsDropdownOpen) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, TuiColors.Border)
                                        .padding(8.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onToggleBuiltinsGlobal() }
                                            .padding(vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = if (builtinsGlobalEnabled) "[x] " else "[ ] ",
                                            color = TuiColors.TextAccent
                                        )
                                        Text(
                                            text = "Включить все",
                                            color = TuiColors.TextPrimary
                                        )
                                    }
                                    BuiltinApp.entries.forEach { app ->
                                        val appOn = builtinsGlobalEnabled && (app in enabledBuiltins)
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable(enabled = builtinsGlobalEnabled) { onToggleBuiltinApp(app) }
                                                .padding(start = 12.dp, top = 6.dp, bottom = 6.dp)
                                        ) {
                                            Text(
                                                text = if (appOn) "[x] " else "[ ] ",
                                                color = if (builtinsGlobalEnabled) TuiColors.TextAccent else TuiColors.Border
                                            )
                                            Text(
                                                text = "${app.symbol} ${app.title}",
                                                color = if (builtinsGlobalEnabled) TuiColors.TextPrimary else TuiColors.TextMuted
                                            )
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            Text("Расположение:", color = TuiColors.TextMuted)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleLeftHanded() }
                                    .padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (leftHandedMode) "[x] " else "[ ] ",
                                    color = TuiColors.TextAccent
                                )
                                Text(
                                    text = "Режим левши (панель слева)",
                                    color = TuiColors.TextPrimary
                                )
                            }
                        }

                        SettingsTab.APPEARANCE -> {
                            Text(
                                text = (if (appViewOpen) "▼ " else "▶ ") + "⌘ Приложения",
                                color = TuiColors.TextAccent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, TuiColors.Border)
                                    .clickable { appViewOpen = !appViewOpen }
                                    .padding(10.dp)
                            )
                            if (appViewOpen) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, TuiColors.Border)
                                        .padding(8.dp)
                                ) {
                                    Text("Режим отображения:", color = TuiColors.TextMuted)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    AppViewMode.entries.forEach { mode ->
                                        val selected = mode == viewMode
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onSetViewMode(mode) }
                                                .padding(vertical = 6.dp)
                                        ) {
                                            Text(text = if (selected) "(*) " else "( ) ", color = TuiColors.TextAccent)
                                            Text(text = mode.title, color = TuiColors.TextPrimary)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = if (viewMode == AppViewMode.GRID) "Размер плиток:" else "Размер строк:",
                                        color = TuiColors.TextMuted
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    AppItemSize.entries.forEach { size ->
                                        val selected = size == itemSize
                                        val hint = when {
                                            viewMode == AppViewMode.GRID && size == AppItemSize.SMALL -> " (4 в ряд)"
                                            viewMode == AppViewMode.GRID && size == AppItemSize.MEDIUM -> " (3 в ряд)"
                                            viewMode == AppViewMode.GRID && size == AppItemSize.LARGE -> " (2 в ряд)"
                                            else -> ""
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onSetItemSize(size) }
                                                .padding(vertical = 6.dp)
                                        ) {
                                            Text(text = if (selected) "(*) " else "( ) ", color = TuiColors.TextAccent)
                                            Text(text = "${size.title}$hint", color = TuiColors.TextPrimary)
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text("Сортировка:", color = TuiColors.TextMuted)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { onToggleAutoSort() }
                                            .padding(vertical = 6.dp)
                                    ) {
                                        Text(
                                            text = if (autoSortEnabled) "[x] " else "[ ] ",
                                            color = TuiColors.TextAccent
                                        )
                                        Text("Автосортировка", color = TuiColors.TextPrimary)
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = if (forceFeedback) "[ Готово: пересортировано ]" else "[ Пересортировать форсом ]",
                                        color = TuiColors.TextAccent,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, TuiColors.Border)
                                            .clickable {
                                                onForceAutoSort()
                                                forceFeedback = true
                                            }
                                            .padding(10.dp)
                                    )

                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "[ Редактировать категории ]",
                                        color = TuiColors.TextAccent,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .border(1.dp, TuiColors.Accent)
                                            .clickable { showCategoryManager = true }
                                            .padding(10.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = (if (filesViewOpen) "▼ " else "▶ ") + "📁 Файл. менеджер",
                                color = TuiColors.TextAccent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, TuiColors.Border)
                                    .clickable { filesViewOpen = !filesViewOpen }
                                    .padding(10.dp)
                            )
                            if (filesViewOpen) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, TuiColors.Border)
                                        .padding(8.dp)
                                ) {
                                    Text("Режим отображения:", color = TuiColors.TextMuted)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    AppViewMode.entries.forEach { mode ->
                                        val selected = mode == filesViewMode
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onSetFilesViewMode(mode) }
                                                .padding(vertical = 6.dp)
                                        ) {
                                            Text(text = if (selected) "(*) " else "( ) ", color = TuiColors.TextAccent)
                                            Text(text = mode.title, color = TuiColors.TextPrimary)
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = if (filesViewMode == AppViewMode.GRID) "Размер плиток:" else "Размер строк:",
                                        color = TuiColors.TextMuted
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    AppItemSize.entries.forEach { size ->
                                        val selected = size == filesItemSize
                                        val hint = when {
                                            filesViewMode == AppViewMode.GRID && size == AppItemSize.SMALL -> " (4 в ряд)"
                                            filesViewMode == AppViewMode.GRID && size == AppItemSize.MEDIUM -> " (3 в ряд)"
                                            filesViewMode == AppViewMode.GRID && size == AppItemSize.LARGE -> " (2 в ряд)"
                                            else -> ""
                                        }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onSetFilesItemSize(size) }
                                                .padding(vertical = 6.dp)
                                        ) {
                                            Text(text = if (selected) "(*) " else "( ) ", color = TuiColors.TextAccent)
                                            Text(text = "${size.title}$hint", color = TuiColors.TextPrimary)
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            Text(
                                text = (if (widgetsViewOpen) "▼ " else "▶ ") + "▦ Виджеты",
                                color = TuiColors.TextAccent,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(1.dp, TuiColors.Border)
                                    .clickable { widgetsViewOpen = !widgetsViewOpen }
                                    .padding(10.dp)
                            )
                            if (widgetsViewOpen) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(1.dp, TuiColors.Border)
                                        .padding(8.dp)
                                ) {
                                    Text(
                                        text = "Плитка поля виджетов: ${widgetTileSizeDp.roundToInt()} dp",
                                        color = TuiColors.TextPrimary
                                    )
                                    Slider(
                                        value = widgetTileSizeDp,
                                        onValueChange = { onSetWidgetTileSizeDp(it) },
                                        valueRange = 56f..130f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = TuiColors.Accent,
                                            activeTrackColor = TuiColors.Accent
                                        )
                                    )
                                }
                            }
                        }

                        SettingsTab.WALLPAPER -> WallpaperSettingsPane(
                            onPickWallpaper = onPickWallpaper,
                            onClearWallpaper = onClearWallpaper,
                            onUpdateConfig = onUpdateThemeConfig
                        )

                        SettingsTab.THEME -> ThemeSettingsPane(
                            presets = themePresets,
                            onUpdateConfig = onUpdateThemeConfig,
                            onPickFont = onPickFont,
                            onClearFont = onClearFont,
                            onSaveCustomPreset = onSaveCustomPreset,
                            onDeleteCustomPreset = onDeleteCustomPreset,
                            onExportTheme = onExportTheme,
                            onImportTheme = onImportTheme
                        )

                        SettingsTab.GESTURES -> {
                            Text("Свайп по категориям:", color = TuiColors.TextMuted)
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleInvertSwipe() }
                                    .padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (invertCategorySwipe) "[x] " else "[ ] ",
                                    color = TuiColors.TextAccent
                                )
                                Text(
                                    text = "Инверсия (вверх -> вниз)",
                                    color = TuiColors.TextPrimary
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onToggleMultiSwipe() }
                                    .padding(vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (multiCategorySwipe) "[x] " else "[ ] ",
                                    color = TuiColors.TextAccent
                                )
                                Text(
                                    text = "Листать несколько за раз",
                                    color = TuiColors.TextPrimary
                                )
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            val sensitivityPct = (((52f - categorySwipeStepDp) / 40f).coerceIn(0f, 1f) * 90f + 10f).roundToInt()
                            Text(
                                text = "Чувствительность: $sensitivityPct%",
                                color = TuiColors.TextPrimary
                            )
                            Slider(
                                value = sensitivityPct.toFloat(),
                                onValueChange = { pct ->
                                    val stepDp = 52f - ((pct - 10f) / 90f) * 40f
                                    onSetSwipeStepDp(stepDp)
                                },
                                valueRange = 10f..100f,
                                colors = SliderDefaults.colors(
                                    thumbColor = TuiColors.Accent,
                                    activeTrackColor = TuiColors.Accent
                                )
                            )
                        }
                    }
                }
            }

            if (leftHandedMode) {
                tabsPane()
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TuiColors.Border))
                contentPane()
            } else {
                contentPane()
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(TuiColors.Border))
                tabsPane()
            }
        }
    }

    if (showCategoryManager) {
        CategoryManagerDialog(
            categories = categories,
            startupCategoryId = startupCategoryId,
            onDismiss = { showCategoryManager = false },
            onSave = { updated, newStartup ->
                onSaveCategories(updated, newStartup)
                showCategoryManager = false
            }
        )
    }
}