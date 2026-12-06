package se.lixo.app.screenshots

import dev.gitlive.firebase.auth.ActionCodeSettings
import kotlinx.coroutines.runBlocking
import kotlin.time.Clock
import se.lixo.app.data.remote.CloudSyncGateway
import se.lixo.app.data.remote.ContentMetaResult
import se.lixo.app.data.remote.LexiconMeta
import se.lixo.app.data.remote.fake.FakeFriendCloud
import se.lixo.app.data.remote.fake.FakeFriendCloudStore
import se.lixo.app.data.repository.LixoRepository
import se.lixo.app.verify.TestContent
import se.lixo.app.domain.model.BalanceConfig
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.Course
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.DictionaryEntry
import se.lixo.app.domain.model.EquipmentSlot
import se.lixo.app.domain.model.HomeworkTask
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.Rarity
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.model.inferPracticeSubject
import se.lixo.app.domain.content.AvatarAppearance
import se.lixo.app.domain.content.ItemPool
import se.lixo.app.domain.social.randomNickname
import kotlin.random.Random

/** Offline gateway so screenshot runs never touch Firebase / the network. */
class FakeCloudGateway(private val uid: String = "dummy_user") : CloudSyncGateway {
    override suspend fun fetchRemoteCourses(): List<Course> = emptyList()
    override suspend fun fetchLevelsForCourse(courseId: String): List<CampaignLevel> = emptyList()
    override suspend fun fetchTasksForCourse(courseId: String): List<HomeworkTask> = emptyList()
    override suspend fun fetchLexiconMeta(): LexiconMeta? = null
    override suspend fun fetchLexiconEntries(chunkCount: Int): List<DictionaryEntry> = emptyList()
    override suspend fun fetchContentMeta(): ContentMetaResult? = null
    override suspend fun fetchContentChunks(schema: Int, version: Int, count: Int): List<String>? = null

    override fun buildEmailLinkActionCodeSettings(): ActionCodeSettings =
        error("Not used in screenshot runs")

    override suspend fun sendSignInLinkToEmail(email: String): Result<Unit> = Result.success(Unit)
    override fun isSignInWithEmailLink(link: String): Boolean = false
    override suspend fun signInWithEmailLink(email: String, link: String): Result<String> =
        Result.success(uid)

    override suspend fun registerOptionalEmailAccount(email: String, password: String): Result<String> =
        Result.success(uid)

    override suspend fun deleteAccountAndAllCloudData(userId: String): Result<Unit> = Result.success(Unit)
    override fun setCrashlyticsCollectionEnabled(enabled: Boolean) = Unit
    override suspend fun ensureSignedIn(): Result<String> = Result.success(uid)
}

object DummyData {

    /** Release-style fresh install: no profile, first-run setup screen. */
    fun freshRepository() = LixoRepository(
        FakeCloudGateway(),
        friendCloud = FakeFriendCloud("dummy_user"),
        isDebugBuild = false,
        profileStore = null,
        content = TestContent.repository
    )

