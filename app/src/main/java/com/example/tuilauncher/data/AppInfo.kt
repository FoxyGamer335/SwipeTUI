package com.example.tuilauncher.data

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.ImageBitmap

@Immutable
data class AppInfo(
    val label: String,
    val packageName: String,
    val icon: ImageBitmap?,
    val autoCategoryId: String
)
