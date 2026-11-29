package dev.stateprint.android.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import dev.stateprint.android.database.dao.ActivityDao
import dev.stateprint.android.database.dao.DeviceProfileDao
import dev.stateprint.android.database.dao.RestoreDao
import dev.stateprint.android.database.dao.SnapshotDao
import dev.stateprint.android.database.entity.ActivityEntity
import dev.stateprint.android.database.entity.DeviceProfileEntity
import dev.stateprint.android.database.entity.RestoreOperationEntity
import dev.stateprint.android.database.entity.RestoreSessionEntity
import dev.stateprint.android.database.entity.SnapshotCategoryEntity
import dev.stateprint.android.database.entity.SnapshotEntity
import dev.stateprint.android.database.entity.SnapshotPayloadEntity
import dev.stateprint.android.database.entity.SnapshotTagEntity
import dev.stateprint.android.database.migration.DatabaseMigrations

@Database(
    entities = [
      DeviceProfileEntity::class,
      SnapshotEntity::class,
      SnapshotCategoryEntity::class,
      SnapshotPayloadEntity::class,
      SnapshotTagEntity::class,
      RestoreSessionEntity::class,
      RestoreOperationEntity::class,
      ActivityEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class StateprintDatabase : RoomDatabase() {
  abstract fun deviceProfileDao(): DeviceProfileDao

  abstract fun snapshotDao(): SnapshotDao

  abstract fun restoreDao(): RestoreDao

  abstract fun activityDao(): ActivityDao

  companion object {
    const val DATABASE_NAME = "stateprint_v1.db"
    const val SCHEMA_VERSION = 1

    @Volatile private var instance: StateprintDatabase? = null

    fun getInstance(context: Context): StateprintDatabase {
      return instance
          ?: synchronized(this) {
            instance
                ?: Room.databaseBuilder(
                        context.applicationContext,
                        StateprintDatabase::class.java,
                        DATABASE_NAME,
                    )
                    .addMigrations(*DatabaseMigrations.ALL_MIGRATIONS)
                    .build()
                    .also { instance = it }
          }
    }
  }
}
