package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.example.data.model.RadioStationEntity
import com.example.data.model.StationCategory
import com.example.data.model.SyncStatus

class RadioTypeConverters {
    @TypeConverter
    fun fromCategory(value: StationCategory): String = value.name

    @TypeConverter
    fun toCategory(value: String): StationCategory =
        runCatching { StationCategory.valueOf(value) }.getOrDefault(StationCategory.VIETNAM_DOMESTIC)

    @TypeConverter
    fun fromSyncStatus(value: SyncStatus): String = value.name

    @TypeConverter
    fun toSyncStatus(value: String): SyncStatus =
        runCatching { SyncStatus.valueOf(value) }.getOrDefault(SyncStatus.PENDING)
}

@Database(
    entities = [RadioStationEntity::class],
    version = 2,
    exportSchema = false,
)
@TypeConverters(RadioTypeConverters::class)
abstract class RadioDatabase : RoomDatabase() {
    abstract fun radioStationDao(): RadioStationDao

    companion object {
        @Volatile
        private var INSTANCE: RadioDatabase? = null

        fun getInstance(context: Context): RadioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    RadioDatabase::class.java,
                    "song_dai_radio.db",
                ).fallbackToDestructiveMigration(dropAllTables = true).build().also { INSTANCE = it }
            }
        }
    }
}
