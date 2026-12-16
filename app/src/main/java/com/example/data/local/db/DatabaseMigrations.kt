package com.example.data.local.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Central non-destructive Room migration registry.
 *
 * Every schema increment from version 1 onward must register an explicit [Migration]
 * in [ALL_MIGRATIONS] and export its JSON schema under `app/schemas/` so automated
 * migration tests verify data preservation without destructive fallbacks.
 */
object DatabaseMigrations {

  val MIGRATION_1_2 =
    object : Migration(1, 2) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `media_items` ADD COLUMN `thumbnail_path` TEXT")
        db.execSQL(
          """
          CREATE TABLE IF NOT EXISTS `media_folders` (
            `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
            `tree_uri` TEXT NOT NULL,
            `display_name` TEXT NOT NULL,
            `added_at` INTEGER NOT NULL,
            `last_scanned_at` INTEGER,
            `status` TEXT NOT NULL,
            `item_count` INTEGER NOT NULL
          )
          """.trimIndent()
        )
        db.execSQL(
          "CREATE UNIQUE INDEX IF NOT EXISTS `index_media_folders_tree_uri` ON `media_folders` (`tree_uri`)"
        )
      }
    }

  val MIGRATION_2_3 =
    object : Migration(2, 3) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `media_items` ADD COLUMN `folder_order` INTEGER NOT NULL DEFAULT 0")
      }
    }

  val MIGRATION_3_4 =
    object : Migration(3, 4) {
      override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `media_items` ADD COLUMN `folder_path` TEXT NOT NULL DEFAULT ''")
      }
    }

  val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
}
