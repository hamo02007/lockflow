package com.m7md.wallrotator.data.library

import android.net.Uri
import com.m7md.wallrotator.core.model.ImportResult
import com.m7md.wallrotator.core.model.WallpaperId
import com.m7md.wallrotator.core.model.WallpaperItem
import java.io.File
import kotlinx.coroutines.flow.Flow

interface WallpaperLibrary {
    val items: Flow<List<WallpaperItem>>

    /** The wallpaper the lock screen should show right now (null when the library is empty). */
    val current: Flow<WallpaperItem?>

    fun fileOf(item: WallpaperItem): File

    suspend fun import(uris: List<Uri>): ImportResult

    suspend fun remove(id: WallpaperId)

    suspend fun reorder(ids: List<WallpaperId>)

    suspend fun setCurrent(id: WallpaperId)

    suspend fun clear()
}
