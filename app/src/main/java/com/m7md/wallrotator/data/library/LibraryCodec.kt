package com.m7md.wallrotator.data.library

import com.m7md.wallrotator.core.model.WallpaperItem
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

internal object LibraryCodec {
    private val json = Json { ignoreUnknownKeys = true }
    private val serializer = ListSerializer(WallpaperItem.serializer())

    fun decode(raw: String?): List<WallpaperItem> =
        if (raw.isNullOrBlank()) emptyList()
        else runCatching { json.decodeFromString(serializer, raw) }.getOrDefault(emptyList())

    fun encode(items: List<WallpaperItem>): String = json.encodeToString(serializer, items)
}
