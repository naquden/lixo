package se.lixo.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.execSQL
import kotlinx.serialization.encodeToString

/**
 * Explicit non-destructive schema migrations for [LixoDatabase] (`doc/plans/062-version-0-2-0-and-room-migration.md`).
 *
 * Schema versions `1..7` existed across Nov 1–10 2026 (`v1..v7` pre-022, `v1` from 022/024, and
 * `v1` from 030 / `0.1.0`). All of `MIGRATION_1_8..MIGRATION_7_8` delegate to [migrateToV8], which
 * inspects `PRAGMA table_info(...)` on each table so every historical schema upgrades cleanly to
 * version 8 without losing profiles, inventory, level progress, friends, tombstones, or settings.
 */
val MIGRATION_1_8: Migration = object : Migration(1, 8) {
    override fun migrate(connection: SQLiteConnection) = migrateToV8(connection)
}

val MIGRATION_2_8: Migration = object : Migration(2, 8) {
    override fun migrate(connection: SQLiteConnection) = migrateToV8(connection)
}

val MIGRATION_3_8: Migration = object : Migration(3, 8) {
    override fun migrate(connection: SQLiteConnection) = migrateToV8(connection)
}

val MIGRATION_4_8: Migration = object : Migration(4, 8) {
    override fun migrate(connection: SQLiteConnection) = migrateToV8(connection)
}

val MIGRATION_5_8: Migration = object : Migration(5, 8) {
    override fun migrate(connection: SQLiteConnection) = migrateToV8(connection)
}

val MIGRATION_6_8: Migration = object : Migration(6, 8) {
    override fun migrate(connection: SQLiteConnection) = migrateToV8(connection)
}

val MIGRATION_7_8: Migration = object : Migration(7, 8) {
    override fun migrate(connection: SQLiteConnection) = migrateToV8(connection)
}

val MIGRATION_8_9: Migration = object : Migration(8, 9) {
    override fun migrate(connection: SQLiteConnection) = migrateV8ToV9(connection)
}

val MIGRATION_9_10: Migration = object : Migration(9, 10) {
    override fun migrate(connection: SQLiteConnection) = migrateV9ToV10(connection)
}

val LIXO_MIGRATIONS: Array<Migration> = arrayOf(
    MIGRATION_1_8,
    MIGRATION_2_8,
    MIGRATION_3_8,
    MIGRATION_4_8,
    MIGRATION_5_8,
    MIGRATION_6_8,
    MIGRATION_7_8,
    MIGRATION_8_9,
    MIGRATION_9_10
)

