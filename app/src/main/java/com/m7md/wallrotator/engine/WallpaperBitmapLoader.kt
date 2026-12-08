package com.m7md.wallrotator.engine

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.IOException
import kotlin.math.max

/**
 * Decodes wallpapers to exactly the surface size (center-crop), honouring EXIF rotation.
 * Every function is blocking — call from Dispatchers.IO only.
 */
object WallpaperBitmapLoader {

    fun loadImage(file: File, width: Int, height: Int): Bitmap? {
        if (!file.exists() || width <= 0 || height <= 0) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val rotation = exifRotation(file)
        val sideways = rotation == 90 || rotation == 270
        val sourceWidth = if (sideways) bounds.outHeight else bounds.outWidth
        val sourceHeight = if (sideways) bounds.outWidth else bounds.outHeight

        var sample = 1
        while (sourceWidth / (sample * 2) >= width && sourceHeight / (sample * 2) >= height) sample *= 2
        val decoded = try {
            BitmapFactory.decodeFile(
                file.path,
                BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            )
        } catch (_: OutOfMemoryError) {
            null
        } ?: return null
        return centerCrop(decoded, width, height, rotation)
    }

    /** First frame of a video — used on API < 29 and as fallback when video playback fails. */
    fun loadVideoPoster(file: File, width: Int, height: Int): Bitmap? {
        if (!file.exists() || width <= 0 || height <= 0) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.path)
            val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                retriever.getScaledFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, width, height)
            } else {
                retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            }
            frame?.let { centerCrop(it, width, height, 0) }
        } catch (_: RuntimeException) {
            null
        } finally {
            runCatching { retriever.release() }
        }
    }

    /** Small copy used for WallpaperColors (system text contrast / Material You). */
    fun colorSample(source: Bitmap): Bitmap? = runCatching {
        Bitmap.createScaledBitmap(source, COLOR_SAMPLE_WIDTH, COLOR_SAMPLE_HEIGHT, true)
    }.getOrNull()

    private fun centerCrop(source: Bitmap, width: Int, height: Int, rotation: Int): Bitmap {
        val sideways = rotation == 90 || rotation == 270
        val rotatedWidth = if (sideways) source.height else source.width
        val rotatedHeight = if (sideways) source.width else source.height
        val scale = max(width / rotatedWidth.toFloat(), height / rotatedHeight.toFloat())

        val matrix = Matrix().apply {
            postTranslate(-source.width / 2f, -source.height / 2f)
            postRotate(rotation.toFloat())
            postScale(scale, scale)
            postTranslate(width / 2f, height / 2f)
        }
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        Canvas(output).drawBitmap(source, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        if (output !== source) source.recycle()
        return output
    }

    private fun exifRotation(file: File): Int = try {
        ExifInterface(file).rotationDegrees
    } catch (_: IOException) {
        0
    } catch (_: RuntimeException) {
        0
    }

    private const val COLOR_SAMPLE_WIDTH = 112
    private const val COLOR_SAMPLE_HEIGHT = 200
}
