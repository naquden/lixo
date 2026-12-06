package se.lixo.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import se.lixo.app.data.local.BackupAppearance
import se.lixo.app.data.local.BackupFriend
import se.lixo.app.data.local.FriendRemovalTombstone
import se.lixo.app.data.local.ImportMode
import se.lixo.app.data.remote.CloudSyncGateway
import se.lixo.app.data.remote.FirebaseSyncService
import se.lixo.app.data.remote.fake.FakeFriendCloud
import se.lixo.app.data.repository.ContentRepository
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.content.AvatarAppearance
import se.lixo.app.domain.content.SampleContentPack
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.EquipmentSlot
import se.lixo.app.domain.model.FriendProfile
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.social.Nickname

class ProfileImportTest {

    private fun newRepo(
        store: FakeProfileStore,
        uid: String = "uid_import",
        gateway: CloudSyncGateway = FirebaseSyncService()
    ) =
        LixoRepository(
            gateway,
            friendCloud = FakeFriendCloud(uid),
            lexiconCache = null,
            isDebugBuild = false,
            profileStore = store,
            content = ContentRepository(SampleContentPack.activeContent())
        )

    @Test
    fun importAsNew_addsProfileProgressAndSelectsIt() = runTest {
        val sourceStore = FakeProfileStore()
        val source = newRepo(sourceStore)
        source.profilesLoaded.first { it }
        val ella = source.createProfile("Ella", 8)
        source.unlockWardrobeItem("item_hat_test_cone")
        source.saveLevelProgress(LevelProgress(ella.id, "level_1", 1, 3, false, 30, 40))
        source.awaitPendingProfileWrites()
        val backup = source.buildProfileBackup(ella.id)!!

        val destStore = FakeProfileStore()
        val dest = newRepo(destStore, "uid_dest")
        dest.profilesLoaded.first { it }

        assertFalse(dest.backupConflictsWithExisting(backup))
        val result = dest.importProfileBackup(backup, ImportMode.AS_NEW)
        dest.awaitPendingProfileWrites()

        val restored = result.getOrThrow()
        assertEquals(ella.id, restored.id)
        assertEquals(ella.id, dest.activeProfileId.value)
        assertEquals(1, dest.levelProgressByProfile.value[ella.id]?.size)
        assertTrue("item_hat_test_cone" in dest.unlockedItemIds.value)
    }

    @Test
    fun importReplace_overwritesProgressKeepsLocalFriendsAndCardId() = runTest {
        val store = FakeProfileStore()
        val now = 1_000L
        val ella = ChildProfile(
            id = "profile_ella",
            displayName = "Ella",
            friendCardId = "card_local",
            nickname = Nickname(1, 1, 1),
            totalStars = 10,
            createdAtEpochMillis = now,
            updatedAtEpochMillis = now
        )
        store.seed(ella)
        store.activeId = ella.id
        store.saveFriend(ella.id, FriendProfile(userId = "friend_uid", cardId = "friend_card", nick = Nickname(2, 2, 2), appearance = AvatarAppearance()))

        val sourceRepo = newRepo(store)
        sourceRepo.profilesLoaded.first { it }
        sourceRepo.saveLevelProgress(LevelProgress(ella.id, "level_1", 1, 3, false, 30, 40))
        sourceRepo.awaitPendingProfileWrites()
        val backup = sourceRepo.buildProfileBackup(ella.id)!!
        assertEquals(10, backup.profile.totalStars)

        // Mutate local state after taking the backup: stars drop, progress changes, an extra
        // local-only level row appears that the backup doesn't know about.
        sourceRepo.updateProfile(sourceRepo.profiles.value.first { it.id == ella.id }.copy(totalStars = 0))
        sourceRepo.saveLevelProgress(LevelProgress(ella.id, "level_1", 1, 0, false, 0, 0))
        sourceRepo.saveLevelProgress(LevelProgress(ella.id, "level_extra", 2, 1, false, 10, 10))
        sourceRepo.awaitPendingProfileWrites()

        assertTrue(sourceRepo.backupConflictsWithExisting(backup))
        val result = sourceRepo.importProfileBackup(backup, ImportMode.REPLACE_EXISTING)
        sourceRepo.awaitPendingProfileWrites()

        val restored = result.getOrThrow()
        assertEquals("card_local", restored.friendCardId)
        assertEquals(Nickname(1, 1, 1), restored.nickname)
        assertEquals(10, restored.totalStars)
        assertEquals(1, sourceRepo.friendsByProfile.value[ella.id]?.size)

        val progress = sourceRepo.levelProgressByProfile.value[ella.id].orEmpty()
        assertEquals(setOf("level_1"), progress.keys)
        assertEquals(3, progress["level_1"]?.starsEarned)
        assertFalse(store.levelProgress.keys.any { it.first == ella.id && it.second == "level_extra" })
    }

