package se.lixo.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import se.lixo.app.data.local.FriendRemovalTombstone
import se.lixo.app.data.local.ImportMode
import se.lixo.app.data.local.ProfileEntity
import se.lixo.app.data.local.ProfileStore
import se.lixo.app.data.local.UnlockedItemRecord
import se.lixo.app.data.local.toDomain
import se.lixo.app.data.local.toEntity
import se.lixo.app.data.remote.FirebaseSyncService
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.domain.engine.ProgressionAndGiftEngine
import se.lixo.app.data.repository.ContentRepository
import se.lixo.app.domain.content.AvatarAppearance
import se.lixo.app.domain.content.SampleContentPack
import se.lixo.app.domain.model.BalanceConfig
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.EquipmentSlot
import se.lixo.app.domain.model.FriendProfile
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathErrorLog
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.RenameProfileResult
import se.lixo.app.domain.model.StruggledWordLog
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.social.Nickname

/**
 * In-memory [ProfileStore] used to exercise [LixoRepository]'s persistence plumbing
 * (doc/plans/008-persist-profiles.md) without a real Room database.
 */
class FakeProfileStore : ProfileStore {
    private val profilesById = LinkedHashMap<String, ChildProfile>()
    var activeId: String? = null
    val unlocked = mutableSetOf<String>()
    val unlockedMeta = LinkedHashMap<String, UnlockedItemRecord>()
    val savedProfileIds = mutableListOf<String>()
    val deletedProfileIds = mutableListOf<String>()
    val levelProgress = LinkedHashMap<Pair<String, String>, LevelProgress>()
    val dailyActivity = LinkedHashMap<Pair<String, String>, DailyActivityRecord>()
    val struggledWords = LinkedHashMap<String, StruggledWordLog>()
    val mathErrors = LinkedHashMap<String, MathErrorLog>()
    val friendsByProfile = LinkedHashMap<String, LinkedHashMap<String, FriendProfile>>()
    var cloudUid: String? = null

    fun seed(profile: ChildProfile) {
        profilesById[profile.id] = profile
    }

    override suspend fun loadProfiles(): List<ChildProfile> =
        profilesById.values.sortedBy { it.createdAtEpochMillis }

    override suspend fun loadActiveProfileId(): String? = activeId

    override suspend fun loadUnlockedItemIds(): Set<String> = unlocked.toSet()

    override suspend fun loadLevelProgress(): List<LevelProgress> = levelProgress.values.toList()

    override suspend fun saveProfile(profile: ChildProfile) {
        profilesById[profile.id] = profile
        savedProfileIds.add(profile.id)
    }

    override suspend fun saveActiveProfileId(profileId: String) {
        activeId = profileId
    }

    override suspend fun deleteProfileData(profileId: String, clearUnlockedItems: Boolean) {
        profilesById.remove(profileId)
        levelProgress.keys.filter { it.first == profileId }.forEach { levelProgress.remove(it) }
        dailyActivity.keys.filter { it.first == profileId }.forEach { dailyActivity.remove(it) }
        tombstones.keys.filter { it.first == profileId }.forEach { tombstones.remove(it) }
        struggledWords.values.filter { it.profileId == profileId }.map { it.id }.forEach { struggledWords.remove(it) }
        mathErrors.values.filter { it.profileId == profileId }.map { it.id }.forEach { mathErrors.remove(it) }
        friendsByProfile.remove(profileId)
        if (activeId == profileId) activeId = null
        if (clearUnlockedItems) {
            unlocked.clear()
            unlockedMeta.clear()
        }
        deletedProfileIds.add(profileId)
    }

    override suspend fun saveUnlockedItem(itemId: String, source: String) {
        unlocked.add(itemId)
        unlockedMeta.getOrPut(itemId) { UnlockedItemRecord(itemId, 0L, source) }
    }

    override suspend fun saveLevelProgress(progress: LevelProgress) {
        levelProgress[progress.profileId to progress.levelId] = progress
    }

    override suspend fun loadUnlockedItems(): List<UnlockedItemRecord> =
        unlocked.map { unlockedMeta[it] ?: UnlockedItemRecord(it, 0L, "UNKNOWN") }

    override suspend fun saveUnlockedItems(items: List<UnlockedItemRecord>) {
        for (record in items) {
            if (record.itemId !in unlocked) {
                unlocked.add(record.itemId)
                unlockedMeta[record.itemId] = record
            }
        }
    }

    override suspend fun replaceLevelProgress(profileId: String, progress: List<LevelProgress>) {
        val keysToRemove = levelProgress.keys.filter { it.first == profileId }
        keysToRemove.forEach { levelProgress.remove(it) }
        progress.forEach { levelProgress[it.profileId to it.levelId] = it }
    }

    override suspend fun loadDailyActivity(): List<DailyActivityRecord> = dailyActivity.values.toList()

    override suspend fun saveDailyActivity(record: DailyActivityRecord) {
        dailyActivity[record.profileId to record.calendarDateIso] = record
    }

