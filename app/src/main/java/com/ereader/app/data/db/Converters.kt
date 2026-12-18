package com.ereader.app.data.db

import androidx.room.TypeConverter
import com.ereader.app.data.model.BookFormat

class Converters {
    @TypeConverter
    fun formatToString(value: BookFormat): String = value.name

    @TypeConverter
    fun stringToFormat(value: String): BookFormat =
        runCatching { BookFormat.valueOf(value) }.getOrDefault(BookFormat.UNKNOWN)
}
