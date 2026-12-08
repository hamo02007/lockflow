package com.m7md.wallrotator.data.library

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import com.m7md.wallrotator.core.di.IoDispatcher
import com.m7md.wallrotator.core.model.ImportResult
import com.m7md.wallrotator.core.model.LibraryLimits
import com.m7md.wallrotator.core.model.MediaType
import com.m7md.wallrotator.core.model.WallpaperId
import com.m7md.wallrotator.core.model.WallpaperItem
import com.m7md.wallrotator.core.time.TimeSource
import com.m7md.wallrotator.data.settings.PreferenceKeys
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

@Singleton
class FileWallpaperLibrary @Inject constructor(
    @ApplicationContext context: Context,
    private val dataStore: DataStore<Preferences>,
    private val files: WallpaperFiles,
    private val time: TimeSource,
    @IoDispatcher private val io: CoroutineDispatcher,
) : WallpaperLibrary {

    private val resolver: ContentResolver = context.contentResolver
    private val importMutex = Mutex()

    private val safeData: Flow<Preferences> = dataStore.data.catch { error ->
        if (error is IOException) emit(emptyPreferences()) else throw error
    }

    override val items: Flow<List<WallpaperItem>> = safeData
        .map { LibraryCodec.decode(it[PreferenceKeys.LIBRARY_JSON]) }
        .distinctUntilChanged()

    override val current: Flow<WallpaperItem?> = safeData
        .map { prefs ->
            val list = LibraryCodec.decode(prefs[PreferenceKeys.LIBRARY_JSON])
            val name = prefs[PreferenceKeys.CURRENT_WALLPAPER_URI]?.let(WallpaperFiles::fileNameOf)
            list.firstOrNull { it.fileName == name } ?: list.firstOrNull()
        }
        .distinctUntilChanged()

    override fun fileOf(item: WallpaperItem): File = files.fileOf(item)

    override suspend fun import(uris: List<Uri>): ImportResult = withContext(io) {
        importMutex.withLock {
            val unique = uris.distinct()
            val existing = LibraryCodec.decode(dataStore.data.first()[PreferenceKeys.LIBRARY_JSON]).size
            val room = (LibraryLimits.MAX_ITEMS - existing).coerceAtLeast(0)
            val accepted = unique.take(room)

            var unsupported = 0
            var tooLarge = 0
            var failed = 0
            val staged = ArrayList<WallpaperItem>(accepted.size)
            for (uri in accepted) {
                when (val outcome = copyIn(uri)) {
                    is CopyOutcome.Copied -> staged += outcome.item
                    CopyOutcome.Unsupported -> unsupported++
                    CopyOutcome.TooLarge -> tooLarge++
                    CopyOutcome.Failed -> failed++
                }
            }

            var added = 0
            dataStore.edit { prefs ->
                val list = LibraryCodec.decode(prefs[PreferenceKeys.LIBRARY_JSON]).toMutableList()
                val space = (LibraryLimits.MAX_ITEMS - list.size).coerceAtLeast(0)
                val toAdd = staged.take(space)
                list += toAdd
                added = toAdd.size
                prefs[PreferenceKeys.LIBRARY_JSON] = LibraryCodec.encode(list)
                if (prefs[PreferenceKeys.CURRENT_WALLPAPER_URI] == null) {
                    toAdd.firstOrNull()?.let { prefs[PreferenceKeys.CURRENT_WALLPAPER_URI] = files.uriStringOf(it) }
                }
            }
            staged.drop(added).forEach { files.fileOf(it).delete() }

            ImportResult(
                added = added,
                skippedOverLimit = (unique.size - accepted.size) + (staged.size - added),
                unsupported = unsupported,
                tooLarge = tooLarge,
                failed = failed,
            )
        }
    }

    override suspend fun remove(id: WallpaperId) {
        withContext(io) {
            var removed: WallpaperItem? = null
            dataStore.edit { prefs ->
                val list = LibraryCodec.decode(prefs[PreferenceKeys.LIBRARY_JSON])
                val index = list.indexOfFirst { it.id == id }
                if (index >= 0) {
                    val target = list[index]
                    val rest = list.filterIndexed { i, _ -> i != index }
                    prefs[PreferenceKeys.LIBRARY_JSON] = LibraryCodec.encode(rest)
                    prefs[PreferenceKeys.SHUFFLE_BAG] = prefs[PreferenceKeys.SHUFFLE_BAG].orEmpty() - id.raw
                    val currentName = prefs[PreferenceKeys.CURRENT_WALLPAPER_URI]?.let(WallpaperFiles::fileNameOf)
                    if (currentName == target.fileName) {
                        if (rest.isEmpty()) {
                            prefs.remove(PreferenceKeys.CURRENT_WALLPAPER_URI)
                        } else {
                            prefs[PreferenceKeys.CURRENT_WALLPAPER_URI] =
                                files.uriStringOf(rest[index.coerceAtMost(rest.lastIndex)])
                        }
                    }
                    removed = target
                }
            }
            removed?.let { files.fileOf(it).delete() }
        }
    }

    override suspend fun reorder(ids: List<WallpaperId>) {
        withContext(io) {
            dataStore.edit { prefs ->
                val list = LibraryCodec.decode(prefs[PreferenceKeys.LIBRARY_JSON])
                val byId = list.associateBy { it.id }
                val wanted = ids.toSet()
                val ordered = ids.mapNotNull { byId[it] }
                val missing = list.filter { it.id !in wanted }
                prefs[PreferenceKeys.LIBRARY_JSON] = LibraryCodec.encode(ordered + missing)
            }
        }
    }

    override suspend fun setCurrent(id: WallpaperId) {
        withContext(io) {
            dataStore.edit { prefs ->
                val item = LibraryCodec.decode(prefs[PreferenceKeys.LIBRARY_JSON]).firstOrNull { it.id == id }
                if (item != null) prefs[PreferenceKeys.CURRENT_WALLPAPER_URI] = files.uriStringOf(item)
            }
        }
    }

    override suspend fun clear() {
        withContext(io) {
            importMutex.withLock {
                dataStore.edit { prefs ->
                    prefs[PreferenceKeys.LIBRARY_JSON] = LibraryCodec.encode(emptyList())
                    prefs.remove(PreferenceKeys.CURRENT_WALLPAPER_URI)
                    prefs.remove(PreferenceKeys.SHUFFLE_BAG)
                }
                files.deleteOrphans(emptySet())
            }
        }
    }

    private sealed interface CopyOutcome {
        data class Copied(val item: WallpaperItem) : CopyOutcome
        data object Unsupported : CopyOutcome
        data object TooLarge : CopyOutcome
        data object Failed : CopyOutcome
    }

    private class SizeLimitExceeded : IOException()

    private fun copyIn(uri: Uri): CopyOutcome {
        val mime = resolver.getType(uri)?.lowercase()
        val type = when {
            mime == null -> null
            mime.startsWith("image/") -> MediaType.IMAGE
            mime.startsWith("video/") -> MediaType.VIDEO
            else -> null
        }
        if (mime == null || type == null) return CopyOutcome.Unsupported

        val limit = if (type == MediaType.VIDEO) LibraryLimits.MAX_VIDEO_BYTES else LibraryLimits.MAX_IMAGE_BYTES
        val declaredSize = querySize(uri)
        if (declaredSize != null && declaredSize > limit) return CopyOutcome.TooLarge

        val id = WallpaperId(UUID.randomUUID().toString().replace("-", "").take(ID_LENGTH))
        val target = files.newFile("${id.raw}.${extensionFor(mime, type)}")
        val partial = File(target.path + PARTIAL_SUFFIX)

        return try {
            val opened = resolver.openInputStream(uri) ?: return CopyOutcome.Failed
            opened.use { input -> partial.outputStream().use { output -> copyLimited(input, output, limit) } }

            val durationMs = when (type) {
                MediaType.IMAGE -> if (MediaInspector.isDecodableImage(partial)) 0L else null
                MediaType.VIDEO -> MediaInspector.videoDurationMs(partial)
            }
            when {
                durationMs == null -> {
                    partial.delete()
                    CopyOutcome.Unsupported
                }
                !partial.renameTo(target) -> {
                    partial.delete()
                    CopyOutcome.Failed
                }
                else -> CopyOutcome.Copied(
                    WallpaperItem(
                        id = id,
                        type = type,
                        fileName = target.name,
                        addedAt = time.nowMillis(),
                        durationMs = durationMs,
                    ),
                )
            }
        } catch (_: SizeLimitExceeded) {
            partial.delete()
            CopyOutcome.TooLarge
        } catch (_: IOException) {
            partial.delete()
            CopyOutcome.Failed
        } catch (_: SecurityException) {
            partial.delete()
            CopyOutcome.Failed
        }
    }

    private fun copyLimited(input: InputStream, output: OutputStream, limit: Long) {
        val buffer = ByteArray(BUFFER_SIZE)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) throw SizeLimitExceeded()
            output.write(buffer, 0, read)
        }
    }

    private fun querySize(uri: Uri): Long? = try {
        resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getLong(0) else null
        }
    } catch (_: RuntimeException) {
        null
    }

    private fun extensionFor(mime: String, type: MediaType): String =
        when (mime) {
            "image/jpeg", "image/jpg" -> "jpg"
            "image/png" -> "png"
            "image/webp" -> "webp"
            "video/mp4" -> "mp4"
            "video/webm" -> "webm"
            else -> MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
                ?: if (type == MediaType.VIDEO) "mp4" else "img"
        }

    private companion object {
        const val ID_LENGTH = 20
        const val BUFFER_SIZE = 64 * 1024
        const val PARTIAL_SUFFIX = ".part"
    }
}