    override suspend fun replaceDailyActivity(profileId: String, rows: List<DailyActivityRecord>) {
        val keysToRemove = dailyActivity.keys.filter { it.first == profileId }
        keysToRemove.forEach { dailyActivity.remove(it) }
        rows.forEach { dailyActivity[it.profileId to it.calendarDateIso] = it }
    }

    override suspend fun loadStruggledWords(): List<StruggledWordLog> = struggledWords.values.toList()

    override suspend fun saveStruggledWord(log: StruggledWordLog) {
        struggledWords[log.id] = log
    }

    override suspend fun replaceStruggledWords(profileId: String, rows: List<StruggledWordLog>) {
        val keysToRemove = struggledWords.values.filter { it.profileId == profileId }.map { it.id }
        keysToRemove.forEach { struggledWords.remove(it) }
        rows.forEach { struggledWords[it.id] = it }
    }

    override suspend fun loadMathErrors(): List<MathErrorLog> = mathErrors.values.toList()

    override suspend fun saveMathError(log: MathErrorLog) {
        mathErrors[log.id] = log
    }

    override suspend fun replaceMathErrors(profileId: String, rows: List<MathErrorLog>) {
        val keysToRemove = mathErrors.values.filter { it.profileId == profileId }.map { it.id }
        keysToRemove.forEach { mathErrors.remove(it) }
        rows.forEach { mathErrors[it.id] = it }
    }

    override suspend fun loadFriends(): Map<String, List<FriendProfile>> =
        friendsByProfile.mapValues { (_, byUid) -> byUid.values.toList() }

    override suspend fun saveFriend(profileId: String, friend: FriendProfile) {
        friendsByProfile.getOrPut(profileId) { LinkedHashMap() }[friend.userId] = friend
    }

    override suspend fun deleteFriend(profileId: String, friendUid: String) {
        friendsByProfile[profileId]?.remove(friendUid)
    }

    override suspend fun replaceFriends(profileId: String, friends: List<FriendProfile>) {
        val map = LinkedHashMap<String, FriendProfile>()
        friends.forEach { map[it.userId] = it }
        friendsByProfile[profileId] = map
    }

    override suspend fun updateFriendCard(profileId: String, friendUid: String, nick: Nickname, appearance: AvatarAppearance) {
        val existing = friendsByProfile[profileId]?.get(friendUid) ?: return
        friendsByProfile.getOrPut(profileId) { LinkedHashMap() }[friendUid] = existing.copy(nick = nick, appearance = appearance)
    }

    override suspend fun setFriendLabel(profileId: String, friendUid: String, label: String?) {
        val existing = friendsByProfile[profileId]?.get(friendUid) ?: return
        friendsByProfile.getOrPut(profileId) { LinkedHashMap() }[friendUid] = existing.copy(label = label)
    }

    override suspend fun markFriendRevealed(profileId: String, friendUid: String, revealedAtEpochMillis: Long) {
        val existing = friendsByProfile[profileId]?.get(friendUid) ?: return
        friendsByProfile.getOrPut(profileId) { LinkedHashMap() }[friendUid] = existing.copy(revealedAtEpochMillis = revealedAtEpochMillis)
    }

    override suspend fun loadCloudUid(): String? = cloudUid

    override suspend fun saveCloudUid(uid: String) {
        cloudUid = uid
    }

    val tombstones = LinkedHashMap<Pair<String, String>, FriendRemovalTombstone>()

    override suspend fun loadFriendRemovalTombstones(): List<FriendRemovalTombstone> = tombstones.values.toList()

    override suspend fun saveFriendRemovalTombstone(tombstone: FriendRemovalTombstone) {
        tombstones[tombstone.profileId to tombstone.friendUid] = tombstone
    }

    override suspend fun deleteFriendRemovalTombstone(profileId: String, friendUid: String) {
        tombstones.remove(profileId to friendUid)
    }

    override suspend fun replaceFriendRemovalTombstones(profileId: String, tombstones: List<FriendRemovalTombstone>) {
        val keysToRemove = this.tombstones.keys.filter { it.first == profileId }
        keysToRemove.forEach { this.tombstones.remove(it) }
        tombstones.forEach { this.tombstones[profileId to it.friendUid] = it }
    }
}

class ProfileStoreTest {

    private fun newRepo(store: ProfileStore?, isDebugBuild: Boolean) =
        LixoRepository(
            FirebaseSyncService(),
            lexiconCache = null,
            isDebugBuild = isDebugBuild,
            profileStore = store,
            content = ContentRepository(SampleContentPack.activeContent())
        )

    @Test
    fun profiles_persistAcrossRepositoryInstances() = runTest {
        val store = FakeProfileStore()
        val repoA = newRepo(store, isDebugBuild = false)
        repoA.profilesLoaded.first { it }
        val ella = repoA.createProfile("Ella", 7)
        repoA.awaitPendingProfileWrites()

        val repoB = newRepo(store, isDebugBuild = false)
        repoB.profilesLoaded.first { it }

        assertEquals(listOf(ella.id), repoB.profiles.value.map { it.id })
        assertEquals("Ella", repoB.profiles.value.single().displayName)
        assertEquals(ella.id, repoB.activeProfileId.value)
    }

