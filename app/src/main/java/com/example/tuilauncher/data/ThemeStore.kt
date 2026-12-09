package com.example.tuilauncher.data

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ThemeConfig(
    val background: Int = 0xFF0C0F0E.toInt(),
    val surface: Int = 0xCC141A17.toInt(),
    val accent: Int = 0xFF3DDC84.toInt(),
    val border: Int = 0xFF2B3831.toInt(),
    val textPrimary: Int = 0xFFE2ECE6.toInt(),
    val textMuted: Int = 0xFF7A8B82.toInt(),
    val textAccent: Int = 0xFF3DDC84.toInt(),
    val wallpaperBlurDp: Float = 0f,
    val wallpaperDim: Float = 0.45f,
    val fontName: String? = null
)

data class ThemePreset(
    val title: String,
    val config: ThemeConfig
)

object TuiThemeState {
    var config by mutableStateOf(ThemeConfig())
    var wallpaperBitmap by mutableStateOf<ImageBitmap?>(null)
    var fontFamily by mutableStateOf<FontFamily>(FontFamily.Monospace)
    var customPresets by mutableStateOf<List<ThemePreset>>(emptyList())
}

class ThemeStore(private val context: Context) {

    private val prefs = context.getSharedPreferences("tui_theme_prefs", Context.MODE_PRIVATE)
    private val wallpaperFile = File(context.filesDir, "wallpaper.img")
    private val fontFile = File(context.filesDir, "custom_font.ttf")

    val presets = listOf(
        ThemePreset("Terminal Green", ThemeConfig()),
        ThemePreset(
            "Amber CRT",
            ThemeConfig(
                background = 0xFF120E08.toInt(),
                surface = 0xCC1D160C.toInt(),
                accent = 0xFFFFB000.toInt(),
                border = 0xFF4A3818.toInt(),
                textPrimary = 0xFFFFE4B5.toInt(),
                textMuted = 0xFF9E7B48.toInt(),
                textAccent = 0xFFFFB000.toInt()
            )
        ),
        ThemePreset(
            "Gruvbox Dark",
            ThemeConfig(
                background = 0xFF1D2021.toInt(),
                surface = 0xCC282828.toInt(),
                accent = 0xFFB8BB26.toInt(),
                border = 0xFF504945.toInt(),
                textPrimary = 0xFFEBDBB2.toInt(),
                textMuted = 0xFF928374.toInt(),
                textAccent = 0xFFFABD2F.toInt()
            )
        ),
        ThemePreset(
            "Catppuccin Mocha",
            ThemeConfig(
                background = 0xFF1E1E2E.toInt(),
                surface = 0xCC313244.toInt(),
                accent = 0xFFCBA6F7.toInt(),
                border = 0xFF45475A.toInt(),
                textPrimary = 0xFFCDD6F4.toInt(),
                textMuted = 0xFF7F849C.toInt(),
                textAccent = 0xFF89B4FA.toInt()
            )
        ),
        ThemePreset(
            "Monochrome",
            ThemeConfig(
                background = 0xFF000000.toInt(),
                surface = 0xCC161616.toInt(),
                accent = 0xFFFFFFFF.toInt(),
                border = 0xFF3A3A3A.toInt(),
                textPrimary = 0xFFEAEAEA.toInt(),
                textMuted = 0xFF777777.toInt(),
                textAccent = 0xFFFFFFFF.toInt()
            )
        )
    )

    fun loadIntoState() {
        val cfg = ThemeConfig(
            background = prefs.getInt("bg", 0xFF0C0F0E.toInt()),
            surface = prefs.getInt("surface", 0xCC141A17.toInt()),
            accent = prefs.getInt("accent", 0xFF3DDC84.toInt()),
            border = prefs.getInt("border", 0xFF2B3831.toInt()),
            textPrimary = prefs.getInt("txt_primary", 0xFFE2ECE6.toInt()),
            textMuted = prefs.getInt("txt_muted", 0xFF7A8B82.toInt()),
            textAccent = prefs.getInt("txt_accent", 0xFF3DDC84.toInt()),
            wallpaperBlurDp = prefs.getFloat("wp_blur", 0f),
            wallpaperDim = prefs.getFloat("wp_dim", 0.45f),
            fontName = prefs.getString("font_name", null)
        )
        TuiThemeState.config = cfg
        TuiThemeState.customPresets = loadCustomPresets()
        reloadWallpaper()
        reloadFont()
    }

    fun saveConfig(cfg: ThemeConfig) {
        TuiThemeState.config = cfg
        prefs.edit()
            .putInt("bg", cfg.background)
            .putInt("surface", cfg.surface)
            .putInt("accent", cfg.accent)
            .putInt("border", cfg.border)
            .putInt("txt_primary", cfg.textPrimary)
            .putInt("txt_muted", cfg.textMuted)
            .putInt("txt_accent", cfg.textAccent)
            .putFloat("wp_blur", cfg.wallpaperBlurDp)
            .putFloat("wp_dim", cfg.wallpaperDim)
            .putString("font_name", cfg.fontName)
            .apply()
    }

