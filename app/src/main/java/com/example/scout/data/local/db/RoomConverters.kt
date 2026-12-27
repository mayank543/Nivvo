package com.example.scout.data.local.db

import androidx.room.TypeConverter
import com.example.scout.domain.model.WishlistPriority

class RoomConverters {

    @TypeConverter
    fun encodeStringList(values: List<String>): String = StringListCodec.encode(values)

    @TypeConverter
    fun decodeStringList(encoded: String): List<String> = StringListCodec.decode(encoded)

    @TypeConverter
    fun encodePriority(priority: WishlistPriority): String = priority.name

    @TypeConverter
    fun decodePriority(name: String): WishlistPriority =
        WishlistPriority.entries.firstOrNull { it.name == name } ?: WishlistPriority.MEDIUM
}