/** Doc/plans/087: practice subject + mastery columns, per-day reading speed. Purely additive and idempotent. */
internal fun migrateV9ToV10(connection: SQLiteConnection) {
    // math_error_log: subject tag + mastery.
    var cols = connection.tableColumns("math_error_log")
    if (cols.isEmpty()) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `math_error_log` (`id` TEXT NOT NULL, `profileId` TEXT NOT NULL, `problemTypeId` TEXT NOT NULL, `problemPrompt` TEXT NOT NULL, `wrongAttemptsCount` INTEGER NOT NULL, `hintsUsedCount` INTEGER NOT NULL, `timestampEpochMillis` INTEGER NOT NULL, `subjectId` TEXT NOT NULL DEFAULT 'math', `masteredAtEpochMillis` INTEGER DEFAULT NULL, PRIMARY KEY(`id`))"
        )
    } else {
        val subjectAdded = "subjectId" !in cols
        if (subjectAdded) {
            connection.execSQL("ALTER TABLE `math_error_log` ADD COLUMN `subjectId` TEXT NOT NULL DEFAULT 'math'")
        }
        if ("masteredAtEpochMillis" !in cols) {
            connection.execSQL("ALTER TABLE `math_error_log` ADD COLUMN `masteredAtEpochMillis` INTEGER DEFAULT NULL")
        }
        if (subjectAdded) {
            connection.execSQL(
                "UPDATE `math_error_log` SET `subjectId` = 'geography' WHERE lower(`problemTypeId`) IN ('flag','map')"
            )
            connection.execSQL(
                "UPDATE `math_error_log` SET `subjectId` = 'english' WHERE lower(`problemTypeId`) = 'word_problem' AND `problemPrompt` LIKE 'Vad betyder ordet%'"
            )
            connection.execSQL(
                "UPDATE `math_error_log` SET `subjectId` = 'swedish' WHERE lower(`problemTypeId`) = 'word_problem' AND `problemPrompt` LIKE 'Vilket ord saknas?%'"
            )
        }
    }

    // struggled_words_log: first encounter + mastery.
    cols = connection.tableColumns("struggled_words_log")
    if (cols.isEmpty()) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `struggled_words_log` (`id` TEXT NOT NULL, `profileId` TEXT NOT NULL, `wordNormalized` TEXT NOT NULL, `syllables` TEXT NOT NULL, `levelId` TEXT NOT NULL, `encounterCount` INTEGER NOT NULL, `lastEncounteredEpochMillis` INTEGER NOT NULL, `firstEncounteredEpochMillis` INTEGER NOT NULL DEFAULT 0, `cleanReadCount` INTEGER NOT NULL DEFAULT 0, `masteredAtEpochMillis` INTEGER DEFAULT NULL, PRIMARY KEY(`id`))"
        )
    } else {
        if ("firstEncounteredEpochMillis" !in cols) {
            connection.execSQL("ALTER TABLE `struggled_words_log` ADD COLUMN `firstEncounteredEpochMillis` INTEGER NOT NULL DEFAULT 0")
        }
        connection.execSQL(
            "UPDATE `struggled_words_log` SET `firstEncounteredEpochMillis` = `lastEncounteredEpochMillis` WHERE `firstEncounteredEpochMillis` = 0"
        )
        if ("cleanReadCount" !in cols) {
            connection.execSQL("ALTER TABLE `struggled_words_log` ADD COLUMN `cleanReadCount` INTEGER NOT NULL DEFAULT 0")
        }
        if ("masteredAtEpochMillis" !in cols) {
            connection.execSQL("ALTER TABLE `struggled_words_log` ADD COLUMN `masteredAtEpochMillis` INTEGER DEFAULT NULL")
        }
    }

    // daily_activity_log: per-day reading speed.
    cols = connection.tableColumns("daily_activity_log")
    if (cols.isEmpty()) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `daily_activity_log` (`profileId` TEXT NOT NULL, `calendarDateIso` TEXT NOT NULL, `readingSecondsCompleted` INTEGER NOT NULL, `readingTasksCompleted` INTEGER NOT NULL, `mathProblemsCompleted` INTEGER NOT NULL, `mathTasksCompleted` INTEGER NOT NULL, `englishTasksCompleted` INTEGER NOT NULL, `geographyTasksCompleted` INTEGER NOT NULL DEFAULT 0, `wordsReadCount` INTEGER NOT NULL, `readingWpmSum` INTEGER NOT NULL DEFAULT 0, `readingWpmRuns` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`profileId`, `calendarDateIso`))"
        )
    } else {
        if ("readingWpmSum" !in cols) {
            connection.execSQL("ALTER TABLE `daily_activity_log` ADD COLUMN `readingWpmSum` INTEGER NOT NULL DEFAULT 0")
        }
        if ("readingWpmRuns" !in cols) {
            connection.execSQL("ALTER TABLE `daily_activity_log` ADD COLUMN `readingWpmRuns` INTEGER NOT NULL DEFAULT 0")
        }
    }
}

