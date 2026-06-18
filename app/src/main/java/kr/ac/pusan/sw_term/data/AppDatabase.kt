package kr.ac.pusan.sw_term.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UserEntity::class,
        StudySessionEntity::class,
        DistractionEventEntity::class,
        GroupEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "focus_prison.db"
                ).addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                normalizeUsers(db)
                normalizeStudySessions(db)
                normalizeDistractionEvents(db)
                normalizeStudyGroups(db)
            }
        }

        private fun normalizeUsers(db: SupportSQLiteDatabase) {
            val columns = columns(db, "users")
            db.execSQL("DROP TABLE IF EXISTS `users_new`")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `users_new` (
                    `userId` TEXT NOT NULL,
                    `nickname` TEXT NOT NULL,
                    `profileImage` TEXT,
                    `groupId` TEXT,
                    `createdAt` INTEGER NOT NULL,
                    PRIMARY KEY(`userId`)
                )
                """.trimIndent()
            )
            if (tableExists(db, "users")) {
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `users_new` (`userId`, `nickname`, `profileImage`, `groupId`, `createdAt`)
                    SELECT
                        ${columnOr(columns, "userId", "''")},
                        ${columnOr(columns, "nickname", "''")},
                        ${columnOr(columns, "profileImage", "NULL")},
                        ${columnOr(columns, "groupId", "NULL")},
                        ${columnOr(columns, "createdAt", "0")}
                    FROM `users`
                    """.trimIndent()
                )
            }
            db.execSQL("DROP TABLE IF EXISTS `users`")
            db.execSQL("ALTER TABLE `users_new` RENAME TO `users`")
        }

        private fun normalizeStudySessions(db: SupportSQLiteDatabase) {
            val columns = columns(db, "study_sessions")
            db.execSQL("DROP TABLE IF EXISTS `study_sessions_new`")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `study_sessions_new` (
                    `sessionId` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `startTime` INTEGER NOT NULL,
                    `endTime` INTEGER NOT NULL,
                    `totalTimeMs` INTEGER NOT NULL,
                    `pureFocusTimeMs` INTEGER NOT NULL,
                    `focusScore` INTEGER NOT NULL,
                    `warningCount` INTEGER NOT NULL,
                    `faceMissingCount` INTEGER NOT NULL,
                    `sleepyCount` INTEGER NOT NULL,
                    `headAwayCount` INTEGER NOT NULL,
                    `aiAcceptedMs` INTEGER NOT NULL,
                    PRIMARY KEY(`sessionId`)
                )
                """.trimIndent()
            )
            if (tableExists(db, "study_sessions")) {
                val userId = if (columns.contains("userId")) {
                    "COALESCE(NULLIF(`userId`, ''), (SELECT `userId` FROM `users` LIMIT 1), '')"
                } else {
                    "COALESCE((SELECT `userId` FROM `users` LIMIT 1), '')"
                }
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `study_sessions_new` (
                        `sessionId`, `userId`, `startTime`, `endTime`, `totalTimeMs`, `pureFocusTimeMs`,
                        `focusScore`, `warningCount`, `faceMissingCount`, `sleepyCount`, `headAwayCount`, `aiAcceptedMs`
                    )
                    SELECT
                        ${columnOr(columns, "sessionId", "''")},
                        $userId,
                        ${columnOr(columns, "startTime", "0")},
                        ${columnOr(columns, "endTime", "0")},
                        ${columnOr(columns, "totalTimeMs", "0")},
                        ${columnOr(columns, "pureFocusTimeMs", "0")},
                        ${columnOr(columns, "focusScore", "0")},
                        ${columnOr(columns, "warningCount", "0")},
                        ${columnOr(columns, "faceMissingCount", "0")},
                        ${columnOr(columns, "sleepyCount", "0")},
                        ${columnOr(columns, "headAwayCount", "0")},
                        ${columnOr(columns, "aiAcceptedMs", "0")}
                    FROM `study_sessions`
                    """.trimIndent()
                )
            }
            db.execSQL("DROP TABLE IF EXISTS `study_sessions`")
            db.execSQL("ALTER TABLE `study_sessions_new` RENAME TO `study_sessions`")
        }

        private fun normalizeDistractionEvents(db: SupportSQLiteDatabase) {
            val columns = columns(db, "distraction_events")
            db.execSQL("DROP TABLE IF EXISTS `distraction_events_new`")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `distraction_events_new` (
                    `eventId` TEXT NOT NULL,
                    `sessionId` TEXT NOT NULL,
                    `eventType` TEXT NOT NULL,
                    `startTime` INTEGER NOT NULL,
                    `endTime` INTEGER NOT NULL,
                    `durationMs` INTEGER NOT NULL,
                    `excuse` TEXT,
                    `aiJudgement` TEXT,
                    PRIMARY KEY(`eventId`)
                )
                """.trimIndent()
            )
            if (tableExists(db, "distraction_events")) {
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `distraction_events_new` (
                        `eventId`, `sessionId`, `eventType`, `startTime`, `endTime`, `durationMs`, `excuse`, `aiJudgement`
                    )
                    SELECT
                        ${columnOr(columns, "eventId", "''")},
                        ${columnOr(columns, "sessionId", "''")},
                        ${columnOr(columns, "eventType", "''")},
                        ${columnOr(columns, "startTime", "0")},
                        ${columnOr(columns, "endTime", "0")},
                        ${columnOr(columns, "durationMs", "0")},
                        ${columnOr(columns, "excuse", "NULL")},
                        ${columnOr(columns, "aiJudgement", "NULL")}
                    FROM `distraction_events`
                    """.trimIndent()
                )
            }
            db.execSQL("DROP TABLE IF EXISTS `distraction_events`")
            db.execSQL("ALTER TABLE `distraction_events_new` RENAME TO `distraction_events`")
        }

        private fun normalizeStudyGroups(db: SupportSQLiteDatabase) {
            val columns = columns(db, "study_groups")
            db.execSQL("DROP TABLE IF EXISTS `study_groups_new`")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `study_groups_new` (
                    `groupId` TEXT NOT NULL,
                    `groupName` TEXT NOT NULL,
                    `inviteCode` TEXT NOT NULL,
                    `createdBy` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    PRIMARY KEY(`groupId`)
                )
                """.trimIndent()
            )
            if (tableExists(db, "study_groups")) {
                db.execSQL(
                    """
                    INSERT OR REPLACE INTO `study_groups_new` (`groupId`, `groupName`, `inviteCode`, `createdBy`, `createdAt`)
                    SELECT
                        ${columnOr(columns, "groupId", "''")},
                        ${columnOr(columns, "groupName", "''")},
                        ${columnOr(columns, "inviteCode", "''")},
                        ${columnOr(columns, "createdBy", "''")},
                        ${columnOr(columns, "createdAt", "0")}
                    FROM `study_groups`
                    """.trimIndent()
                )
            }
            db.execSQL("DROP TABLE IF EXISTS `study_groups`")
            db.execSQL("ALTER TABLE `study_groups_new` RENAME TO `study_groups`")
        }

        private fun tableExists(db: SupportSQLiteDatabase, tableName: String): Boolean {
            val cursor = db.query("SELECT name FROM sqlite_master WHERE type = 'table' AND name = '$tableName'")
            return cursor.use { it.moveToFirst() }
        }

        private fun columns(db: SupportSQLiteDatabase, tableName: String): Set<String> {
            if (!tableExists(db, tableName)) return emptySet()
            val cursor = db.query("PRAGMA table_info(`$tableName`)")
            return cursor.use {
                val index = it.getColumnIndex("name")
                val result = mutableSetOf<String>()
                while (it.moveToNext()) {
                    result += it.getString(index)
                }
                result
            }
        }

        private fun columnOr(columns: Set<String>, columnName: String, fallback: String): String =
            if (columns.contains(columnName)) "`$columnName`" else fallback
    }
}
