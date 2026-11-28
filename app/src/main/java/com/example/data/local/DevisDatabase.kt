package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(entities = [DevisEntity::class], version = 1, exportSchema = false)
abstract class DevisDatabase : RoomDatabase() {
    abstract fun devisDao(): DevisDao

    companion object {
        @Volatile
        private var INSTANCE: DevisDatabase? = null

        fun getInstance(context: Context): DevisDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DevisDatabase::class.java,
                    "devis_vocal_offline.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
