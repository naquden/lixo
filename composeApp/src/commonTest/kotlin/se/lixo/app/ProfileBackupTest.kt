package se.lixo.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import se.lixo.app.data.local.BackupAppearance
import se.lixo.app.data.local.BackupDailyActivity
import se.lixo.app.data.local.BackupFriend
import se.lixo.app.data.local.BackupFriendRemovalTombstone
import se.lixo.app.data.local.BackupLevelProgress
import se.lixo.app.data.local.BackupMathError
import se.lixo.app.data.local.BackupProfile
import se.lixo.app.data.local.BackupStruggledWord
import se.lixo.app.data.local.BackupUnlockedItem
import se.lixo.app.data.local.ProfileBackup
import se.lixo.app.data.local.ProfileBackupError
import se.lixo.app.data.local.decodeProfileBackup
import se.lixo.app.data.local.encodeProfileBackup
import se.lixo.app.data.local.profileBackupFileName
import se.lixo.app.data.local.toBackupProfile
import se.lixo.app.data.local.toChildProfile
import se.lixo.app.data.local.toDomain
import se.lixo.app.domain.content.AvatarAppearance
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.EquipmentSlot
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.social.Nickname
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn

class ProfileBackupTest {

    private fun sampleProfile(): ChildProfile = ChildProfile(
        id = "profile_ella",
        displayName = "Ella",
        nickname = Nickname(adj = 2, animal = 3, num = 42),
        friendCardId = "card_secret_123",
        ageYears = 8,
        tutorialCompleted = true,
        appearance = AvatarAppearance(
            avatarId = "avatar_cat",
            tintHex = 0xFF112233,
            eyeIndex = 1,
            smileIndex = 2,
            equipped = mapOf(EquipmentSlot.HAT to "item_hat_test_cone", EquipmentSlot.PANTS to "item_pants_test_shorts")
        ),
        unlockedAvatarIds = setOf("avatar_cat", "avatar_dog"),
        currentLevelOrder = 12,
        totalStars = 37,
        currentStreakDays = 4,
        bestStreakDays = 9,
        lastStreakDateIso = "2026-11-10",
        createdAtEpochMillis = 1_000L,
        updatedAtEpochMillis = 2_000L,
        chestProgressHalfPoints = 3,
        achievementProgress = mapOf("ach_1" to 2, "ach_2" to 5),
        achievementCountedLevelIds = mapOf("ach_1" to setOf("level_1", "level_2")),
        unlockedAchievementIds = setOf("ach_1"),
        pendingAchievementRewardIds = setOf("ach_2"),
        chestsSinceRarePlus = 1,
        chestsSinceEpicPlus = 2,
        chestsSinceLegendary = 3
    )

    private fun sampleBackup(): ProfileBackup = ProfileBackup(
        exportedAtEpochMillis = 123_456L,
        appVersionCode = 7,
        firebaseUid = "firebase_uid_abc123",
        profile = sampleProfile().toBackupProfile(),
        levelProgress = listOf(
            BackupLevelProgress(levelId = "level_1", levelOrder = 1, starsEarned = 3, bestTimeSeconds = 30, bestWpm = 40),
            BackupLevelProgress(levelId = "level_2", levelOrder = 2, starsEarned = 2)
        ),
        unlockedItems = listOf(
            BackupUnlockedItem("item_hat_test_cone", 10L, "LEVEL_REWARD"),
            BackupUnlockedItem("item_pants_test_shorts", 20L, "STAR_MILESTONE")
        ),
        dailyActivity = listOf(
            BackupDailyActivity(
                calendarDateIso = "2026-11-27",
                readingSecondsCompleted = 180,
                readingTasksCompleted = 2,
                mathProblemsCompleted = 12,
                mathTasksCompleted = 2,
                englishTasksCompleted = 1,
                geographyTasksCompleted = 3,
                wordsReadCount = 95,
                readingWpmSum = 82,
                readingWpmRuns = 2
            )
        ),
        struggledWords = listOf(
            BackupStruggledWord(
                id = "sw_profile_ella_djungel",
                wordNormalized = "djungel",
                syllables = "djung-el",
                levelId = "level_1",
                encounterCount = 3,
                lastEncounteredEpochMillis = 4_000L,
                firstEncounteredEpochMillis = 1_000L,
                cleanReadCount = 2,
                masteredAtEpochMillis = 4_500L
            )
        ),
        mathErrors = listOf(
            BackupMathError(
                id = "me_profile_ella_5000",
                problemType = "multiplication",
                problemPrompt = "Vad blir 7 × 8?",
                wrongAttemptsCount = 2,
                hintsUsedCount = 1,
                timestampEpochMillis = 5_000L,
                subject = "math",
                masteredAtEpochMillis = 5_500L
            )
        ),
        friends = listOf(
            BackupFriend(
                userId = "friend_uid_1",
                cardId = "card_friend_1",
                nick = Nickname(adj = 1, animal = 4, num = 19),
                appearance = BackupAppearance(avatarId = "avatar_dog", equipped = mapOf("HAT" to "item_hat_test_cone")),
                label = "Olle",
                addedAtEpochMillis = 6_000L,
                revealedAtEpochMillis = 6_500L
            )
        ),
        friendRemovalTombstones = listOf(
            BackupFriendRemovalTombstone(
                friendUid = "removed_uid_9",
                myCardId = "card_secret_123",
                friendCardId = "card_removed_9",
                createdAtEpochMillis = 7_000L
            )
        )
    )

