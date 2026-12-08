package com.m7md.wallrotator.data.library

import android.content.Context
import android.net.Uri
import com.m7md.wallrotator.core.model.WallpaperItem
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** Owns the on-disk folder context.filesDir/wallpapers/ (skill §2). */
@Singleton
class WallpaperFiles @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    val directory: File by lazy { File(context.filesDir, DIRECTORY).apply { mkdirs() } }

    fun fileOf(item: WallpaperItem): File = File(directory, item.fileName)

    fun newFile(fileName: String): File = File(directory, fileName)

    fun uriStringOf(item: WallpaperItem): String = Uri.fromFile(fileOf(item)).toString()

    fun deleteOrphans(keepFileNames: Set<String>) {
        directory.listFiles()?.forEach { file ->
            if (file.name !in keepFileNames) file.delete()
        }
    }

    companion object {
        const val DIRECTORY: String = "wallpapers"

        fun fileNameOf(uriString: String): String = uriString.substringAfterLast('/')
    }
}
