package com.relexica.db.converters

import androidx.room.TypeConverter
import com.relexica.db.GameMode

class GameModeTypeConverter {

    @TypeConverter
    fun fromType(value: GameMode.Type): String {
        return value.name
    }

    @TypeConverter
    fun toType(value: String): GameMode.Type {
        return GameMode.Type.valueOf(value)
    }

}