    @Test
    fun debugSeed_doesNotOverwriteUserProfiles() = runTest {
        val now = 1_000L
        val store = FakeProfileStore()
        val ella = ChildProfile(id = "profile_ella", displayName = "Ella", createdAtEpochMillis = now, updatedAtEpochMillis = now)
        val saga = ChildProfile(
            id = LixoRepository.DEBUG_SAGA_PROFILE_ID,
            displayName = "Saga2",
            totalStars = 9,
            createdAtEpochMillis = now + 1,
            updatedAtEpochMillis = now + 1
        )
        store.seed(ella)
        store.seed(saga)

        val repo = newRepo(store, isDebugBuild = true)
        repo.profilesLoaded.first { it }
        repo.awaitPendingProfileWrites()

        val byId = repo.profiles.value.associateBy { it.id }
        assertEquals("Ella", byId.getValue("profile_ella").displayName)
        assertEquals("Saga2", byId.getValue(LixoRepository.DEBUG_SAGA_PROFILE_ID).displayName)
        assertEquals(9, byId.getValue(LixoRepository.DEBUG_SAGA_PROFILE_ID).totalStars)
        assertTrue(store.savedProfileIds.isEmpty())
    }

    @Test
    fun debugSeed_addsSagaWhenMissing() = runTest {
        val now = 1_000L
        val store = FakeProfileStore()
        store.seed(ChildProfile(id = "profile_ella", displayName = "Ella", createdAtEpochMillis = now, updatedAtEpochMillis = now))
        store.activeId = "profile_ella"

        val repo = newRepo(store, isDebugBuild = true)
        repo.profilesLoaded.first { it }
        repo.awaitPendingProfileWrites()

        val ids = repo.profiles.value.map { it.id }.toSet()
        assertTrue(ids.contains(LixoRepository.DEBUG_SAGA_PROFILE_ID))
        assertTrue(ids.contains("profile_ella"))
        assertEquals("profile_ella", repo.activeProfileId.value)
        assertTrue(repo.unlockedItemIds.value.contains(repo.content.active.value.dropRules.tutorialRewardItemId))
        assertEquals(listOf(LixoRepository.DEBUG_SAGA_PROFILE_ID), store.savedProfileIds)
    }

    @Test
    fun release_neverSeedsSaga() = runTest {
        val store = FakeProfileStore()
        val repo = newRepo(store, isDebugBuild = false)
        repo.profilesLoaded.first { it }
        repo.awaitPendingProfileWrites()

        assertTrue(repo.profiles.value.isEmpty())
        assertNull(repo.activeProfileId.value)
        assertTrue(store.loadProfiles().isEmpty())
    }

    @Test
    fun unlockAndEquip_persisted() = runTest {
        val store = FakeProfileStore()
        val repoA = newRepo(store, isDebugBuild = false)
        repoA.profilesLoaded.first { it }
        val ella = repoA.createProfile("Ella", 7)
        repoA.awaitPendingProfileWrites()

        repoA.unlockWardrobeItem("item_hat_test_cone")
        repoA.equipItemOnActiveProfile(EquipmentSlot.HAT, "item_hat_test_cone")
        repoA.awaitPendingProfileWrites()

        val repoB = newRepo(store, isDebugBuild = false)
        repoB.profilesLoaded.first { it }

        assertTrue(repoB.unlockedItemIds.value.contains("item_hat_test_cone"))
        val profile = repoB.profiles.value.single { it.id == ella.id }
        assertEquals("item_hat_test_cone", profile.appearance.equipped[EquipmentSlot.HAT])
    }

    @Test
    fun equipLeftHandItemInRightHand_stored() = runTest {
        val store = FakeProfileStore()
        val repoA = newRepo(store, isDebugBuild = false)
        repoA.profilesLoaded.first { it }
        val ella = repoA.createProfile("Ella", 7)
        repoA.awaitPendingProfileWrites()

        repoA.unlockWardrobeItem("item_hand_left_test_shield")
        repoA.equipItemOnActiveProfile(EquipmentSlot.HAND_RIGHT, "item_hand_left_test_shield")
        repoA.awaitPendingProfileWrites()

        val profile = repoA.profiles.value.single { it.id == ella.id }
        assertEquals("item_hand_left_test_shield", profile.appearance.equipped[EquipmentSlot.HAND_RIGHT])
    }

    @Test
    fun equipHatInShoes_ignored() = runTest {
        val store = FakeProfileStore()
        val repoA = newRepo(store, isDebugBuild = false)
        repoA.profilesLoaded.first { it }
        val ella = repoA.createProfile("Ella", 7)
        repoA.awaitPendingProfileWrites()

        repoA.unlockWardrobeItem("item_hat_test_cone")
        repoA.equipItemOnActiveProfile(EquipmentSlot.SHOES, "item_hat_test_cone")
        repoA.awaitPendingProfileWrites()

        val profile = repoA.profiles.value.single { it.id == ella.id }
        assertTrue(EquipmentSlot.SHOES !in profile.appearance.equipped)
    }

