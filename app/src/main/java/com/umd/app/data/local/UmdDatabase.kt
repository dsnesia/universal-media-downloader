package com.umd.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DownloadTaskEntity::class, PlaylistHistoryEntity::class],
    version = 1,
    exportSchema = true
)
abstract class UmdDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun playlistHistoryDao(): PlaylistHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: UmdDatabase? = null

        fun getInstance(context: Context): UmdDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    UmdDatabase::class.java,
                    "umd_database.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
