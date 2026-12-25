package com.officestock.app.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.math.max
import kotlin.math.roundToInt

object PhotoUtils {
    private const val MAX_DIMENSION = 720
    private const val MAX_UPLOAD_BYTES = 220_000

    fun getPhotoDir(context: Context): File {
        return File(context.filesDir, "photos").apply { mkdirs() }
    }

    fun getPhotoFile(context: Context, photoId: String): File {
        return File(getPhotoDir(context), "$photoId.jpg")
    }

    fun createTempCameraFile(context: Context): File {
        val dir = File(context.cacheDir, "camera").apply { mkdirs() }
        return File(dir, "capture_${System.currentTimeMillis()}.jpg")
    }

    suspend fun compressAndSaveUri(
        context: Context,
        uri: Uri,
        photoId: String = "ph_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    ): Pair<String, ByteArray>? = withContext(Dispatchers.IO) {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@withContext null
        compressAndSaveBytes(context, bytes, photoId)
    }

    suspend fun compressAndSaveBytes(
        context: Context,
        rawBytes: ByteArray,
        photoId: String = "ph_${UUID.randomUUID().toString().replace("-", "").take(16)}"
    ): Pair<String, ByteArray>? = withContext(Dispatchers.IO) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null

        var sampleSize = 1
        val maxSide = max(bounds.outWidth, bounds.outHeight)
        while (maxSide / sampleSize > MAX_DIMENSION * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts) ?: return@withContext null
        val rotated = applyExifRotation(decoded, rawBytes)
        val scaled = scaleDownIfNeeded(rotated, MAX_DIMENSION)
        if (rotated !== decoded) decoded.recycle()
        if (scaled !== rotated) rotated.recycle()

        val out = ByteArrayOutputStream()
        var quality = 80
        var compressed: ByteArray
        do {
            out.reset()
            scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
            compressed = out.toByteArray()
            quality -= 10
        } while (compressed.size > MAX_UPLOAD_BYTES && quality >= 35)
        scaled.recycle()

        val target = getPhotoFile(context, photoId)
        target.writeBytes(compressed)
        photoId to compressed
    }

    private fun applyExifRotation(bitmap: Bitmap, rawBytes: ByteArray): Bitmap {
        val orientation = runCatching {
            ExifInterface(rawBytes.inputStream()).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleDownIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = max(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
    }
}