    @Test
    fun equipSameHandItemInOtherHand_movesIt() = runTest {
        val store = FakeProfileStore()
        val repoA = newRepo(store, isDebugBuild = false)
        repoA.profilesLoaded.first { it }
        val ella = repoA.createProfile("Ella", 7)
        repoA.awaitPendingProfileWrites()

        repoA.unlockWardrobeItem("item_hat_test_cone")
        repoA.unlockWardrobeItem("item_hand_right_test_wand")
        repoA.equipItemOnActiveProfile(EquipmentSlot.HAT, "item_hat_test_cone")
        repoA.equipItemOnActiveProfile(EquipmentSlot.HAND_RIGHT, "item_hand_right_test_wand")
        repoA.equipItemOnActiveProfile(EquipmentSlot.HAND_LEFT, "item_hand_right_test_wand")
        repoA.awaitPendingProfileWrites()

        val profile = repoA.profiles.value.single { it.id == ella.id }
        assertEquals(
            mapOf(EquipmentSlot.HAT to "item_hat_test_cone", EquipmentSlot.HAND_LEFT to "item_hand_right_test_wand"),
            profile.appearance.equipped
        )

        val repoB = newRepo(store, isDebugBuild = false)
        repoB.profilesLoaded.first { it }
        val reloaded = repoB.profiles.value.single { it.id == ella.id }
        assertEquals(profile.appearance.equipped, reloaded.appearance.equipped)
    }

    @Test
    fun selectProfile_persistsActiveId() = runTest {
        val store = FakeProfileStore()
        val repoA = newRepo(store, isDebugBuild = false)
        repoA.profilesLoaded.first { it }
        val ella = repoA.createProfile("Ella", 7)
        val kalle = repoA.createProfile("Kalle", 8)
        repoA.selectProfile(ella.id)
        repoA.awaitPendingProfileWrites()

        assertEquals(ella.id, store.loadActiveProfileId())

        val repoB = newRepo(store, isDebugBuild = false)
        repoB.profilesLoaded.first { it }
        assertEquals(ella.id, repoB.activeProfileId.value)
        assertEquals(2, repoB.profiles.value.size)
        assertFalse(kalle.id == ella.id)
    }

    @Test
    fun mapper_roundTrip() {
        val p = ChildProfile(
            id = "profile_x",
            displayName = "Testa",
            nickname = Nickname(adj = 1, animal = 2, num = 42),
            friendCardId = "card_testa_123",
            ageYears = 9,
            tutorialCompleted = true,
            tutorialSkippableByParent = true,
            appearance = AvatarAppearance(
                avatarId = "avatar_dog",
                tintHex = 0xFF112233,
                eyeIndex = 2,
                smileIndex = 1,
                equipped = mapOf(
                    EquipmentSlot.HAT to "item_hat_1",
                    EquipmentSlot.SHOES to "item_shoes_1"
                )
            ),
            unlockedAvatarIds = setOf("avatar_cat", "avatar_dog"),
            currentLevelOrder = 12,
            totalStars = 42,
            currentStreakDays = 3,
            bestStreakDays = 10,
            lastStreakDateIso = "2026-11-01",
            dailyReadingGoalMinutes = 20,
            dailyMathGoalProblems = 15,
            createdAtEpochMillis = 1000L,
            updatedAtEpochMillis = 2000L,
            chestProgressHalfPoints = 3,
            achievementProgress = mapOf("ach_1" to 2, "ach_2" to 5),
            achievementCountedLevelIds = mapOf("ach_1" to setOf("level_1", "level_2")),
            unlockedAchievementIds = setOf("ach_1"),
            pendingAchievementRewardIds = setOf("ach_2"),
            chestsSinceRarePlus = 2,
            chestsSinceEpicPlus = 7,
            chestsSinceLegendary = 13
        )

        assertEquals(p, p.toEntity().toDomain())
    }

    @Test
    fun levelProgress_persistsAcrossRepositoryInstances() = runTest {
        val store = FakeProfileStore()
        val repoA = newRepo(store, isDebugBuild = false)
        repoA.profilesLoaded.first { it }
        val ella = repoA.createProfile("Ella", 7)
        val l1 = repoA.levels.value.filter { it.subject == Subject.SWEDISH }.sortedBy { it.order }.first()
        val saved = LevelProgress(
            profileId = ella.id,
            levelId = l1.id,
            levelOrder = l1.order,
            starsEarned = 2,
            completedInAiMode = false,
            bestTimeSeconds = 42,
            bestWpm = 30,
            completedTimedChallenge = true,
            timesCompleted = 3,
            updatedAtEpochMillis = 1234L
        )
        repoA.saveLevelProgress(saved)
        repoA.awaitPendingProfileWrites()

        val repoB = newRepo(store, isDebugBuild = false)
        repoB.profilesLoaded.first { it }

        assertEquals(saved, repoB.levelProgressByProfile.value[ella.id]?.get(l1.id))
    }