    @Test
    fun roundTrip_encodeDecode_preservesAllFields() {
        val backup = sampleBackup()
        val json = encodeProfileBackup(backup)
        val decoded = decodeProfileBackup(json).getOrThrow()

        assertEquals(backup.profile, decoded.profile)
        assertEquals("card_secret_123", decoded.profile.friendCardId)
        assertEquals(backup.levelProgress, decoded.levelProgress)
        assertEquals(backup.unlockedItems, decoded.unlockedItems)
        assertEquals(backup.dailyActivity, decoded.dailyActivity)
        assertEquals(backup.struggledWords, decoded.struggledWords)
        assertEquals(backup.mathErrors, decoded.mathErrors)
        assertEquals(backup.friends, decoded.friends)
        assertEquals(backup.friendRemovalTombstones, decoded.friendRemovalTombstones)
        assertEquals(backup.appVersionCode, decoded.appVersionCode)
        assertEquals(backup.exportedAtEpochMillis, decoded.exportedAtEpochMillis)
        assertEquals(backup.firebaseUid, decoded.firebaseUid)
    }

    @Test
    fun decode_legacyV1BackupWithoutNewFields_defaultsToNull() {
        val legacyJson = """
            {
              "format":"lixo-profile-backup",
              "schemaVersion":1,
              "exportedAtEpochMillis":123456,
              "appVersionCode":7,
              "profile":{"id":"profile_legacy","displayName":"Legacy"}
            }
        """.trimIndent()
        val decoded = decodeProfileBackup(legacyJson).getOrThrow()
        assertNull(decoded.firebaseUid)
        assertNull(decoded.profile.friendCardId)
        assertNull(decoded.dailyActivity)
        assertNull(decoded.struggledWords)
        assertNull(decoded.mathErrors)
        assertNull(decoded.friends)
        assertNull(decoded.friendRemovalTombstones)
        assertEquals("profile_legacy", decoded.profile.id)
    }

    @Test
    fun decode_unknownMathProblemType_fallsBackSafely() {
        val json = """
            {
              "format":"lixo-profile-backup",
              "schemaVersion":1,
              "exportedAtEpochMillis":123456,
              "profile":{"id":"profile_math","displayName":"Math"},
              "mathErrors":[
                {
                  "id":"me_1",
                  "problemType":"FUTURE_CALCULUS",
                  "problemPrompt":"Integrera x^2",
                  "wrongAttemptsCount":1,
                  "hintsUsedCount":2,
                  "timestampEpochMillis":999
                }
              ]
            }
        """.trimIndent()
        val decoded = decodeProfileBackup(json).getOrThrow()
        val domainError = decoded.mathErrors!!.single().toDomain("profile_math")
        assertEquals(MathProblemType.ADDITION, domainError.problemType)
        assertEquals("Integrera x^2", domainError.problemPrompt)
    }

    @Test
    fun decode_rejectsWrongFormat() {
        val wrongFormat = """{"format":"x","schemaVersion":1,"exportedAtEpochMillis":1,"profile":{"id":"p","displayName":"P"}}"""
        assertIs<ProfileBackupError.NotABackup>(decodeProfileBackup(wrongFormat).exceptionOrNull())
        assertIs<ProfileBackupError.NotABackup>(decodeProfileBackup("{}").exceptionOrNull())
    }

    @Test
    fun decode_rejectsNewerSchemaVersion() {
        val json = """{"format":"lixo-profile-backup","schemaVersion":2,"exportedAtEpochMillis":1,"profile":{"id":"p","displayName":"P"}}"""
        val error = decodeProfileBackup(json).exceptionOrNull()
        assertIs<ProfileBackupError.UnsupportedVersion>(error)
        assertEquals(2, error.version)
    }

    @Test
    fun decode_rejectsGarbage() {
        assertIs<ProfileBackupError.NotABackup>(decodeProfileBackup("not json").exceptionOrNull())

        val missingProfile = """{"format":"lixo-profile-backup","schemaVersion":1,"exportedAtEpochMillis":1}"""
        assertIs<ProfileBackupError.Corrupt>(decodeProfileBackup(missingProfile).exceptionOrNull())

        val blankDisplayName = """{"format":"lixo-profile-backup","schemaVersion":1,"exportedAtEpochMillis":1,"profile":{"id":"p","displayName":""}}"""
        assertIs<ProfileBackupError.Corrupt>(decodeProfileBackup(blankDisplayName).exceptionOrNull())
    }

