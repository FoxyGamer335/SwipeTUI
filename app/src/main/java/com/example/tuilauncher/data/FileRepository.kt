package com.example.tuilauncher.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import androidx.compose.runtime.Immutable
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

@Immutable
data class SafRoot(
    val uriString: String,
    val title: String
)

sealed interface FileLocation {
    data class Local(val path: String) : FileLocation
    data class Saf(
        val treeUri: Uri,
        val docId: String,
        val title: String,
        val stack: List<Pair<String, String>>
    ) : FileLocation
}

@Immutable
data class FileNode(
    val name: String,
    val isDirectory: Boolean,
    val localPath: String? = null,
    val safTreeUri: Uri? = null,
    val safDocId: String? = null,
    val safParentDocId: String? = null,
    val mimeType: String? = null
)

class FileRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("tui_files_prefs", Context.MODE_PRIVATE)

    fun hasAllFilesAccess(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun localRootPath(): String = Environment.getExternalStorageDirectory().absolutePath

    fun loadSafRoots(): List<SafRoot> {
        val raw = prefs.getString(KEY_SAF_ROOTS, null) ?: return emptyList()
        val arr = JSONArray(raw)
        return buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                add(SafRoot(obj.getString("uri"), obj.getString("title")))
            }
        }
    }

    fun addSafRoot(uri: Uri) {
        val docId = DocumentsContract.getTreeDocumentId(uri)
        val title = docId.substringAfterLast(":").substringAfterLast("/").ifBlank { "Папка приложения" }
        val existing = loadSafRoots().filterNot { it.uriString == uri.toString() }
        val updated = existing + SafRoot(uri.toString(), title)
        saveSafRoots(updated)
    }

    fun removeSafRoot(uriString: String) {
        val updated = loadSafRoots().filterNot { it.uriString == uriString }
        saveSafRoots(updated)
    }

    private fun saveSafRoots(list: List<SafRoot>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("uri", r.uriString)
                put("title", r.title)
            })
        }
        prefs.edit().putString(KEY_SAF_ROOTS, arr.toString()).apply()
    }

    fun loadShowHidden(): Boolean = prefs.getBoolean(KEY_SHOW_HIDDEN, false)

    fun saveShowHidden(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_HIDDEN, show).apply()
    }

    fun createNode(location: FileLocation, name: String, isDirectory: Boolean): Boolean {
        val clean = name.trim()
        if (clean.isEmpty()) return false
        return runCatching {
            when (location) {
                is FileLocation.Local -> {
                    val target = File(location.path, clean)
                    if (isDirectory) target.mkdirs() else target.createNewFile()
                }
                is FileLocation.Saf -> {
                    val parentUri = DocumentsContract.buildDocumentUriUsingTree(location.treeUri, location.docId)
                    val mime = if (isDirectory) DocumentsContract.Document.MIME_TYPE_DIR else "application/octet-stream"
                    DocumentsContract.createDocument(context.contentResolver, parentUri, mime, clean) != null
                }
            }
        }.getOrDefault(false)
    }

    fun listLocalChildren(path: String, onlyDirs: Boolean = false, showHidden: Boolean = true): List<FileNode> {
        val dir = File(path)
        val files = dir.listFiles() ?: return emptyList()
        return files
            .asSequence()
            .filter { (!onlyDirs || it.isDirectory) && (showHidden || !it.name.startsWith(".")) }
            .map { f ->
                FileNode(
                    name = f.name,
                    isDirectory = f.isDirectory,
                    localPath = f.absolutePath
                )
            }
            .sortedWith(compareBy<FileNode> { !it.isDirectory }.thenBy { it.name.lowercase() })
            .toList()
    }

    fun listSafChildren(treeUri: Uri, parentDocId: String, onlyDirs: Boolean = false, showHidden: Boolean = true): List<FileNode> {
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        val result = mutableListOf<FileNode>()
        runCatching {
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idIdx)
                    val name = cursor.getString(nameIdx) ?: docId
                    val mime = cursor.getString(mimeIdx) ?: ""
                    val isDir = mime == DocumentsContract.Document.MIME_TYPE_DIR
                    if ((!onlyDirs || isDir) && (showHidden || !name.startsWith("."))) {
                        result.add(
                            FileNode(
                                name = name,
                                isDirectory = isDir,
                                safTreeUri = treeUri,
                                safDocId = docId,
                                safParentDocId = parentDocId,
                                mimeType = mime
                            )
                        )
                    }
                }
            }
        }
        return result.sortedWith(compareBy<FileNode> { !it.isDirectory }.thenBy { it.name.lowercase() })
    }

    fun renameNode(node: FileNode, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty()) return false
        return runCatching {
            if (node.localPath != null) {
                val src = File(node.localPath)
                val dst = File(src.parentFile, clean)
                src.renameTo(dst)
            } else if (node.safTreeUri != null && node.safDocId != null) {
                val uri = DocumentsContract.buildDocumentUriUsingTree(node.safTreeUri, node.safDocId)
                DocumentsContract.renameDocument(context.contentResolver, uri, clean) != null
            } else false
        }.getOrDefault(false)
    }

    fun deleteNode(node: FileNode): Boolean {
        return runCatching {
            if (node.localPath != null) {
                File(node.localPath).deleteRecursively()
            } else if (node.safTreeUri != null && node.safDocId != null) {
                val uri = DocumentsContract.buildDocumentUriUsingTree(node.safTreeUri, node.safDocId)
                DocumentsContract.deleteDocument(context.contentResolver, uri)
            } else false
        }.getOrDefault(false)
    }

    fun moveNode(node: FileNode, targetLocation: FileLocation): Boolean {
        return runCatching {
            when {
                node.localPath != null && targetLocation is FileLocation.Local -> {
                    val src = File(node.localPath)
                    val dst = File(targetLocation.path, src.name)
                    if (src.absolutePath == dst.absolutePath) return false
                    if (!src.renameTo(dst)) {
                        src.copyRecursively(dst, overwrite = true)
                        src.deleteRecursively()
                    } else true
                }
                node.safTreeUri != null && node.safDocId != null && node.safParentDocId != null &&
                    targetLocation is FileLocation.Saf && node.safTreeUri == targetLocation.treeUri -> {
                    val srcUri = DocumentsContract.buildDocumentUriUsingTree(node.safTreeUri, node.safDocId)
                    val srcParentUri = DocumentsContract.buildDocumentUriUsingTree(node.safTreeUri, node.safParentDocId)
                    val dstParentUri = DocumentsContract.buildDocumentUriUsingTree(targetLocation.treeUri, targetLocation.docId)
                    DocumentsContract.moveDocument(context.contentResolver, srcUri, srcParentUri, dstParentUri) != null
                }
                else -> false
            }
        }.getOrDefault(false)
    }

    fun openFile(node: FileNode) {
        runCatching {
            val intent = if (node.localPath != null) {
                val file = File(node.localPath)
                val uri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    file
                )
                val ext = file.extension.lowercase()
                val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, mime)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else if (node.safTreeUri != null && node.safDocId != null) {
                val docUri = DocumentsContract.buildDocumentUriUsingTree(node.safTreeUri, node.safDocId)
                Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(docUri, node.mimeType ?: "*/*")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                return
            }
            context.startActivity(intent)
        }
    }

    private companion object {
        const val KEY_SAF_ROOTS = "saf_roots_v1"
        const val KEY_SHOW_HIDDEN = "show_hidden_files_v1"
    }
}
