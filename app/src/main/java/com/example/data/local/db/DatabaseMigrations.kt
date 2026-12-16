package com.example.data.local.db

import androidx.room.migration.Migration

/**
 * Central non-destructive Room migration registry.
 *
 * Every schema increment from version 1 onward must register an explicit [Migration]
 * in [ALL_MIGRATIONS] and export its JSON schema under `app/schemas/` so automated
 * migration tests can verify data preservation without destructive fallbacks.
 */
object DatabaseMigrations {
  val ALL_MIGRATIONS: Array<Migration> = emptyArray()
}
