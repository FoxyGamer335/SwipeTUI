package com.example.tuilauncher.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap

class AppRepository(private val context: Context) {

    fun loadLaunchableApps(): List<AppInfo> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }

        return activities
            .asSequence()
            .filter { it.activityInfo.packageName != context.packageName }
            .map { resolveInfo ->
                val appInfo = resolveInfo.activityInfo.applicationInfo
                val pkg = resolveInfo.activityInfo.packageName
                val label = resolveInfo.loadLabel(pm).toString()
                val iconBitmap = runCatching {
                    resolveInfo.loadIcon(pm).toBitmap(64, 64).asImageBitmap()
                }.getOrNull()

                AppInfo(
                    label = label,
                    packageName = pkg,
                    icon = iconBitmap,
                    autoCategoryId = detectCategoryId(appInfo, pkg, label)
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
            .toList()
    }

    fun launchApp(packageName: String) {
        val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (launchIntent != null) {
            launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(launchIntent)
        }
    }

    private fun detectCategoryId(info: ApplicationInfo, pkg: String, label: String): String {
        val p = pkg.lowercase()
        val l = label.lowercase()

        when (info.category) {
            ApplicationInfo.CATEGORY_GAME -> return "games"
            ApplicationInfo.CATEGORY_AUDIO,
            ApplicationInfo.CATEGORY_VIDEO,
            ApplicationInfo.CATEGORY_IMAGE -> return "media"
            ApplicationInfo.CATEGORY_SOCIAL,
            ApplicationInfo.CATEGORY_NEWS -> return "net"
            ApplicationInfo.CATEGORY_PRODUCTIVITY -> return "work"
            ApplicationInfo.CATEGORY_MAPS -> return "dev"
        }

        val netKeywords = listOf(
            "browser", "chrome", "firefox", "opera", "vivaldi", "brave", "edge", "yabrowser",
            "telegram", "whatsapp", "viber", "discord", "slack", "vk", "mail", "gmail", "outlook",
            "instagram", "reddit", "twitter", "youtube", "tiktok", "twitch"
        )
        if (netKeywords.any { p.contains(it) || l.contains(it) }) return "net"

        val mediaKeywords = listOf(
            "music", "spotify", "player", "vlc", "mxtech", "gallery", "camera", "photo", "kinopoisk",
            "podcast", "radio", "soundcloud", "audio", "video"
        )
        if (mediaKeywords.any { p.contains(it) || l.contains(it) }) return "media"

        val workKeywords = listOf(
            "docs", "sheets", "slides", "office", "word", "excel", "notion", "obsidian", "keep",
            "notes", "calendar", "bank", "pay", "wallet", "todo", "tasks", "drive", "cloud"
        )
        if (workKeywords.any { p.contains(it) || l.contains(it) }) return "work"

        val devKeywords = listOf(
            "termux", "terminal", "ssh", "git", "code", "files", "explorer", "manager", "calculator",
            "calc", "clock", "alarm", "compass", "recorder", "scanner", "qr", "adb", "shizuku"
        )
        if (devKeywords.any { p.contains(it) || l.contains(it) }) return "dev"

        val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        if (isSystem) return "sys"

        return "dev"
    }
}