    @Test
    fun import_unionsUnlockedItems_neverRemoves() = runTest {
        val store = FakeProfileStore()
        val repo = newRepo(store)
        repo.profilesLoaded.first { it }
        val ella = repo.createProfile("Ella", 8)
        repo.unlockWardrobeItem("item_pants_test_shorts")
        repo.awaitPendingProfileWrites()

        val backup = repo.buildProfileBackup(ella.id)!!.copy(
            unlockedItems = listOf(
                se.lixo.app.data.local.BackupUnlockedItem("item_pants_test_shorts", 1L, "STAR_MILESTONE"),
                se.lixo.app.data.local.BackupUnlockedItem("item_hat_test_cone", 2L, "LEVEL_REWARD")
            )
        )
        repo.importProfileBackup(backup, ImportMode.REPLACE_EXISTING)
        repo.awaitPendingProfileWrites()

        assertTrue("item_pants_test_shorts" in repo.unlockedItemIds.value)
        assertTrue("item_hat_test_cone" in repo.unlockedItemIds.value)
    }

    @Test
    fun import_unknownAvatarOrEquippedItem_fallsBackToDefaults() = runTest {
        val store = FakeProfileStore()
        val repo = newRepo(store)
        repo.profilesLoaded.first { it }
        val ella = repo.createProfile("Ella", 8)
        repo.awaitPendingProfileWrites()
        val backup = repo.buildProfileBackup(ella.id)!!

        val defaultAvatarId = repo.content.active.value.defaultAvatar.id
        val backupWithBogusAppearance = backup.copy(
            profile = backup.profile.copy(
                appearance = backup.profile.appearance.copy(
                    avatarId = "avatar_nope",
                    equipped = mapOf(
                        "HAT" to "item_not_in_pack",
                        "PANTS" to "item_pants_test_shorts" // not unlocked by this profile
                    )
                ),
                unlockedAvatarIds = listOf("avatar_nope")
            )
        )

        val result = repo.importProfileBackup(backupWithBogusAppearance, ImportMode.REPLACE_EXISTING)
        repo.awaitPendingProfileWrites()
        val restored = result.getOrThrow()

        assertEquals(defaultAvatarId, restored.appearance.avatarId)
        assertTrue(restored.appearance.equipped.isEmpty())
        assertFalse("avatar_nope" in restored.unlockedAvatarIds)
    }

    @Test
    fun exportThenImportAfterWipe_restoresSameProfile() = runTest {
        val store = FakeProfileStore()
        val repoA = newRepo(store)
        repoA.profilesLoaded.first { it }
        val ella = repoA.createProfile("Ella", 8)
        repoA.unlockWardrobeItem("item_hat_test_cone")
        repoA.saveLevelProgress(LevelProgress(ella.id, "level_1", 1, 3, false, 30, 40))
        repoA.awaitPendingProfileWrites()
        val backup = repoA.buildProfileBackup(ella.id)!!

        val freshStore = FakeProfileStore()
        val repoB = newRepo(freshStore, "uid_fresh")
        repoB.profilesLoaded.first { it }
        repoB.importProfileBackup(backup, ImportMode.AS_NEW)
        repoB.awaitPendingProfileWrites()

        val repoC = newRepo(freshStore, "uid_fresh_2")
        repoC.profilesLoaded.first { it }
        assertEquals(listOf(ella.id), repoC.profiles.value.map { it.id })
        assertEquals(1, repoC.levelProgressByProfile.value[ella.id]?.size)
        assertTrue("item_hat_test_cone" in repoC.unlockedItemIds.value)
    }

