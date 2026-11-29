package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

object PhotoStorageHelper {

    private const val MAX_WIDTH_PX = 800
    private const val JPEG_QUALITY = 75

    fun createTempCaptureFile(context: Context): File {
        val cacheDir = File(context.cacheDir, "raw_captures").apply { mkdirs() }
        return File(cacheDir, "raw_${System.currentTimeMillis()}.jpg")
    }

    suspend fun saveResizedJpeg(
        context: Context,
        sourceFile: File,
        maxWidthPx: Int = MAX_WIDTH_PX,
        quality: Int = JPEG_QUALITY
    ): File = withContext(Dispatchers.IO) {
        val photosDir = File(context.filesDir, "photos").apply { mkdirs() }
        val outputFile = File(photosDir, "item_${System.currentTimeMillis()}.jpg")

        val orientation = runCatching {
            ExifInterface(sourceFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)

        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(sourceFile.absolutePath, boundsOptions)

        val sampleSize = calculateInSampleSize(
            rawWidth = boundsOptions.outWidth,
            rawHeight = boundsOptions.outHeight,
            targetSize = maxWidthPx * 2
        )

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOptions)
            ?: throw IllegalStateException("Unable to decode captured photo")

        val orientedBitmap = applyExifOrientation(decoded, orientation)
        if (orientedBitmap !== decoded) {
            decoded.recycle()
        }

        val finalBitmap = if (orientedBitmap.width > maxWidthPx) {
            val scale = maxWidthPx.toFloat() / orientedBitmap.width.toFloat()
            val targetHeight = (orientedBitmap.height * scale).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(orientedBitmap, maxWidthPx, targetHeight, true).also {
                if (it !== orientedBitmap) {
                    orientedBitmap.recycle()
                }
            }
        } else {
            orientedBitmap
        }

        try {
            FileOutputStream(outputFile).use { fos ->
                finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality, fos)
                fos.flush()
            }
        } finally {
            finalBitmap.recycle()
            runCatching { sourceFile.delete() }
        }

        outputFile
    }

    private fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, targetSize: Int): Int {
        var inSampleSize = 1
        if (rawWidth <= 0 || rawHeight <= 0) return inSampleSize
        val largest = maxOf(rawWidth, rawHeight)
        while (largest / inSampleSize > targetSize) {
            inSampleSize *= 2
        }
        return inSampleSize.coerceAtLeast(1)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.preScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.preScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
