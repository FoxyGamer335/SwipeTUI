package com.example.tuilauncher

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import com.example.tuilauncher.data.*
import com.example.tuilauncher.ui.screens.LauncherRoot
import com.example.tuilauncher.ui.theme.TuiLauncherTheme
import java.util.UUID

class MainActivity : ComponentActivity() {

    private lateinit var appWidgetHost: AppWidgetHost
    private lateinit var appWidgetManager: AppWidgetManager
    private lateinit var widgetStore: WidgetStore
    private lateinit var themeStore: ThemeStore
    private lateinit var fileRepo: FileRepository
    private lateinit var smsRepo: SmsRepository
    private lateinit var mediaRepo: MediaRepository
    private lateinit var mediaController: MediaPlaybackController

    private var widgetsState by mutableStateOf<List<WidgetEntry>>(emptyList())
    private var widgetTileSizeDp by mutableFloatStateOf(88f)
    private var pendingWidgetSlot = listOf(0, 0, 2, 2)
    private var safRootsState by mutableStateOf<List<SafRoot>>(emptyList())
    private var openSmsRequestTick by mutableIntStateOf(0)
    private var openSmsThreadId by mutableStateOf<Long?>(null)

    private val bindWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val widgetId = result.data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) ?: -1
        if (result.resultCode == RESULT_OK && widgetId != -1) {
            configureOrAddWidget(widgetId)
        } else if (widgetId != -1) {
            appWidgetHost.deleteAppWidgetId(widgetId)
        }
    }

    private val pickWallpaperLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) themeStore.importWallpaper(uri)
    }

    private val pickSafTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            fileRepo.addSafRoot(uri)
            safRootsState = fileRepo.loadSafRoots()
        }
    }

    private val exportThemeLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) themeStore.exportCurrentToUri(uri)
    }

    private val importThemeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) themeStore.importPresetFromUri(uri)
    }

    private val pickFontLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val name = queryFileName(uri)
            themeStore.importFont(uri, name)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        WindowCompat.getInsetsController(window, window.decorView).apply {
            show(WindowInsetsCompat.Type.statusBars())
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }

        appWidgetHost = AppWidgetHost(applicationContext, APPWIDGET_HOST_ID)
        appWidgetManager = AppWidgetManager.getInstance(applicationContext)

        val appRepo = AppRepository(applicationContext)
        val categoryStore = CategoryStore(applicationContext)
        widgetStore = WidgetStore(applicationContext)
        themeStore = ThemeStore(applicationContext)
        fileRepo = FileRepository(applicationContext)
        smsRepo = SmsRepository(applicationContext)
        mediaRepo = MediaRepository(applicationContext)
        mediaController = MediaPlaybackController(applicationContext)
        safRootsState = fileRepo.loadSafRoots()
        themeStore.loadIntoState()
        widgetsState = widgetStore.loadWidgets()
        widgetTileSizeDp = widgetStore.loadTileSizeDp()
        handleSmsIntent(intent)

        setContent {
            val apps = remember { appRepo.loadLaunchableApps() }
            var appCategories by remember { mutableStateOf(categoryStore.loadCategories()) }
            var startupCategoryId by remember { mutableStateOf(categoryStore.loadStartupCategoryId()) }
            var appCatsMap by remember { mutableStateOf(categoryStore.loadAppCategoriesMap()) }
            var autoSortEnabled by remember { mutableStateOf(categoryStore.loadAutoSortEnabled()) }
            var viewMode by remember { mutableStateOf(categoryStore.loadViewMode()) }
            var filesViewMode by remember { mutableStateOf(categoryStore.loadFilesViewMode()) }
            var itemSize by remember { mutableStateOf(categoryStore.loadItemSize()) }
            var filesItemSize by remember { mutableStateOf(categoryStore.loadFilesItemSize()) }
            var leftHandedMode by remember { mutableStateOf(categoryStore.loadLeftHandedMode()) }
            var invertCategorySwipe by remember { mutableStateOf(categoryStore.loadInvertCategorySwipe()) }
            var multiCategorySwipe by remember { mutableStateOf(categoryStore.loadMultiCategorySwipe()) }
            var categorySwipeStepDp by remember { mutableFloatStateOf(categoryStore.loadCategorySwipeStepDp()) }
            var enabledSections by remember { mutableStateOf(categoryStore.loadEnabledSections()) }
            var builtinsGlobalEnabled by remember { mutableStateOf(categoryStore.loadBuiltinsGlobalEnabled()) }
            var enabledBuiltins by remember { mutableStateOf(categoryStore.loadEnabledBuiltins()) }
            var noteText by remember { mutableStateOf(widgetStore.loadNote()) }

            TuiLauncherTheme {
                LauncherRoot(
                    apps = apps,
                    appCategories = appCategories,
                    startupCategoryId = startupCategoryId,
                    appCategoriesMap = appCatsMap,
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
                    enabledSections = enabledSections,
                    builtinsGlobalEnabled = builtinsGlobalEnabled,
                    enabledBuiltins = enabledBuiltins,
                    widgets = widgetsState,
                    noteText = noteText,
                    themePresets = themeStore.presets,
                    appWidgetHost = appWidgetHost,
                    appWidgetManager = appWidgetManager,
                    fileRepo = fileRepo,
                    smsRepo = smsRepo,
                    mediaRepo = mediaRepo,
                    mediaController = mediaController,
                    safRoots = safRootsState,
                    onAppClick = { app -> appRepo.launchApp(app.packageName) },
                    onUpdateAppCategories = { pkg, cats ->
                        val updated = appCatsMap.toMutableMap().apply {
                            if (cats == null) remove(pkg) else put(pkg, cats)
                        }
                        appCatsMap = updated
                        categoryStore.saveAppCategoriesMap(updated)
                    },
                    onSaveCategories = { updated, newStartup ->
                        appCategories = updated
                        startupCategoryId = newStartup
                        categoryStore.saveCategories(updated)
                        categoryStore.saveStartupCategoryId(newStartup)
                    },
                    onSetViewMode = { mode ->
                        viewMode = mode
                        categoryStore.saveViewMode(mode)
                    },
                    onSetFilesViewMode = { mode ->
                        filesViewMode = mode
                        categoryStore.saveFilesViewMode(mode)
                    },
                    onSetItemSize = { size ->
                        itemSize = size
                        categoryStore.saveItemSize(size)
                    },
                    onSetFilesItemSize = { size ->
                        filesItemSize = size
                        categoryStore.saveFilesItemSize(size)
                    },
                    onSetWidgetTileSizeDp = {
                        widgetTileSizeDp = it
                        widgetStore.saveTileSizeDp(it)
                    },
                    onToggleAutoSort = {
                        autoSortEnabled = !autoSortEnabled
                        categoryStore.saveAutoSortEnabled(autoSortEnabled)
                    },
                    onForceAutoSort = {
                        val keptFavorites = appCatsMap
                            .mapValues { (_, cats) -> cats.filter { it == "fav" }.toSet() }
                            .filterValues { it.isNotEmpty() }
                        appCatsMap = keptFavorites
                        categoryStore.saveAppCategoriesMap(keptFavorites)
                        autoSortEnabled = true
                        categoryStore.saveAutoSortEnabled(true)
                    },
                    onToggleSection = { section ->
                        val updated = if (section in enabledSections) {
                            enabledSections - section
                        } else {
                            enabledSections + section
                        }
                        enabledSections = updated + MainSection.SETTINGS
                        categoryStore.saveEnabledSections(enabledSections)
                    },
                    onToggleBuiltinsGlobal = {
                        builtinsGlobalEnabled = !builtinsGlobalEnabled
                        categoryStore.saveBuiltinsGlobalEnabled(builtinsGlobalEnabled)
                    },
                    onToggleBuiltinApp = { app ->
                        val updated = if (app in enabledBuiltins) enabledBuiltins - app else enabledBuiltins + app
                        enabledBuiltins = updated
                        categoryStore.saveEnabledBuiltins(updated)
                    },
                    onToggleLeftHanded = {
                        leftHandedMode = !leftHandedMode
                        categoryStore.saveLeftHandedMode(leftHandedMode)
                    },
                    onToggleInvertSwipe = {
                        invertCategorySwipe = !invertCategorySwipe
                        categoryStore.saveInvertCategorySwipe(invertCategorySwipe)
                    },
                    onToggleMultiSwipe = {
                        multiCategorySwipe = !multiCategorySwipe
                        categoryStore.saveMultiCategorySwipe(multiCategorySwipe)
                    },
                    onSetSwipeStepDp = {
                        categorySwipeStepDp = it
                        categoryStore.saveCategorySwipeStepDp(it)
                    },
                    onPickWallpaper = { pickWallpaperLauncher.launch("image/*") },
                    onClearWallpaper = { themeStore.clearWallpaper() },
                    onUpdateThemeConfig = { cfg -> themeStore.saveConfig(cfg) },
                    onPickFont = { pickFontLauncher.launch(arrayOf("*/*")) },
                    onClearFont = { themeStore.clearFont() },
                    onSaveCustomPreset = { title -> themeStore.saveCustomPreset(title) },
                    onDeleteCustomPreset = { idx -> themeStore.deleteCustomPreset(idx) },
                    onExportTheme = { exportThemeLauncher.launch("tui-theme.json") },
                    onImportTheme = { importThemeLauncher.launch(arrayOf("application/json", "*/*")) },
                    onAddBuiltInWidget = { type, x, y, w, h ->
                        val updated = widgetsState + WidgetEntry.BuiltIn(UUID.randomUUID().toString(), type, x, y, w, h)
                        widgetsState = updated
                        widgetStore.saveWidgets(updated)
                    },
                    onSelectAppWidgetProvider = { info, x, y, w, h ->
                        pendingWidgetSlot = listOf(x, y, w, h)
                        bindAppWidget(info)
                    },
                    onUpdateWidgetLayout = { uid, x, y, w, h ->
                        val updated = widgetsState.map {
                            when (it) {
                                is WidgetEntry.BuiltIn -> if (it.uid == uid) it.copy(gridX = x, gridY = y, colSpan = w, rowSpan = h) else it
                                is WidgetEntry.AppWidget -> if (it.uid == uid) it.copy(gridX = x, gridY = y, colSpan = w, rowSpan = h) else it
                            }
                        }
                        widgetsState = updated
                        widgetStore.saveWidgets(updated)
                    },
                    onRemoveWidget = { entry ->
                        if (entry is WidgetEntry.AppWidget) {
                            appWidgetHost.deleteAppWidgetId(entry.appWidgetId)
                        }
                        val updated = widgetsState.filterNot { it.uid == entry.uid }
                        widgetsState = updated
                        widgetStore.saveWidgets(updated)
                    },
                    onPickSafFolder = { pickSafTreeLauncher.launch(null) },
                    onRemoveSafRoot = { uriStr ->
                        fileRepo.removeSafRoot(uriStr)
                        safRootsState = fileRepo.loadSafRoots()
                    },
                    onSaveNote = { text ->
                        noteText = text
                        widgetStore.saveNote(text)
                    },
                    openSmsRequestTick = openSmsRequestTick,
                    openSmsThreadId = openSmsThreadId
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleSmsIntent(intent)
    }

    private fun handleSmsIntent(intent: Intent?) {
        if (intent?.getBooleanExtra("open_sms", false) == true) {
            openSmsThreadId = intent.getLongExtra("sms_thread_id", -1L).takeIf { it > 0L }
            openSmsRequestTick += 1
            intent.removeExtra("open_sms")
        }
    }

    override fun onStart() {
        super.onStart()
        runCatching { appWidgetHost.startListening() }
    }

    override fun onStop() {
        super.onStop()
        runCatching { appWidgetHost.stopListening() }
    }

    override fun onDestroy() {
        super.onDestroy()
        mediaController.release()
    }

    @Deprecated("Required for AppWidgetHost configure callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_CONFIGURE_WIDGET) {
            val widgetId = data?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1) ?: -1
            if (resultCode == RESULT_OK && widgetId != -1) {
                addAppWidgetToStore(widgetId)
            } else if (widgetId != -1) {
                appWidgetHost.deleteAppWidgetId(widgetId)
            }
        }
    }

    private fun queryFileName(uri: Uri): String? {
        return runCatching {
            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
    }

    private fun bindAppWidget(info: AppWidgetProviderInfo) {
        val widgetId = appWidgetHost.allocateAppWidgetId()
        val allowed = appWidgetManager.bindAppWidgetIdIfAllowed(widgetId, info.provider)
        if (allowed) {
            configureOrAddWidget(widgetId)
        } else {
            val bindIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
            }
            bindWidgetLauncher.launch(bindIntent)
        }
    }

    private fun configureOrAddWidget(widgetId: Int) {
        val info = appWidgetManager.getAppWidgetInfo(widgetId)
        if (info?.configure != null) {
            appWidgetHost.startAppWidgetConfigureActivityForResult(
                this,
                widgetId,
                0,
                REQUEST_CONFIGURE_WIDGET,
                null
            )
        } else {
            addAppWidgetToStore(widgetId)
        }
    }

    private fun addAppWidgetToStore(widgetId: Int) {
        val (x, y, w, h) = pendingWidgetSlot
        val updated = widgetsState + WidgetEntry.AppWidget(UUID.randomUUID().toString(), widgetId, x, y, w, h)
        widgetsState = updated
        widgetStore.saveWidgets(updated)
    }

    private companion object {
        const val APPWIDGET_HOST_ID = 1024
        const val REQUEST_CONFIGURE_WIDGET = 1025
    }
}