    @Test
    fun levelProgress_nextLevelUnlockedAfterColdStart() = runTest {
        val store = FakeProfileStore()
        val repoA = newRepo(store, isDebugBuild = false)
        repoA.profilesLoaded.first { it }
        val ella = repoA.createProfile("Ella", 7)
        val swedishLevels = repoA.levels.value.filter { it.subject == Subject.SWEDISH }.sortedBy { it.order }
        val l1 = swedishLevels[0]
        val l2 = swedishLevels[1]
        val l3 = swedishLevels[2]
        repoA.saveLevelProgress(
            LevelProgress(
                profileId = ella.id,
                levelId = l1.id,
                levelOrder = l1.order,
                starsEarned = 2,
                completedInAiMode = false,
                bestTimeSeconds = 42,
                bestWpm = 30,
                completedTimedChallenge = true,
                timesCompleted = 3,
                updatedAtEpochMillis = 1234L
            )
        )
        repoA.awaitPendingProfileWrites()

        val repoB = newRepo(store, isDebugBuild = false)
        repoB.profilesLoaded.first { it }

        val progressByLevelId = repoB.levelProgressByProfile.value[ella.id].orEmpty()
        val engine = ProgressionAndGiftEngine()
        assertTrue(engine.isLevelUnlocked(l2.order, progressByLevelId, repoB.levels.value))
        assertFalse(engine.isLevelUnlocked(l3.order, progressByLevelId, repoB.levels.value))
    }

    @Test
    fun levelProgress_mapperRoundTrip() {
        val p = LevelProgress(
            profileId = "profile_x",
            levelId = "level_1",
            levelOrder = 1,
            starsEarned = 3,
            completedInAiMode = true,
            bestTimeSeconds = 60,
            bestWpm = 55,
            completedTimedChallenge = true,
            timesCompleted = 5,
            updatedAtEpochMillis = 9999L
        )

        assertEquals(p, p.toEntity().toDomain())
    }

    @Test
    fun friend_mapperRoundTrip() {
        val friend = FriendProfile(
            userId = "friend_uid_1",
            cardId = "card_friend_1",
            nick = Nickname(adj = 3, animal = 4, num = 7),
            appearance = AvatarAppearance(avatarId = "avatar_dog", equipped = mapOf(EquipmentSlot.HAT to "item_hat_1")),
            label = "Olle",
            addedAtEpochMillis = 1000L,
            revealedAtEpochMillis = 2000L
        )
        assertEquals(friend, friend.toEntity("profile_x").toDomain())
    }

    @Test
    fun friends_persistAcrossRepositoryInstancesAndStayScopedPerProfile() = runTest {
        val store = FakeProfileStore()
        val repoA = newRepo(store, isDebugBuild = false)
        repoA.profilesLoaded.first { it }
        val ella = repoA.createProfile("Ella", 7)
        val kalle = repoA.createProfile("Kalle", 8)

        store.saveFriend(
            ella.id,
            FriendProfile(
                userId = "friend_1",
                cardId = "card_1",
                nick = Nickname(0, 0, 1),
                appearance = AvatarAppearance(),
                label = "Min vän",
                addedAtEpochMillis = 500L
            )
        )

        val repoB = newRepo(store, isDebugBuild = false)
        repoB.profilesLoaded.first { it }

        assertEquals(1, repoB.friendsByProfile.value[ella.id]?.size)
        assertEquals("Min vän", repoB.friendsByProfile.value[ella.id]?.first()?.label)
        assertTrue(repoB.friendsByProfile.value[kalle.id].orEmpty().isEmpty())
    }

    // --- doc/plans/050: rename profile ---

    @Test
    fun renameProfile_persistsAcrossRepositoryInstances() = runTest {
        val store = FakeProfileStore()
        val repoA = newRepo(store, isDebugBuild = false)
        repoA.profilesLoaded.first { it }
        val ella = repoA.createProfile("Ella", 7)
        repoA.awaitPendingProfileWrites()

        assertEquals(RenameProfileResult.RENAMED, repoA.renameProfile(ella.id, "  Elsa  "))
        repoA.awaitPendingProfileWrites()

        val repoB = newRepo(store, isDebugBuild = false)
        repoB.profilesLoaded.first { it }
        val reloaded = repoB.profiles.value.single()
        assertEquals("Elsa", reloaded.displayName)
        assertEquals(ella.id, reloaded.id)
    }

    @Test
    fun renameProfile_blankName_isRejected() = runTest {
        val repo = newRepo(FakeProfileStore(), isDebugBuild = false)
        repo.profilesLoaded.first { it }
        val ella = repo.createProfile("Ella", 7)

        assertEquals(RenameProfileResult.BLANK, repo.renameProfile(ella.id, "   "))
        assertEquals("Ella", repo.profiles.value.single().displayName)
    }