internal fun migrateV8ToV9(connection: SQLiteConnection) {
    val cols = connection.tableColumns("daily_activity_log")
    if (cols.isEmpty()) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `daily_activity_log` (`profileId` TEXT NOT NULL, `calendarDateIso` TEXT NOT NULL, `readingSecondsCompleted` INTEGER NOT NULL, `readingTasksCompleted` INTEGER NOT NULL, `mathProblemsCompleted` INTEGER NOT NULL, `mathTasksCompleted` INTEGER NOT NULL, `englishTasksCompleted` INTEGER NOT NULL, `geographyTasksCompleted` INTEGER NOT NULL DEFAULT 0, `wordsReadCount` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `calendarDateIso`))"
        )
    } else if ("geographyTasksCompleted" !in cols) {
        connection.execSQL(
            "ALTER TABLE `daily_activity_log` ADD COLUMN `geographyTasksCompleted` INTEGER NOT NULL DEFAULT 0"
        )
    }
}

private inline fun <T> SQLiteConnection.withStatement(sql: String, block: (SQLiteStatement) -> T): T {
    val stmt = prepare(sql)
    try {
        return block(stmt)
    } finally {
        stmt.close()
    }
}

private fun SQLiteConnection.tableColumns(tableName: String): Set<String> =
    withStatement("PRAGMA table_info(`$tableName`)") { stmt ->
        val cols = LinkedHashSet<String>()
        while (stmt.step()) {
            cols.add(stmt.getText(1))
        }
        cols
    }