    @Test
    fun decode_ignoresUnknownKeys() {
        val json = """
            {
              "format":"lixo-profile-backup",
              "schemaVersion":1,
              "exportedAtEpochMillis":1,
              "unknownTopLevelKey":"ignored",
              "profile":{
                "id":"profile_x",
                "displayName":"X",
                "unknownProfileKey":"ignored",
                "appearance":{
                  "avatarId":"avatar_cat",
                  "equipped":{"WINGS":"item_mystery","HAT":"item_hat_test_cone"}
                }
              }
            }
        """.trimIndent()
        val decoded = decodeProfileBackup(json).getOrThrow()
        assertEquals(mapOf("WINGS" to "item_mystery", "HAT" to "item_hat_test_cone"), decoded.profile.appearance.equipped)

        val domain = decoded.profile.toChildProfile()
        assertFalse(domain.appearance.equipped.values.contains("item_mystery"))
        assertEquals("item_hat_test_cone", domain.appearance.equipped[EquipmentSlot.HAT])
    }

    @Test
    fun export_includesFriendCardIdFriendsAndLogs() {
        val backup = sampleBackup()
        val json = encodeProfileBackup(backup)

        assertTrue(json.contains("\"friendCardId\""))
        assertTrue(json.contains("card_secret_123"))
        assertTrue(json.contains("\"friends\""))
        assertTrue(json.contains("Olle"))
        assertTrue(json.contains("\"dailyActivity\""))
        assertTrue(json.contains("\"struggledWords\""))
        assertTrue(json.contains("\"mathErrors\""))
        assertTrue(json.contains("\"friendRemovalTombstones\""))
    }

    @Test
    fun fileName_sanitizes() {
        val nowMillis = LocalDate(2026, 11, 12)
            .atStartOfDayIn(TimeZone.UTC)
            .toEpochMilliseconds()
        assertEquals("lixo-EllaÅ1-2026-11-12.json", profileBackupFileName("Ella Å/1", nowMillis, TimeZone.UTC))
        assertTrue(profileBackupFileName("///", nowMillis, TimeZone.UTC).startsWith("lixo-profil-"))
    }

    @Test
    fun practiceFields_roundTripThroughDomain() {
        val decoded = decodeProfileBackup(encodeProfileBackup(sampleBackup())).getOrThrow()
        assertEquals(1, decoded.schemaVersion)

        val error = decoded.mathErrors!!.single().toDomain("profile_ella")
        assertEquals(Subject.MATH, error.subject)
        assertEquals(5_500L, error.masteredAtEpochMillis)

        val word = decoded.struggledWords!!.single().toDomain("profile_ella")
        assertEquals(1_000L, word.firstEncounteredEpochMillis)
        assertEquals(2, word.cleanReadCount)
        assertEquals(4_500L, word.masteredAtEpochMillis)

        val daily = decoded.dailyActivity!!.single().toDomain("profile_ella")
        assertEquals(82, daily.readingWpmSum)
        assertEquals(2, daily.readingWpmRuns)
    }

    @Test
    fun decode_oldMistakeRowsWithoutSubject_inferSubjectFromTypeAndPrompt() {
        val json = """
            {
              "format":"lixo-profile-backup",
              "schemaVersion":1,
              "exportedAtEpochMillis":1,
              "profile":{"id":"p","displayName":"P"},
              "dailyActivity":[{"calendarDateIso":"2026-11-01","readingSecondsCompleted":60}],
              "struggledWords":[{"wordNormalized":"djungel","lastEncounteredEpochMillis":7000}],
              "mathErrors":[
                {"id":"a","problemType":"flag","problemPrompt":"Vilken flagga har Peru?","timestampEpochMillis":1},
                {"id":"b","problemType":"map","problemPrompt":"Klicka på Peru på kartan!","timestampEpochMillis":2},
                {"id":"c","problemType":"word_problem","problemPrompt":"Vad betyder ordet \"dog\"?\n(I have a dog.)","timestampEpochMillis":3},
                {"id":"d","problemType":"word_problem","problemPrompt":"Vilket ord saknas?\n\"k_tten\"","timestampEpochMillis":4},
                {"id":"e","problemType":"addition","problemPrompt":"Vad blir 5 + 7?","timestampEpochMillis":5}
              ]
            }
        """.trimIndent()
        val decoded = decodeProfileBackup(json).getOrThrow()
        assertEquals(1, decoded.schemaVersion)
        assertEquals(
            listOf(Subject.GEOGRAPHY, Subject.GEOGRAPHY, Subject.ENGLISH, Subject.SWEDISH, Subject.MATH),
            decoded.mathErrors!!.map { it.toDomain("p").subject }
        )
        assertTrue(decoded.mathErrors!!.all { it.toDomain("p").masteredAtEpochMillis == null })

        val daily = decoded.dailyActivity!!.single().toDomain("p")
        assertEquals(0, daily.readingWpmSum)
        assertEquals(0, daily.readingWpmRuns)

        val word = decoded.struggledWords!!.single().toDomain("p")
        assertEquals(7000L, word.firstEncounteredEpochMillis)
        assertEquals(0, word.cleanReadCount)
        assertNull(word.masteredAtEpochMillis)
    }
}