    @Test
    fun renameProfile_unknownId_returnsUnknownProfile() = runTest {
        val repo = newRepo(FakeProfileStore(), isDebugBuild = false)
        repo.profilesLoaded.first { it }
        repo.createProfile("Ella", 7)

        assertEquals(RenameProfileResult.UNKNOWN_PROFILE, repo.renameProfile("nope", "Elsa"))
        assertEquals("Ella", repo.profiles.value.single().displayName)
    }

    @Test
    fun renameProfile_truncatesToMaxLength() = runTest {
        val repo = newRepo(FakeProfileStore(), isDebugBuild = false)
        repo.profilesLoaded.first { it }
        val ella = repo.createProfile("Ella", 7)
        val longName = "abcdefghij".repeat(3)

        assertEquals(RenameProfileResult.RENAMED, repo.renameProfile(ella.id, longName))
        assertEquals(longName.take(BalanceConfig.PROFILE_NAME_MAX_LENGTH), repo.profiles.value.single().displayName)
    }

    @Test
    fun renameProfile_onlyTouchesTargetProfile() = runTest {
        val repo = newRepo(FakeProfileStore(), isDebugBuild = false)
        repo.profilesLoaded.first { it }
        val ella = repo.createProfile("Ella", 7)
        val olle = repo.createProfile("Olle", 8)

        assertEquals(RenameProfileResult.RENAMED, repo.renameProfile(olle.id, "Elsa"))
        val byId = repo.profiles.value.associateBy { it.id }
        assertEquals("Ella", byId.getValue(ella.id).displayName)
        assertEquals("Elsa", byId.getValue(olle.id).displayName)
    }

    @Test
    fun renameProfile_duplicateName_isRejected() = runTest {
        val store = FakeProfileStore()
        val repo = newRepo(store, isDebugBuild = false)
        repo.profilesLoaded.first { it }
        val ella = repo.createProfile("Ella", 7)
        val olle = repo.createProfile("Olle", 8)
        repo.awaitPendingProfileWrites()
        val writesBefore = store.savedProfileIds.size

        assertEquals(RenameProfileResult.TAKEN, repo.renameProfile(olle.id, " ella "))
        repo.awaitPendingProfileWrites()

        val byId = repo.profiles.value.associateBy { it.id }
        assertEquals("Ella", byId.getValue(ella.id).displayName)
        assertEquals("Olle", byId.getValue(olle.id).displayName)
        assertEquals(writesBefore, store.savedProfileIds.size)
    }

    @Test
    fun renameProfile_caseChangeOfOwnName_isAllowed() = runTest {
        val repo = newRepo(FakeProfileStore(), isDebugBuild = false)
        repo.profilesLoaded.first { it }
        val ella = repo.createProfile("ella", 7)

        assertEquals(RenameProfileResult.RENAMED, repo.renameProfile(ella.id, "Ella"))
        assertEquals("Ella", repo.profiles.value.single().displayName)
    }

    @Test
    fun createProfile_duplicateName_getsSuffix() = runTest {
        val repo = newRepo(FakeProfileStore(), isDebugBuild = false)
        repo.profilesLoaded.first { it }

        assertEquals("Ella", repo.createProfile("Ella", 7).displayName)
        assertEquals("Ella 2", repo.createProfile("Ella", 7).displayName)
        assertEquals("Ella 3", repo.createProfile("Ella", 7).displayName)
    }

    @Test
    fun importAsNew_duplicateName_getsSuffix() = runTest {
        val repoA = newRepo(FakeProfileStore(), isDebugBuild = false)
        repoA.profilesLoaded.first { it }
        val remoteElla = repoA.createProfile("Ella", 7)
        val backup = repoA.buildProfileBackup(remoteElla.id)!!
        val otherDeviceBackup = backup.copy(profile = backup.profile.copy(id = "profile_other_device_ella"))

        val repoB = newRepo(FakeProfileStore(), isDebugBuild = false)
        repoB.profilesLoaded.first { it }
        repoB.createProfile("Ella", 7)

        val imported = repoB.importProfileBackup(otherDeviceBackup, ImportMode.AS_NEW).getOrThrow()
        assertEquals("Ella 2", imported.displayName)
        assertEquals(listOf("Ella", "Ella 2"), repoB.profiles.value.map { it.displayName })
    }

    // --- doc/plans/062: legacy v7 appearanceJson + unlockedAvatarsCsv decoding ---

