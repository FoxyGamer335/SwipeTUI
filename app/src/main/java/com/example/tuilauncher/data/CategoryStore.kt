package com.example.tuilauncher.data

import android.content.Context
import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class AppCategory(
    val id: String,
    val title: String,
    val emoji: String
)

enum class MainSection(val id: String, val title: String, val symbol: String) {
    WIDGETS("widgets", "Виджеты", "▦"),
    APPS("apps", "Приложения", "⌘"),
    FILES("files", "Файлы", "📁"),
    SMS("sms", "СМС", "✉"),
    MEDIA("media", "Медиа", "🎵"),
    SETTINGS("settings", "Настройки", "⚙")
}

enum class BuiltinApp(val id: String, val title: String, val symbol: String) {
    FILES("files", "Файлы", "📁"),
    SMS("sms", "СМС", "✉"),
    MEDIA("media", "Медиа", "🎵")
}

enum class AppViewMode(val id: String, val title: String) {
    GRID("grid", "Плитки"),
    LIST("list", "Список")
}

enum class AppItemSize(val id: String, val title: String) {
    SMALL("small", "Мелкий"),
    MEDIUM("medium", "Средний"),
    LARGE("large", "Крупный")
}

class CategoryStore(context: Context) {

    private val prefs = context.getSharedPreferences("tui_launcher_prefs", Context.MODE_PRIVATE)

    val defaultAppCategories = listOf(
        AppCategory("all", "Все", "⌘"),
        AppCategory("fav", "Избр.", "★"),
        AppCategory("net", "Сеть", "🌐"),
        AppCategory("work", "Офис", "💼"),
        AppCategory("media", "Медиа", "🎵"),
        AppCategory("games", "Игры", "🎮"),
        AppCategory("dev", "Утилиты", "🛠"),
        AppCategory("sys", "Система", "⚙")
    )

