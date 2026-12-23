package com.farid.simvoicecall

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File

/** রেজাল্ট CSV শেয়ার করার ছোট provider (AndroidX FileProvider-এর বদলে)। */
class ShareProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    private fun fileFor(uri: Uri): File? {
        val name = uri.lastPathSegment ?: return null
        if (name.isBlank() || name.contains("/") || name.contains("\\") || name.contains("..")) return null
        if (name != File(name).name) return null
        val ctx = context ?: return null
        val dirs = listOf(
            File(ctx.cacheDir, "exports"),
            File(ctx.cacheDir, "updates"),
            File(ctx.filesDir, "recordings")
        )
        for (base in dirs) {
            try {
                val baseCanon = base.canonicalPath + File.separator
                val f = File(base, name)
                if (f.exists() && f.isFile && f.canonicalPath.startsWith(baseCanon)) return f
            } catch (_: Exception) {}
        }
        return null
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val f = fileFor(uri) ?: return null
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?,
                       selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        val f = fileFor(uri)
        val cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE))
        if (f != null) cursor.addRow(arrayOf(f.name, f.length()))
        return cursor
    }

    override fun getType(uri: Uri): String {
        val lower = (uri.lastPathSegment ?: "").lowercase()
        return when {
            lower.endsWith(".apk") -> "application/vnd.android.package-archive"
            lower.endsWith(".mp3") -> "audio/mpeg"
            lower.endsWith(".wav") -> "audio/wav"
            lower.endsWith(".m4a") || lower.endsWith(".mp4") -> "audio/mp4"
            lower.endsWith(".ogg") -> "audio/ogg"
            lower.endsWith(".aac") -> "audio/aac"
            else -> "text/csv"
        }
    }
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?,
                        selectionArgs: Array<out String>?): Int = 0
}
