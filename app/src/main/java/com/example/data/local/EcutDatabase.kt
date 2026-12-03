package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.UUID

@Database(
    entities = [
        CourseEntity::class,
        CourseReminderEntity::class,
        GradeEntity::class,
        GrabTargetEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class EcutDatabase : RoomDatabase() {
    abstract fun ecutDao(): EcutDao

    companion object {
        /**
         * Explicit non-destructive migration v3 -> v4:
         * Adds cross-platform sync fields (`syncId`, `updatedAtMillis`, `deletedAtMillis`)
         * to `courses` and `course_reminders` and backfills unique UUID v4 values for existing rows.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                val now = System.currentTimeMillis()

                db.execSQL("ALTER TABLE courses ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE courses ADD COLUMN updatedAtMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE courses ADD COLUMN deletedAtMillis INTEGER")
                db.execSQL("ALTER TABLE courses ADD COLUMN updatedByDeviceId TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE course_reminders ADD COLUMN syncId TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE course_reminders ADD COLUMN updatedAtMillis INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE course_reminders ADD COLUMN deletedAtMillis INTEGER")
                db.execSQL("ALTER TABLE course_reminders ADD COLUMN updatedByDeviceId TEXT NOT NULL DEFAULT ''")

                // Backfill unique UUID v4 syncId & initial updatedAtMillis for existing courses
                val courseIds = mutableListOf<Long>()
                db.query("SELECT id FROM courses").use { cursor ->
                    while (cursor.moveToNext()) {
                        courseIds.add(cursor.getLong(0))
                    }
                }
                for (id in courseIds) {
                    val uid = UUID.randomUUID().toString().lowercase()
                    db.execSQL(
                        "UPDATE courses SET syncId = ?, updatedAtMillis = ? WHERE id = ?",
                        arrayOf<Any>(uid, now, id)
                    )
                }

                // Backfill unique UUID v4 syncId & preserve createdAt as initial updatedAtMillis for reminders
                val reminderRows = mutableListOf<Pair<Long, Long>>()
                db.query("SELECT id, createdAt FROM course_reminders").use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        val created = cursor.getLong(1)
                        reminderRows.add(id to (if (created > 0L) created else now))
                    }
                }
                for ((id, ts) in reminderRows) {
                    val uid = UUID.randomUUID().toString().lowercase()
                    db.execSQL(
                        "UPDATE course_reminders SET syncId = ?, updatedAtMillis = ? WHERE id = ?",
                        arrayOf<Any>(uid, ts, id)
                    )
                }
            }
        }

        @Volatile
        private var INSTANCE: EcutDatabase? = null

        fun getInstance(context: Context): EcutDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    EcutDatabase::class.java,
                    "ecut_toolkit_offline.db"
                )
                    .addMigrations(MIGRATION_3_4)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
