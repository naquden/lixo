package se.lixo.app.verify

import android.content.Context
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import se.lixo.app.data.local.FriendRemovalTombstone
import se.lixo.app.domain.content.AvatarAppearance
import se.lixo.app.domain.content.Sha256
import se.lixo.app.domain.model.EquipmentSlot
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.social.Nickname
import se.lixo.app.platform.AndroidPlatformContext
import se.lixo.app.platform.createAndroidContentPackCache
import se.lixo.app.platform.createAndroidProfileStore

/**
 * Verifies feature 062 (`doc/plans/062-version-0-2-0-and-room-migration.md`): upgrading from
 * 1-week-old Room schemas (`v7` pre-022, `v1` from 022/024, and `v1` from 030 / `0.1.0`) to
 * `LixoDatabase` v8 preserves child profiles, converted avatar appearances, unlocked inventory,
 * level progress, friends, tombstones, content pack cache, and settings without destructive data loss.
 */
class DatabaseMigrationTest {

    private lateinit var ctx: Context
    private val createdDbs = mutableListOf<String>()

    @Before
    fun setUp() {
        ctx = InstrumentationRegistry.getInstrumentation().targetContext
        AndroidPlatformContext.init(ctx)
    }

    @After
    fun tearDown() {
        for (db in createdDbs) {
            ctx.deleteDatabase(db)
        }
        createdDbs.clear()
    }

    private fun prepareDbPath(name: String): String {
        ctx.deleteDatabase(name)
        createdDbs.add(name)
        val file = ctx.getDatabasePath(name)
        file.parentFile?.mkdirs()
        return file.absolutePath
    }

