package com.shiftiron.app.data

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * A copy of the training log in Downloads/ShiftIron. Uninstall leaves that folder
 * in place. Nothing here is sent off the phone.
 */
object LogArchive {
    const val FOLDER = "ShiftIron"
    const val FILE_NAME = "shiftiron-log.json"

    private const val TAG = "ShiftIron"
    private const val PREFS = "shiftiron-archive"
    private const val ASKED = "asked_files"

    fun shouldAsk(context: Context): Boolean {
        if (canWritePublic()) return false
        return !context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(ASKED, false)
    }

    fun markAsked(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(ASKED, true).apply()
    }

    fun ask(activity: Activity) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                val intent = android.content.Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
                intent.data = Uri.parse("package:${activity.packageName}")
                activity.startActivity(intent)
                return
            } catch (ex: RuntimeException) {
                Log.w(TAG, "App file-access screen did not open", ex)
            }
            try {
                activity.startActivity(android.content.Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
            } catch (ex: RuntimeException) {
                Log.w(TAG, "All-files screen did not open", ex)
            }
            return
        }
        activity.requestPermissions(
            arrayOf(
                android.Manifest.permission.READ_EXTERNAL_STORAGE,
                android.Manifest.permission.WRITE_EXTERNAL_STORAGE,
            ),
            41,
        )
    }

    fun read(context: Context): String? {
        val file = publicFile()
        if (file != null && file.isFile && file.canRead()) {
            try {
                return FileInputStream(file).use { readStream(it) }
            } catch (ex: Exception) {
                Log.w(TAG, "Could not read the Downloads log copy", ex)
            }
        }
        if (Build.VERSION.SDK_INT >= 29) return readMediaStore(context)
        return null
    }

    fun write(context: Context, json: String) {
        val bytes = json.toByteArray(Charsets.UTF_8)
        if (canWritePublic()) {
            writePublicFile(bytes)
            return
        }
        if (Build.VERSION.SDK_INT >= 29) writeMediaStore(context, bytes)
    }

    private fun canWritePublic(): Boolean {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager()
        val dir = publicDir() ?: return false
        return (dir.isDirectory || dir.mkdirs()) && dir.canWrite()
    }

    private fun publicDir(): File? {
        val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS) ?: return null
        return File(downloads, FOLDER)
    }

    private fun publicFile(): File? {
        val dir = publicDir() ?: return null
        return File(dir, FILE_NAME)
    }

    private fun writePublicFile(bytes: ByteArray) {
        val dir = publicDir() ?: return
        if (!dir.isDirectory && !dir.mkdirs()) return
        val dest = File(dir, FILE_NAME)
        val tmp = File(dir, "$FILE_NAME.tmp")
        val bak = File(dir, "$FILE_NAME.bak")
        try {
            FileOutputStream(tmp).use { out ->
                out.write(bytes)
                out.flush()
            }
        } catch (ex: Exception) {
            Log.w(TAG, "Could not write the Downloads log copy", ex)
            tmp.delete()
            return
        }
        if (bak.exists() && !bak.delete()) Log.w(TAG, "Could not clear the previous Downloads log copy")
        if (dest.exists() && !dest.renameTo(bak)) {
            Log.w(TAG, "Could not replace the Downloads log copy")
            tmp.delete()
            return
        }
        if (!tmp.renameTo(dest)) {
            Log.w(TAG, "Could not move the Downloads log copy into place")
            if (bak.exists() && !bak.renameTo(dest)) Log.w(TAG, "Could not restore the previous Downloads log copy")
            tmp.delete()
            return
        }
        if (bak.exists() && !bak.delete()) Log.w(TAG, "Could not remove the previous Downloads log copy")
    }

    private fun readMediaStore(context: Context): String? {
        if (Build.VERSION.SDK_INT < 29) return null
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Downloads._ID)
        val selection = "${MediaStore.Downloads.DISPLAY_NAME}=? AND ${MediaStore.Downloads.RELATIVE_PATH}=?"
        val args = arrayOf(FILE_NAME, Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER + "/")
        return try {
            context.contentResolver.query(collection, projection, selection, args, null)?.use { cursor ->
                if (!cursor.moveToFirst()) return null
                val uri = Uri.withAppendedPath(collection, cursor.getLong(0).toString())
                context.contentResolver.openInputStream(uri)?.use { readStream(it) }
            }
        } catch (ex: Exception) {
            Log.w(TAG, "Could not read the Downloads log copy", ex)
            null
        }
    }

    private fun writeMediaStore(context: Context, bytes: ByteArray) {
        if (Build.VERSION.SDK_INT < 29) return
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val relative = Environment.DIRECTORY_DOWNLOADS + "/" + FOLDER + "/"
        try {
            var existing = findDownload(resolver, collection, relative)
            if (existing == null) {
                val values = ContentValues()
                values.put(MediaStore.Downloads.DISPLAY_NAME, FILE_NAME)
                values.put(MediaStore.Downloads.MIME_TYPE, "application/json")
                values.put(MediaStore.Downloads.RELATIVE_PATH, relative)
                values.put(MediaStore.Downloads.IS_PENDING, 1)
                existing = resolver.insert(collection, values) ?: return
            }
            resolver.openOutputStream(existing, "w")?.use { it.write(bytes) } ?: return
            val done = ContentValues()
            done.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(existing, done, null, null)
        } catch (ex: Exception) {
            Log.w(TAG, "Could not write the Downloads log copy", ex)
        }
    }

    private fun findDownload(resolver: android.content.ContentResolver, collection: Uri, relative: String): Uri? {
        val projection = arrayOf(MediaStore.MediaColumns._ID)
        val selection = "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?"
        val args = arrayOf(FILE_NAME, relative)
        return try {
            resolver.query(collection, projection, selection, args, null)?.use { cursor ->
                if (!cursor.moveToFirst()) null
                else Uri.withAppendedPath(collection, cursor.getLong(0).toString())
            }
        } catch (ex: Exception) {
            null
        }
    }

    private fun readStream(input: java.io.InputStream): String {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        while (true) {
            val read = input.read(chunk)
            if (read == -1) break
            buffer.write(chunk, 0, read)
        }
        return buffer.toString(Charsets.UTF_8.name())
    }
}
