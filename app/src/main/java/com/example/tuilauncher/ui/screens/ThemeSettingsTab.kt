package com.example.tuilauncher.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.tuilauncher.data.ThemeConfig
import com.example.tuilauncher.data.ThemePreset
import com.example.tuilauncher.data.ThemeStore
import com.example.tuilauncher.data.TuiThemeState
import com.example.tuilauncher.ui.theme.TuiColors
import kotlin.math.roundToInt

@Composable
fun WallpaperSettingsPane(
    onPickWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
    onUpdateConfig: (ThemeConfig) -> Unit
) {
    val cfg = TuiThemeState.config
    val hasWallpaper = TuiThemeState.wallpaperBitmap != null

    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text("Картинка обоев:", color = TuiColors.TextMuted)
        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = if (hasWallpaper) "[ Сменить картинку ]" else "[ Выбрать картинку ]",
            color = TuiColors.TextAccent,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, TuiColors.Accent)
                .clickable { onPickWallpaper() }
                .padding(10.dp)
        )

        if (hasWallpaper) {
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "[ Убрать обои ]",
                color = TuiColors.TextMuted,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, TuiColors.Border)
                    .clickable { onClearWallpaper() }
                    .padding(10.dp)
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Блюр (Android 12+): ${cfg.wallpaperBlurDp.roundToInt()} dp",
            color = TuiColors.TextPrimary
        )
        Slider(
            value = cfg.wallpaperBlurDp,
            onValueChange = { onUpdateConfig(cfg.copy(wallpaperBlurDp = it)) },
            valueRange = 0f..25f,
            colors = SliderDefaults.colors(
                thumbColor = TuiColors.Accent,
                activeTrackColor = TuiColors.Accent
            )
        )

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Затемнение: ${(cfg.wallpaperDim * 100).roundToInt()}%",
            color = TuiColors.TextPrimary
        )
        Slider(
            value = cfg.wallpaperDim,
            onValueChange = { onUpdateConfig(cfg.copy(wallpaperDim = it)) },
            valueRange = 0f..0.92f,
            colors = SliderDefaults.colors(
                thumbColor = TuiColors.Accent,
                activeTrackColor = TuiColors.Accent
            )
        )
    }
}

private enum class ColorSlot(val title: String) {
    BG("Фон (без обоев)"),
    SURFACE("Фон плиток / панелей"),
    ACCENT("Подсветка / акцент"),
    BORDER("Обычные рамки"),
    TXT_PRIMARY("Шрифт: основной"),
    TXT_MUTED("Шрифт: тусклый"),
    TXT_ACCENT("Шрифт: активный")
}