    @Test
    fun conflictAndModeMismatchFailures() = runTest {
        val store = FakeProfileStore()
        val repo = newRepo(store)
        repo.profilesLoaded.first { it }
        val ella = repo.createProfile("Ella", 8)
        repo.awaitPendingProfileWrites()
        val backup = repo.buildProfileBackup(ella.id)!!

        assertTrue(repo.backupConflictsWithExisting(backup))

        val asNewOnExisting = repo.importProfileBackup(backup, ImportMode.AS_NEW)
        assertTrue(asNewOnExisting.isFailure)

        val nonExistentBackup = backup.copy(profile = backup.profile.copy(id = "profile_nobody"))
        assertFalse(repo.backupConflictsWithExisting(nonExistentBackup))
        val replaceMissing = repo.importProfileBackup(nonExistentBackup, ImportMode.REPLACE_EXISTING)
        assertTrue(replaceMissing.isFailure)
    }

    @Test
    fun exportAndImport_preservesFirebaseUid() = runTest {
        val sourceStore = FakeProfileStore().apply { cloudUid = "uid_source_123" }
        val source = newRepo(sourceStore, "uid_source_123")
        source.profilesLoaded.first { it }
        val ella = source.createProfile("Ella", 8)
        source.awaitPendingProfileWrites()

        val backup = source.buildProfileBackup(ella.id)!!
        assertEquals("uid_source_123", backup.firebaseUid)

        val destStore = FakeProfileStore()
        val dest = newRepo(destStore, "uid_dest")
        dest.profilesLoaded.first { it }
        dest.importProfileBackup(backup, ImportMode.AS_NEW).getOrThrow()
        dest.awaitPendingProfileWrites()

        assertEquals("uid_source_123", dest.cloudUid.value)
        assertEquals("uid_source_123", destStore.cloudUid)
    }

    @Test
    fun export_fallsBackToGatewayCurrentSignedInUid_whenCloudUidUnset() = runTest {
        val gateway = object : CloudSyncGateway by FirebaseSyncService() {
            override fun currentSignedInUid(): String = "uid_live_auth"
        }
        val sourceStore = FakeProfileStore()
        val source = newRepo(sourceStore, "uid_live_auth", gateway)
        source.profilesLoaded.first { it }
        val ella = source.createProfile("Ella", 8)
        source.awaitPendingProfileWrites()

        val backup = source.buildProfileBackup(ella.id)!!
        assertEquals("uid_live_auth", backup.firebaseUid)
    }

    @Test
    fun import_legacyBackupWithoutFirebaseUid_keepsExistingCloudUid() = runTest {
        val sourceStore = FakeProfileStore()
        val source = newRepo(sourceStore)
        source.profilesLoaded.first { it }
        val ella = source.createProfile("Ella", 8)
        source.awaitPendingProfileWrites()
        val legacyBackup = source.buildProfileBackup(ella.id)!!.copy(firebaseUid = null)

        val destStore = FakeProfileStore().apply { cloudUid = "uid_existing" }
        val dest = newRepo(destStore, "uid_existing")
        dest.profilesLoaded.first { it }
        dest.importProfileBackup(legacyBackup, ImportMode.AS_NEW).getOrThrow()
        dest.awaitPendingProfileWrites()

        assertEquals("uid_existing", dest.cloudUid.value)
        assertEquals("uid_existing", destStore.cloudUid)
    }