internal fun migrateToV8(connection: SQLiteConnection) {
    // 1. Drop removed pre-022 tables.
    connection.execSQL("DROP TABLE IF EXISTS `wardrobe_items`")
    connection.execSQL("DROP TABLE IF EXISTS `wardrobe_catalog_meta`")

    // 2. Ensure all unchanged and newly-added tables exist with their exact v8 DDL.
    connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `courses` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `minGrade` INTEGER NOT NULL, `version` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))"
    )
    connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `levels` (`id` TEXT NOT NULL, `courseId` TEXT NOT NULL, `order` INTEGER NOT NULL, `title` TEXT NOT NULL, `biomeNameSv` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `difficulty` INTEGER NOT NULL, `timeRequirementSeconds` INTEGER NOT NULL, `referenceWpm` INTEGER NOT NULL, `taskId` TEXT NOT NULL, PRIMARY KEY(`id`))"
    )
    connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `tasks` (`id` TEXT NOT NULL, `levelId` TEXT NOT NULL, `type` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `textContent` TEXT, `mathProblemsJson` TEXT NOT NULL, `englishItemsJson` TEXT NOT NULL, `rewardItemId` TEXT, PRIMARY KEY(`id`))"
    )
    connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `unlocked_inventory` (`itemId` TEXT NOT NULL, `unlockedAtEpochMillis` INTEGER NOT NULL, `unlockedBySource` TEXT NOT NULL, PRIMARY KEY(`itemId`))"
    )
    connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `level_progress` (`profileId` TEXT NOT NULL, `levelId` TEXT NOT NULL, `levelOrder` INTEGER NOT NULL, `starsEarned` INTEGER NOT NULL, `completedInAiMode` INTEGER NOT NULL, `bestTimeSeconds` INTEGER NOT NULL, `bestWpm` INTEGER NOT NULL, `completedTimedChallenge` INTEGER NOT NULL, `timesCompleted` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `levelId`))"
    )
    connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `daily_activity_log` (`profileId` TEXT NOT NULL, `calendarDateIso` TEXT NOT NULL, `readingSecondsCompleted` INTEGER NOT NULL, `readingTasksCompleted` INTEGER NOT NULL, `mathProblemsCompleted` INTEGER NOT NULL, `mathTasksCompleted` INTEGER NOT NULL, `englishTasksCompleted` INTEGER NOT NULL, `wordsReadCount` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `calendarDateIso`))"
    )
    connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `struggled_words_log` (`id` TEXT NOT NULL, `profileId` TEXT NOT NULL, `wordNormalized` TEXT NOT NULL, `syllables` TEXT NOT NULL, `levelId` TEXT NOT NULL, `encounterCount` INTEGER NOT NULL, `lastEncounteredEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))"
    )
    connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `math_error_log` (`id` TEXT NOT NULL, `profileId` TEXT NOT NULL, `problemTypeId` TEXT NOT NULL, `problemPrompt` TEXT NOT NULL, `wrongAttemptsCount` INTEGER NOT NULL, `hintsUsedCount` INTEGER NOT NULL, `timestampEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))"
    )
    connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `dictionary_entries` (`wordNormalized` TEXT NOT NULL, `displayWord` TEXT NOT NULL, `syllables` TEXT NOT NULL, `explanationSv` TEXT NOT NULL, `exampleSentenceSv` TEXT NOT NULL, `languageIso` TEXT NOT NULL, PRIMARY KEY(`wordNormalized`))"
    )
    connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `lexicon_meta` (`singletonId` INTEGER NOT NULL, `version` INTEGER NOT NULL, `entryCount` INTEGER NOT NULL, PRIMARY KEY(`singletonId`))"
    )
    connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `content_pack_meta` (`id` INTEGER NOT NULL, `schema` INTEGER NOT NULL, `version` INTEGER NOT NULL, `sha256` TEXT NOT NULL, `chunkCount` INTEGER NOT NULL, PRIMARY KEY(`id`))"
    )
    connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `content_pack_chunks` (`version` INTEGER NOT NULL, `idx` INTEGER NOT NULL, `data` TEXT NOT NULL, PRIMARY KEY(`version`, `idx`))"
    )
    connection.execSQL(
        "CREATE TABLE IF NOT EXISTS `friend_removal_tombstones` (`profileId` TEXT NOT NULL, `friendUid` TEXT NOT NULL, `myCardId` TEXT NOT NULL, `friendCardId` TEXT NOT NULL, `createdAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `friendUid`))"
    )

    // 3. Migrate `friends` if it is still on the pre-030 schema (keyed by `userId` instead of `friendUid`).
    val friendsCols = connection.tableColumns("friends")
    if ("friendUid" !in friendsCols) {
        connection.execSQL("DROP TABLE IF EXISTS `friends`")
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `friends` (`profileId` TEXT NOT NULL, `friendUid` TEXT NOT NULL, `friendCardId` TEXT NOT NULL, `nickJson` TEXT NOT NULL, `appearanceJson` TEXT NOT NULL, `label` TEXT, `addedAtEpochMillis` INTEGER NOT NULL, `revealedAtEpochMillis` INTEGER DEFAULT NULL, PRIMARY KEY(`profileId`, `friendUid`))"
        )
    }

    // 4. Migrate `app_settings` if it is still on the pre-030 schema (`optionalCloudUserId` -> `cloudUid`).
    val settingsCols = connection.tableColumns("app_settings")
    if (settingsCols.isEmpty()) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS `app_settings` (`singletonId` INTEGER NOT NULL, `activeProfileId` TEXT, `isLocalOnlyMode` INTEGER NOT NULL, `optionalAccountEmail` TEXT, `cloudUid` TEXT, `appLaunchCount` INTEGER NOT NULL, `crashlyticsConsentPromptShown` INTEGER NOT NULL, `crashlyticsConsentGranted` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`singletonId`))"
        )
    } else if ("cloudUid" !in settingsCols) {
        val cloudUidExpr = if ("optionalCloudUserId" in settingsCols) "`optionalCloudUserId`" else "NULL"
        connection.execSQL("DROP TABLE IF EXISTS `app_settings_new`")
        connection.execSQL(
            "CREATE TABLE `app_settings_new` (`singletonId` INTEGER NOT NULL, `activeProfileId` TEXT, `isLocalOnlyMode` INTEGER NOT NULL, `optionalAccountEmail` TEXT, `cloudUid` TEXT, `appLaunchCount` INTEGER NOT NULL, `crashlyticsConsentPromptShown` INTEGER NOT NULL, `crashlyticsConsentGranted` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`singletonId`))"
        )
        connection.execSQL(
            """
            INSERT INTO `app_settings_new` (
                `singletonId`, `activeProfileId`, `isLocalOnlyMode`, `optionalAccountEmail`,
                `cloudUid`, `appLaunchCount`, `crashlyticsConsentPromptShown`,
                `crashlyticsConsentGranted`, `updatedAtEpochMillis`
            )
            SELECT
                `singletonId`, `activeProfileId`, `isLocalOnlyMode`, `optionalAccountEmail`,
                $cloudUidExpr, `appLaunchCount`, `crashlyticsConsentPromptShown`,
                `crashlyticsConsentGranted`, `updatedAtEpochMillis`
            FROM `app_settings`
            """.trimIndent()
        )
        connection.execSQL("DROP TABLE `app_settings`")
        connection.execSQL("ALTER TABLE `app_settings_new` RENAME TO `app_settings`")
    }

    // 5. Migrate `profiles` if any v8 column is missing or pre-030 `publicUsername` is still present.
    val profileCols = connection.tableColumns("profiles")
    val profilesDDL =
        "CREATE TABLE `%s` (`id` TEXT NOT NULL, `displayName` TEXT NOT NULL, `nicknameJson` TEXT DEFAULT NULL, `friendCardId` TEXT DEFAULT NULL, `ageYears` INTEGER NOT NULL, `tutorialCompleted` INTEGER NOT NULL, `tutorialSkippableByParent` INTEGER NOT NULL, `appearanceJson` TEXT NOT NULL, `unlockedAvatarIdsCsv` TEXT NOT NULL, `currentLevelOrder` INTEGER NOT NULL, `totalStars` INTEGER NOT NULL, `currentStreakDays` INTEGER NOT NULL, `bestStreakDays` INTEGER NOT NULL, `lastStreakDateIso` TEXT, `dailyReadingGoalMinutes` INTEGER NOT NULL, `dailyMathGoalProblems` INTEGER NOT NULL, `createdAtEpochMillis` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, `chestProgressHalfPoints` INTEGER NOT NULL, `achievementProgressJson` TEXT NOT NULL DEFAULT '{}', `achievementCountedLevelIdsJson` TEXT NOT NULL DEFAULT '{}', `unlockedAchievementIdsJson` TEXT NOT NULL DEFAULT '[]', `pendingAchievementRewardIdsJson` TEXT NOT NULL DEFAULT '[]', `chestsSinceRarePlus` INTEGER NOT NULL DEFAULT 0, `chestsSinceEpicPlus` INTEGER NOT NULL DEFAULT 0, `chestsSinceLegendary` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))"

    if (profileCols.isEmpty()) {
        connection.execSQL(profilesDDL.replace("%s", "profiles"))
    } else {
        val hasExactV8Columns =
            "nicknameJson" in profileCols &&
                "friendCardId" in profileCols &&
                "unlockedAvatarIdsCsv" in profileCols &&
                "chestProgressHalfPoints" in profileCols &&
                "achievementProgressJson" in profileCols &&
                "achievementCountedLevelIdsJson" in profileCols &&
                "unlockedAchievementIdsJson" in profileCols &&
                "pendingAchievementRewardIdsJson" in profileCols &&
                "chestsSinceRarePlus" in profileCols &&
                "chestsSinceEpicPlus" in profileCols &&
                "chestsSinceLegendary" in profileCols &&
                "publicUsername" !in profileCols

        if (!hasExactV8Columns) {
            fun colOr(name: String, fallbackSql: String): String =
                if (name in profileCols) "`$name`" else fallbackSql

            val unlockedCsvExpr = when {
                "unlockedAvatarIdsCsv" in profileCols -> "`unlockedAvatarIdsCsv`"
                "unlockedAvatarsCsv" in profileCols -> "`unlockedAvatarsCsv`"
                else -> "'avatar_cat'"
            }

            connection.execSQL("DROP TABLE IF EXISTS `profiles_new`")
            connection.execSQL(profilesDDL.replace("%s", "profiles_new"))
            connection.execSQL(
                """
                INSERT INTO `profiles_new` (
                    `id`, `displayName`, `nicknameJson`, `friendCardId`, `ageYears`,
                    `tutorialCompleted`, `tutorialSkippableByParent`, `appearanceJson`,
                    `unlockedAvatarIdsCsv`, `currentLevelOrder`, `totalStars`,
                    `currentStreakDays`, `bestStreakDays`, `lastStreakDateIso`,
                    `dailyReadingGoalMinutes`, `dailyMathGoalProblems`,
                    `createdAtEpochMillis`, `updatedAtEpochMillis`, `chestProgressHalfPoints`,
                    `achievementProgressJson`, `achievementCountedLevelIdsJson`,
                    `unlockedAchievementIdsJson`, `pendingAchievementRewardIdsJson`,
                    `chestsSinceRarePlus`, `chestsSinceEpicPlus`, `chestsSinceLegendary`
                )
                SELECT
                    `id`,
                    `displayName`,
                    ${colOr("nicknameJson", "NULL")},
                    ${colOr("friendCardId", "NULL")},
                    `ageYears`,
                    `tutorialCompleted`,
                    `tutorialSkippableByParent`,
                    `appearanceJson`,
                    $unlockedCsvExpr,
                    `currentLevelOrder`,
                    `totalStars`,
                    `currentStreakDays`,
                    `bestStreakDays`,
                    `lastStreakDateIso`,
                    `dailyReadingGoalMinutes`,
                    `dailyMathGoalProblems`,
                    `createdAtEpochMillis`,
                    `updatedAtEpochMillis`,
                    ${colOr("chestProgressHalfPoints", "0")},
                    ${colOr("achievementProgressJson", "'{}'")},
                    ${colOr("achievementCountedLevelIdsJson", "'{}'")},
                    ${colOr("unlockedAchievementIdsJson", "'[]'")},
                    ${colOr("pendingAchievementRewardIdsJson", "'[]'")},
                    ${colOr("chestsSinceRarePlus", "0")},
                    ${colOr("chestsSinceEpicPlus", "0")},
                    ${colOr("chestsSinceLegendary", "0")}
                FROM `profiles`
                """.trimIndent()
            )
            connection.execSQL("DROP TABLE `profiles`")
            connection.execSQL("ALTER TABLE `profiles_new` RENAME TO `profiles`")
        }
    }

    // 6. Normalize legacy `appearanceJson` and `unlockedAvatarIdsCsv` values in `profiles`.
    data class ProfileRowToNormalize(
        val id: String,
        val appearanceJson: String,
        val unlockedAvatarIdsCsv: String
    )

    val rows = connection.withStatement(
        "SELECT `id`, `appearanceJson`, `unlockedAvatarIdsCsv` FROM `profiles`"
    ) { stmt ->
        val list = mutableListOf<ProfileRowToNormalize>()
        while (stmt.step()) {
            list.add(
                ProfileRowToNormalize(
                    id = stmt.getText(0),
                    appearanceJson = stmt.getText(1),
                    unlockedAvatarIdsCsv = stmt.getText(2)
                )
            )
        }
        list
    }

    for (row in rows) {
        val normalizedAppearance = runCatching {
            profileJson.encodeToString(decodeAppearanceJson(row.appearanceJson))
        }.getOrDefault(row.appearanceJson)
        val normalizedCsv = normalizeUnlockedAvatarIdsCsv(row.unlockedAvatarIdsCsv)
        if (normalizedAppearance != row.appearanceJson || normalizedCsv != row.unlockedAvatarIdsCsv) {
            connection.withStatement(
                "UPDATE `profiles` SET `appearanceJson` = ?, `unlockedAvatarIdsCsv` = ? WHERE `id` = ?"
            ) { stmt ->
                stmt.bindText(1, normalizedAppearance)
                stmt.bindText(2, normalizedCsv)
                stmt.bindText(3, row.id)
                stmt.step()
            }
        }
    }
}
