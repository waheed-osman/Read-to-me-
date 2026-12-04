package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DocumentEntity::class, BookmarkEntity::class],
    version = 1,
    exportSchema = false
)
abstract class EqraliDatabase : RoomDatabase() {
    abstract fun documentDao(): DocumentDao
    abstract fun bookmarkDao(): BookmarkDao

    companion object {
        @Volatile
        private var INSTANCE: EqraliDatabase? = null

        fun getInstance(context: Context): EqraliDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    EqraliDatabase::class.java,
                    "eqrali_library.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