    @Test
    fun import_differentFirebaseUid_resetsVerificationFlag() = runTest {
        var liveUid = "uid_device_a"
        var ensureCalls = 0
        val gateway = object : CloudSyncGateway by FirebaseSyncService() {
            override suspend fun ensureSignedIn(): Result<String> {
                ensureCalls += 1
                return Result.success(liveUid)
            }
        }
        val store = FakeProfileStore()
        val repo = newRepo(store, liveUid, gateway)
        repo.profilesLoaded.first { it }
        val ella = repo.createProfile("Ella", 8)
        repo.awaitPendingProfileWrites()

        // First verification caches cloudUidVerified = true for uid_device_a.
        assertEquals("uid_device_a", repo.ensureCloudIdentity().getOrThrow())
        assertEquals(1, ensureCalls)
        assertEquals("uid_device_a", repo.ensureCloudIdentity().getOrThrow())
        assertEquals(1, ensureCalls)

        // Import a backup carrying a different firebaseUid.
        val backup = repo.buildProfileBackup(ella.id)!!.copy(firebaseUid = "uid_imported_b")
        repo.importProfileBackup(backup, ImportMode.REPLACE_EXISTING).getOrThrow()
        repo.awaitPendingProfileWrites()
        assertEquals("uid_imported_b", repo.cloudUid.value)
        assertEquals("uid_imported_b", store.cloudUid)

        // Subsequent ensureCloudIdentity() must NOT short-circuit on the old verified flag;
        // it reconciles against cloudGateway.ensureSignedIn().
        assertEquals("uid_device_a", repo.ensureCloudIdentity().getOrThrow())
        assertEquals(2, ensureCalls)
        assertEquals("uid_device_a", repo.cloudUid.value)
    }

