package com.lumenvid.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [ProfileEntity::class], version = 2, exportSchema = false)
abstract class LumenvidDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao

    companion object {
        @Volatile
        private var INSTANCE: LumenvidDatabase? = null

        fun getDatabase(context: Context): LumenvidDatabase {
            return INSTANCE ?: synchronized(this) {
                Room.databaseBuilder(
                    context.applicationContext,
                    LumenvidDatabase::class.java,
                    "lumenvid_database"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
