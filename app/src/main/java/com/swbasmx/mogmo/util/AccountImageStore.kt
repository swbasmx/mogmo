package com.swbasmx.mogmo.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import java.io.FileOutputStream
import android.net.Uri
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import java.io.File
import java.util.UUID

object AccountImageStore {

    private const val MAX_BYTES = 5L * 1024L * 1024L

    fun copyToInternal(context: Context, uri: Uri): String? {
        val dir = File(context.filesDir, "account_images").apply { mkdirs() }
        val temp = File(dir, "account_${UUID.randomUUID()}.tmp")
        val target = File(dir, "account_${UUID.randomUUID()}.jpg")
        return try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > MAX_BYTES) return null
                        output.write(buffer, 0, count)
                    }
                }
            } ?: return null
            val decoded = decodeSampled(temp, 512) ?: return null
            val scaled = if (decoded.width > 512 || decoded.height > 512) {
                val ratio = minOf(512f / decoded.width, 512f / decoded.height)
                Bitmap.createScaledBitmap(
                    decoded,
                    (decoded.width * ratio).toInt().coerceAtLeast(1),
                    (decoded.height * ratio).toInt().coerceAtLeast(1),
                    true
                ).also { if (it !== decoded) decoded.recycle() }
            } else decoded
            FileOutputStream(target).use { output ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 85, output)
            }
            scaled.recycle()
            target.takeIf { it.length() > 0 }?.absolutePath
        } catch (_: Exception) {
            target.delete()
            null
        } finally {
            temp.delete()
        }
    }

    fun delete(path: String?) {
        if (!path.isNullOrBlank()) {
            try {
                File(path).delete()
            } catch (_: Exception) {
            }
        }
    }

    fun loadRounded(context: Context, path: String?, cornerDp: Int): Drawable? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists()) return null
        val bitmap = decodeSampled(file, 512) ?: return null
        return RoundedBitmapDrawableFactory.create(context.resources, bitmap).apply {
            setAntiAlias(true)
            cornerRadius = cornerDp * context.resources.displayMetrics.density
        }
    }

    private fun decodeSampled(file: File, maxSize: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / sample > maxSize || bounds.outHeight / sample > maxSize) {
                sample *= 2
            }
            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            BitmapFactory.decodeFile(file.absolutePath, options)
        } catch (_: Exception) {
            null
        }
    }
}