    @Test
    fun migrateFromV7_preservesProfileInventoryLevelProgressAndSettings() = runBlocking {
        val dbName = "lixo_mig_v7_test.db"
        val path = prepareDbPath(dbName)

        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            conn.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, 'a8d894c847a4ea01d5076e6fa4312dd5')")
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `profiles` (`id` TEXT NOT NULL, `displayName` TEXT NOT NULL, `publicUsername` TEXT, `ageYears` INTEGER NOT NULL, `tutorialCompleted` INTEGER NOT NULL, `tutorialSkippableByParent` INTEGER NOT NULL, `appearanceJson` TEXT NOT NULL, `unlockedAvatarsCsv` TEXT NOT NULL, `currentLevelOrder` INTEGER NOT NULL, `totalStars` INTEGER NOT NULL, `currentStreakDays` INTEGER NOT NULL, `bestStreakDays` INTEGER NOT NULL, `lastStreakDateIso` TEXT, `dailyReadingGoalMinutes` INTEGER NOT NULL, `dailyMathGoalProblems` INTEGER NOT NULL, `createdAtEpochMillis` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, `chestProgressHalfPoints` INTEGER NOT NULL, `achievementProgressJson` TEXT NOT NULL DEFAULT '{}', `achievementCountedLevelIdsJson` TEXT NOT NULL DEFAULT '{}', `unlockedAchievementIdsJson` TEXT NOT NULL DEFAULT '[]', `pendingAchievementRewardIdsJson` TEXT NOT NULL DEFAULT '[]', `chestsSinceRarePlus` INTEGER NOT NULL DEFAULT 0, `chestsSinceEpicPlus` INTEGER NOT NULL DEFAULT 0, `chestsSinceLegendary` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))"
            )
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `wardrobe_items` (`id` TEXT NOT NULL, `nameSv` TEXT NOT NULL, `descriptionSv` TEXT NOT NULL, `slotId` TEXT NOT NULL, `rarityId` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `meshAssetPath` TEXT NOT NULL, `meshNodeName` TEXT NOT NULL, `scaleMultiplier` REAL NOT NULL, `unlockStarRequirement` INTEGER NOT NULL, `unlockAchievementId` TEXT, `isWeeklyStreakSetPiece` INTEGER NOT NULL, `primaryColorHex` INTEGER NOT NULL, `styleIndex` INTEGER NOT NULL DEFAULT 0, `secondaryColorHex` INTEGER NOT NULL DEFAULT 4294967295, `pattern` TEXT NOT NULL DEFAULT 'NONE', `ornament` TEXT NOT NULL DEFAULT 'NONE', `retired` INTEGER NOT NULL DEFAULT 0, `minAppVersionCode` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))"
            )
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `wardrobe_catalog_meta` (`singletonId` INTEGER NOT NULL, `version` INTEGER NOT NULL, `appVersionCode` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`singletonId`))"
            )
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `unlocked_inventory` (`itemId` TEXT NOT NULL, `unlockedAtEpochMillis` INTEGER NOT NULL, `unlockedBySource` TEXT NOT NULL, PRIMARY KEY(`itemId`))"
            )
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `level_progress` (`profileId` TEXT NOT NULL, `levelId` TEXT NOT NULL, `levelOrder` INTEGER NOT NULL, `starsEarned` INTEGER NOT NULL, `completedInAiMode` INTEGER NOT NULL, `bestTimeSeconds` INTEGER NOT NULL, `bestWpm` INTEGER NOT NULL, `completedTimedChallenge` INTEGER NOT NULL, `timesCompleted` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `levelId`))"
            )
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `friends` (`userId` TEXT NOT NULL, `username` TEXT NOT NULL, `appearanceJson` TEXT NOT NULL, `totalStars` INTEGER NOT NULL, `addedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`userId`))"
            )
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `app_settings` (`singletonId` INTEGER NOT NULL, `activeProfileId` TEXT, `isLocalOnlyMode` INTEGER NOT NULL, `optionalAccountEmail` TEXT, `optionalCloudUserId` TEXT, `appLaunchCount` INTEGER NOT NULL, `crashlyticsConsentPromptShown` INTEGER NOT NULL, `crashlyticsConsentGranted` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`singletonId`))"
            )

            conn.execSQL(
                """
                INSERT INTO `profiles` (
                    `id`, `displayName`, `publicUsername`, `ageYears`, `tutorialCompleted`,
                    `tutorialSkippableByParent`, `appearanceJson`, `unlockedAvatarsCsv`,
                    `currentLevelOrder`, `totalStars`, `currentStreakDays`, `bestStreakDays`,
                    `lastStreakDateIso`, `dailyReadingGoalMinutes`, `dailyMathGoalProblems`,
                    `createdAtEpochMillis`, `updatedAtEpochMillis`, `chestProgressHalfPoints`,
                    `achievementProgressJson`, `achievementCountedLevelIdsJson`,
                    `unlockedAchievementIdsJson`, `pendingAchievementRewardIdsJson`,
                    `chestsSinceRarePlus`, `chestsSinceEpicPlus`, `chestsSinceLegendary`
                ) VALUES (
                    'profile_v7', 'Ella', 'ella_old', 7, 1,
                    1, '{"avatarType":"DOG","primaryTintHex":4294288931,"eyeExpressionIndex":2,"smileExpressionIndex":1,"equippedItems":{"HAT":"item_hat_1"}}', 'CAT,DOG',
                    5, 24, 3, 6,
                    '2026-11-08', 15, 10,
                    1000, 2000, 1,
                    '{"ach_read":4}', '{}',
                    '["ach_1"]', '[]',
                    1, 2, 3
                )
                """.trimIndent()
            )
            conn.execSQL("INSERT INTO `unlocked_inventory` VALUES ('item_hat_1', 1500, 'GIFT_BOX')")
            conn.execSQL("INSERT INTO `level_progress` VALUES ('profile_v7', 'level_1', 1, 3, 1, 35, 45, 1, 2, 1800)")
            conn.execSQL("INSERT INTO `wardrobe_items` VALUES ('remote_item_1', 'Hatt', 'Beskrivning', 'HAT', 'RARE', 'SWEDISH', '', '', 1.0, 0, NULL, 0, 4294967295, 0, 4294967295, 'NONE', 'NONE', 0, 0)")
            conn.execSQL("INSERT INTO `app_settings` VALUES (1, 'profile_v7', 1, NULL, 'cloud_uid_from_v7', 4, 1, 0, 1900)")
            conn.execSQL("PRAGMA user_version = 7")
        } finally {
            conn.close()
        }

        val store = createAndroidProfileStore(ctx, dbName)
        val profiles = store.loadProfiles()
        assertEquals(1, profiles.size)
        val ella = profiles.single()
        assertEquals("profile_v7", ella.id)
        assertEquals("Ella", ella.displayName)
        assertEquals(24, ella.totalStars)
        assertEquals(3, ella.currentStreakDays)
        assertEquals(6, ella.bestStreakDays)
        assertEquals(1, ella.chestProgressHalfPoints)
        assertEquals(mapOf("ach_read" to 4), ella.achievementProgress)
        assertEquals(setOf("ach_1"), ella.unlockedAchievementIds)
        assertEquals(1, ella.chestsSinceRarePlus)
        assertEquals(2, ella.chestsSinceEpicPlus)
        assertEquals(3, ella.chestsSinceLegendary)
        assertEquals(
            AvatarAppearance(
                avatarId = "avatar_dog",
                tintHex = null,
                eyeIndex = 2,
                smileIndex = 1,
                equipped = mapOf(EquipmentSlot.HAT to "item_hat_1")
            ),
            ella.appearance
        )
        assertEquals(setOf("avatar_cat", "avatar_dog"), ella.unlockedAvatarIds)

        assertEquals(setOf("item_hat_1"), store.loadUnlockedItemIds())
        val progress = store.loadLevelProgress()
        assertEquals(1, progress.size)
        assertEquals("level_1", progress.single().levelId)
        assertEquals(3, progress.single().starsEarned)

        assertEquals("profile_v7", store.loadActiveProfileId())
        assertEquals("cloud_uid_from_v7", store.loadCloudUid())
    }

    @Test
    fun migrateFromV1Pre030_preservesProfileAndContentPackCache() = runBlocking {
        val dbName = "lixo_mig_v1_pre030_test.db"
        val path = prepareDbPath(dbName)

        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            conn.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '6c1f1593ecd6f89cf625bad0b92fcc28')")
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `profiles` (`id` TEXT NOT NULL, `displayName` TEXT NOT NULL, `publicUsername` TEXT, `ageYears` INTEGER NOT NULL, `tutorialCompleted` INTEGER NOT NULL, `tutorialSkippableByParent` INTEGER NOT NULL, `appearanceJson` TEXT NOT NULL, `unlockedAvatarIdsCsv` TEXT NOT NULL, `currentLevelOrder` INTEGER NOT NULL, `totalStars` INTEGER NOT NULL, `currentStreakDays` INTEGER NOT NULL, `bestStreakDays` INTEGER NOT NULL, `lastStreakDateIso` TEXT, `dailyReadingGoalMinutes` INTEGER NOT NULL, `dailyMathGoalProblems` INTEGER NOT NULL, `createdAtEpochMillis` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, `chestProgressHalfPoints` INTEGER NOT NULL, `achievementProgressJson` TEXT NOT NULL DEFAULT '{}', `achievementCountedLevelIdsJson` TEXT NOT NULL DEFAULT '{}', `unlockedAchievementIdsJson` TEXT NOT NULL DEFAULT '[]', `pendingAchievementRewardIdsJson` TEXT NOT NULL DEFAULT '[]', `chestsSinceRarePlus` INTEGER NOT NULL DEFAULT 0, `chestsSinceEpicPlus` INTEGER NOT NULL DEFAULT 0, `chestsSinceLegendary` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))"
            )
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `friends` (`userId` TEXT NOT NULL, `username` TEXT NOT NULL, `appearanceJson` TEXT NOT NULL, `totalStars` INTEGER NOT NULL, `addedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`userId`))"
            )
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `app_settings` (`singletonId` INTEGER NOT NULL, `activeProfileId` TEXT, `isLocalOnlyMode` INTEGER NOT NULL, `optionalAccountEmail` TEXT, `optionalCloudUserId` TEXT, `appLaunchCount` INTEGER NOT NULL, `crashlyticsConsentPromptShown` INTEGER NOT NULL, `crashlyticsConsentGranted` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`singletonId`))"
            )
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `content_pack_meta` (`id` INTEGER NOT NULL, `schema` INTEGER NOT NULL, `version` INTEGER NOT NULL, `sha256` TEXT NOT NULL, `chunkCount` INTEGER NOT NULL, PRIMARY KEY(`id`))"
            )
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `content_pack_chunks` (`version` INTEGER NOT NULL, `idx` INTEGER NOT NULL, `data` TEXT NOT NULL, PRIMARY KEY(`version`, `idx`))"
            )

            conn.execSQL(
                """
                INSERT INTO `profiles` (
                    `id`, `displayName`, `publicUsername`, `ageYears`, `tutorialCompleted`,
                    `tutorialSkippableByParent`, `appearanceJson`, `unlockedAvatarIdsCsv`,
                    `currentLevelOrder`, `totalStars`, `currentStreakDays`, `bestStreakDays`,
                    `lastStreakDateIso`, `dailyReadingGoalMinutes`, `dailyMathGoalProblems`,
                    `createdAtEpochMillis`, `updatedAtEpochMillis`, `chestProgressHalfPoints`,
                    `achievementProgressJson`, `achievementCountedLevelIdsJson`,
                    `unlockedAchievementIdsJson`, `pendingAchievementRewardIdsJson`,
                    `chestsSinceRarePlus`, `chestsSinceEpicPlus`, `chestsSinceLegendary`
                ) VALUES (
                    'profile_pre030', 'Kalle', 'kalle_old', 8, 1,
                    1, '{"avatarId":"avatar_knight","tintHex":null,"eyeIndex":1,"smileIndex":0,"equipped":{}}', 'avatar_cat,avatar_knight',
                    3, 18, 2, 4,
                    '2026-11-09', 15, 10,
                    1000, 2000, 0,
                    '{}', '{}',
                    '[]', '[]',
                    0, 0, 0
                )
                """.trimIndent()
            )
            val rawPack = "{\"schema\":1}"
            val sha = Sha256.hex(rawPack)
            conn.execSQL("INSERT INTO `app_settings` VALUES (1, 'profile_pre030', 1, NULL, 'cloud_uid_pre030', 2, 0, 0, 1500)")
            conn.execSQL("INSERT INTO `content_pack_meta` VALUES (0, 1, 2, '$sha', 1)")
            conn.execSQL("INSERT INTO `content_pack_chunks` VALUES (2, 0, '$rawPack')")
            conn.execSQL("PRAGMA user_version = 1")
        } finally {
            conn.close()
        }

        val store = createAndroidProfileStore(ctx, dbName)
        val profiles = store.loadProfiles()
        assertEquals(1, profiles.size)
        val kalle = profiles.single()
        assertEquals("profile_pre030", kalle.id)
        assertEquals("Kalle", kalle.displayName)
        assertEquals("avatar_knight", kalle.appearance.avatarId)
        assertEquals(setOf("avatar_cat", "avatar_knight"), kalle.unlockedAvatarIds)
        assertEquals("cloud_uid_pre030", store.loadCloudUid())

        val packCache = createAndroidContentPackCache(ctx, dbName)
        assertEquals("{\"schema\":1}", packCache.load())
    }

    @Test
    fun migrateFromV1Post030_preservesProfileFriendsAndTombstones() = runBlocking {
        val dbName = "lixo_mig_v1_post030_test.db"
        val path = prepareDbPath(dbName)

        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            conn.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '89a4c1d6b0ac96587255bbcf618da3a2')")
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `profiles` (`id` TEXT NOT NULL, `displayName` TEXT NOT NULL, `nicknameJson` TEXT DEFAULT NULL, `friendCardId` TEXT DEFAULT NULL, `ageYears` INTEGER NOT NULL, `tutorialCompleted` INTEGER NOT NULL, `tutorialSkippableByParent` INTEGER NOT NULL, `appearanceJson` TEXT NOT NULL, `unlockedAvatarIdsCsv` TEXT NOT NULL, `currentLevelOrder` INTEGER NOT NULL, `totalStars` INTEGER NOT NULL, `currentStreakDays` INTEGER NOT NULL, `bestStreakDays` INTEGER NOT NULL, `lastStreakDateIso` TEXT, `dailyReadingGoalMinutes` INTEGER NOT NULL, `dailyMathGoalProblems` INTEGER NOT NULL, `createdAtEpochMillis` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, `chestProgressHalfPoints` INTEGER NOT NULL, `achievementProgressJson` TEXT NOT NULL DEFAULT '{}', `achievementCountedLevelIdsJson` TEXT NOT NULL DEFAULT '{}', `unlockedAchievementIdsJson` TEXT NOT NULL DEFAULT '[]', `pendingAchievementRewardIdsJson` TEXT NOT NULL DEFAULT '[]', `chestsSinceRarePlus` INTEGER NOT NULL DEFAULT 0, `chestsSinceEpicPlus` INTEGER NOT NULL DEFAULT 0, `chestsSinceLegendary` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))"
            )
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `friends` (`profileId` TEXT NOT NULL, `friendUid` TEXT NOT NULL, `friendCardId` TEXT NOT NULL, `nickJson` TEXT NOT NULL, `appearanceJson` TEXT NOT NULL, `label` TEXT, `addedAtEpochMillis` INTEGER NOT NULL, `revealedAtEpochMillis` INTEGER DEFAULT NULL, PRIMARY KEY(`profileId`, `friendUid`))"
            )
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `friend_removal_tombstones` (`profileId` TEXT NOT NULL, `friendUid` TEXT NOT NULL, `myCardId` TEXT NOT NULL, `friendCardId` TEXT NOT NULL, `createdAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `friendUid`))"
            )
            conn.execSQL(
                "CREATE TABLE IF NOT EXISTS `app_settings` (`singletonId` INTEGER NOT NULL, `activeProfileId` TEXT, `isLocalOnlyMode` INTEGER NOT NULL, `optionalAccountEmail` TEXT, `cloudUid` TEXT, `appLaunchCount` INTEGER NOT NULL, `crashlyticsConsentPromptShown` INTEGER NOT NULL, `crashlyticsConsentGranted` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`singletonId`))"
            )

            conn.execSQL(
                """
                INSERT INTO `profiles` VALUES (
                    'profile_010', 'Saga', '{"adj":1,"animal":2,"num":7}', 'card_saga_1', 7, 1, 1,
                    '{"avatarId":"avatar_cat","tintHex":null,"eyeIndex":0,"smileIndex":0,"equipped":{}}',
                    'avatar_cat', 4, 15, 2, 5, '2026-11-10', 15, 10, 1000, 2000, 0,
                    '{}', '{}', '[]', '[]', 0, 0, 0
                )
                """.trimIndent()
            )
            conn.execSQL(
                """
                INSERT INTO `friends` VALUES (
                    'profile_010', 'friend_uid_1', 'card_friend_1',
                    '{"adj":3,"animal":4,"num":9}',
                    '{"avatarId":"avatar_dog","tintHex":null,"eyeIndex":1,"smileIndex":1,"equipped":{}}',
                    'Olle i klassen', 1200, 1300
                )
                """.trimIndent()
            )
            conn.execSQL(
                "INSERT INTO `friend_removal_tombstones` VALUES ('profile_010', 'removed_uid', 'card_saga_1', 'card_removed', 1400)"
            )
            conn.execSQL("INSERT INTO `app_settings` VALUES (1, 'profile_010', 1, NULL, 'cloud_uid_010', 5, 1, 1, 1600)")
            conn.execSQL("PRAGMA user_version = 1")
        } finally {
            conn.close()
        }

        val store = createAndroidProfileStore(ctx, dbName)
        val profiles = store.loadProfiles()
        assertEquals(1, profiles.size)
        val saga = profiles.single()
        assertEquals("profile_010", saga.id)
        assertEquals(Nickname(1, 2, 7), saga.nickname)
        assertEquals("card_saga_1", saga.friendCardId)

        val friends = store.loadFriends()["profile_010"].orEmpty()
        assertEquals(1, friends.size)
        assertEquals("friend_uid_1", friends.single().userId)
        assertEquals("Olle i klassen", friends.single().label)
        assertEquals(1300L, friends.single().revealedAtEpochMillis)

        val tombstones = store.loadFriendRemovalTombstones()
        assertEquals(
            listOf(FriendRemovalTombstone("profile_010", "removed_uid", "card_saga_1", "card_removed", 1400L)),
            tombstones
        )
        assertEquals("cloud_uid_010", store.loadCloudUid())
        assertTrue(store.loadActiveProfileId() == "profile_010")
    }

    @Test
    fun migrateFromV8_addsGeographyTasksCompletedAndPreservesLogs() = runBlocking {
        val dbName = "lixo_mig_v8_to_v9_test.db"
        val path = prepareDbPath(dbName)

        // First open a v9 DB to get all current tables cleanly, then downgrade daily_activity_log & user_version to v8.
        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            conn.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '32edd69fd6fe5edde25f943d3984844b')")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `courses` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `minGrade` INTEGER NOT NULL, `version` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `levels` (`id` TEXT NOT NULL, `courseId` TEXT NOT NULL, `order` INTEGER NOT NULL, `title` TEXT NOT NULL, `biomeNameSv` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `difficulty` INTEGER NOT NULL, `timeRequirementSeconds` INTEGER NOT NULL, `referenceWpm` INTEGER NOT NULL, `taskId` TEXT NOT NULL, PRIMARY KEY(`id`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `tasks` (`id` TEXT NOT NULL, `levelId` TEXT NOT NULL, `type` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `textContent` TEXT, `mathProblemsJson` TEXT NOT NULL, `englishItemsJson` TEXT NOT NULL, `rewardItemId` TEXT, PRIMARY KEY(`id`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `unlocked_inventory` (`itemId` TEXT NOT NULL, `unlockedAtEpochMillis` INTEGER NOT NULL, `unlockedBySource` TEXT NOT NULL, PRIMARY KEY(`itemId`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `level_progress` (`profileId` TEXT NOT NULL, `levelId` TEXT NOT NULL, `levelOrder` INTEGER NOT NULL, `starsEarned` INTEGER NOT NULL, `completedInAiMode` INTEGER NOT NULL, `bestTimeSeconds` INTEGER NOT NULL, `bestWpm` INTEGER NOT NULL, `completedTimedChallenge` INTEGER NOT NULL, `timesCompleted` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `levelId`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `daily_activity_log` (`profileId` TEXT NOT NULL, `calendarDateIso` TEXT NOT NULL, `readingSecondsCompleted` INTEGER NOT NULL, `readingTasksCompleted` INTEGER NOT NULL, `mathProblemsCompleted` INTEGER NOT NULL, `mathTasksCompleted` INTEGER NOT NULL, `englishTasksCompleted` INTEGER NOT NULL, `wordsReadCount` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `calendarDateIso`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `struggled_words_log` (`id` TEXT NOT NULL, `profileId` TEXT NOT NULL, `wordNormalized` TEXT NOT NULL, `syllables` TEXT NOT NULL, `levelId` TEXT NOT NULL, `encounterCount` INTEGER NOT NULL, `lastEncounteredEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `math_error_log` (`id` TEXT NOT NULL, `profileId` TEXT NOT NULL, `problemTypeId` TEXT NOT NULL, `problemPrompt` TEXT NOT NULL, `wrongAttemptsCount` INTEGER NOT NULL, `hintsUsedCount` INTEGER NOT NULL, `timestampEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `dictionary_entries` (`wordNormalized` TEXT NOT NULL, `displayWord` TEXT NOT NULL, `syllables` TEXT NOT NULL, `explanationSv` TEXT NOT NULL, `exampleSentenceSv` TEXT NOT NULL, `languageIso` TEXT NOT NULL, PRIMARY KEY(`wordNormalized`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `lexicon_meta` (`singletonId` INTEGER NOT NULL, `version` INTEGER NOT NULL, `entryCount` INTEGER NOT NULL, PRIMARY KEY(`singletonId`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `content_pack_meta` (`id` INTEGER NOT NULL, `schema` INTEGER NOT NULL, `version` INTEGER NOT NULL, `sha256` TEXT NOT NULL, `chunkCount` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `content_pack_chunks` (`version` INTEGER NOT NULL, `idx` INTEGER NOT NULL, `data` TEXT NOT NULL, PRIMARY KEY(`version`, `idx`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `friends` (`profileId` TEXT NOT NULL, `friendUid` TEXT NOT NULL, `friendCardId` TEXT NOT NULL, `nickJson` TEXT NOT NULL, `appearanceJson` TEXT NOT NULL, `label` TEXT, `addedAtEpochMillis` INTEGER NOT NULL, `revealedAtEpochMillis` INTEGER DEFAULT NULL, PRIMARY KEY(`profileId`, `friendUid`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `friend_removal_tombstones` (`profileId` TEXT NOT NULL, `friendUid` TEXT NOT NULL, `myCardId` TEXT NOT NULL, `friendCardId` TEXT NOT NULL, `createdAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `friendUid`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `app_settings` (`singletonId` INTEGER NOT NULL, `activeProfileId` TEXT, `isLocalOnlyMode` INTEGER NOT NULL, `optionalAccountEmail` TEXT, `cloudUid` TEXT, `appLaunchCount` INTEGER NOT NULL, `crashlyticsConsentPromptShown` INTEGER NOT NULL, `crashlyticsConsentGranted` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`singletonId`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `profiles` (`id` TEXT NOT NULL, `displayName` TEXT NOT NULL, `nicknameJson` TEXT DEFAULT NULL, `friendCardId` TEXT DEFAULT NULL, `ageYears` INTEGER NOT NULL, `tutorialCompleted` INTEGER NOT NULL, `tutorialSkippableByParent` INTEGER NOT NULL, `appearanceJson` TEXT NOT NULL, `unlockedAvatarIdsCsv` TEXT NOT NULL, `currentLevelOrder` INTEGER NOT NULL, `totalStars` INTEGER NOT NULL, `currentStreakDays` INTEGER NOT NULL, `bestStreakDays` INTEGER NOT NULL, `lastStreakDateIso` TEXT, `dailyReadingGoalMinutes` INTEGER NOT NULL, `dailyMathGoalProblems` INTEGER NOT NULL, `createdAtEpochMillis` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, `chestProgressHalfPoints` INTEGER NOT NULL, `achievementProgressJson` TEXT NOT NULL DEFAULT '{}', `achievementCountedLevelIdsJson` TEXT NOT NULL DEFAULT '{}', `unlockedAchievementIdsJson` TEXT NOT NULL DEFAULT '[]', `pendingAchievementRewardIdsJson` TEXT NOT NULL DEFAULT '[]', `chestsSinceRarePlus` INTEGER NOT NULL DEFAULT 0, `chestsSinceEpicPlus` INTEGER NOT NULL DEFAULT 0, `chestsSinceLegendary` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")

            conn.execSQL(
                "INSERT INTO `daily_activity_log` VALUES ('profile_v8', '2026-11-20', 360, 2, 12, 1, 1, 90)"
            )
            conn.execSQL(
                "INSERT INTO `struggled_words_log` VALUES ('sw_profile_v8_ekvatorn', 'profile_v8', 'ekvatorn', 'ek-va-torn', 'level_9', 2, 1900)"
            )
            conn.execSQL(
                "INSERT INTO `math_error_log` VALUES ('me_profile_v8_1', 'profile_v8', 'addition', 'Vad blir 9 + 6?', 1, 1, 1950)"
            )
            conn.execSQL("PRAGMA user_version = 8")
        } finally {
            conn.close()
        }

        val store = createAndroidProfileStore(ctx, dbName)
        val activities = store.loadDailyActivity()
        assertEquals(1, activities.size)
        val act = activities.single()
        assertEquals("profile_v8", act.profileId)
        assertEquals("2026-11-20", act.calendarDateIso)
        assertEquals(360, act.readingSecondsCompleted)
        assertEquals(0, act.geographyTasksCompleted)
        assertEquals(90, act.wordsReadCount)

        assertEquals(1, store.loadStruggledWords().size)
        assertEquals("ekvatorn", store.loadStruggledWords().single().wordNormalized)
        assertEquals(1, store.loadMathErrors().size)
        assertEquals("Vad blir 9 + 6?", store.loadMathErrors().single().problemPrompt)
    }

    @Test
    fun migrateFromV9_tagsPracticeSubjectsAndAddsMasteryColumns() = runBlocking {
        val dbName = "lixo_mig_v9_to_v10_test.db"
        val path = prepareDbPath(dbName)

        val conn = BundledSQLiteDriver().open(path)
        try {
            conn.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            conn.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '22f7e30d1318300637e74b06b8c1f2a7')")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `courses` (`id` TEXT NOT NULL, `title` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `minGrade` INTEGER NOT NULL, `version` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `levels` (`id` TEXT NOT NULL, `courseId` TEXT NOT NULL, `order` INTEGER NOT NULL, `title` TEXT NOT NULL, `biomeNameSv` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `difficulty` INTEGER NOT NULL, `timeRequirementSeconds` INTEGER NOT NULL, `referenceWpm` INTEGER NOT NULL, `taskId` TEXT NOT NULL, PRIMARY KEY(`id`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `tasks` (`id` TEXT NOT NULL, `levelId` TEXT NOT NULL, `type` TEXT NOT NULL, `subjectId` TEXT NOT NULL, `textContent` TEXT, `mathProblemsJson` TEXT NOT NULL, `englishItemsJson` TEXT NOT NULL, `rewardItemId` TEXT, PRIMARY KEY(`id`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `unlocked_inventory` (`itemId` TEXT NOT NULL, `unlockedAtEpochMillis` INTEGER NOT NULL, `unlockedBySource` TEXT NOT NULL, PRIMARY KEY(`itemId`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `level_progress` (`profileId` TEXT NOT NULL, `levelId` TEXT NOT NULL, `levelOrder` INTEGER NOT NULL, `starsEarned` INTEGER NOT NULL, `completedInAiMode` INTEGER NOT NULL, `bestTimeSeconds` INTEGER NOT NULL, `bestWpm` INTEGER NOT NULL, `completedTimedChallenge` INTEGER NOT NULL, `timesCompleted` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `levelId`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `daily_activity_log` (`profileId` TEXT NOT NULL, `calendarDateIso` TEXT NOT NULL, `readingSecondsCompleted` INTEGER NOT NULL, `readingTasksCompleted` INTEGER NOT NULL, `mathProblemsCompleted` INTEGER NOT NULL, `mathTasksCompleted` INTEGER NOT NULL, `englishTasksCompleted` INTEGER NOT NULL, `geographyTasksCompleted` INTEGER NOT NULL DEFAULT 0, `wordsReadCount` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `calendarDateIso`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `struggled_words_log` (`id` TEXT NOT NULL, `profileId` TEXT NOT NULL, `wordNormalized` TEXT NOT NULL, `syllables` TEXT NOT NULL, `levelId` TEXT NOT NULL, `encounterCount` INTEGER NOT NULL, `lastEncounteredEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `math_error_log` (`id` TEXT NOT NULL, `profileId` TEXT NOT NULL, `problemTypeId` TEXT NOT NULL, `problemPrompt` TEXT NOT NULL, `wrongAttemptsCount` INTEGER NOT NULL, `hintsUsedCount` INTEGER NOT NULL, `timestampEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `dictionary_entries` (`wordNormalized` TEXT NOT NULL, `displayWord` TEXT NOT NULL, `syllables` TEXT NOT NULL, `explanationSv` TEXT NOT NULL, `exampleSentenceSv` TEXT NOT NULL, `languageIso` TEXT NOT NULL, PRIMARY KEY(`wordNormalized`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `lexicon_meta` (`singletonId` INTEGER NOT NULL, `version` INTEGER NOT NULL, `entryCount` INTEGER NOT NULL, PRIMARY KEY(`singletonId`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `content_pack_meta` (`id` INTEGER NOT NULL, `schema` INTEGER NOT NULL, `version` INTEGER NOT NULL, `sha256` TEXT NOT NULL, `chunkCount` INTEGER NOT NULL, PRIMARY KEY(`id`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `content_pack_chunks` (`version` INTEGER NOT NULL, `idx` INTEGER NOT NULL, `data` TEXT NOT NULL, PRIMARY KEY(`version`, `idx`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `friends` (`profileId` TEXT NOT NULL, `friendUid` TEXT NOT NULL, `friendCardId` TEXT NOT NULL, `nickJson` TEXT NOT NULL, `appearanceJson` TEXT NOT NULL, `label` TEXT, `addedAtEpochMillis` INTEGER NOT NULL, `revealedAtEpochMillis` INTEGER DEFAULT NULL, PRIMARY KEY(`profileId`, `friendUid`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `friend_removal_tombstones` (`profileId` TEXT NOT NULL, `friendUid` TEXT NOT NULL, `myCardId` TEXT NOT NULL, `friendCardId` TEXT NOT NULL, `createdAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`profileId`, `friendUid`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `app_settings` (`singletonId` INTEGER NOT NULL, `activeProfileId` TEXT, `isLocalOnlyMode` INTEGER NOT NULL, `optionalAccountEmail` TEXT, `cloudUid` TEXT, `appLaunchCount` INTEGER NOT NULL, `crashlyticsConsentPromptShown` INTEGER NOT NULL, `crashlyticsConsentGranted` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, PRIMARY KEY(`singletonId`))")
            conn.execSQL("CREATE TABLE IF NOT EXISTS `profiles` (`id` TEXT NOT NULL, `displayName` TEXT NOT NULL, `nicknameJson` TEXT DEFAULT NULL, `friendCardId` TEXT DEFAULT NULL, `ageYears` INTEGER NOT NULL, `tutorialCompleted` INTEGER NOT NULL, `tutorialSkippableByParent` INTEGER NOT NULL, `appearanceJson` TEXT NOT NULL, `unlockedAvatarIdsCsv` TEXT NOT NULL, `currentLevelOrder` INTEGER NOT NULL, `totalStars` INTEGER NOT NULL, `currentStreakDays` INTEGER NOT NULL, `bestStreakDays` INTEGER NOT NULL, `lastStreakDateIso` TEXT, `dailyReadingGoalMinutes` INTEGER NOT NULL, `dailyMathGoalProblems` INTEGER NOT NULL, `createdAtEpochMillis` INTEGER NOT NULL, `updatedAtEpochMillis` INTEGER NOT NULL, `chestProgressHalfPoints` INTEGER NOT NULL, `achievementProgressJson` TEXT NOT NULL DEFAULT '{}', `achievementCountedLevelIdsJson` TEXT NOT NULL DEFAULT '{}', `unlockedAchievementIdsJson` TEXT NOT NULL DEFAULT '[]', `pendingAchievementRewardIdsJson` TEXT NOT NULL DEFAULT '[]', `chestsSinceRarePlus` INTEGER NOT NULL DEFAULT 0, `chestsSinceEpicPlus` INTEGER NOT NULL DEFAULT 0, `chestsSinceLegendary` INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(`id`))")

            conn.execSQL(
                "INSERT INTO `daily_activity_log` VALUES ('profile_v9', '2026-11-20', 360, 2, 12, 1, 1, 2, 90)"
            )
            conn.execSQL(
                "INSERT INTO `struggled_words_log` VALUES ('sw_profile_v9_ekvatorn', 'profile_v9', 'ekvatorn', 'ek-va-torn', 'level_9', 2, 1900)"
            )
            val mistakes = listOf(
                Triple("me_1", "flag", "Vilken flagga har Peru?"),
                Triple("me_2", "map", "Klicka på Peru på kartan!"),
                Triple("me_3", "word_problem", "Vad betyder ordet \"dog\"?\n(I have a dog.)"),
                Triple("me_4", "word_problem", "Vilket ord saknas?\n\"k_tten\""),
                Triple("me_5", "addition", "Vad blir 9 + 6?")
            )
            mistakes.forEachIndexed { i, (id, type, prompt) ->
                val escaped = prompt.replace("'", "''")
                conn.execSQL(
                    "INSERT INTO `math_error_log` VALUES ('$id', 'profile_v9', '$type', '$escaped', 1, 1, ${2000 + i})"
                )
            }
            conn.execSQL("PRAGMA user_version = 9")
        } finally {
            conn.close()
        }

        val store = createAndroidProfileStore(ctx, dbName)
        val errors = store.loadMathErrors().sortedBy { it.timestampEpochMillis }
        assertEquals(
            listOf(Subject.GEOGRAPHY, Subject.GEOGRAPHY, Subject.ENGLISH, Subject.SWEDISH, Subject.MATH),
            errors.map { it.subject }
        )
        assertTrue(errors.all { it.masteredAtEpochMillis == null })
        assertEquals("Vad blir 9 + 6?", errors.last().problemPrompt)

        val word = store.loadStruggledWords().single()
        assertEquals("ekvatorn", word.wordNormalized)
        assertEquals(word.lastEncounteredEpochMillis, word.firstEncounteredEpochMillis)
        assertEquals(0, word.cleanReadCount)
        assertNull(word.masteredAtEpochMillis)

        val daily = store.loadDailyActivity().single()
        assertEquals(90, daily.wordsReadCount)
        assertEquals(2, daily.geographyTasksCompleted)
        assertEquals(0, daily.readingWpmSum)
        assertEquals(0, daily.readingWpmRuns)
    }
}