    fun saveCustomPreset(title: String) {
        val clean = title.trim().ifEmpty { "Пресет ${TuiThemeState.customPresets.size + 1}" }
        val updated = TuiThemeState.customPresets + ThemePreset(clean, TuiThemeState.config)
        persistCustomPresets(updated)
    }

    fun deleteCustomPreset(index: Int) {
        val list = TuiThemeState.customPresets.toMutableList()
        if (index in list.indices) {
            list.removeAt(index)
            persistCustomPresets(list)
        }
    }

    fun exportCurrentToUri(uri: Uri): Boolean {
        return runCatching {
            val obj = presetToJson(ThemePreset("TUI Preset", TuiThemeState.config))
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(obj.toString(2).toByteArray(Charsets.UTF_8))
            }
            true
        }.getOrDefault(false)
    }

    fun importPresetFromUri(uri: Uri): Boolean {
        return runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { inp ->
                inp.bufferedReader(Charsets.UTF_8).readText()
            } ?: return false
            val obj = JSONObject(text)
            val preset = jsonToPreset(obj)
            val updated = TuiThemeState.customPresets + preset
            persistCustomPresets(updated)
            val cur = TuiThemeState.config
            saveConfig(
                preset.config.copy(
                    wallpaperBlurDp = cur.wallpaperBlurDp,
                    wallpaperDim = cur.wallpaperDim,
                    fontName = cur.fontName
                )
            )
            true
        }.getOrDefault(false)
    }

    private fun loadCustomPresets(): List<ThemePreset> {
        val raw = prefs.getString("custom_presets_v1", null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    add(jsonToPreset(arr.getJSONObject(i)))
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun persistCustomPresets(list: List<ThemePreset>) {
        TuiThemeState.customPresets = list
        val arr = JSONArray()
        list.forEach { arr.put(presetToJson(it)) }
        prefs.edit().putString("custom_presets_v1", arr.toString()).apply()
    }

    private fun presetToJson(preset: ThemePreset): JSONObject {
        val c = preset.config
        return JSONObject().apply {
            put("title", preset.title)
            put("bg", c.background)
            put("surface", c.surface)
            put("accent", c.accent)
            put("border", c.border)
            put("txt_primary", c.textPrimary)
            put("txt_muted", c.textMuted)
            put("txt_accent", c.textAccent)
        }
    }

    private fun jsonToPreset(obj: JSONObject): ThemePreset {
        val def = ThemeConfig()
        return ThemePreset(
            title = obj.optString("title", "Импорт").ifBlank { "Импорт" },
            config = ThemeConfig(
                background = obj.optInt("bg", def.background),
                surface = obj.optInt("surface", def.surface),
                accent = obj.optInt("accent", def.accent),
                border = obj.optInt("border", def.border),
                textPrimary = obj.optInt("txt_primary", def.textPrimary),
                textMuted = obj.optInt("txt_muted", def.textMuted),
                textAccent = obj.optInt("txt_accent", def.textAccent)
            )
        )
    }

    fun importWallpaper(uri: Uri): Boolean {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                wallpaperFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            reloadWallpaper()
            TuiThemeState.wallpaperBitmap != null
        }.getOrDefault(false)
    }

    fun clearWallpaper() {
        if (wallpaperFile.exists()) wallpaperFile.delete()
        TuiThemeState.wallpaperBitmap = null
    }

    fun importFont(uri: Uri, displayName: String?): Boolean {
        return runCatching {
            val tmp = File(context.cacheDir, "tmp_font.ttf")
            context.contentResolver.openInputStream(uri)?.use { input ->
                tmp.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            Typeface.createFromFile(tmp)
            tmp.copyTo(fontFile, overwrite = true)
            tmp.delete()
            saveConfig(TuiThemeState.config.copy(fontName = displayName ?: "custom.ttf"))
            reloadFont()
            true
        }.getOrDefault(false)
    }

    fun clearFont() {
        if (fontFile.exists()) fontFile.delete()
        saveConfig(TuiThemeState.config.copy(fontName = null))
        TuiThemeState.fontFamily = FontFamily.Monospace
    }

    private fun reloadWallpaper() {
        TuiThemeState.wallpaperBitmap = if (wallpaperFile.exists()) {
            runCatching {
                BitmapFactory.decodeFile(wallpaperFile.absolutePath)?.asImageBitmap()
            }.getOrNull()
        } else {
            null
        }
    }

    private fun reloadFont() {
        TuiThemeState.fontFamily = if (fontFile.exists()) {
            runCatching {
                FontFamily(Typeface.createFromFile(fontFile))
            }.getOrElse { FontFamily.Monospace }
        } else {
            FontFamily.Monospace
        }
    }

    companion object {
        fun colorToHex(argb: Int): String = String.format("#%08X", argb)
        fun hexToColorInt(hex: String): Int? {
            val clean = hex.trim().removePrefix("#")
            return when (clean.length) {
                6 -> runCatching { (0xFF000000L or clean.toLong(16)).toInt() }.getOrNull()
                8 -> runCatching { clean.toLong(16).toInt() }.getOrNull()
                else -> null
            }
        }
        fun Color.toArgbInt(): Int = this.toArgb()
    }
}