    @Test
    fun exportAndImportAsNew_restoresFriendsLogsActivityAndCardId() = runTest {
        val sourceStore = FakeProfileStore().apply { cloudUid = "uid_same_device" }
        val ellaSeed = ChildProfile(
            id = "profile_ella_full",
            displayName = "Ella",
            nickname = Nickname(adj = 2, animal = 5, num = 17),
            friendCardId = "card_ella_full",
            totalStars = 21,
            tutorialCompleted = true,
            createdAtEpochMillis = 1_000L,
            updatedAtEpochMillis = 2_000L
        )
        sourceStore.seed(ellaSeed)
        sourceStore.activeId = ellaSeed.id
        sourceStore.saveFriend(
            ellaSeed.id,
            FriendProfile(
                userId = "friend_olle",
                cardId = "card_olle",
                nick = Nickname(1, 2, 3),
                appearance = AvatarAppearance(avatarId = "avatar_dog"),
                label = "Olle",
                addedAtEpochMillis = 3_000L,
                revealedAtEpochMillis = 3_500L
            )
        )
        sourceStore.saveFriendRemovalTombstone(
            FriendRemovalTombstone(
                profileId = ellaSeed.id,
                friendUid = "friend_removed",
                myCardId = "card_ella_full",
                friendCardId = "card_removed",
                createdAtEpochMillis = 4_000L
            )
        )

        val source = newRepo(sourceStore, "uid_same_device")
        source.profilesLoaded.first { it }
        val activity = DailyActivityRecord(
            profileId = ellaSeed.id,
            calendarDateIso = "2026-11-27",
            readingSecondsCompleted = 300,
            readingTasksCompleted = 2,
            mathProblemsCompleted = 16,
            mathTasksCompleted = 2,
            englishTasksCompleted = 1,
            geographyTasksCompleted = 4,
            wordsReadCount = 150
        )
        source.saveDailyActivity(activity)
        source.logStruggledWord(ellaSeed.id, "Djungel", "level_1")
        source.logMathError(ellaSeed.id, MathProblemType.SUBTRACTION, "Vad blir 14 - 8?", wrongAttempts = 2, hintsUsed = 1, subject = Subject.MATH)
        source.awaitPendingProfileWrites()

        val backup = source.buildProfileBackup(ellaSeed.id)!!
        assertEquals("card_ella_full", backup.profile.friendCardId)
        assertEquals(1, backup.friends?.size)
        assertEquals(1, backup.friendRemovalTombstones?.size)
        assertEquals(1, backup.dailyActivity?.size)
        assertEquals(1, backup.struggledWords?.size)
        assertEquals(1, backup.mathErrors?.size)

        val destStore = FakeProfileStore()
        val dest = newRepo(destStore, "uid_same_device")
        dest.profilesLoaded.first { it }
        val restored = dest.importProfileBackup(backup, ImportMode.AS_NEW).getOrThrow()
        dest.awaitPendingProfileWrites()

        assertEquals("card_ella_full", restored.friendCardId)
        assertEquals(Nickname(2, 5, 17), restored.nickname)

        val reloaded = newRepo(destStore, "uid_same_device")
        reloaded.profilesLoaded.first { it }
        val ellaReloaded = reloaded.profiles.value.single { it.id == ellaSeed.id }
        assertEquals("card_ella_full", ellaReloaded.friendCardId)
        assertEquals(Nickname(2, 5, 17), ellaReloaded.nickname)

        val friend = reloaded.friendsByProfile.value[ellaSeed.id]!!.single()
        assertEquals("friend_olle", friend.userId)
        assertEquals("Olle", friend.label)
        assertEquals(3_500L, friend.revealedAtEpochMillis)

        assertEquals(1, destStore.tombstones.size)
        assertEquals("friend_removed", destStore.tombstones.values.single().friendUid)

        val restoredActivity = reloaded.dailyActivityByProfile.value[ellaSeed.id]!!.getValue("2026-11-27")
        assertEquals(activity, restoredActivity)
        assertEquals(4, restoredActivity.geographyTasksCompleted)

        val restoredWord = reloaded.struggledWordsByProfile.value[ellaSeed.id]!!.single()
        assertEquals("djungel", restoredWord.wordNormalized)

        val restoredMath = reloaded.mathErrorsByProfile.value[ellaSeed.id]!!.single()
        assertEquals(MathProblemType.SUBTRACTION, restoredMath.problemType)
        assertEquals("Vad blir 14 - 8?", restoredMath.problemPrompt)
    }

    @Test
    fun importReplace_replacesFriendsAndLogsFromBackup() = runTest {
        val store = FakeProfileStore().apply { cloudUid = "uid_replace" }
        val ella = ChildProfile(
            id = "profile_ella",
            displayName = "Ella",
            friendCardId = "card_backup",
            nickname = Nickname(1, 2, 3),
            createdAtEpochMillis = 1_000L,
            updatedAtEpochMillis = 1_000L
        )
        store.seed(ella)
        store.activeId = ella.id
        store.saveFriend(ella.id, FriendProfile("friend_1", "card_1", Nickname(1, 1, 1), AvatarAppearance(), label = "Kalle"))

        val repo = newRepo(store, "uid_replace")
        repo.profilesLoaded.first { it }
        repo.saveDailyActivity(DailyActivityRecord(ella.id, "2026-11-26", readingSecondsCompleted = 120))
        repo.logStruggledWord(ella.id, "korallrev", "level_39")
        repo.logMathError(ella.id, MathProblemType.ADDITION, "Vad blir 5 + 7?", wrongAttempts = 1, hintsUsed = 0, subject = Subject.MATH)
        repo.awaitPendingProfileWrites()

        val backup = repo.buildProfileBackup(ella.id)!!

        // Mutate local friends and logs after backup.
        store.saveFriend(ella.id, FriendProfile("friend_extra", "card_extra", Nickname(9, 9, 9), AvatarAppearance()))
        repo.saveDailyActivity(DailyActivityRecord(ella.id, "2026-11-27", readingSecondsCompleted = 60))
        repo.logStruggledWord(ella.id, "vulkan", "level_53")
        repo.logMathError(ella.id, MathProblemType.DIVISION, "Vad blir 12 / 3?", wrongAttempts = 2, hintsUsed = 2, subject = Subject.MATH)
        repo.awaitPendingProfileWrites()

        repo.importProfileBackup(backup, ImportMode.REPLACE_EXISTING).getOrThrow()
        repo.awaitPendingProfileWrites()

        assertEquals(listOf("friend_1"), repo.friendsByProfile.value[ella.id]?.map { it.userId })
        assertEquals(setOf("2026-11-26"), repo.dailyActivityByProfile.value[ella.id]?.keys)
        assertEquals(listOf("korallrev"), repo.struggledWordsByProfile.value[ella.id]?.map { it.wordNormalized })
        assertEquals(listOf("Vad blir 5 + 7?"), repo.mathErrorsByProfile.value[ella.id]?.map { it.problemPrompt })
    }

