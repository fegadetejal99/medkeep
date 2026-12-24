package com.medkeep.app.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

data class StoredDocument(val path: String, val displayName: String)

object DocumentStorage {

    private fun docsDir(context: Context): File = File(context.filesDir, "docs").apply { mkdirs() }

    fun importFromUri(context: Context, uri: Uri): StoredDocument? {
        val resolver = context.contentResolver
        var displayName = "document"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && !cursor.isNull(idx)) {
                    displayName = cursor.getString(idx).ifBlank { "document" }
                }
            }
        }
        val safeExt = displayName.substringAfterLast('.', "").lowercase()
            .filter { it.isLetterOrDigit() }
            .ifBlank {
                MimeTypeMap.getSingleton().getExtensionFromMimeType(resolver.getType(uri)) ?: "pdf"
            }
        val target = File(docsDir(context), "${UUID.randomUUID()}.$safeExt")
        resolver.openInputStream(uri)?.use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        } ?: return null
        return StoredDocument(path = target.absolutePath, displayName = displayName)
    }

    fun deleteIfExists(path: String) {
        if (path.isBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists()) file.delete()
        }
    }

    fun createViewIntent(context: Context, path: String): Intent? {
        val file = File(path)
        if (!file.exists()) return null
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val ext = file.extension.lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/pdf"
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun createShareFileIntent(context: Context, file: File, mimeType: String, title: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, title)
    }
}
