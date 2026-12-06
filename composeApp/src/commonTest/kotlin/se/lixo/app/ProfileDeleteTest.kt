package se.lixo.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import se.lixo.app.data.local.FriendRemovalTombstone
import se.lixo.app.data.local.ProfileStore
import se.lixo.app.data.remote.FirebaseSyncService
import se.lixo.app.data.repository.ContentRepository
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.content.AvatarAppearance
import se.lixo.app.domain.content.SampleContentPack
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.FriendProfile
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathErrorLog
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.StruggledWordLog
import se.lixo.app.domain.social.Nickname

/** doc/plans/086: deleting a child profile removes every local row it owns. */
class ProfileDeleteTest {

    private val ellaId = "profile_ella_086"
    private val olleId = "profile_olle_086"

    private fun newRepo(store: ProfileStore, isDebugBuild: Boolean = false) =
        LixoRepository(
            FirebaseSyncService(),
            lexiconCache = null,
            isDebugBuild = isDebugBuild,
            profileStore = store,
            content = ContentRepository(SampleContentPack.activeContent())
        )

    private fun profile(id: String, name: String, createdAt: Long) = ChildProfile(
        id = id,
        displayName = name,
        tutorialCompleted = true,
        createdAtEpochMillis = createdAt,
        updatedAtEpochMillis = createdAt
    )

    private suspend fun seedRows(store: FakeProfileStore, id: String) {
        store.saveLevelProgress(LevelProgress(id, "level_1", 1, 3, false, 30, 40))
        store.saveDailyActivity(DailyActivityRecord(id, "2026-11-27", readingSecondsCompleted = 60))
        store.saveStruggledWord(StruggledWordLog("sw_$id", id, "korallrev", "ko-rall-rev", "level_1", 2, 1L))
        store.saveMathError(MathErrorLog("me_$id", id, MathProblemType.ADDITION, "5 + 7", 1, 0, 1L))
        store.saveFriend(id, FriendProfile("friend_$id", "card_$id", Nickname(1, 1, 1), AvatarAppearance()))
        store.saveFriendRemovalTombstone(FriendRemovalTombstone(id, "gone_$id", "mycard_$id", "gonecard_$id", 1L))
    }

    private fun hasRows(store: FakeProfileStore, id: String): Boolean =
        store.levelProgress.keys.any { it.first == id } ||
            store.dailyActivity.keys.any { it.first == id } ||
            store.struggledWords.values.any { it.profileId == id } ||
            store.mathErrors.values.any { it.profileId == id } ||
            store.friendsByProfile.containsKey(id) ||
            store.tombstones.keys.any { it.first == id }

    private suspend fun twoProfileStore(activeId: String = olleId): FakeProfileStore {
        val store = FakeProfileStore()
        store.seed(profile(ellaId, "Ella", 1000L))
        store.seed(profile(olleId, "Olle", 2000L))
        store.activeId = activeId
        seedRows(store, ellaId)
        seedRows(store, olleId)
        store.saveUnlockedItem("item_shared_1", "REWARD")
        return store
    }

    private suspend fun loadedRepo(store: ProfileStore, isDebugBuild: Boolean = false): LixoRepository {
        val repo = newRepo(store, isDebugBuild)
        repo.profilesLoaded.first { it }
        return repo
    }

    @Test
    fun deleteActiveSibling_removesAllRowsForThatProfileOnly() = runTest {
        val store = twoProfileStore()
        val repo = loadedRepo(store)

        assertTrue(repo.deleteProfile(olleId))
        repo.awaitPendingProfileWrites()

        assertFalse(hasRows(store, olleId))
        assertTrue(store.loadProfiles().none { it.id == olleId })
        assertTrue(hasRows(store, ellaId))
        assertEquals(1, store.levelProgress.keys.count { it.first == ellaId })
        assertEquals(1, store.dailyActivity.keys.count { it.first == ellaId })
        assertEquals(1, store.struggledWords.values.count { it.profileId == ellaId })
        assertEquals(1, store.mathErrors.values.count { it.profileId == ellaId })
        assertEquals(1, store.friendsByProfile[ellaId]?.size)
        assertEquals(1, store.tombstones.keys.count { it.first == ellaId })
        assertEquals(setOf("item_shared_1"), store.unlocked)
        assertEquals(ellaId, store.activeId)
    }

