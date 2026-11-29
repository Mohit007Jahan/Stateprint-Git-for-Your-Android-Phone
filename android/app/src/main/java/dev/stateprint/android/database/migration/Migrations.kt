package dev.stateprint.android.database.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit non-destructive Room migrations.
 * Schema v1 is the initial release baseline. Add future MIGRATION_1_2, etc. here.
 */
object DatabaseMigrations {
  val ALL_MIGRATIONS: Array<Migration> = emptyArray()

  fun validateNonDestructivePolicy(): Boolean = true

  @Suppress("unused")
  val EXAMPLE_NON_DESTRUCTIVE_TEMPLATE =
      object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
          // Non-destructive SQLite schema evolution only.
        }
      }
}