    fun loadCategories(): List<AppCategory> {
        val raw = prefs.getString(KEY_CATEGORIES_LIST, null) ?: return defaultAppCategories
        val arr = JSONArray(raw)
        val loaded = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(
                    AppCategory(
                        id = obj.getString("id"),
                        title = obj.getString("title"),
                        emoji = obj.optString("emoji", "•")
                    )
                )
            }
        }
        return loaded.ifEmpty { defaultAppCategories }
    }

    fun saveCategories(categories: List<AppCategory>) {
        val arr = JSONArray()
        categories.forEach { cat ->
            arr.put(JSONObject().apply {
                put("id", cat.id)
                put("title", cat.title)
                put("emoji", cat.emoji)
            })
        }
        prefs.edit().putString(KEY_CATEGORIES_LIST, arr.toString()).apply()
    }

    fun loadAppCategoriesMap(): Map<String, Set<String>> {
        val raw = prefs.getString(KEY_APP_CATS, null) ?: return emptyMap()
        val root = JSONObject(raw)
        val result = mutableMapOf<String, Set<String>>()

        root.keys().forEach { pkg ->
            val arr = root.getJSONArray(pkg)
            result[pkg] = buildSet {
                for (i in 0 until arr.length()) add(arr.getString(i))
            }
        }
        return result
    }

    fun saveAppCategoriesMap(map: Map<String, Set<String>>) {
        val root = JSONObject()
        map.forEach { (pkg, cats) ->
            root.put(pkg, JSONArray(cats.toList()))
        }
        prefs.edit().putString(KEY_APP_CATS, root.toString()).apply()
    }

    fun loadLeftHandedMode(): Boolean = prefs.getBoolean(KEY_LEFT_HANDED, false)

    fun loadInvertCategorySwipe(): Boolean = prefs.getBoolean(KEY_INVERT_SWIPE, false)

    fun saveInvertCategorySwipe(invert: Boolean) {
        prefs.edit().putBoolean(KEY_INVERT_SWIPE, invert).apply()
    }

    fun loadMultiCategorySwipe(): Boolean = prefs.getBoolean(KEY_MULTI_SWIPE, false)

    fun saveMultiCategorySwipe(multi: Boolean) {
        prefs.edit().putBoolean(KEY_MULTI_SWIPE, multi).apply()
    }

    fun loadCategorySwipeStepDp(): Float = prefs.getFloat(KEY_SWIPE_STEP_DP, 22f)

    fun saveCategorySwipeStepDp(dp: Float) {
        prefs.edit().putFloat(KEY_SWIPE_STEP_DP, dp).apply()
    }

    fun saveLeftHandedMode(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LEFT_HANDED, enabled).apply()
    }

    fun loadStartupCategoryId(): String = prefs.getString(KEY_STARTUP_CATEGORY, "all") ?: "all"

    fun saveStartupCategoryId(id: String) {
        prefs.edit().putString(KEY_STARTUP_CATEGORY, id).apply()
    }

    fun loadAutoSortEnabled(): Boolean = prefs.getBoolean(KEY_AUTO_SORT, true)

    fun saveAutoSortEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AUTO_SORT, enabled).apply()
    }

    fun loadFilesViewMode(): AppViewMode {
        val id = prefs.getString(KEY_FILES_VIEW_MODE, AppViewMode.GRID.id)
        return AppViewMode.entries.firstOrNull { it.id == id } ?: AppViewMode.GRID
    }

    fun saveFilesViewMode(mode: AppViewMode) {
        prefs.edit().putString(KEY_FILES_VIEW_MODE, mode.id).apply()
    }

    fun loadViewMode(): AppViewMode {
        val id = prefs.getString(KEY_VIEW_MODE, AppViewMode.GRID.id)
        return AppViewMode.entries.firstOrNull { it.id == id } ?: AppViewMode.GRID
    }

    fun saveViewMode(mode: AppViewMode) {
        prefs.edit().putString(KEY_VIEW_MODE, mode.id).apply()
    }

    fun loadFilesItemSize(): AppItemSize {
        val id = prefs.getString(KEY_FILES_ITEM_SIZE, AppItemSize.MEDIUM.id)
        return AppItemSize.entries.firstOrNull { it.id == id } ?: AppItemSize.MEDIUM
    }

    fun saveFilesItemSize(size: AppItemSize) {
        prefs.edit().putString(KEY_FILES_ITEM_SIZE, size.id).apply()
    }

    fun loadItemSize(): AppItemSize {
        val id = prefs.getString(KEY_ITEM_SIZE, AppItemSize.MEDIUM.id)
        return AppItemSize.entries.firstOrNull { it.id == id } ?: AppItemSize.MEDIUM
    }

    fun saveItemSize(size: AppItemSize) {
        prefs.edit().putString(KEY_ITEM_SIZE, size.id).apply()
    }

    fun loadBuiltinsGlobalEnabled(): Boolean = prefs.getBoolean(KEY_BUILTINS_GLOBAL, true)

    fun saveBuiltinsGlobalEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BUILTINS_GLOBAL, enabled).apply()
    }

    fun loadEnabledBuiltins(): Set<BuiltinApp> {
        val allIds = BuiltinApp.entries.map { it.id }.toSet()
        val saved = prefs.getStringSet(KEY_ENABLED_BUILTINS, null)
            ?: return BuiltinApp.entries.toSet().also {
                prefs.edit().putStringSet(KEY_KNOWN_BUILTINS, allIds).apply()
            }
        val known = prefs.getStringSet(KEY_KNOWN_BUILTINS, null) ?: setOf("files", "sms")
        val newlyAdded = allIds - known
        val merged = if (newlyAdded.isNotEmpty()) {
            val updated = saved + newlyAdded
            prefs.edit()
                .putStringSet(KEY_ENABLED_BUILTINS, updated)
                .putStringSet(KEY_KNOWN_BUILTINS, allIds)
                .apply()
            updated
        } else {
            saved
        }
        return BuiltinApp.entries.filter { it.id in merged }.toSet()
    }

    fun saveEnabledBuiltins(set: Set<BuiltinApp>) {
        prefs.edit().putStringSet(KEY_ENABLED_BUILTINS, set.map { it.id }.toSet()).apply()
    }

    fun loadEnabledSections(): Set<MainSection> {
        val saved = prefs.getStringSet(KEY_ENABLED_SECTIONS, null)
            ?: return MainSection.entries.toSet()
        return MainSection.entries
            .filter { it == MainSection.SETTINGS || it.id in saved }
            .toSet()
    }

    fun saveEnabledSections(sections: Set<MainSection>) {
        val ids = (sections + MainSection.SETTINGS).map { it.id }.toSet()
        prefs.edit().putStringSet(KEY_ENABLED_SECTIONS, ids).apply()
    }

    companion object {
        private const val KEY_CATEGORIES_LIST = "categories_list_v1"
        private const val KEY_APP_CATS = "app_cats_v2"
        private const val KEY_LEFT_HANDED = "left_handed_v1"
        private const val KEY_INVERT_SWIPE = "invert_cat_swipe_v1"
        private const val KEY_MULTI_SWIPE = "multi_cat_swipe_v1"
        private const val KEY_SWIPE_STEP_DP = "cat_swipe_step_dp_v1"
        private const val KEY_STARTUP_CATEGORY = "startup_category_v1"
        private const val KEY_AUTO_SORT = "auto_sort_v1"
        private const val KEY_VIEW_MODE = "app_view_mode_v1"
        private const val KEY_FILES_VIEW_MODE = "files_view_mode_v1"
        private const val KEY_ITEM_SIZE = "app_item_size_v1"
        private const val KEY_FILES_ITEM_SIZE = "files_item_size_v1"
        private const val KEY_ENABLED_SECTIONS = "enabled_sections_v3"
        private const val KEY_BUILTINS_GLOBAL = "builtins_global_v1"
        private const val KEY_ENABLED_BUILTINS = "enabled_builtins_v1"
        private const val KEY_KNOWN_BUILTINS = "known_builtins_v1"

        fun effectiveCategoriesFor(
            app: AppInfo,
            manualMap: Map<String, Set<String>>,
            autoSortEnabled: Boolean
        ): Set<String> {
            val manual = manualMap[app.packageName]
            if (manual != null) return manual
            return if (autoSortEnabled) setOf(app.autoCategoryId) else emptySet()
        }
    }
}