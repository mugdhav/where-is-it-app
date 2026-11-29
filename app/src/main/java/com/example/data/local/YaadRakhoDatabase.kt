package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [SavedItemEntity::class],
    version = 1,
    exportSchema = false
)
abstract class YaadRakhoDatabase : RoomDatabase() {
    abstract fun savedItemDao(): SavedItemDao

    companion object {
        @Volatile
        private var INSTANCE: YaadRakhoDatabase? = null

        fun getInstance(context: Context): YaadRakhoDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    YaadRakhoDatabase::class.java,
                    "yaad_rakho.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
