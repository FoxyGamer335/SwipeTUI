package com.example.tuilauncher.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import com.example.tuilauncher.data.TuiThemeState

object TuiColors {
    val Background: Color get() = Color(TuiThemeState.config.background)
    val Surface: Color get() = Color(TuiThemeState.config.surface)
    val Accent: Color get() = Color(TuiThemeState.config.accent)
    val Border: Color get() = Color(TuiThemeState.config.border)
    val TextPrimary: Color get() = Color(TuiThemeState.config.textPrimary)
    val TextMuted: Color get() = Color(TuiThemeState.config.textMuted)
    val TextAccent: Color get() = Color(TuiThemeState.config.textAccent)
}

@Composable
fun TuiLauncherTheme(content: @Composable () -> Unit) {
    val font = TuiThemeState.fontFamily
    val typography = Typography(
        bodyLarge = TextStyle(
            fontFamily = font,
            fontSize = 15.sp,
            color = TuiColors.TextPrimary
        ),
        bodyMedium = TextStyle(
            fontFamily = font,
            fontSize = 14.sp,
            color = TuiColors.TextPrimary
        ),
        labelMedium = TextStyle(
            fontFamily = font,
            fontSize = 13.sp,
            color = TuiColors.TextMuted
        )
    )

    MaterialTheme(
        colorScheme = darkColorScheme(
            background = TuiColors.Background,
            surface = TuiColors.Surface,
            primary = TuiColors.Accent,
            onBackground = TuiColors.TextPrimary,
            onSurface = TuiColors.TextPrimary
        ),
        typography = typography,
        content = content
    )
}
