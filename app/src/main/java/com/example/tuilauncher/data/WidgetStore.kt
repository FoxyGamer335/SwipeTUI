package com.example.tuilauncher.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

enum class TuiWidgetType(val id: String, val title: String) {
    CLOCK("clock", "Часы"),
    BATTERY("battery", "Батарея"),
    NOTE("note", "Заметка"),
    MEDIA_PLAYER("media_player", "Медиаплеер")
}

sealed interface WidgetEntry {
    val uid: String
    val gridX: Int
    val gridY: Int
    val colSpan: Int
    val rowSpan: Int

    data class BuiltIn(
        override val uid: String,
        val type: TuiWidgetType,
        override val gridX: Int = 0,
        override val gridY: Int = 0,
        override val colSpan: Int = 2,
        override val rowSpan: Int = 1
    ) : WidgetEntry

    data class AppWidget(
        override val uid: String,
        val appWidgetId: Int,
        override val gridX: Int = 0,
        override val gridY: Int = 0,
        override val colSpan: Int = 2,
        override val rowSpan: Int = 2
    ) : WidgetEntry
}

class WidgetStore(context: Context) {

    private val prefs = context.getSharedPreferences("tui_launcher_prefs", Context.MODE_PRIVATE)

    fun loadWidgets(): List<WidgetEntry> {
        val raw = prefs.getString(KEY_WIDGETS, null)
        if (raw == null) {
            return listOf(
                WidgetEntry.BuiltIn(UUID.randomUUID().toString(), TuiWidgetType.CLOCK, gridX = 0, gridY = 0, colSpan = 2, rowSpan = 1),
                WidgetEntry.BuiltIn(UUID.randomUUID().toString(), TuiWidgetType.BATTERY, gridX = 2, gridY = 0, colSpan = 2, rowSpan = 1)
            )
        }
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val uid = obj.getString("uid")
                val kind = obj.optString("kind", "builtin")
                val gx = obj.optInt("gridX", 0).coerceAtLeast(0)
                val gy = obj.optInt("gridY", i).coerceAtLeast(0)
                val colSpan = obj.optInt("colSpan", 2).coerceAtLeast(1)
                val rowSpan = obj.optInt("rowSpan", if (kind == "appwidget") 2 else 1).coerceAtLeast(1)
                if (kind == "appwidget") {
                    val widgetId = obj.optInt("appWidgetId", -1)
                    if (widgetId != -1) add(WidgetEntry.AppWidget(uid, widgetId, gx, gy, colSpan, rowSpan))
                } else {
                    val typeId = obj.getString("type")
                    val type = TuiWidgetType.entries.firstOrNull { it.id == typeId } ?: continue
                    add(WidgetEntry.BuiltIn(uid, type, gx, gy, colSpan, rowSpan))
                }
            }
        }
    }

    fun saveWidgets(list: List<WidgetEntry>) {
        val arr = JSONArray()
        list.forEach { item ->
            when (item) {
                is WidgetEntry.BuiltIn -> arr.put(JSONObject().apply {
                    put("kind", "builtin")
                    put("uid", item.uid)
                    put("type", item.type.id)
                    put("gridX", item.gridX)
                    put("gridY", item.gridY)
                    put("colSpan", item.colSpan)
                    put("rowSpan", item.rowSpan)
                })
                is WidgetEntry.AppWidget -> arr.put(JSONObject().apply {
                    put("kind", "appwidget")
                    put("uid", item.uid)
                    put("appWidgetId", item.appWidgetId)
                    put("gridX", item.gridX)
                    put("gridY", item.gridY)
                    put("colSpan", item.colSpan)
                    put("rowSpan", item.rowSpan)
                })
            }
        }
        prefs.edit().putString(KEY_WIDGETS, arr.toString()).apply()
    }

    fun loadTileSizeDp(): Float = prefs.getFloat(KEY_TILE_SIZE_DP, 88f).coerceIn(56f, 130f)

    fun saveTileSizeDp(dp: Float) {
        prefs.edit().putFloat(KEY_TILE_SIZE_DP, dp.coerceIn(56f, 130f)).apply()
    }

    fun loadNote(): String = prefs.getString(KEY_NOTE, "Нажми, чтобы написать заметку...") ?: ""

    fun saveNote(text: String) {
        prefs.edit().putString(KEY_NOTE, text).apply()
    }

    companion object {
        private const val KEY_WIDGETS = "widgets_v2"
        private const val KEY_TILE_SIZE_DP = "widget_tile_size_dp_v1"
        private const val KEY_NOTE = "tui_note_v1"

        fun canPlace(
            widgets: List<WidgetEntry>,
            ignoreUid: String?,
            x: Int,
            y: Int,
            w: Int,
            h: Int,
            maxCols: Int,
            maxRows: Int
        ): Boolean {
            if (x < 0 || y < 0 || w < 1 || h < 1 || x + w > maxCols || y + h > maxRows) return false
            return widgets.none { other ->
                if (other.uid == ignoreUid) return@none false
                val noOverlap = x + w <= other.gridX ||
                    other.gridX + other.colSpan <= x ||
                    y + h <= other.gridY ||
                    other.gridY + other.rowSpan <= y
                !noOverlap
            }
        }

        fun findFreeSlot(
            widgets: List<WidgetEntry>,
            prefW: Int,
            prefH: Int,
            maxCols: Int,
            maxRows: Int
        ): Pair<Int, Int>? {
            val w = prefW.coerceIn(1, maxCols)
            val h = prefH.coerceIn(1, maxRows)
            for (y in 0..(maxRows - h)) {
                for (x in 0..(maxCols - w)) {
                    if (canPlace(widgets, null, x, y, w, h, maxCols, maxRows)) {
                        return x to y
                    }
                }
            }
            for (y in 0 until maxRows) {
                for (x in 0 until maxCols) {
                    if (canPlace(widgets, null, x, y, 1, 1, maxCols, maxRows)) {
                        return x to y
                    }
                }
            }
            return null
        }
    }
}