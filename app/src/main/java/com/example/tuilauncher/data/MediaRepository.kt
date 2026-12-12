package com.example.tuilauncher.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.ConcurrentHashMap

@Immutable
data class MediaFolder(
    val id: String,
    val title: String,
    val localPath: String? = null,
    val safTreeUri: String? = null,
    val safDocId: String? = null
)

@Immutable
data class MediaTrack(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val uri: Uri,
    val folderName: String,
    val isVideo: Boolean = false
)

enum class DurationFilterMode {
    NONE,
    LONGER_THAN,
    SHORTER_THAN
}

enum class RepeatMode(val label: String) {
    NONE("выкл"),
    ALL("папка"),
    ONE("1 файл")
}

class MediaPlaybackController(private val context: Context) {
    private var player: MediaPlayer? = null
    private val idleHandler = Handler(Looper.getMainLooper())
    private val idleRunnable = Runnable { closeAndUnload() }

    var currentTrack by mutableStateOf<MediaTrack?>(null)
        private set
    var isPlaying by mutableStateOf(false)
        private set
    var positionMs by mutableLongStateOf(0L)
        private set
    var durationMs by mutableLongStateOf(0L)
        private set
    var playlist by mutableStateOf<List<MediaTrack>>(emptyList())
        private set
    var repeatMode by mutableStateOf(RepeatMode.NONE)
        private set

    var filterQuery by mutableStateOf("")
    var filterDurationMode by mutableStateOf(DurationFilterMode.NONE)
    var filterHours by mutableStateOf("")
    var filterMinutes by mutableStateOf("")
    var filterSeconds by mutableStateOf("")

    fun resetFilter() {
        filterQuery = ""
        filterDurationMode = DurationFilterMode.NONE
        filterHours = ""
        filterMinutes = ""
        filterSeconds = ""
    }

    fun cycleRepeatMode() {
        repeatMode = when (repeatMode) {
            RepeatMode.NONE -> RepeatMode.ALL
            RepeatMode.ALL -> RepeatMode.ONE
            RepeatMode.ONE -> RepeatMode.NONE
        }
    }

    fun playTrack(track: MediaTrack, tracks: List<MediaTrack>) {
        playlist = tracks
        currentTrack = track
        startTrack(track)
    }

    private fun scheduleIdleClose() {
        idleHandler.removeCallbacks(idleRunnable)
        if (currentTrack != null && !isPlaying) {
            idleHandler.postDelayed(idleRunnable, 10L * 60L * 1000L)
        }
    }

    private fun cancelIdleClose() {
        idleHandler.removeCallbacks(idleRunnable)
    }

    private fun startTrack(track: MediaTrack) {
        cancelIdleClose()
        releasePlayer()
        val mp = MediaPlayer().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .build()
            )
            setOnPreparedListener {
                durationMs = it.duration.toLong().coerceAtLeast(track.durationMs).coerceAtLeast(1L)
                positionMs = 0L
                it.start()
                this@MediaPlaybackController.isPlaying = true
            }
            setOnCompletionListener {
                this@MediaPlaybackController.isPlaying = false
                onTrackCompleted()
            }
            setOnErrorListener { _, _, _ ->
                this@MediaPlaybackController.isPlaying = false
                true
            }
        }
        player = mp
        runCatching {
            mp.setDataSource(context, track.uri)
            mp.prepareAsync()
        }.onFailure {
            isPlaying = false
        }
    }

    fun togglePlayPause(fallbackPlaylist: List<MediaTrack> = emptyList()) {
        val mp = player
        if (mp == null || currentTrack == null) {
            val list = playlist.ifEmpty { fallbackPlaylist }
            val first = list.firstOrNull() ?: return
            playTrack(first, list)
            return
        }
        runCatching {
            if (mp.isPlaying) {
                mp.pause()
                isPlaying = false
                scheduleIdleClose()
            } else {
                cancelIdleClose()
                mp.start()
                isPlaying = true
            }
        }
    }

    private fun onTrackCompleted() {
        val list = playlist
        val cur = currentTrack ?: return
        when (repeatMode) {
            RepeatMode.ONE -> startTrack(cur)
            RepeatMode.ALL -> playNext()
            RepeatMode.NONE -> {
                val idx = list.indexOfFirst { it.id == cur.id }
                if (idx >= 0 && idx < list.lastIndex) {
                    playTrack(list[idx + 1], list)
                } else {
                    positionMs = 0L
                    runCatching { player?.seekTo(0) }
                    scheduleIdleClose()
                }
            }
        }
    }

    fun playNext() {
        val list = playlist
        val cur = currentTrack ?: return
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == cur.id }
        val next = if (idx >= 0 && idx < list.lastIndex) list[idx + 1] else list.first()
        playTrack(next, list)
    }

    fun playPrevious() {
        val mp = player
        if (mp != null && runCatching { mp.currentPosition }.getOrDefault(0) > 3000) {
            seekTo(0L)
            return
        }
        val list = playlist
        val cur = currentTrack ?: return
        if (list.isEmpty()) return
        val idx = list.indexOfFirst { it.id == cur.id }
        val prev = if (idx > 0) list[idx - 1] else list.last()
        playTrack(prev, list)
    }

    fun seekTo(ms: Long) {
        val mp = player ?: return
        val maxDur = durationMs.coerceAtLeast(1L)
        val clamped = ms.coerceIn(0L, maxDur)
        runCatching {
            mp.seekTo(clamped.toInt())
            positionMs = clamped
        }
    }

    fun seekBy(deltaMs: Long) {
        val mp = player ?: return
        val cur = runCatching { mp.currentPosition.toLong() }.getOrDefault(positionMs)
        seekTo(cur + deltaMs)
    }

    fun syncProgress() {
        val mp = player ?: return
        runCatching {
            if (mp.isPlaying) {
                positionMs = mp.currentPosition.toLong().coerceAtLeast(0L)
                val d = mp.duration.toLong()
                if (d > 0L) durationMs = d
            }
        }
    }

    private fun releasePlayer() {
        runCatching {
            player?.stop()
        }
        runCatching {
            player?.release()
        }
        player = null
        isPlaying = false
    }

    fun closeAndUnload() {
        cancelIdleClose()
        releasePlayer()
        currentTrack = null
        positionMs = 0L
        durationMs = 0L
        playlist = emptyList()
    }

    fun release() {
        closeAndUnload()
    }
}

class MediaRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("tui_media_prefs", Context.MODE_PRIVATE)
    private val durationCache = ConcurrentHashMap<String, Long>()

    fun hasMediaPermission(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager()) {
            return true
        }
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun loadFolders(): List<MediaFolder> {
        val allFolder = MediaFolder(id = "all", title = "Все")
        val raw = prefs.getString(KEY_MEDIA_FOLDERS, null) ?: return listOf(allFolder)
        val custom = runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        MediaFolder(
                            id = obj.getString("id"),
                            title = obj.getString("title"),
                            localPath = obj.optString("localPath").takeIf { it.isNotBlank() },
                            safTreeUri = obj.optString("safTreeUri").takeIf { it.isNotBlank() },
                            safDocId = obj.optString("safDocId").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
        return listOf(allFolder) + custom
    }

    fun addFolderFromLocation(location: FileLocation): List<MediaFolder> {
        val newFolder = when (location) {
            is FileLocation.Local -> {
                val f = File(location.path)
                val title = f.name.ifBlank { "Память" }
                MediaFolder(
                    id = "local:${location.path}",
                    title = title,
                    localPath = location.path
                )
            }
            is FileLocation.Saf -> {
                MediaFolder(
                    id = "saf:${location.treeUri}|${location.docId}",
                    title = location.title,
                    safTreeUri = location.treeUri.toString(),
                    safDocId = location.docId
                )
            }
        }
        val current = loadFolders().filter { it.id != "all" && it.id != newFolder.id }
        val updated = current + newFolder
        saveCustomFolders(updated)
        return listOf(MediaFolder(id = "all", title = "Все")) + updated
    }

    fun loadStartupFolderId(): String =
        prefs.getString(KEY_STARTUP_MEDIA_FOLDER, "all") ?: "all"

    fun saveStartupFolderId(folderId: String) {
        prefs.edit().putString(KEY_STARTUP_MEDIA_FOLDER, folderId).apply()
    }

    fun removeFolder(folderId: String): List<MediaFolder> {
        if (folderId == "all") return loadFolders()
        val updated = loadFolders().filter { it.id != "all" && it.id != folderId }
        saveCustomFolders(updated)
        if (loadStartupFolderId() == folderId) {
            saveStartupFolderId("all")
        }
        return listOf(MediaFolder(id = "all", title = "Все")) + updated
    }

    private fun saveCustomFolders(list: List<MediaFolder>) {
        val arr = JSONArray()
        list.forEach { f ->
            arr.put(JSONObject().apply {
                put("id", f.id)
                put("title", f.title)
                f.localPath?.let { put("localPath", it) }
                f.safTreeUri?.let { put("safTreeUri", it) }
                f.safDocId?.let { put("safDocId", it) }
            })
        }
        prefs.edit().putString(KEY_MEDIA_FOLDERS, arr.toString()).apply()
    }

    fun loadTracksForFolder(folder: MediaFolder): List<MediaTrack> {
        return when {
            folder.id == "all" -> loadAllSystemMedia()
            folder.localPath != null -> scanLocalFolder(File(folder.localPath))
            folder.safTreeUri != null && folder.safDocId != null ->
                scanSafFolder(Uri.parse(folder.safTreeUri), folder.safDocId, folder.title)
            else -> emptyList()
        }
    }

    fun loadAllSystemMedia(): List<MediaTrack> {
        if (!hasMediaPermission()) return emptyList()
        val result = mutableListOf<MediaTrack>()
        val audioProj = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.DURATION
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                audioProj,
                "${MediaStore.Audio.Media.DURATION} > 0",
                null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC"
            )?.use { c ->
                val idIdx = c.getColumnIndex(MediaStore.Audio.Media._ID)
                val nameIdx = c.getColumnIndex(MediaStore.Audio.Media.DISPLAY_NAME)
                val titleIdx = c.getColumnIndex(MediaStore.Audio.Media.TITLE)
                val artistIdx = c.getColumnIndex(MediaStore.Audio.Media.ARTIST)
                val durIdx = c.getColumnIndex(MediaStore.Audio.Media.DURATION)
                while (c.moveToNext()) {
                    val id = c.getLong(idIdx)
                    val disp = if (nameIdx >= 0) c.getString(nameIdx) else null
                    val title = (if (titleIdx >= 0) c.getString(titleIdx) else null)
                        ?.takeIf { it.isNotBlank() }
                        ?: disp?.substringBeforeLast('.')
                        ?: "Трек #$id"
                    val artist = (if (artistIdx >= 0) c.getString(artistIdx) else null)
                        ?.takeIf { it.isNotBlank() && it != "<unknown>" }
                        ?: ""
                    val dur = if (durIdx >= 0) c.getLong(durIdx) else 0L
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    result.add(
                        MediaTrack(
                            id = uri.toString(),
                            title = title,
                            artist = artist,
                            durationMs = dur,
                            uri = uri,
                            folderName = "Система",
                            isVideo = false
                        )
                    )
                }
            }
        }
        return result
    }

    private fun scanLocalFolder(rootDir: File): List<MediaTrack> {
        if (!rootDir.exists() || !rootDir.isDirectory) return emptyList()
        val result = mutableListOf<MediaTrack>()
        rootDir.walkTopDown().maxDepth(4).forEach { file ->
            if (file.isFile) {
                val ext = file.extension.lowercase()
                val isAudio = ext in AUDIO_EXTS
                val isVideo = ext in VIDEO_EXTS
                if (isAudio || isVideo) {
                    val uri = Uri.fromFile(file)
                    val dur = resolveDuration(uri.toString(), uri)
                    result.add(
                        MediaTrack(
                            id = file.absolutePath,
                            title = file.nameWithoutExtension.ifBlank { file.name },
                            artist = file.parentFile?.name ?: "",
                            durationMs = dur,
                            uri = uri,
                            folderName = rootDir.name,
                            isVideo = isVideo
                        )
                    )
                }
            }
        }
        return result.sortedBy { it.title.lowercase() }
    }

    private fun scanSafFolder(
        treeUri: Uri,
        docId: String,
        folderTitle: String,
        depth: Int = 0
    ): List<MediaTrack> {
        if (depth > 3) return emptyList()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val result = mutableListOf<MediaTrack>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val childId = cursor.getString(idIdx)
                    val name = cursor.getString(nameIdx) ?: childId
                    val mime = cursor.getString(mimeIdx) ?: ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        result.addAll(scanSafFolder(treeUri, childId, folderTitle, depth + 1))
                    } else {
                        val ext = name.substringAfterLast(".", "").lowercase()
                        val isAudio = ext in AUDIO_EXTS || mime.startsWith("audio/")
                        val isVideo = ext in VIDEO_EXTS || mime.startsWith("video/")
                        if (isAudio || isVideo) {
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childId)
                            val dur = resolveDuration(docUri.toString(), docUri)
                            result.add(
                                MediaTrack(
                                    id = docUri.toString(),
                                    title = name.substringBeforeLast(".").ifBlank { name },
                                    artist = folderTitle,
                                    durationMs = dur,
                                    uri = docUri,
                                    folderName = folderTitle,
                                    isVideo = isVideo
                                )
                            )
                        }
                    }
                }
            }
        }
        return result.sortedBy { it.title.lowercase() }
    }

    private fun resolveDuration(key: String, uri: Uri): Long {
        durationCache[key]?.let { return it }
        val dur = runCatching {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, uri)
                mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            } finally {
                mmr.release()
            }
        }.getOrDefault(0L)
        durationCache[key] = dur
        return dur
    }

    companion object {
        private const val KEY_MEDIA_FOLDERS = "media_folders_v1"
        private const val KEY_STARTUP_MEDIA_FOLDER = "startup_media_folder_v1"
        private val AUDIO_EXTS = setOf("mp3", "flac", "ogg", "opus", "wav", "m4a", "aac", "wma", "amr")
        private val VIDEO_EXTS = setOf("mp4", "mkv", "webm", "avi", "mov", "m4v", "3gp")
    }
}