    @Test
    fun legacyV7ProfileEntity_decodesAvatarTypeEquippedItemsAndUnlockedAvatars() {
        val entity = ProfileEntity(
            id = "profile_legacy",
            displayName = "Ella",
            nicknameJson = null,
            friendCardId = null,
            ageYears = 7,
            tutorialCompleted = true,
            tutorialSkippableByParent = true,
            appearanceJson = """{"avatarType":"DOG","primaryTintHex":4294288931,"eyeExpressionIndex":2,"smileExpressionIndex":1,"equippedItems":{"HAT":"item_hat_1"}}""",
            unlockedAvatarIdsCsv = "CAT,DOG,KNIGHT",
            currentLevelOrder = 4,
            totalStars = 15,
            currentStreakDays = 2,
            bestStreakDays = 5,
            lastStreakDateIso = "2026-11-08",
            dailyReadingGoalMinutes = 15,
            dailyMathGoalProblems = 10,
            createdAtEpochMillis = 1000L,
            updatedAtEpochMillis = 2000L,
            chestProgressHalfPoints = 1
        )

        val decoded = entity.toDomain()
        assertEquals(
            AvatarAppearance(
                avatarId = "avatar_dog",
                tintHex = null,
                eyeIndex = 2,
                smileIndex = 1,
                equipped = mapOf(EquipmentSlot.HAT to "item_hat_1")
            ),
            decoded.appearance
        )
        assertEquals(setOf("avatar_cat", "avatar_dog", "avatar_knight"), decoded.unlockedAvatarIds)
    }

    @Test
    fun legacyV7ProfileEntity_customTintHex_isPreserved() {
        val entity = ProfileEntity(
            id = "profile_legacy_tint",
            displayName = "Kalle",
            nicknameJson = null,
            friendCardId = null,
            ageYears = 8,
            tutorialCompleted = true,
            tutorialSkippableByParent = false,
            appearanceJson = """{"avatarType":"WIZARD","primaryTintHex":4279312947,"eyeExpressionIndex":1,"smileExpressionIndex":0,"equippedItems":{}}""",
            unlockedAvatarIdsCsv = "CAT,WIZARD",
            currentLevelOrder = 2,
            totalStars = 90,
            currentStreakDays = 1,
            bestStreakDays = 3,
            lastStreakDateIso = null,
            dailyReadingGoalMinutes = 15,
            dailyMathGoalProblems = 10,
            createdAtEpochMillis = 1000L,
            updatedAtEpochMillis = 2000L,
            chestProgressHalfPoints = 0
        )

        val decoded = entity.toDomain()
        assertEquals("avatar_wizard", decoded.appearance.avatarId)
        assertEquals(4279312947L, decoded.appearance.tintHex)
        assertEquals(setOf("avatar_cat", "avatar_wizard"), decoded.unlockedAvatarIds)
    }

    // --- doc/plans/063: wardrobe tint choices + reset tintHex on avatar switch ---

    @Test
    fun wardrobeTintChoices_startsWithNullDefaultAndIncludesBrownAndMetallicGrey() {
        val choices = se.lixo.app.ui.screens.wardrobe.WARDROBE_TINT_CHOICES
        assertNull(choices.first(), "first swatch must be null (no tint / avatar default)")
        assertTrue(0xFF6D4C41L in choices, "brown swatch must be present for Bear")
        assertTrue(0xFF90A4AEL in choices, "metallic grey swatch must be present for Robot")
    }

    @Test
    fun selectAvatarOnActiveProfile_resetsTintHexToNullWhenSwitchingCharacter() = runTest {
        val store = FakeProfileStore()
        store.seed(
            ChildProfile(
                id = "p_tint",
                displayName = "Ella",
                unlockedAvatarIds = setOf("avatar_cat", "avatar_dog")
            )
        )
        store.activeId = "p_tint"
        val repo = newRepo(store, isDebugBuild = false)
        repo.profilesLoaded.first { it }

        repo.customizeBaseAppearanceOnActiveProfile(0xFFE74C3CL, 1, 0)
        assertEquals(0xFFE74C3CL, repo.profiles.value.first().appearance.tintHex)

        // Selecting the already-active avatar keeps custom tintHex
        repo.selectAvatarOnActiveProfile("avatar_cat")
        assertEquals(0xFFE74C3CL, repo.profiles.value.first().appearance.tintHex)

        // Switching to a different avatar resets tintHex to null (avatar default)
        repo.selectAvatarOnActiveProfile("avatar_dog")
        assertEquals("avatar_dog", repo.profiles.value.first().appearance.avatarId)
        assertNull(repo.profiles.value.first().appearance.tintHex, "switching character must reset tintHex to null (avatar default)")
    }

    // --- doc/plans/065: completeTutorial idempotency ---

    @Test
    fun completeTutorial_equipsStarterHatOnce() = runTest {
        val store = FakeProfileStore()
        val repo = newRepo(store, isDebugBuild = false)
        repo.profilesLoaded.first { it }
        val ella = repo.createProfile("Ella", 7)
        val rewardId = repo.content.active.value.dropRules.tutorialRewardItemId

        repo.completeTutorial(ella.id)

        val updated = repo.profiles.value.single { it.id == ella.id }
        assertTrue(updated.tutorialCompleted)
        assertEquals(rewardId, updated.appearance.equipped[EquipmentSlot.HAT])
        assertTrue(rewardId in repo.unlockedItemIds.value)
    }

