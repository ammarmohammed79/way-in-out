package com.wayinout.app

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

class CameraFileProvider : ContentProvider() {

    companion object {
        const val AUTHORITY = "com.wayinout.app.camera"

        fun getCaptureUri(fileName: String): Uri = Uri.Builder()
            .scheme("content")
            .authority(AUTHORITY)
            .appendPath(fileName)
            .build()

        fun getCaptureFile(context: Context, fileName: String): File {
            val dir = File(context.cacheDir, "camera")
            if (!dir.exists()) dir.mkdirs()
            val safeName = File(fileName).name
            return File(dir, safeName)
        }
    }

    override fun onCreate(): Boolean = true

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val ctx = context ?: throw FileNotFoundException("No context")
        val seg = uri.lastPathSegment ?: throw FileNotFoundException("Invalid URI")
        val file = getCaptureFile(ctx, seg)
        val pfdMode = ParcelFileDescriptor.parseMode(mode)
        if (mode.contains("w")) {
            try {
                if (!file.exists()) file.createNewFile()
            } catch (_: IOException) {
                throw FileNotFoundException("Could not create capture file")
            }
        }
        return ParcelFileDescriptor.open(file, pfdMode)
    }

    override fun getType(uri: Uri): String {
        val seg = uri.lastPathSegment ?: return "image/jpeg"
        return when {
            seg.endsWith(".pdf", ignoreCase = true) -> "application/pdf"
            seg.endsWith(".json", ignoreCase = true) -> "application/json"
            else -> "image/jpeg"
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        val ctx = context ?: return null
        val seg = uri.lastPathSegment ?: return null
        val file = getCaptureFile(ctx, seg)
        val cols = projection ?: arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val cursor = MatrixCursor(cols, 1)
        val row = Array<Any?>(cols.size) { i ->
            when (cols[i]) {
                OpenableColumns.DISPLAY_NAME -> file.name
                OpenableColumns.SIZE -> if (file.exists()) file.length() else 0L
                else -> null
            }
        }
        cursor.addRow(row)
        return cursor
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