    @Test
    fun importReplace_legacyBackupWithNullFriends_keepsLocalFriendsAndCardId() = runTest {
        val store = FakeProfileStore()
        val ella = ChildProfile(
            id = "profile_ella",
            displayName = "Ella",
            friendCardId = "card_local_kept",
            nickname = Nickname(3, 3, 3),
            createdAtEpochMillis = 1_000L,
            updatedAtEpochMillis = 1_000L
        )
        store.seed(ella)
        store.activeId = ella.id
        store.saveFriend(ella.id, FriendProfile("friend_local", "card_friend", Nickname(4, 4, 4), AvatarAppearance(), label = "Maja"))

        val repo = newRepo(store)
        repo.profilesLoaded.first { it }
        val fullBackup = repo.buildProfileBackup(ella.id)!!
        val legacyBackup = fullBackup.copy(
            profile = fullBackup.profile.copy(friendCardId = null, nickname = Nickname(9, 9, 9)),
            friends = null,
            friendRemovalTombstones = null,
            dailyActivity = null,
            struggledWords = null,
            mathErrors = null
        )

        val restored = repo.importProfileBackup(legacyBackup, ImportMode.REPLACE_EXISTING).getOrThrow()
        repo.awaitPendingProfileWrites()

        assertEquals("card_local_kept", restored.friendCardId)
        assertEquals(Nickname(3, 3, 3), restored.nickname)
        assertEquals(listOf("friend_local"), repo.friendsByProfile.value[ella.id]?.map { it.userId })
    }

    @Test
    fun import_friendWithUnknownAvatar_fallsBackToDefaultWithoutFilteringItems() = runTest {
        val store = FakeProfileStore()
        val repo = newRepo(store)
        repo.profilesLoaded.first { it }
        val ella = repo.createProfile("Ella", 8)
        repo.awaitPendingProfileWrites()

        val baseBackup = repo.buildProfileBackup(ella.id)!!
        val backupWithFriend = baseBackup.copy(
            friends = listOf(
                BackupFriend(
                    userId = "friend_unowned_gear",
                    cardId = "card_unowned_gear",
                    nick = Nickname(1, 2, 3),
                    appearance = BackupAppearance(
                        avatarId = "avatar_future_unknown",
                        equipped = mapOf(
                            "HAT" to "item_hat_test_cone", // NOT unlocked locally
                            "UNKNOWN_FUTURE_SLOT" to "item_future"
                        )
                    )
                )
            )
        )

        repo.importProfileBackup(backupWithFriend, ImportMode.REPLACE_EXISTING).getOrThrow()
        repo.awaitPendingProfileWrites()

        val restoredFriend = repo.friendsByProfile.value[ella.id]!!.single()
        assertEquals(repo.content.active.value.defaultAvatar.id, restoredFriend.appearance.avatarId)
        assertEquals(mapOf(EquipmentSlot.HAT to "item_hat_test_cone"), restoredFriend.appearance.equipped)
    }
}