    @Test
    fun deleteActiveSibling_clearsInMemoryStateAndSwitchesActive() = runTest {
        val store = twoProfileStore()
        val repo = loadedRepo(store)
        assertEquals(olleId, repo.activeProfileId.value)

        assertTrue(repo.deleteProfile(olleId))

        assertEquals(listOf(ellaId), repo.profiles.value.map { it.id })
        assertEquals(ellaId, repo.activeProfileId.value)
        assertFalse(repo.levelProgressByProfile.value.containsKey(olleId))
        assertFalse(repo.dailyActivityByProfile.value.containsKey(olleId))
        assertFalse(repo.struggledWordsByProfile.value.containsKey(olleId))
        assertFalse(repo.mathErrorsByProfile.value.containsKey(olleId))
        assertFalse(repo.friendsByProfile.value.containsKey(olleId))
        assertTrue(repo.levelProgressByProfile.value.containsKey(ellaId))
        assertTrue(repo.unlockedItemIds.value.contains("item_shared_1"))
    }

    @Test
    fun deleteNonActiveSibling_keepsActiveProfile() = runTest {
        val store = twoProfileStore(activeId = olleId)
        val repo = loadedRepo(store)

        assertTrue(repo.deleteProfile(ellaId))
        repo.awaitPendingProfileWrites()

        assertEquals(listOf(olleId), repo.profiles.value.map { it.id })
        assertEquals(olleId, repo.activeProfileId.value)
        assertEquals(olleId, store.activeId)
        assertFalse(hasRows(store, ellaId))
        assertTrue(hasRows(store, olleId))
    }

    @Test
    fun delete_persistsAcrossRepositoryInstances() = runTest {
        val store = twoProfileStore()
        val repoA = loadedRepo(store)
        assertTrue(repoA.deleteProfile(olleId))
        repoA.awaitPendingProfileWrites()

        val repoB = loadedRepo(store)

        assertEquals(listOf(ellaId), repoB.profiles.value.map { it.id })
        assertEquals(ellaId, repoB.activeProfileId.value)
    }

    @Test
    fun deleteLastProfile_clearsActiveAndUnlockedPool() = runTest {
        val store = FakeProfileStore()
        store.seed(profile(ellaId, "Ella", 1000L))
        store.activeId = ellaId
        seedRows(store, ellaId)
        store.saveUnlockedItem("item_shared_1", "REWARD")
        val repo = loadedRepo(store)

        assertTrue(repo.deleteProfile(ellaId))
        repo.awaitPendingProfileWrites()

        assertTrue(repo.profiles.value.isEmpty())
        assertNull(repo.activeProfileId.value)
        assertTrue(repo.unlockedItemIds.value.isEmpty())
        assertNull(store.activeId)
        assertTrue(store.unlocked.isEmpty())
        assertFalse(hasRows(store, ellaId))

        val repoB = loadedRepo(store)
        assertTrue(repoB.profiles.value.isEmpty())
        assertNull(repoB.activeProfileId.value)
    }

    @Test
    fun deleteLastProfile_debugBuild_sagaReseededOnNextLaunch() = runTest {
        val store = FakeProfileStore()
        val repoA = loadedRepo(store, isDebugBuild = true)
        repoA.awaitPendingProfileWrites()
        assertTrue(repoA.profiles.value.any { it.id == LixoRepository.DEBUG_SAGA_PROFILE_ID })

        assertTrue(repoA.deleteProfile(LixoRepository.DEBUG_SAGA_PROFILE_ID))
        repoA.awaitPendingProfileWrites()
        assertTrue(repoA.profiles.value.isEmpty())

        val repoB = loadedRepo(store, isDebugBuild = true)
        assertTrue(repoB.profiles.value.any { it.id == LixoRepository.DEBUG_SAGA_PROFILE_ID })
    }

    @Test
    fun deleteUnknownProfile_returnsFalseAndChangesNothing() = runTest {
        val store = twoProfileStore()
        val repo = loadedRepo(store)

        assertFalse(repo.deleteProfile("profile_nope"))
        repo.awaitPendingProfileWrites()

        assertEquals(2, repo.profiles.value.size)
        assertEquals(olleId, repo.activeProfileId.value)
        assertTrue(store.deletedProfileIds.isEmpty())
        assertTrue(hasRows(store, ellaId))
        assertTrue(hasRows(store, olleId))
    }
}