@Composable
fun ThemeSettingsPane(
    presets: List<ThemePreset>,
    onUpdateConfig: (ThemeConfig) -> Unit,
    onPickFont: () -> Unit,
    onClearFont: () -> Unit,
    onSaveCustomPreset: (String) -> Unit,
    onDeleteCustomPreset: (Int) -> Unit,
    onExportTheme: () -> Unit,
    onImportTheme: () -> Unit
) {
    val cfg = TuiThemeState.config
    val customPresets = TuiThemeState.customPresets
    var editingSlot by remember { mutableStateOf<ColorSlot?>(null) }
    var colorsExpanded by remember { mutableStateOf(false) }
    var builtInExpanded by remember { mutableStateOf(false) }
    var customExpanded by remember { mutableStateOf(false) }
    var showSaveDialog by remember { mutableStateOf(false) }
    var deletePresetIndex by remember { mutableStateOf<Int?>(null) }

    Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
        Text("Шрифт (.ttf / .otf):", color = TuiColors.TextMuted)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Текущий: ${cfg.fontName ?: "Стандартный Monospace"}",
            color = TuiColors.TextPrimary
        )
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = "[ Выбрать .ttf ]",
                color = TuiColors.TextAccent,
                modifier = Modifier
                    .weight(1f)
                    .border(1.dp, TuiColors.Accent)
                    .clickable { onPickFont() }
                    .padding(8.dp)
            )
            if (cfg.fontName != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "[ Сброс ]",
                    color = TuiColors.TextMuted,
                    modifier = Modifier
                        .border(1.dp, TuiColors.Border)
                        .clickable { onClearFont() }
                        .padding(8.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 1. Дроп-даун: Цвета элементов
        Text(
            text = (if (colorsExpanded) "▼ " else "▶ ") + "Цвета элементов",
            color = TuiColors.TextAccent,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, TuiColors.Border)
                .clickable { colorsExpanded = !colorsExpanded }
                .padding(10.dp)
        )
        if (colorsExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, TuiColors.Border)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                ColorSlot.entries.forEach { slot ->
                    val currentInt = when (slot) {
                        ColorSlot.BG -> cfg.background
                        ColorSlot.SURFACE -> cfg.surface
                        ColorSlot.ACCENT -> cfg.accent
                        ColorSlot.BORDER -> cfg.border
                        ColorSlot.TXT_PRIMARY -> cfg.textPrimary
                        ColorSlot.TXT_MUTED -> cfg.textMuted
                        ColorSlot.TXT_ACCENT -> cfg.textAccent
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { editingSlot = slot }
                            .padding(vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .background(Color(currentInt))
                                .border(1.dp, TuiColors.TextPrimary)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = slot.title,
                            color = TuiColors.TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 2. Дроп-даун: Готовые пресеты
        Text(
            text = (if (builtInExpanded) "▼ " else "▶ ") + "Готовые пресеты",
            color = TuiColors.TextAccent,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, TuiColors.Border)
                .clickable { builtInExpanded = !builtInExpanded }
                .padding(10.dp)
        )
        if (builtInExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, TuiColors.Border)
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                presets.forEach { preset ->
                    Text(
                        text = "> ${preset.title}",
                        color = TuiColors.TextPrimary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                onUpdateConfig(
                                    preset.config.copy(
                                        wallpaperBlurDp = cfg.wallpaperBlurDp,
                                        wallpaperDim = cfg.wallpaperDim,
                                        fontName = cfg.fontName
                                    )
                                )
                            }
                            .padding(vertical = 8.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 3. Дроп-даун: Свои пресеты
        Text(
            text = (if (customExpanded) "▼ " else "▶ ") + "Свои пресеты (${customPresets.size})",
            color = TuiColors.TextAccent,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, TuiColors.Border)
                .clickable { customExpanded = !customExpanded }
                .padding(10.dp)
        )
        if (customExpanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, TuiColors.Border)
                    .padding(8.dp)
            ) {
                Text(
                    text = "[ Сохранить ]",
                    color = TuiColors.Accent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TuiColors.Accent)
                        .clickable { showSaveDialog = true }
                        .padding(8.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "[ Экспортировать ]",
                    color = TuiColors.TextAccent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TuiColors.Border)
                        .clickable { onExportTheme() }
                        .padding(8.dp)
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "[ Импортировать ]",
                    color = TuiColors.TextAccent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, TuiColors.Border)
                        .clickable { onImportTheme() }
                        .padding(8.dp)
                )

                if (customPresets.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    customPresets.forEachIndexed { idx, preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "> ${preset.title}",
                                color = TuiColors.TextPrimary,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        onUpdateConfig(
                                            preset.config.copy(
                                                wallpaperBlurDp = cfg.wallpaperBlurDp,
                                                wallpaperDim = cfg.wallpaperDim,
                                                fontName = cfg.fontName
                                            )
                                        )
                                    }
                            )
                            Text(
                                text = " ×",
                                color = TuiColors.TextMuted,
                                modifier = Modifier
                                    .clickable { deletePresetIndex = idx }
                                    .padding(horizontal = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSaveDialog) {
        var presetName by remember { mutableStateOf("") }
        Dialog(onDismissRequest = { showSaveDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(text = "[ НАЗВАНИЕ ПРЕСЕТА ]", color = TuiColors.Accent)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it.take(24) },
                    label = { Text("Название") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(12.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "[ ОТМЕНА ]",
                        color = TuiColors.TextMuted,
                        modifier = Modifier
                            .clickable { showSaveDialog = false }
                            .padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "[ СОХРАНИТЬ ]",
                        color = TuiColors.Accent,
                        modifier = Modifier
                            .clickable {
                                onSaveCustomPreset(presetName)
                                showSaveDialog = false
                            }
                            .padding(8.dp)
                    )
                }
            }
        }
    }

    deletePresetIndex?.let { idx ->
        val targetTitle = customPresets.getOrNull(idx)?.title ?: "пресет"
        Dialog(onDismissRequest = { deletePresetIndex = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TuiColors.Background)
                    .border(1.dp, TuiColors.Accent)
                    .padding(14.dp)
            ) {
                Text(text = "[ УДАЛЕНИЕ ПРЕСЕТА ]", color = TuiColors.Accent)
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "Удалить пресет «$targetTitle»?",
                    color = TuiColors.TextPrimary
                )
                Spacer(modifier = Modifier.height(14.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Text(
                        text = "[ ОТМЕНА ]",
                        color = TuiColors.TextMuted,
                        modifier = Modifier
                            .clickable { deletePresetIndex = null }
                            .padding(8.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "[ УДАЛИТЬ ]",
                        color = TuiColors.Accent,
                        modifier = Modifier
                            .clickable {
                                onDeleteCustomPreset(idx)
                                deletePresetIndex = null
                            }
                            .padding(8.dp)
                    )
                }
            }
        }
    }

    editingSlot?.let { slot ->
        val initialInt = when (slot) {
            ColorSlot.BG -> cfg.background
            ColorSlot.SURFACE -> cfg.surface
            ColorSlot.ACCENT -> cfg.accent
            ColorSlot.BORDER -> cfg.border
            ColorSlot.TXT_PRIMARY -> cfg.textPrimary
            ColorSlot.TXT_MUTED -> cfg.textMuted
            ColorSlot.TXT_ACCENT -> cfg.textAccent
        }
        TuiColorPickerDialog(
            title = slot.title,
            initialArgb = initialInt,
            onDismiss = { editingSlot = null },
            onSave = { newArgb ->
                val updated = when (slot) {
                    ColorSlot.BG -> cfg.copy(background = newArgb)
                    ColorSlot.SURFACE -> cfg.copy(surface = newArgb)
                    ColorSlot.ACCENT -> cfg.copy(accent = newArgb)
                    ColorSlot.BORDER -> cfg.copy(border = newArgb)
                    ColorSlot.TXT_PRIMARY -> cfg.copy(textPrimary = newArgb)
                    ColorSlot.TXT_MUTED -> cfg.copy(textMuted = newArgb)
                    ColorSlot.TXT_ACCENT -> cfg.copy(textAccent = newArgb)
                }
                onUpdateConfig(updated)
                editingSlot = null
            }
        )
    }
}

@Composable
private fun TuiColorPickerDialog(
    title: String,
    initialArgb: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    val initColor = Color(initialArgb)
    var r by remember { mutableFloatStateOf(initColor.red) }
    var g by remember { mutableFloatStateOf(initColor.green) }
    var b by remember { mutableFloatStateOf(initColor.blue) }
    var a by remember { mutableFloatStateOf(initColor.alpha) }
    var hexInput by remember { mutableStateOf(ThemeStore.colorToHex(initialArgb)) }

    val currentColor = Color(r, g, b, a)

    val quickSwatches = listOf(
        0xFF000000.toInt(), 0xFF0C0F0E.toInt(), 0xFF1E1E2E.toInt(), 0xFF282828.toInt(),
        0xFF3DDC84.toInt(), 0xFFFFB000.toInt(), 0xFF89B4FA.toInt(), 0xFFCBA6F7.toInt(),
        0xFFFF5555.toInt(), 0xFFE2ECE6.toInt(), 0xFF7A8B82.toInt(), 0xFFFFFFFF.toInt()
    )

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(TuiColors.Background)
                .border(1.dp, TuiColors.Accent)
                .padding(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .background(currentColor)
                        .border(1.dp, TuiColors.TextPrimary)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(text = "[ $title ]", color = TuiColors.Accent)
            }

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = hexInput,
                onValueChange = { str ->
                    hexInput = str.take(9)
                    ThemeStore.hexToColorInt(str)?.let { parsed ->
                        val c = Color(parsed)
                        r = c.red; g = c.green; b = c.blue; a = c.alpha
                    }
                },
                label = { Text("HEX (#AARRGGBB или #RRGGBB)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickSwatches.take(6).forEach { sw ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(22.dp)
                            .background(Color(sw))
                            .border(1.dp, TuiColors.Border)
                            .clickable {
                                val c = Color(sw)
                                r = c.red; g = c.green; b = c.blue; a = c.alpha
                                hexInput = ThemeStore.colorToHex(sw)
                            }
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                quickSwatches.drop(6).forEach { sw ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(22.dp)
                            .background(Color(sw))
                            .border(1.dp, TuiColors.Border)
                            .clickable {
                                val c = Color(sw)
                                r = c.red; g = c.green; b = c.blue; a = c.alpha
                                hexInput = ThemeStore.colorToHex(sw)
                            }
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            ColorSliderRow("R", r, Color.Red) {
                r = it; hexInput = ThemeStore.colorToHex(Color(r, g, b, a).toArgb())
            }
            ColorSliderRow("G", g, Color.Green) {
                g = it; hexInput = ThemeStore.colorToHex(Color(r, g, b, a).toArgb())
            }
            ColorSliderRow("B", b, Color.Cyan) {
                b = it; hexInput = ThemeStore.colorToHex(Color(r, g, b, a).toArgb())
            }
            ColorSliderRow("A", a, Color.White) {
                a = it; hexInput = ThemeStore.colorToHex(Color(r, g, b, a).toArgb())
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(
                    text = "[ ОТМЕНА ]",
                    color = TuiColors.TextMuted,
                    modifier = Modifier
                        .clickable { onDismiss() }
                        .padding(8.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "[ ПРИМЕНИТЬ ]",
                    color = TuiColors.Accent,
                    modifier = Modifier
                        .clickable { onSave(currentColor.toArgb()) }
                        .padding(8.dp)
                )
            }
        }
    }
}

@Composable
private fun ColorSliderRow(
    label: String,
    value: Float,
    tint: Color,
    onChange: (Float) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label ${(value * 255).roundToInt().toString().padStart(3)}",
            color = TuiColors.TextMuted,
            modifier = Modifier.width(56.dp)
        )
        Slider(
            value = value,
            onValueChange = onChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(thumbColor = tint, activeTrackColor = tint),
            modifier = Modifier.weight(1f)
        )
    }
}