    @Test
    fun completeTutorial_isNoOpForCompletedProfile_keepsChosenHat() = runTest {
        val store = FakeProfileStore()
        val repoA = newRepo(store, isDebugBuild = false)
        repoA.profilesLoaded.first { it }
        val ella = repoA.createProfile("Ella", 7)
        val rewardId = repoA.content.active.value.dropRules.tutorialRewardItemId
        val otherHatId = repoA.content.active.value.itemsById.values
            .first { it.slot == EquipmentSlot.HAT && it.id != rewardId }.id

        repoA.completeTutorial(ella.id)
        repoA.unlockWardrobeItem(otherHatId)
        repoA.equipItemOnActiveProfile(EquipmentSlot.HAT, otherHatId)
        assertEquals(otherHatId, repoA.profiles.value.single { it.id == ella.id }.appearance.equipped[EquipmentSlot.HAT])

        // Calling completeTutorial again must be a no-op and never overwrite the chosen hat.
        repoA.completeTutorial(ella.id)
        assertEquals(otherHatId, repoA.profiles.value.single { it.id == ella.id }.appearance.equipped[EquipmentSlot.HAT])

        repoA.awaitPendingProfileWrites()
        val repoB = newRepo(store, isDebugBuild = false)
        repoB.profilesLoaded.first { it }
        assertEquals(otherHatId, repoB.profiles.value.single { it.id == ella.id }.appearance.equipped[EquipmentSlot.HAT])
    }

    // --- doc/plans/088: reading intro runs on first reading level, so a hat may already be equipped ---

    @Test
    fun completeTutorial_keepsAlreadyEquippedHat_whenChildEarnedHatBeforeReading() = runTest {
        val store = FakeProfileStore()
        val repo = newRepo(store, isDebugBuild = false)
        repo.profilesLoaded.first { it }
        val ella = repo.createProfile("Ella", 7)
        val rewardId = repo.content.active.value.dropRules.tutorialRewardItemId
        val otherHatId = repo.content.active.value.itemsById.values
            .first { it.slot == EquipmentSlot.HAT && it.id != rewardId }.id

        // The child earned and equipped another hat (e.g. from Math/Geography) before reading.
        repo.unlockWardrobeItem(otherHatId)
        repo.equipItemOnActiveProfile(EquipmentSlot.HAT, otherHatId)
        assertEquals(otherHatId, repo.profiles.value.single { it.id == ella.id }.appearance.equipped[EquipmentSlot.HAT])

        repo.completeTutorial(ella.id)

        val updated = repo.profiles.value.single { it.id == ella.id }
        assertTrue(updated.tutorialCompleted)
        assertEquals(otherHatId, updated.appearance.equipped[EquipmentSlot.HAT], "equipped hat must be preserved")
        assertTrue(rewardId in repo.unlockedItemIds.value, "starter hat is still unlocked")
    }

    // --- doc/plans/072: daily activity, struggled words, and math errors persist across restarts ---

    @Test
    fun dailyActivityStruggledWordsAndMathErrors_persistAcrossRepositoryInstances() = runTest {
        val store = FakeProfileStore()
        val repoA = newRepo(store, isDebugBuild = false)
        repoA.profilesLoaded.first { it }
        val ella = repoA.createProfile("Ella", 8)

        val record = DailyActivityRecord(
            profileId = ella.id,
            calendarDateIso = "2026-11-27",
            readingSecondsCompleted = 240,
            readingTasksCompleted = 2,
            mathProblemsCompleted = 14,
            mathTasksCompleted = 2,
            englishTasksCompleted = 1,
            geographyTasksCompleted = 3,
            wordsReadCount = 120
        )
        repoA.saveDailyActivity(record)
        repoA.logStruggledWord(ella.id, "Kretslopp", "level_21")
        repoA.logStruggledWord(ella.id, "kretslopp", "level_21")
        repoA.logMathError(ella.id, MathProblemType.MULTIPLICATION, "Vad blir 6 × 7?", wrongAttempts = 2, hintsUsed = 1, subject = Subject.MATH)
        repoA.awaitPendingProfileWrites()

        val repoB = newRepo(store, isDebugBuild = false)
        repoB.profilesLoaded.first { it }

        assertEquals(record, repoB.dailyActivityByProfile.value[ella.id]?.get("2026-11-27"))
        val words = repoB.struggledWordsByProfile.value[ella.id].orEmpty()
        assertEquals(1, words.size)
        assertEquals("kretslopp", words.single().wordNormalized)
        assertEquals(2, words.single().encounterCount)

        val errors = repoB.mathErrorsByProfile.value[ella.id].orEmpty()
        assertEquals(1, errors.size)
        assertEquals(MathProblemType.MULTIPLICATION, errors.single().problemType)
        assertEquals("Vad blir 6 × 7?", errors.single().problemPrompt)
        assertEquals(2, errors.single().wrongAttemptsCount)
        assertEquals(1, errors.single().hintsUsedCount)
    }
}
