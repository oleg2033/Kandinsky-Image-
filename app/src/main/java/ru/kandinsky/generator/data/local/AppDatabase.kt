package ru.kandinsky.generator.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [GenerationEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun generationDao(): GenerationDao
}
