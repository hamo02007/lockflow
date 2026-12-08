package com.m7md.wallrotator.core.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

/** Stable identifier of a wallpaper stored inside filesDir/wallpapers/. */
@JvmInline
@Serializable
value class WallpaperId(val raw: String)

@Serializable
enum class MediaType { IMAGE, VIDEO }

/** One entry of the carousel. [fileName] is relative to filesDir/wallpapers/. */
@Immutable
@Serializable
data class WallpaperItem(
    val id: WallpaperId,
    val type: MediaType,
    val fileName: String,
    val addedAt: Long,
    val durationMs: Long = 0L,
)

object LibraryLimits {
    const val MIN_ITEMS: Int = 3
    const val MAX_ITEMS: Int = 100
    const val MAX_IMAGE_BYTES: Long = 40L * 1024L * 1024L
    const val MAX_VIDEO_BYTES: Long = 200L * 1024L * 1024L
}

@Immutable
data class ImportResult(
    val added: Int,
    val skippedOverLimit: Int,
    val unsupported: Int,
    val tooLarge: Int,
    val failed: Int,
)