    /**
     * Repository that looks "mid-game" (the "Saga" mock profile): tutorial done, 12 levels played,
     * the first [geographyLevelsDone] levels of each geography track (Flaggor + Kartan) completed,
     * a curated wardrobe (up to 2 LEGENDARY + 2 EPIC standard items per slot, falling back to lower
     * rarities) unlocked with one item per slot equipped, daily activity, struggled words, math
     * errors and two extra friends.
     *
     * Pass `geographyLevelsDone = 0` for tests that need the geography levels untouched (e.g. so
     * the campaign map does not auto-scroll past them).
     */
    fun populatedRepository(geographyLevelsDone: Int = 8): LixoRepository {
        val friendCloudStore = FakeFriendCloudStore()
        val repo = LixoRepository(
            FakeCloudGateway(),
            friendCloud = FakeFriendCloud("dummy_user", friendCloudStore),
            isDebugBuild = true,
            profileStore = null,
            content = TestContent.repository
        )
        val now = Clock.System.now().toEpochMilliseconds()
        val profileId = repo.profiles.value.first().id

        // Wardrobe: unlock a curated, visually distinctive set (prefer EPIC/LEGENDARY, 2 per
        // slot, falling back to lower rarities for slots that have none) and equip one per slot,
        // so the avatar looks flashy in screenshots instead of all-COMMON (plan 084).
        // Skip blades (sword/knife/dagger) — Google Play listing must not show them.
        val content = repo.content.active.value
        val allItems = content.items
            .filter { it.pool == ItemPool.STANDARD && it.eventId == null && !it.retired }
            .filterNot { isBladedWeaponForStoreListing(it.id, content.itemName(it)) }
        val curated = EquipmentSlot.entries.flatMap { slot ->
            val bySlot = allItems.filter { it.slot == slot }
            fun ofRarity(rarity: Rarity) = bySlot.filter { it.rarity == rarity }
            val flashy = ofRarity(Rarity.LEGENDARY).take(2) + ofRarity(Rarity.EPIC).take(2)
            when {
                flashy.isNotEmpty() -> flashy
                ofRarity(Rarity.RARE).isNotEmpty() -> ofRarity(Rarity.RARE).take(2)
                ofRarity(Rarity.UNCOMMON).isNotEmpty() -> ofRarity(Rarity.UNCOMMON).take(2)
                else -> ofRarity(Rarity.COMMON).take(2)
            }
        }
        curated.forEach { repo.unlockWardrobeItem(it.id) }
        curated.distinctBy { it.slot }.forEach { item ->
            when (item.slot) {
                // Hands on the Play listing: no blades / flame-daggers. Right = cute prop,
                // left = an obvious shield (fenixfjader reads as a flaming dagger at thumbnail size).
                EquipmentSlot.HAND_RIGHT -> {
                    val safeRight = listOf(
                        "item_hand_right_lila_milkshake",
                        "item_hand_right_ljusa_ogon_mikrofon",
                        "item_hand_right_trollstav_rostbrun",
                        "item_hand_right_trollstav_solgyllene",
                        "item_hand_right_trollstav_kungabla",
                    ).firstOrNull { id -> content.itemsById[id] != null }
                    if (safeRight != null) repo.unlockWardrobeItem(safeRight)
                    repo.equipItemOnActiveProfile(EquipmentSlot.HAND_RIGHT, safeRight)
                }
                EquipmentSlot.HAND_LEFT -> {
                    // Leave empty: even "shield" props (kraken/phoenix) silhouette as blades
                    // at Play Store thumbnail size.
                    repo.equipItemOnActiveProfile(EquipmentSlot.HAND_LEFT, null)
                }
                EquipmentSlot.SHOULDERS_BACK -> {
                    // Wings/capes can silhouette as a sheathed blade behind the avatar at
                    // map/friends thumbnail size — leave the back empty for listing shots.
                    repo.equipItemOnActiveProfile(EquipmentSlot.SHOULDERS_BACK, null)
                }
                EquipmentSlot.TAIL -> {
                    // Comet/galaxy tails read as a purple dagger sticking out behind the avatar.
                    val safeTail = listOf(
                        "item_tail_kattsvans_vintervit",
                        "item_tail_kattsvans_lavendellila",
                        "item_tail_hundsvans_regnbags",
                    ).firstOrNull { id -> content.itemsById[id] != null }
                    if (safeTail != null) repo.unlockWardrobeItem(safeTail)
                    repo.equipItemOnActiveProfile(EquipmentSlot.TAIL, safeTail)
                }
                else -> repo.equipItemOnActiveProfile(item.slot, item.id)
            }
        }

        // Campaign progress: levels 1..12 completed with varying stars.
        var totalStars = 0
        for (order in 1..12) {
            val stars = 1 + (order % 3)
            totalStars += stars
            repo.saveLevelProgress(
                LevelProgress(
                    profileId = profileId,
                    levelId = "level_$order",
                    levelOrder = order,
                    starsEarned = stars,
                    completedInAiMode = order % 2 == 1,
                    bestTimeSeconds = 70 + order * 4,
                    bestWpm = if (order % 2 == 1) 55 + order else 0,
                    completedTimedChallenge = order % 4 == 1,
                    timesCompleted = 1 + order % 3,
                    updatedAtEpochMillis = now
                )
            )
        }

        // Geography progress: the first 8 levels of each parallel track (Flaggor + Kartan, plan
        // 079/084) so both the world card counter and the Flaggor/Kartan switcher show real
        // completed, starred nodes instead of an empty course.
        BalanceConfig.PARALLEL_TRACK_COURSE_IDS.forEach { courseId ->
            repo.levels.value
                .filter { it.courseId == courseId }
                .sortedBy { it.order }
                .take(geographyLevelsDone)
                .forEach { level ->
                    val stars = 2 + (level.order % 2)
                    totalStars += stars
                    repo.saveLevelProgress(
                        LevelProgress(
                            profileId = profileId,
                            levelId = level.id,
                            levelOrder = level.order,
                            starsEarned = stars,
                            completedInAiMode = false,
                            bestTimeSeconds = 40 + level.order,
                            bestWpm = 0,
                            completedTimedChallenge = level.order % 3 == 0,
                            timesCompleted = 1,
                            updatedAtEpochMillis = now
                        )
                    )
                }
        }

        val current = repo.profiles.value.first { it.id == profileId }
        repo.updateProfile(
            current.copy(
                tutorialCompleted = true,
                totalStars = totalStars,
                currentLevelOrder = 13,
                currentStreakDays = 5,
                bestStreakDays = 9,
                updatedAtEpochMillis = now
            )
        )

        // Parent dashboard data.
        repo.saveDailyActivity(
            DailyActivityRecord(
                profileId = profileId,
                calendarDateIso = repo.currentLocalDateIso(),
                readingSecondsCompleted = 11 * 60,
                readingTasksCompleted = 2,
                mathProblemsCompleted = 14,
                mathTasksCompleted = 2,
                englishTasksCompleted = 1,
                wordsReadCount = 180
            )
        )
        listOf("riddarvagn", "porlar", "glittrande", "skogsbrynet", "mässingskompass").forEachIndexed { i, word ->
            repeat(i + 1) { repo.logStruggledWord(profileId, word, "level_${i + 1}") }
        }
        repo.logMathError(profileId, MathProblemType.values().first(), "7 + 8 = ?", 2, 1, subject = Subject.MATH)
        MathProblemType.values().drop(1).take(2).forEachIndexed { i, type ->
            val prompt = "Dummy-uppgift ${i + 1}"
            repo.logMathError(profileId, type, prompt, 1 + i, 2, subject = inferPracticeSubject(type, prompt))
        }

        // A couple of extra friends so the Kompisbyn zig-zag layout is visible in screenshots:
        // each is a separate fake "device" on the same FakeFriendCloud store, whose invite the
        // repo under test redeems (doc/plans/030 §4/§8).
        runBlocking {
            // Dog + princess (not knight/wizard): knight's default silhouette includes a
            // sheathed blade that shows up in Play Store friends shots.
            listOf("friend_device_1" to "avatar_dog", "friend_device_2" to "avatar_princess").forEach { (uid, avatarId) ->
                val friendDevice = FakeFriendCloud(uid, friendCloudStore)
                val cardId = friendDevice.upsertMyCard(
                    cardId = null,
                    nick = randomNickname(TestContent.active.nicknameWords, Random(uid.hashCode())),
                    appearance = AvatarAppearance(avatarId = avatarId)
                ).getOrThrow()
                val invite = friendDevice.createInvite(cardId).getOrThrow()
                repo.addFriendByCode(invite.code, fromQr = false)
            }
        }

        return repo
    }

    /**
     * Weapons / blade-like props must not appear in Google Play listing screenshots.
     * Matches item id and localized name (ASCII-folded) so both `…_svard` ids and "Svärd" names hit.
     */
    private fun isBladedWeaponForStoreListing(itemId: String, itemName: String): Boolean {
        val blob = "$itemId $itemName".lowercase()
            .replace('ä', 'a').replace('ö', 'o').replace('å', 'a')
        return listOf(
            "svard", "sword", "kniv", "knife", "dolk", "dagger",
            "yxa", "axe", "klinga", "sabel", "katana",
        ).any { it in blob }
    }
}
