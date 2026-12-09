package com.example.tuilauncher.ui.screens

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.example.tuilauncher.data.*
import com.example.tuilauncher.ui.theme.TuiColors

@Composable
fun LauncherRoot(
    apps: List<AppInfo>,
    appCategories: List<AppCategory>,
    startupCategoryId: String,
    appCategoriesMap: Map<String, Set<String>>,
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
    enabledSections: Set<MainSection>,
    builtinsGlobalEnabled: Boolean,
    enabledBuiltins: Set<BuiltinApp>,
    widgets: List<WidgetEntry>,
    noteText: String,
    themePresets: List<ThemePreset>,
    appWidgetHost: AppWidgetHost,
    appWidgetManager: AppWidgetManager,
    fileRepo: FileRepository,
    smsRepo: SmsRepository,
    mediaRepo: MediaRepository,
    mediaController: MediaPlaybackController,
    safRoots: List<SafRoot>,
    onAppClick: (AppInfo) -> Unit,
    onUpdateAppCategories: (String, Set<String>?) -> Unit,
    onSaveCategories: (List<AppCategory>, String) -> Unit,
    onSetViewMode: (AppViewMode) -> Unit,
    onSetFilesViewMode: (AppViewMode) -> Unit,
    onSetItemSize: (AppItemSize) -> Unit,
    onSetFilesItemSize: (AppItemSize) -> Unit,
    onSetWidgetTileSizeDp: (Float) -> Unit,
    onToggleAutoSort: () -> Unit,
    onForceAutoSort: () -> Unit,
    onToggleSection: (MainSection) -> Unit,
    onToggleBuiltinsGlobal: () -> Unit,
    onToggleBuiltinApp: (BuiltinApp) -> Unit,
    onToggleLeftHanded: () -> Unit,
    onToggleInvertSwipe: () -> Unit,
    onToggleMultiSwipe: () -> Unit,
    onSetSwipeStepDp: (Float) -> Unit,
    onPickWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
    onUpdateThemeConfig: (ThemeConfig) -> Unit,
    onPickFont: () -> Unit,
    onClearFont: () -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (Int) -> Unit,
    onExportTheme: () -> Unit,
    onImportTheme: () -> Unit,
    onAddBuiltInWidget: (TuiWidgetType, Int, Int, Int, Int) -> Unit,
    onSelectAppWidgetProvider: (AppWidgetProviderInfo, Int, Int, Int, Int) -> Unit,
    onUpdateWidgetLayout: (String, Int, Int, Int, Int) -> Unit,
    onRemoveWidget: (WidgetEntry) -> Unit,
    onPickSafFolder: () -> Unit,
    onRemoveSafRoot: (String) -> Unit,
    onSaveNote: (String) -> Unit,
    openSmsRequestTick: Int = 0,
    openSmsThreadId: Long? = null
) {
    val visibleSections = remember(enabledSections, builtinsGlobalEnabled, enabledBuiltins) {
        MainSection.entries.filter { sec ->
            when (sec) {
                MainSection.FILES -> builtinsGlobalEnabled && (BuiltinApp.FILES in enabledBuiltins)
                MainSection.SMS -> builtinsGlobalEnabled && (BuiltinApp.SMS in enabledBuiltins)
                MainSection.MEDIA -> builtinsGlobalEnabled && (BuiltinApp.MEDIA in enabledBuiltins)
                else -> sec in enabledSections
            }
        }
    }

    var activeSection by remember { mutableStateOf(MainSection.APPS) }
    var isDrawerOpen by remember { mutableStateOf(false) }

    LaunchedEffect(openSmsRequestTick) {
        if (openSmsRequestTick > 0 && MainSection.SMS in visibleSections) {
            activeSection = MainSection.SMS
            isDrawerOpen = false
        }
    }

    if (activeSection !in visibleSections && visibleSections.isNotEmpty()) {
        activeSection = visibleSections.first()
    }

    BackHandler(enabled = true) {
        if (isDrawerOpen) isDrawerOpen = false
    }

    val wpBitmap = TuiThemeState.wallpaperBitmap
    val themeCfg = TuiThemeState.config

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TuiColors.Background)
    ) {
        if (wpBitmap != null) {
            val wpMod = if (themeCfg.wallpaperBlurDp > 0.5f) {
                Modifier.fillMaxSize().blur(themeCfg.wallpaperBlurDp.dp)
            } else {
                Modifier.fillMaxSize()
            }
            Image(
                bitmap = wpBitmap,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = wpMod
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = themeCfg.wallpaperDim))
            )
        }

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .pointerInput(isDrawerOpen, leftHandedMode, activeSection) {
                    val ratio = when (activeSection) {
                        MainSection.FILES -> 0.22f
                        MainSection.APPS, MainSection.SETTINGS, MainSection.SMS -> 0.35f
                        else -> 0.5f
                    }
                    val leftZone = size.width * ratio
                    val rightZone = size.width * (1f - ratio)
                    var canTriggerOpen = false
                    var dragSum = 0f

                    detectHorizontalDragGestures(
                        onDragStart = { start ->
                            canTriggerOpen = if (leftHandedMode) {
                                !isDrawerOpen && start.x <= leftZone
                            } else {
                                !isDrawerOpen && start.x >= rightZone
                            }
                            dragSum = 0f
                        },
                        onHorizontalDrag = { _, dragAmount ->
                            dragSum += dragAmount
                            if (leftHandedMode) {
                                if (canTriggerOpen && dragSum > 40f) {
                                    isDrawerOpen = true
                                    canTriggerOpen = false
                                } else if (isDrawerOpen && dragSum < -40f) {
                                    isDrawerOpen = false
                                }
                            } else {
                                if (canTriggerOpen && dragSum < -40f) {
                                    isDrawerOpen = true
                                    canTriggerOpen = false
                                } else if (isDrawerOpen && dragSum > 40f) {
                                    isDrawerOpen = false
                                }
                            }
                        }
                    )
                }
        ) {
            when (activeSection) {
                MainSection.APPS -> AppsSplitScreen(
                    apps = apps,
                    categories = appCategories,
                    startupCategoryId = startupCategoryId,
                    appCategoriesMap = appCategoriesMap,
                    autoSortEnabled = autoSortEnabled,
                    viewMode = viewMode,
                    itemSize = itemSize,
                    leftHandedMode = leftHandedMode,
                    invertCategorySwipe = invertCategorySwipe,
                    multiCategorySwipe = multiCategorySwipe,
                    categorySwipeStepDp = categorySwipeStepDp,
                    onAppClick = onAppClick,
                    onUpdateAppCategories = onUpdateAppCategories,
                    onSaveCategories = onSaveCategories
                )
                MainSection.FILES -> FileManagerScreen(
                    fileRepo = fileRepo,
                    filesViewMode = filesViewMode,
                    itemSize = filesItemSize,
                    leftHandedMode = leftHandedMode,
                    invertCategorySwipe = invertCategorySwipe,
                    multiCategorySwipe = multiCategorySwipe,
                    categorySwipeStepDp = categorySwipeStepDp,
                    safRoots = safRoots,
                    onPickSafFolder = onPickSafFolder,
                    onRemoveSafRoot = onRemoveSafRoot
                )
                MainSection.SMS -> SmsScreen(
                    smsRepo = smsRepo,
                    leftHandedMode = leftHandedMode,
                    invertCategorySwipe = invertCategorySwipe,
                    multiCategorySwipe = multiCategorySwipe,
                    categorySwipeStepDp = categorySwipeStepDp,
                    initialThreadId = openSmsThreadId,
                    openRequestTick = openSmsRequestTick
                )
                MainSection.MEDIA -> MediaScreen(
                    mediaRepo = mediaRepo,
                    mediaController = mediaController,
                    fileRepo = fileRepo,
                    safRoots = safRoots,
                    onPickSafFolder = onPickSafFolder,
                    onRemoveSafRoot = onRemoveSafRoot,
                    filesViewMode = filesViewMode,
                    filesItemSize = filesItemSize,
                    leftHandedMode = leftHandedMode,
                    invertCategorySwipe = invertCategorySwipe,
                    multiCategorySwipe = multiCategorySwipe,
                    categorySwipeStepDp = categorySwipeStepDp
                )
                MainSection.WIDGETS -> WidgetsScreen(
                    widgets = widgets,
                    tileSizeDp = widgetTileSizeDp,
                    noteText = noteText,
                    appWidgetHost = appWidgetHost,
                    appWidgetManager = appWidgetManager,
                    mediaRepo = mediaRepo,
                    mediaController = mediaController,
                    onAddBuiltInWidget = onAddBuiltInWidget,
                    onSelectAppWidgetProvider = onSelectAppWidgetProvider,
                    onUpdateWidgetLayout = onUpdateWidgetLayout,
                    onRemoveWidget = onRemoveWidget,
                    onSaveNote = onSaveNote
                )
                MainSection.SETTINGS -> SettingsScreen(
                    enabledSections = enabledSections,
                    builtinsGlobalEnabled = builtinsGlobalEnabled,
                    enabledBuiltins = enabledBuiltins,
                    autoSortEnabled = autoSortEnabled,
                    viewMode = viewMode,
                    filesViewMode = filesViewMode,
                    itemSize = itemSize,
                    filesItemSize = filesItemSize,
                    widgetTileSizeDp = widgetTileSizeDp,
                    leftHandedMode = leftHandedMode,
                    invertCategorySwipe = invertCategorySwipe,
                    multiCategorySwipe = multiCategorySwipe,
                    categorySwipeStepDp = categorySwipeStepDp,
                    categories = appCategories,
                    startupCategoryId = startupCategoryId,
                    themePresets = themePresets,
                    onToggleSection = onToggleSection,
                    onToggleBuiltinsGlobal = onToggleBuiltinsGlobal,
                    onToggleBuiltinApp = onToggleBuiltinApp,
                    onToggleLeftHanded = onToggleLeftHanded,
                    onToggleInvertSwipe = onToggleInvertSwipe,
                    onToggleMultiSwipe = onToggleMultiSwipe,
                    onSetSwipeStepDp = onSetSwipeStepDp,
                    onSetViewMode = onSetViewMode,
                    onSetFilesViewMode = onSetFilesViewMode,
                    onSetItemSize = onSetItemSize,
                    onSetFilesItemSize = onSetFilesItemSize,
                    onSetWidgetTileSizeDp = onSetWidgetTileSizeDp,
                    onToggleAutoSort = onToggleAutoSort,
                    onForceAutoSort = onForceAutoSort,
                    onSaveCategories = onSaveCategories,
                    onPickWallpaper = onPickWallpaper,
                    onClearWallpaper = onClearWallpaper,
                    onUpdateThemeConfig = onUpdateThemeConfig,
                    onPickFont = onPickFont,
                    onClearFont = onClearFont,
                    onSaveCustomPreset = onSaveCustomPreset,
                    onDeleteCustomPreset = onDeleteCustomPreset,
                    onExportTheme = onExportTheme,
                    onImportTheme = onImportTheme
                )
            }

            AnimatedVisibility(
                visible = isDrawerOpen,
                enter = fadeIn(),
                exit = fadeOut()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.55f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { isDrawerOpen = false }
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                AnimatedVisibility(
                    visible = isDrawerOpen,
                    enter = slideInHorizontally { if (leftHandedMode) -it else it },
                    exit = slideOutHorizontally { if (leftHandedMode) -it else it },
                    modifier = Modifier.align(if (leftHandedMode) Alignment.CenterStart else Alignment.CenterEnd)
                ) {
                    val curVisible by rememberUpdatedState(visibleSections)
                    val curSection by rememberUpdatedState(activeSection)
                    val curInvert by rememberUpdatedState(invertCategorySwipe)
                    val curMulti by rememberUpdatedState(multiCategorySwipe)
                    val curStepDp by rememberUpdatedState(categorySwipeStepDp)

                    Column(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(0.5f)
                            .background(TuiColors.Surface)
                            .border(1.dp, TuiColors.Accent)
                            .pointerInput(Unit) {
                                var verticalDragSum = 0f
                                var stepped = false
                                detectVerticalDragGestures(
                                    onDragStart = {
                                        verticalDragSum = 0f
                                        stepped = false
                                    },
                                    onVerticalDrag = { _, dragAmount ->
                                        if (!curMulti && stepped) return@detectVerticalDragGestures
                                        val thresholdPx = curStepDp.dp.toPx()
                                        verticalDragSum += dragAmount
                                        val list = curVisible
                                        val idx = list.indexOf(curSection)
                                        if (idx >= 0 && list.isNotEmpty()) {
                                            val goDown = if (curInvert) verticalDragSum < -thresholdPx else verticalDragSum > thresholdPx
                                            val goUp = if (curInvert) verticalDragSum > thresholdPx else verticalDragSum < -thresholdPx
                                            if (goDown) {
                                                val nextIdx = if (idx < list.lastIndex) idx + 1 else 0
                                                activeSection = list[nextIdx]
                                                verticalDragSum = 0f
                                                stepped = true
                                            } else if (goUp) {
                                                val prevIdx = if (idx > 0) idx - 1 else list.lastIndex
                                                activeSection = list[prevIdx]
                                                verticalDragSum = 0f
                                                stepped = true
                                            }
                                        }
                                    }
                                )
                            }
                            .padding(12.dp)
                    ) {
                        Text(
                            text = "┌─[ КАТЕГОРИИ ]",
                            color = TuiColors.TextAccent
                        )
                        Spacer(modifier = Modifier.height(12.dp))

                        visibleSections.forEach { section ->
                            val selected = section == activeSection
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (selected) TuiColors.Background else Color.Transparent)
                                    .clickable {
                                        activeSection = section
                                        isDrawerOpen = false
                                    }
                                    .padding(horizontal = 8.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = if (selected) "> " else "  ",
                                    color = TuiColors.TextAccent
                                )
                                Text(
                                    text = "${section.symbol} ${section.title}",
                                    color = if (selected) TuiColors.TextAccent else TuiColors.TextPrimary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            text = if (leftHandedMode) {
                                "↕ свайп: переключить\n← свайп: закрыть"
                            } else {
                                "↕ свайп: переключить\n→ свайп: закрыть"
                            },
                            color = TuiColors.TextMuted
                        )
                    }
                }
            }
        }
    }
}