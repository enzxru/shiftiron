package com.shiftiron.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object ImageStore {
    fun readAndCompress(context: Context, uri: Uri): String? {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (bytes.size > 20_000_000) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val longest = max(bounds.outWidth, bounds.outHeight)
        while (longest / sample > 960) sample *= 2
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample },
        ) ?: return null
        val scale = min(1f, 960f / max(decoded.width, decoded.height).coerceAtLeast(1))
        val width = max(1, (decoded.width * scale).roundToInt())
        val height = max(1, (decoded.height * scale).roundToInt())
        val scaled = if (width == decoded.width && height == decoded.height) {
            decoded
        } else {
            Bitmap.createScaledBitmap(decoded, width, height, true)
        }
        val output = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 72, output)
        if (scaled !== decoded) {
            scaled.recycle()
            decoded.recycle()
        } else {
            decoded.recycle()
        }
        val data = "data:image/jpeg;base64," + Base64.encodeToString(output.toByteArray(), Base64.NO_WRAP)
        return data.takeIf { it.length < 1_500_000 }
    }

    fun persist(context: Context, exerciseId: String, dataUrl: String?): String? {
        if (dataUrl.isNullOrBlank()) return null
        val comma = dataUrl.indexOf(',')
        if (comma < 0 || !dataUrl.startsWith("data:image")) return dataUrl
        val bytes = try {
            Base64.decode(dataUrl.substring(comma + 1), Base64.DEFAULT)
        } catch (_: Exception) {
            return null
        }
        val dir = File(context.filesDir, "demos").apply { mkdirs() }
        val file = File(dir, "$exerciseId.jpg")
        file.writeBytes(bytes)
        return "demos/$exerciseId.jpg"
    }

    fun delete(context: Context, ref: String?) {
        if (ref.isNullOrBlank() || ref.startsWith("data:")) return
        File(context.filesDir, ref).delete()
    }

    fun toDataUrl(context: Context, ref: String?): String? {
        if (ref.isNullOrBlank()) return null
        if (ref.startsWith("data:image")) return ref.takeIf { it.length < 1_500_000 }
        val file = File(context.filesDir, ref)
        if (!file.exists()) return null
        val bytes = file.readBytes()
        val data = "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        return data.takeIf { it.length < 1_500_000 }
    }

    fun bitmap(context: Context, ref: String?): ImageBitmap? {
        if (ref.isNullOrBlank()) return null
        val bytes = if (ref.startsWith("data:image")) {
            val comma = ref.indexOf(',')
            if (comma < 0) return null
            try {
                Base64.decode(ref.substring(comma + 1), Base64.DEFAULT)
            } catch (_: Exception) {
                return null
            }
        } else {
            val file = File(context.filesDir, ref)
            if (!file.exists()) return null
            file.readBytes()
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    }
}
