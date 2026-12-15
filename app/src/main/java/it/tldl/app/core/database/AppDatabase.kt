package it.tldl.app.core.database

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [TranscriptionEntity::class], version = 1, exportSchema = true)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transcriptionDao(): TranscriptionDao
}
