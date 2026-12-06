package se.lixo.app.data.repository

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.random.Random
import kotlin.time.Clock
import se.lixo.app.data.local.BackupUnlockedItem
import se.lixo.app.data.local.FriendRemovalTombstone
import se.lixo.app.data.local.ImportMode
import se.lixo.app.data.local.LexiconCache
import se.lixo.app.data.local.ProfileBackup
import se.lixo.app.data.local.ProfileStore
import se.lixo.app.data.local.createPlatformLexiconCache
import se.lixo.app.data.local.createPlatformProfileStore
import se.lixo.app.data.local.toBackup
import se.lixo.app.data.local.toBackupProfile
import se.lixo.app.data.local.toChildProfile
import se.lixo.app.data.local.toDomain
import se.lixo.app.data.local.toUnlockedItemRecord
import se.lixo.app.data.remote.CardState
import se.lixo.app.data.remote.CloudSyncGateway
import se.lixo.app.data.remote.FirebaseSyncService
import se.lixo.app.data.remote.FriendCloud
import se.lixo.app.data.remote.FriendInvite
import se.lixo.app.data.remote.SyncMergeEngine
import se.lixo.app.data.remote.isValidFriendCardId
import se.lixo.app.domain.content.ActiveContent
import se.lixo.app.domain.content.AvatarAppearance
import se.lixo.app.domain.content.ContentItem
import se.lixo.app.domain.content.GeographyChoices
import se.lixo.app.domain.content.GeographyCurriculum
import se.lixo.app.domain.content.GeographyMapChoices
import se.lixo.app.domain.content.GeographyMapCurriculum
import se.lixo.app.domain.content.LevelReward
import se.lixo.app.domain.content.MathCurriculum
import se.lixo.app.domain.engine.ForcedAlignmentEngine
import se.lixo.app.domain.engine.ProgressionAndGiftEngine
import se.lixo.app.domain.model.ACHIEVEMENT_LADDERS
import se.lixo.app.domain.model.Achievement
import se.lixo.app.domain.model.AchievementAction
import se.lixo.app.domain.model.rollsRewardByRarity
import se.lixo.app.domain.model.AddFriendError
import se.lixo.app.domain.model.AddFriendException
import se.lixo.app.domain.model.BalanceConfig
import se.lixo.app.domain.model.CampaignLevel
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.Course
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.DictionaryEntry
import se.lixo.app.domain.model.EnglishGlosaItem
import se.lixo.app.domain.model.EquipmentSlot
import se.lixo.app.domain.model.FriendProfile
import se.lixo.app.domain.model.HomeworkTask
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathErrorLog
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.RenameProfileResult
import se.lixo.app.domain.model.StruggledWordLog
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.model.TaskType
import se.lixo.app.domain.model.accepts
import se.lixo.app.domain.model.achievementId
import se.lixo.app.domain.model.isHand
import se.lixo.app.domain.model.isProfileNameTaken
import se.lixo.app.domain.model.normalizeProfileName
import se.lixo.app.domain.model.uniqueProfileName
import se.lixo.app.domain.model.requiresAiMode
import se.lixo.app.domain.social.Nickname
import se.lixo.app.domain.social.parseFriendCode
import se.lixo.app.domain.social.randomNickname
import se.lixo.app.platform.PendingEmailLinkStorage
import se.lixo.app.platform.PlatformFeatureFlags
import se.lixo.app.domain.model.AchievementStrings

data class AppPrivacySettings(
    val isLocalOnlyMode: Boolean = true,
    val optionalAccountEmail: String? = null,
    val optionalCloudUserId: String? = null,
    val pendingSignInEmail: String? = PendingEmailLinkStorage.getSavedEmail(),
    val emailLinkSent: Boolean = false,
    val pendingIncomingEmailLink: String? = null,
    val appLaunchCount: Int = 1,
    val crashlyticsConsentPromptShown: Boolean = false,
    val crashlyticsConsentGranted: Boolean = false,
    val showCrashlyticsDialogNow: Boolean = false
)

/**
 * Offline-first repository coordinating local Room/state storage, bundled curriculum seed data,
 * and optional cloud sync via [CloudSyncGateway].
 */
class LixoRepository(
    private val cloudGateway: CloudSyncGateway = FirebaseSyncService(),
    /** doc/plans/030 §4: separate from [cloudGateway] so tests can inject a `FakeFriendCloud`. */
    private val friendCloud: FriendCloud = cloudGateway as? FriendCloud ?: FirebaseSyncService(),
    /** Injected so friend-flow tests can fast-forward a 10-minute invite window deterministically. */
    private val clockMillis: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val lexiconCache: LexiconCache? = createPlatformLexiconCache(),
    /**
     * Debug builds seed the dummy "Saga" profile (`DEBUG_SAGA_PROFILE_ID`) only when it is
     * missing from [profileStore] -- never modifying or removing other profiles, including a
     * user-edited Saga. Release builds seed no profile; the first profile comes from
     * [se.lixo.app.ui.screens.onboarding.FirstProfileSetupScreen]. Profiles, the active profile
     * id and the universal unlocked-item pool persist in Room through [profileStore].
     */
    private val isDebugBuild: Boolean = PlatformFeatureFlags().isDebugBuild,
    private val profileStore: ProfileStore? = createPlatformProfileStore(),
    val content: ContentRepository
) {
    private var lexiconVersion: Int? = null

    /**
     * The tutorial's curated reward item, from `content.dropRules.tutorialRewardItemId`
     * (doc/content/content-pack.md § Drop rules). A getter (not an initializer), so it always
     * reads the live pack and there is no init-order problem with [content], a constructor val.
     */
    private val tutorialRewardItemId: String get() = content.active.value.dropRules.tutorialRewardItemId

    private val _profiles = MutableStateFlow<List<ChildProfile>>(emptyList())
    val profiles: StateFlow<List<ChildProfile>> = _profiles.asStateFlow()

    private val _activeProfileId = MutableStateFlow<String?>(null)
    val activeProfileId: StateFlow<String?> = _activeProfileId.asStateFlow()

    private val _courses = MutableStateFlow<List<Course>>(emptyList())
    val courses: StateFlow<List<Course>> = _courses.asStateFlow()

    private val _levels = MutableStateFlow<List<CampaignLevel>>(emptyList())
    val levels: StateFlow<List<CampaignLevel>> = _levels.asStateFlow()

    private val _tasksById = MutableStateFlow<Map<String, HomeworkTask>>(emptyMap())
    val tasksById: StateFlow<Map<String, HomeworkTask>> = _tasksById.asStateFlow()

    /**
     * Universal Wardrobe (`project.md` §2):
     * "Alla upplåsta föremål ligger i en gemensam pott och kan användas av vilken avatar som helst."
     * Locked items remain hidden (mysterium).
     */
    private val _unlockedItemIds = MutableStateFlow<Set<String>>(emptySet())
    val unlockedItemIds: StateFlow<Set<String>> = _unlockedItemIds.asStateFlow()

    private val _levelProgressByProfile = MutableStateFlow<Map<String, Map<String, LevelProgress>>>(emptyMap())
    val levelProgressByProfile: StateFlow<Map<String, Map<String, LevelProgress>>> = _levelProgressByProfile.asStateFlow()

    private val _dailyActivityByProfile = MutableStateFlow<Map<String, Map<String, DailyActivityRecord>>>(emptyMap())
    val dailyActivityByProfile: StateFlow<Map<String, Map<String, DailyActivityRecord>>> = _dailyActivityByProfile.asStateFlow()

    private val _struggledWordsByProfile = MutableStateFlow<Map<String, List<StruggledWordLog>>>(emptyMap())
    val struggledWordsByProfile: StateFlow<Map<String, List<StruggledWordLog>>> = _struggledWordsByProfile.asStateFlow()

    private val _mathErrorsByProfile = MutableStateFlow<Map<String, List<MathErrorLog>>>(emptyMap())
    val mathErrorsByProfile: StateFlow<Map<String, List<MathErrorLog>>> = _mathErrorsByProfile.asStateFlow()

    private val _dictionary = MutableStateFlow<Map<String, DictionaryEntry>>(emptyMap())
    val dictionary: StateFlow<Map<String, DictionaryEntry>> = _dictionary.asStateFlow()

    private val _achievements = MutableStateFlow<List<Achievement>>(emptyList())
    val achievements: StateFlow<List<Achievement>> = _achievements.asStateFlow()

    private val _friendsByProfile = MutableStateFlow<Map<String, List<FriendProfile>>>(emptyMap())
    val friendsByProfile: StateFlow<Map<String, List<FriendProfile>>> = _friendsByProfile.asStateFlow()

    fun friendsOfActiveProfile(): List<FriendProfile> =
        _activeProfileId.value?.let { _friendsByProfile.value[it] }.orEmpty()

    /** doc/plans/030 §1: the current Firebase Auth uid, or null until [ensureCloudIdentity] succeeds. */
    private val _cloudUid = MutableStateFlow<String?>(null)
    val cloudUid: StateFlow<String?> = _cloudUid.asStateFlow()

    /** The open invite per profile created by [createFriendCode], so re-opening the sheet within the 10-min window shows the same code. */
    private val openInviteByProfile = mutableMapOf<String, FriendInvite>()

    /** doc/plans/030 §6: `content.sync()` is triggered at most once per session for an unknown friend item id. */
    private var didSyncForUnknownFriendItem = false

    private var cardUpsertJob: Job? = null

    /**
     * doc/plans/030 review M8: serializes [ensureMyCard] so two near-simultaneous callers (e.g.
     * [createFriendCode] and [addFriendByCode] both firing from a cold Avatar-tab open) can't both
     * see `profile.friendCardId == null` and each create their own `friend_cards` document.
     */
    private val ensureMyCardMutex = kotlinx.coroutines.sync.Mutex()

    /**
     * 041 review HIGH 1: serializes [ensureCloudIdentity] so the startup call (LixoApp), the
     * startup tombstone retry and any friend action can't verify/reset concurrently.
     */
    private val cloudIdentityMutex = kotlinx.coroutines.sync.Mutex()

    /**
     * 041 review HIGH 1: true once [_cloudUid] has been checked against the real Firebase Auth
     * uid in this process. A persisted uid (e.g. restored onto a new phone via Android
     * device-to-device transfer) is never trusted before that.
     */
    private var cloudUidVerified = false

    /**
     * doc/plans/030 review L4: profile ids whose own card failed to push (debounced upsert, or an
     * offline [ensureMyCard]); retried from [refreshFriends] rather than lost.
     */
    private val dirtyCardProfileIds = mutableSetOf<String>()

    /** doc/plans/030 review M2: uids currently tombstoned per profile, loaded once at startup. */
    private val _tombstonedUidsByProfile = MutableStateFlow<Map<String, Set<String>>>(emptyMap())

    private val _privacySettings = MutableStateFlow(AppPrivacySettings())
    val privacySettings: StateFlow<AppPrivacySettings> = _privacySettings.asStateFlow()

    private val persistScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val profileWrites = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    private val _profilesLoaded = MutableStateFlow(profileStore == null)
    val profilesLoaded: StateFlow<Boolean> = _profilesLoaded.asStateFlow()

    init {
        seedInitialData()
        val store = profileStore
        if (store != null) {
            persistScope.launch {
                loadPersistedProfiles(store)
                for (op in profileWrites) {
                    runCatching { op() }.onFailure { println("LixoProfiles: WARN profile store write failed: $it") }
                }
            }
        }
    }

    private fun buildDebugSagaProfile(now: Long): ChildProfile = ChildProfile(
        id = DEBUG_SAGA_PROFILE_ID,
        displayName = "Saga",
        ageYears = 8,
        tutorialCompleted = true,
        tutorialSkippableByParent = false,
        appearance = AvatarAppearance(
            avatarId = content.active.value.defaultAvatar.id,
            equipped = mapOf(EquipmentSlot.HAT to tutorialRewardItemId)
        ),
        unlockedAvatarIds = content.active.value.defaultAvatarIds,
        currentLevelOrder = 1,
        totalStars = 0,
        currentStreakDays = 0,
        bestStreakDays = 0,
        createdAtEpochMillis = now,
        updatedAtEpochMillis = now
    )

    /**
     * Reads the persisted profiles, unlocked item ids, active profile id and per-level progress
     * from [store], merges them with whatever is already in memory (in-memory wins so a user
     * edit made before the load finished is never clobbered), and resolves the active profile
     * id. Any failure is treated as "store is empty" so a corrupt/missing DB never blocks the UI
     * (`finally` always flips [_profilesLoaded] to true).
     */
    private suspend fun loadPersistedProfiles(store: ProfileStore) {
        try {
            val persisted = runCatching { store.loadProfiles() }
                .onFailure { println("LixoProfiles: WARN loadProfiles failed: $it") }
                .getOrDefault(emptyList())
            var persistedUnlocked = runCatching { store.loadUnlockedItemIds() }
                .onFailure { println("LixoProfiles: WARN loadUnlockedItemIds failed: $it") }
                .getOrDefault(emptySet())
            val persistedActiveId = runCatching { store.loadActiveProfileId() }
                .onFailure { println("LixoProfiles: WARN loadActiveProfileId failed: $it") }
                .getOrNull()
            val persistedProgress = runCatching { store.loadLevelProgress() }
                .onFailure { println("LixoProfiles: WARN loadLevelProgress failed: $it") }
                .getOrDefault(emptyList())
            val persistedFriends = runCatching { store.loadFriends() }
                .onFailure { println("LixoProfiles: WARN loadFriends failed: $it") }
                .getOrDefault(emptyMap())
            val persistedCloudUid = runCatching { store.loadCloudUid() }
                .onFailure { println("LixoProfiles: WARN loadCloudUid failed: $it") }
                .getOrNull()
            val persistedTombstones = runCatching { store.loadFriendRemovalTombstones() }
                .onFailure { println("LixoProfiles: WARN loadFriendRemovalTombstones failed: $it") }
                .getOrDefault(emptyList())
            val persistedDailyActivity = runCatching { store.loadDailyActivity() }
                .onFailure { println("LixoProfiles: WARN loadDailyActivity failed: $it") }
                .getOrDefault(emptyList())
            val persistedStruggledWords = runCatching { store.loadStruggledWords() }
                .onFailure { println("LixoProfiles: WARN loadStruggledWords failed: $it") }
                .getOrDefault(emptyList())
            val persistedMathErrors = runCatching { store.loadMathErrors() }
                .onFailure { println("LixoProfiles: WARN loadMathErrors failed: $it") }
                .getOrDefault(emptyList())

            var profilesToMerge = persisted
            if (isDebugBuild && persisted.none { it.id == DEBUG_SAGA_PROFILE_ID }) {
                val now = Clock.System.now().toEpochMilliseconds()
                val saga = buildDebugSagaProfile(now)
                profilesToMerge = persisted + saga
                persistedUnlocked = persistedUnlocked + tutorialRewardItemId
                runCatching { store.saveProfile(saga) }
                    .onFailure { println("LixoProfiles: WARN debug saveProfile(saga) failed: $it") }
                runCatching { store.saveUnlockedItem(tutorialRewardItemId, "DEBUG_SEED") }
                    .onFailure { println("LixoProfiles: WARN debug saveUnlockedItem failed: $it") }
            }

            _profiles.update { mem ->
                val memIds = mem.map { it.id }.toSet()
                profilesToMerge.filterNot { it.id in memIds } + mem
            }
            _unlockedItemIds.update { it + persistedUnlocked }
            _levelProgressByProfile.update { mem ->
                val persistedByProfile = persistedProgress.groupBy { it.profileId }
                    .mapValues { (_, rows) -> rows.associateBy { it.levelId } }
                (persistedByProfile.keys + mem.keys).associateWith { pid ->
                    persistedByProfile[pid].orEmpty() + mem[pid].orEmpty()
                }
            }
            _dailyActivityByProfile.update { mem ->
                val persistedByProfile = persistedDailyActivity.groupBy { it.profileId }
                    .mapValues { (_, rows) -> rows.associateBy { it.calendarDateIso } }
                (persistedByProfile.keys + mem.keys).associateWith { pid ->
                    persistedByProfile[pid].orEmpty() + mem[pid].orEmpty()
                }
            }
            _struggledWordsByProfile.update { mem ->
                val persistedByProfile = persistedStruggledWords.groupBy { it.profileId }
                (persistedByProfile.keys + mem.keys).associateWith { pid ->
                    val memWords = mem[pid].orEmpty()
                    val memNorms = memWords.map { it.wordNormalized.lowercase() }.toSet()
                    (memWords + persistedByProfile[pid].orEmpty().filterNot { it.wordNormalized.lowercase() in memNorms })
                        .sortedWith(
                            compareByDescending<StruggledWordLog> { it.encounterCount }
                                .thenByDescending { it.lastEncounteredEpochMillis }
                        )
                }
            }
            _mathErrorsByProfile.update { mem ->
                val persistedByProfile = persistedMathErrors.groupBy { it.profileId }
                (persistedByProfile.keys + mem.keys).associateWith { pid ->
                    val memErrors = mem[pid].orEmpty()
                    val memIds = memErrors.map { it.id }.toSet()
                    (memErrors + persistedByProfile[pid].orEmpty().filterNot { it.id in memIds })
                        .sortedByDescending { it.timestampEpochMillis }
                }
            }
            _friendsByProfile.update { mem ->
                (persistedFriends.keys + mem.keys).associateWith { pid ->
                    val memUids = mem[pid].orEmpty().map { it.userId }.toSet()
                    persistedFriends[pid].orEmpty().filterNot { it.userId in memUids } + mem[pid].orEmpty()
                }
            }
            if (_cloudUid.value == null) _cloudUid.value = persistedCloudUid
            for (tombstone in persistedTombstones) {
                pendingRemovalsByProfile.getOrPut(tombstone.profileId) { mutableMapOf() }
                    .getOrPut(tombstone.friendUid) { tombstone }
            }
            _tombstonedUidsByProfile.update { mem ->
                val persistedByProfile = persistedTombstones.groupBy({ it.profileId }, { it.friendUid })
                    .mapValues { (_, uids) -> uids.toSet() }
                (persistedByProfile.keys + mem.keys).associateWith { pid ->
                    persistedByProfile[pid].orEmpty() + mem[pid].orEmpty()
                }
            }
            if (persistedCloudUid != null) {
                // 041 review HIGH 1: verify the restored uid before replaying removals keyed to it; on a
                // mismatch ensureCloudIdentity() wipes the tombstones, so replay only what is left.
                // (ensureCloudIdentity waits for _profilesLoaded, set in `finally` below -- no deadlock,
                // this is a separate coroutine.)
                persistScope.launch {
                    if (ensureCloudIdentity().isSuccess) {
                        retryPendingFriendRemovals(pendingRemovalsByProfile.values.flatMap { it.values.toList() })
                    }
                }
            } else {
                persistScope.launch { retryPendingFriendRemovals(persistedTombstones) }
            }

            val merged = _profiles.value
            val resolvedActiveId = _activeProfileId.value?.takeIf { id -> merged.any { it.id == id } }
                ?: persistedActiveId?.takeIf { id -> merged.any { it.id == id } }
                ?: merged.firstOrNull()?.id
            _activeProfileId.value = resolvedActiveId
            if (resolvedActiveId != null && resolvedActiveId != persistedActiveId) {
                enqueueProfileWrite { saveActiveProfileId(resolvedActiveId) }
            }
        } catch (t: Throwable) {
            println("LixoProfiles: WARN loadPersistedProfiles failed, treating store as empty: $t")
            // Treat as empty; debug Saga seed below still applies so a debug build never ends up
            // with zero profiles just because the store failed to read.
            if (isDebugBuild && _profiles.value.none { it.id == DEBUG_SAGA_PROFILE_ID }) {
                val now = Clock.System.now().toEpochMilliseconds()
                val saga = buildDebugSagaProfile(now)
                _profiles.update { it + saga }
                _unlockedItemIds.update { it + tutorialRewardItemId }
                _activeProfileId.value = _activeProfileId.value ?: saga.id
            }
        } finally {
            _profilesLoaded.value = true
        }
    }

    private fun enqueueProfileWrite(op: suspend ProfileStore.() -> Unit) {
        val store = profileStore ?: return
        profileWrites.trySend { store.op() }
    }

    /**
     * Updates [_profiles] and persists only the profiles that actually changed, in enqueue order
     * (a single FIFO [profileWrites] consumer, never one launch per mutation, so concurrent
     * writes on [Dispatchers.Default] can never finish out of order and persist a stale profile).
     */
    private fun updateProfiles(transform: (List<ChildProfile>) -> List<ChildProfile>) {
        var before: List<ChildProfile> = emptyList()
        var after: List<ChildProfile> = emptyList()
        _profiles.update { cur ->
            before = cur
            transform(cur).also { after = it }
        }
        val beforeById = before.associateBy { it.id }
        after.filter { beforeById[it.id] != it }.forEach { p ->
            enqueueProfileWrite { saveProfile(p) }
        }
    }

    /** Lets unit tests wait for all previously enqueued profile writes to finish. */
    internal suspend fun awaitPendingProfileWrites() {
        if (profileStore == null) return
        val done = CompletableDeferred<Unit>()
        profileWrites.send { done.complete(Unit) }
        done.await()
    }

    private fun seedInitialData() {
        val now = Clock.System.now().toEpochMilliseconds()

        // Debug builds seed a dummy "Saga" profile with the tutorial already completed, ending
        // in the same state as finishing it (LixoApp onTutorialCompleted): starter hat unlocked
        // and equipped. Release builds seed no profile ("Ingenting är upplåst första gången;
        // spelaren börjar med en ren bas-avatar utan extra tillbehör" - project.md §2): profiles
        // stays empty, activeProfileId stays null, and nothing is unlocked until the player
        // creates their first profile via FirstProfileSetupScreen. When a [profileStore] exists,
        // the debug Saga seed happens in [loadPersistedProfiles] instead, only if Saga is
        // missing, so a persisted/edited Saga is never duplicated or overwritten.
        if (profileStore == null && isDebugBuild) {
            val saga = buildDebugSagaProfile(now)
            _profiles.value = listOf(saga)
            _unlockedItemIds.value = setOf(tutorialRewardItemId)
            _activeProfileId.value = saga.id
        }

        // Seed Courses (baseline version 1 so Firestore version 2+ triggers delta download)
        val seedTimestamp = 1730000000000L
        _courses.value = listOf(
            Course("course_sv_1", "Svenska Sagor: Den Gömda Djungeln", Subject.SWEDISH, minGrade = 1, version = 1, updatedAt = seedTimestamp),
            Course("course_sv_2", "Svenska Sagor: Djuphavet & Vulkanön", Subject.SWEDISH, minGrade = 2, version = 1, updatedAt = seedTimestamp),
            Course("course_sv_3", "Svenska Sagor: Resan till Jordens Kärna", Subject.SWEDISH, minGrade = 3, version = 1, updatedAt = seedTimestamp),
            Course("course_math_1", "Matteäventyret: Plus, Minus & Tiokompisar", Subject.MATH, minGrade = 1, version = 1, updatedAt = seedTimestamp),
            Course("course_math_2", "Klocktornet & Guldbörsen: Tiotal, Tid och Pengar", Subject.MATH, minGrade = 1, version = 1, updatedAt = seedTimestamp),
            Course("course_math_3", "Sifferdalens Kluringar: Hundratal, Gåtor & Klockmästaren", Subject.MATH, minGrade = 2, version = 1, updatedAt = seedTimestamp),
            Course("course_en_1", "Engelska Glosresan", Subject.ENGLISH, minGrade = 2, version = 1, updatedAt = seedTimestamp),
            Course("course_geo_1", "Världsresan: Länder & flaggor", Subject.GEOGRAPHY, minGrade = 1, version = 1, updatedAt = seedTimestamp),
            Course("course_geo_2", "Världsresan: Kartan", Subject.GEOGRAPHY, minGrade = 1, version = 1, updatedAt = seedTimestamp)
        )

        // Seed 220 Campaign Levels (40 Swedish, 100 Math, 20 English, 60 Geography) + Tasks
        val (generatedLevels, generatedTasks) = buildSeedCampaignLevelsAndTasks(content.active.value.dropRules.levelRewards)
        _levels.value = generatedLevels
        _tasksById.value = generatedTasks

        // Seed the plan-014 ladders (48 tiered achievements, see AchievementLadders.kt)
        _achievements.value = buildSeedAchievements(content.active.value.dropRules.achievementRewards)
    }

    fun recordAppLaunch() {
        _privacySettings.update { current ->
            val nextCount = current.appLaunchCount + 1
            val shouldPrompt = nextCount >= BalanceConfig.CRASHLYTICS_CONSENT_LAUNCH_COUNT &&
                !current.crashlyticsConsentPromptShown
            current.copy(
                appLaunchCount = nextCount,
                showCrashlyticsDialogNow = shouldPrompt
            )
        }
    }

    fun setCrashlyticsConsent(granted: Boolean) {
        cloudGateway.setCrashlyticsCollectionEnabled(granted)
        _privacySettings.update { current ->
            current.copy(
                crashlyticsConsentPromptShown = true,
                crashlyticsConsentGranted = granted,
                showCrashlyticsDialogNow = false
            )
        }
    }

    fun selectProfile(profileId: String) {
        _activeProfileId.value = profileId
        enqueueProfileWrite { saveActiveProfileId(profileId) }
    }

    /** Creates and activates a new profile; used both for the first-run profile and for siblings. */
    fun createProfile(displayName: String, ageYears: Int): ChildProfile {
        val now = Clock.System.now().toEpochMilliseconds()
        val newProfile = ChildProfile(
            id = "profile_${now}_${displayName.lowercase().hashCode().toUInt()}",
            displayName = uniqueProfileName(_profiles.value, normalizeProfileName(displayName).ifBlank { "Syskon" }),
            ageYears = ageYears.coerceIn(BalanceConfig.PROFILE_MIN_AGE_YEARS, BalanceConfig.PROFILE_MAX_AGE_YEARS),
            tutorialCompleted = false,
            appearance = AvatarAppearance(avatarId = content.active.value.defaultAvatar.id),
            unlockedAvatarIds = content.active.value.defaultAvatarIds,
            createdAtEpochMillis = now,
            updatedAtEpochMillis = now
        )
        updateProfiles { it + newProfile }
        _activeProfileId.value = newProfile.id
        enqueueProfileWrite { saveActiveProfileId(newProfile.id) }
        return newProfile
    }

    fun updateProfile(updated: ChildProfile) {
        updateProfiles { list ->
            list.map { if (it.id == updated.id) updated else it }
        }
    }

    /**
     * Renames a profile (doc/plans/050). The name is normalized (trimmed, capped) and must be
     * unique among the other profiles, ignoring case. The profile id never changes.
     */
    fun renameProfile(profileId: String, newName: String): RenameProfileResult {
        val name = normalizeProfileName(newName)
        if (name.isEmpty()) return RenameProfileResult.BLANK
        val current = _profiles.value.firstOrNull { it.id == profileId } ?: return RenameProfileResult.UNKNOWN_PROFILE
        if (current.displayName == name) return RenameProfileResult.UNCHANGED
        val now = Clock.System.now().toEpochMilliseconds()
        var result = RenameProfileResult.RENAMED
        updateProfiles { cur ->
            when {
                cur.none { it.id == profileId } -> {
                    result = RenameProfileResult.UNKNOWN_PROFILE
                    cur
                }
                isProfileNameTaken(cur, name, profileId) -> {
                    result = RenameProfileResult.TAKEN
                    cur
                }
                else -> {
                    result = RenameProfileResult.RENAMED
                    cur.map { if (it.id == profileId) it.copy(displayName = name, updatedAtEpochMillis = now) else it }
                }
            }
        }
        return result
    }

    /**
     * Deletes [profileId] and all of its local data (doc/plans/086). If it was active, the first
     * remaining profile becomes active; deleting the last profile also clears the universal
     * unlocked pool and leaves no active profile (the app returns to first-profile setup). Its
     * friend card is deleted from the cloud best-effort. False if the id is unknown or profiles
     * haven't loaded yet.
     */
    fun deleteProfile(profileId: String): Boolean {
        // Otherwise the "in-memory wins" merge in loadPersistedProfiles could bring it back.
        if (!_profilesLoaded.value) return false
        val target = _profiles.value.firstOrNull { it.id == profileId } ?: return false
        var remaining = emptyList<ChildProfile>()
        // Not updateProfiles: that only ever saves changed/added profiles, it never deletes.
        _profiles.update { cur -> cur.filterNot { it.id == profileId }.also { remaining = it } }
        val wasLast = remaining.isEmpty()

        // Snapshot cloud cleanup inputs BEFORE clearing memory.
        val cardId = target.friendCardId
        val tombstones = loadTombstonesFor(profileId)

        _levelProgressByProfile.update { it - profileId }
        _dailyActivityByProfile.update { it - profileId }
        _struggledWordsByProfile.update { it - profileId }
        _mathErrorsByProfile.update { it - profileId }
        _friendsByProfile.update { it - profileId }
        _tombstonedUidsByProfile.update { it - profileId }
        pendingRemovalsByProfile.remove(profileId)
        openInviteByProfile.remove(profileId)
        dirtyCardProfileIds.remove(profileId)
        if (wasLast) _unlockedItemIds.value = emptySet()

        enqueueProfileWrite { deleteProfileData(profileId, clearUnlockedItems = wasLast) }

        if (_activeProfileId.value == profileId) {
            cardUpsertJob?.cancel()
            cardUpsertJob = null
            val next = remaining.firstOrNull()?.id
            _activeProfileId.value = next
            // After the delete in the FIFO queue, so it wins over the transaction's "clear if matches".
            if (next != null) enqueueProfileWrite { saveActiveProfileId(next) }
        }

        // Fire-and-forget on persistScope (the dashboard may leave composition on a last-profile delete).
        if (cardId != null) {
            persistScope.launch {
                if (ensureCloudIdentity().isFailure) return@launch
                for (t in tombstones) {
                    runCatching { friendCloud.removeFriend(t.myCardId, t.friendUid, t.friendCardId) }
                }
                runCatching { friendCloud.deleteMyCard(cardId) }
            }
        }
        return true
    }

    fun unlockWardrobeItem(itemId: String) {
        val isNew = itemId !in _unlockedItemIds.value
        _unlockedItemIds.update { it + itemId }
        if (isNew) enqueueProfileWrite { saveUnlockedItem(itemId, "REWARD") }
    }

    fun equipItemOnActiveProfile(slot: EquipmentSlot, itemId: String?) {
        val activeId = _activeProfileId.value ?: return
        val now = Clock.System.now().toEpochMilliseconds()
        updateProfiles { list ->
            list.map { profile ->
                if (profile.id != activeId) profile
                else {
                    val nextEquipped = profile.appearance.equipped.toMutableMap()
                    if (itemId == null) {
                        nextEquipped.remove(slot)
                    } else {
                        // 032: hand items are shared, but one item is held in only one hand; equipping it in the other hand moves it.
                        val item = content.active.value.itemsById[itemId]
                        if (_unlockedItemIds.value.contains(itemId) && item != null && slot.accepts(item.slot)) {
                            if (slot.isHand) {
                                val otherHand = if (slot == EquipmentSlot.HAND_LEFT) EquipmentSlot.HAND_RIGHT else EquipmentSlot.HAND_LEFT
                                if (nextEquipped[otherHand] == itemId) nextEquipped.remove(otherHand)
                            }
                            nextEquipped[slot] = itemId
                        }
                    }
                    profile.copy(
                        appearance = profile.appearance.copy(equipped = nextEquipped),
                        updatedAtEpochMillis = now
                    )
                }
            }
        }
        scheduleCardUpsertDebounced()
    }

    /**
     * doc/plans/065: marks [profileId]'s tutorial as completed and grants + equips the tutorial
     * reward hat, exactly once. No-op for a profile whose tutorial is already completed, so the
     * player's chosen hat is never overwritten. Reads the current profile from [_profiles]
     * (never a stale UI snapshot).
     */
    fun completeTutorial(profileId: String) {
        val current = _profiles.value.firstOrNull { it.id == profileId } ?: return
        if (current.tutorialCompleted) return
        val rewardId = tutorialRewardItemId
        unlockWardrobeItem(rewardId)
        val now = Clock.System.now().toEpochMilliseconds()
        updateProfiles { list ->
            list.map { p ->
                if (p.id != profileId || p.tutorialCompleted) p
                else p.copy(
                    tutorialCompleted = true,
                    // Reading intro now runs the first time a reading level starts, so the child may
                    // already have equipped another hat: unlock the starter hat, never overwrite.
                    appearance = if (EquipmentSlot.HAT in p.appearance.equipped) {
                        p.appearance
                    } else {
                        p.appearance.copy(equipped = p.appearance.equipped + (EquipmentSlot.HAT to rewardId))
                    },
                    updatedAtEpochMillis = now
                )
            }
        }
        scheduleCardUpsertDebounced()
    }

    fun selectAvatarOnActiveProfile(avatarId: String) {
        val activeId = _activeProfileId.value ?: return
        val now = Clock.System.now().toEpochMilliseconds()
        updateProfiles { list ->
            list.map { profile ->
                if (profile.id != activeId || avatarId !in content.active.value.unlockedAvatarIds(profile.unlockedAvatarIds)) profile
                else profile.copy(
                    appearance = profile.appearance.copy(
                        avatarId = avatarId,
                        tintHex = if (profile.appearance.avatarId != avatarId) null else profile.appearance.tintHex
                    ),
                    updatedAtEpochMillis = now
                )
            }
        }
        scheduleCardUpsertDebounced()
    }

    fun customizeBaseAppearanceOnActiveProfile(
        tintHex: Long?,
        eyeIndex: Int,
        smileIndex: Int
    ) {
        val activeId = _activeProfileId.value ?: return
        val now = Clock.System.now().toEpochMilliseconds()
        updateProfiles { list ->
            list.map { profile ->
                if (profile.id != activeId) profile
                else profile.copy(
                    appearance = profile.appearance.copy(
                        tintHex = tintHex,
                        eyeIndex = eyeIndex,
                        smileIndex = smileIndex
                    ),
                    updatedAtEpochMillis = now
                )
            }
        }
        scheduleCardUpsertDebounced()
    }

    /**
     * doc/plans/030 §4: "own gear goes live" -- 2 s after the equip/avatar/customize calls above,
     * re-upserts the active profile's own friend card (if it has one) so friends see the change.
     * The label is device-only and never part of this payload.
     */
    private fun scheduleCardUpsertDebounced() {
        val activeId = _activeProfileId.value ?: return
        cardUpsertJob?.cancel()
        cardUpsertJob = persistScope.launch {
            delay(2000)
            val profile = _profiles.value.firstOrNull { it.id == activeId } ?: return@launch
            val cardId = profile.friendCardId ?: return@launch
            val nickname = profile.nickname ?: return@launch
            // doc/plans/030 review L4: the debounced push's result used to be discarded, so a
            // failed push (offline, transient error) was silently lost -- the friend's gear would
            // never update for anyone else until the NEXT unrelated equip/avatar change happened
            // to succeed. Mark the profile dirty on failure and retry from [refreshFriends].
            friendCloud.upsertMyCard(cardId, nickname, profile.appearance)
                .onSuccess { dirtyCardProfileIds.remove(activeId) }
                .onFailure { dirtyCardProfileIds.add(activeId) }
        }
    }

    /**
     * doc/plans/030 review L4: retries this profile's own card push if [scheduleCardUpsertDebounced]
     * (or [ensureMyCard]) previously failed. Called from [refreshFriends].
     */
    private suspend fun retryDirtyCardIfAny(profile: ChildProfile) {
        if (profile.id !in dirtyCardProfileIds) return
        val cardId = profile.friendCardId ?: return
        val nickname = profile.nickname ?: return
        friendCloud.upsertMyCard(cardId, nickname, profile.appearance)
            .onSuccess { dirtyCardProfileIds.remove(profile.id) }
    }

    fun saveLevelProgress(progress: LevelProgress) {
        _levelProgressByProfile.update { map ->
            val currentForProfile = map[progress.profileId].orEmpty().toMutableMap()
            currentForProfile[progress.levelId] = progress
            map + (progress.profileId to currentForProfile)
        }
        enqueueProfileWrite { saveLevelProgress(progress) }
    }

    /**
     * Builds a [ProfileBackup] for [profileId] from in-memory state (doc/plans/045 §C): the
     * universal unlocked pool (`_unlockedItemIds`) is the source of truth for WHICH items are
     * unlocked, Room only supplies a stored item's timestamp/source metadata. Waits on
     * [awaitPendingProfileWrites] first so the latest unlock is already in Room. Null if
     * [profileId] isn't a known profile.
     */
    suspend fun buildProfileBackup(profileId: String, appVersionCode: Int? = null): ProfileBackup? {
        _profilesLoaded.first { it }
        val profile = _profiles.value.firstOrNull { it.id == profileId } ?: return null
        awaitPendingProfileWrites()
        val stored = runCatching { profileStore?.loadUnlockedItems().orEmpty() }
            .onFailure { println("LixoProfiles: WARN loadUnlockedItems failed: $it") }
            .getOrDefault(emptyList())
            .associateBy { it.itemId }
        val unlockedItems = _unlockedItemIds.value.sorted().map { id ->
            stored[id]?.toBackup() ?: BackupUnlockedItem(id, 0L, "UNKNOWN")
        }
        val levelProgress = _levelProgressByProfile.value[profileId].orEmpty().values
            .sortedBy { it.levelOrder }
            .map { it.toBackup() }
        val dailyActivity = _dailyActivityByProfile.value[profileId].orEmpty().values
            .sortedBy { it.calendarDateIso }
            .map { it.toBackup() }
        val struggledWords = _struggledWordsByProfile.value[profileId].orEmpty()
            .map { it.toBackup() }
        val mathErrors = _mathErrorsByProfile.value[profileId].orEmpty()
            .map { it.toBackup() }
        val friends = _friendsByProfile.value[profileId].orEmpty()
            .map { it.toBackup() }
        val friendRemovalTombstones = loadTombstonesFor(profileId)
            .map { it.toBackup() }
        val firebaseUid = (_cloudUid.value ?: cloudGateway.currentSignedInUid() ?: _privacySettings.value.optionalCloudUserId)
            ?.takeIf { it.isNotBlank() }
        return ProfileBackup(
            exportedAtEpochMillis = Clock.System.now().toEpochMilliseconds(),
            appVersionCode = appVersionCode,
            firebaseUid = firebaseUid,
            profile = profile.toBackupProfile(),
            levelProgress = levelProgress,
            unlockedItems = unlockedItems,
            dailyActivity = dailyActivity,
            struggledWords = struggledWords,
            mathErrors = mathErrors,
            friends = friends,
            friendRemovalTombstones = friendRemovalTombstones
        )
    }

    /** Whether a profile with [backup]'s id already exists on this device (doc/plans/045 §C). */
    fun backupConflictsWithExisting(backup: ProfileBackup): Boolean =
        _profiles.value.any { it.id == backup.profile.id }

    /**
     * Restores [backup] per [mode] (doc/plans/045 §C, doc/plans/070, doc/plans/072). Restores
     * profile state, `friendCardId`, `firebaseUid`, level progress, daily activity, struggled
     * words, math errors, friends, and friend removal tombstones. Legacy v1 backups that omit the
     * 072 fields (`friends == null && profile.friendCardId == null`) preserve existing local
     * friends and `friendCardId` on [ImportMode.REPLACE_EXISTING]. Unlocked items are unioned into
     * the universal pool and never removed. Appearance is sanitized against the active content pack
     * so an import from an older/newer/different pack can't crash rendering.
     */
    suspend fun importProfileBackup(backup: ProfileBackup, mode: ImportMode): Result<ChildProfile> {
        _profilesLoaded.first { it }
        val existing = _profiles.value.firstOrNull { it.id == backup.profile.id }
        if (mode == ImportMode.REPLACE_EXISTING && existing == null) {
            return Result.failure(IllegalStateException("No existing profile ${backup.profile.id} to replace"))
        }
        if (mode == ImportMode.AS_NEW && existing != null) {
            return Result.failure(IllegalStateException("Profile ${backup.profile.id} already exists"))
        }
        val now = Clock.System.now().toEpochMilliseconds()

        val importedUid = backup.firebaseUid?.trim()?.takeIf { it.isNotEmpty() }
        if (importedUid != null) {
            cloudIdentityMutex.withLock {
                if (_cloudUid.value != importedUid) {
                    _cloudUid.value = importedUid
                    cloudUidVerified = false
                    enqueueProfileWrite { saveCloudUid(importedUid) }
                }
            }
        }

        val incomingItems = backup.unlockedItems
            .filter { it.itemId.isNotBlank() }
            .distinctBy { it.itemId }
            .map { if (it.unlockedAtEpochMillis == 0L) it.copy(unlockedAtEpochMillis = now) else it }
        val newRecords = incomingItems.filter { it.itemId !in _unlockedItemIds.value }
        val incomingIds = incomingItems.map { it.itemId }.toSet()
        if (incomingIds.isNotEmpty()) _unlockedItemIds.update { it + incomingIds }
        if (newRecords.isNotEmpty()) {
            enqueueProfileWrite { saveUnlockedItems(newRecords.map { it.toUnlockedItemRecord() }) }
        }

        val active = content.active.value
        val incomingAppearance = backup.profile.appearance
        val avatarId = incomingAppearance.avatarId.takeIf { it in active.avatarsById } ?: active.defaultAvatar.id
        val postUnionUnlocked = _unlockedItemIds.value
        val equipped = incomingAppearance.equipped.mapNotNull { (slotName, itemId) ->
            val slot = EquipmentSlot.entries.firstOrNull { it.name == slotName } ?: return@mapNotNull null
            if (itemId !in postUnionUnlocked) return@mapNotNull null
            val item = active.itemsById[itemId] ?: return@mapNotNull null
            if (!slot.accepts(item.slot)) return@mapNotNull null
            slot to itemId
        }.toMap()
        val sanitizedAppearance = AvatarAppearance(
            avatarId = avatarId,
            tintHex = incomingAppearance.tintHex,
            eyeIndex = incomingAppearance.eyeIndex,
            smileIndex = incomingAppearance.smileIndex,
            equipped = equipped
        )
        val unlockedAvatarIds = backup.profile.unlockedAvatarIds.filter { it in active.avatarsById }.toSet() + active.defaultAvatarIds

        val restoredBase = backup.profile.toChildProfile().copy(
            displayName = uniqueProfileName(_profiles.value, backup.profile.displayName, excludingProfileId = backup.profile.id),
            appearance = sanitizedAppearance,
            unlockedAvatarIds = unlockedAvatarIds,
            updatedAtEpochMillis = now
        )
        val incomingCardId = backup.profile.friendCardId?.takeIf { it.isNotBlank() }
        val restored = if (mode == ImportMode.REPLACE_EXISTING) {
            if (backup.friends != null || incomingCardId != null) {
                restoredBase.copy(
                    friendCardId = incomingCardId ?: existing!!.friendCardId,
                    nickname = backup.profile.nickname ?: existing!!.nickname
                )
            } else {
                val keptNickname = if (existing!!.friendCardId != null) existing.nickname else backup.profile.nickname
                restoredBase.copy(friendCardId = existing.friendCardId, nickname = keptNickname)
            }
        } else {
            restoredBase.copy(friendCardId = incomingCardId, nickname = backup.profile.nickname)
        }

        updateProfiles { list ->
            if (mode == ImportMode.REPLACE_EXISTING) list.map { if (it.id == restored.id) restored else it }
            else list + restored
        }

        val rows = backup.levelProgress
            .filter { it.levelId.isNotBlank() }
            .distinctBy { it.levelId }
            .map { it.toDomain(restored.id) }
        _levelProgressByProfile.update { it + (restored.id to rows.associateBy { row -> row.levelId }) }
        enqueueProfileWrite { replaceLevelProgress(restored.id, rows) }

        backup.dailyActivity?.let { incomingDaily ->
            val dailyRows = incomingDaily
                .filter { it.calendarDateIso.isNotBlank() }
                .distinctBy { it.calendarDateIso }
                .map { it.toDomain(restored.id) }
            _dailyActivityByProfile.update { it + (restored.id to dailyRows.associateBy { r -> r.calendarDateIso }) }
            enqueueProfileWrite { replaceDailyActivity(restored.id, dailyRows) }
        }

        backup.struggledWords?.let { incomingWords ->
            val wordRows = incomingWords
                .filter { it.wordNormalized.isNotBlank() }
                .distinctBy { it.wordNormalized.lowercase() }
                .map { it.toDomain(restored.id) }
                .sortedWith(
                    compareByDescending<StruggledWordLog> { it.encounterCount }
                        .thenByDescending { it.lastEncounteredEpochMillis }
                )
            _struggledWordsByProfile.update { it + (restored.id to wordRows) }
            enqueueProfileWrite { replaceStruggledWords(restored.id, wordRows) }
        }

        backup.mathErrors?.let { incomingErrors ->
            val mathRows = incomingErrors
                .filter { it.problemPrompt.isNotBlank() }
                .map { it.toDomain(restored.id) }
                .distinctBy { it.id }
                .sortedByDescending { it.timestampEpochMillis }
            _mathErrorsByProfile.update { it + (restored.id to mathRows) }
            enqueueProfileWrite { replaceMathErrors(restored.id, mathRows) }
        }

        backup.friends?.let { incomingFriends ->
            val restoredFriends = incomingFriends
                .filter { it.userId.isNotBlank() && it.cardId.isNotBlank() }
                .distinctBy { it.userId }
                .map { bf ->
                    val domainFriend = bf.toDomain()
                    val friendAvatarId = domainFriend.appearance.avatarId
                        .takeIf { it in active.avatarsById } ?: active.defaultAvatar.id
                    domainFriend.copy(
                        appearance = domainFriend.appearance.copy(avatarId = friendAvatarId)
                    )
                }
            _friendsByProfile.update { it + (restored.id to restoredFriends) }
            enqueueProfileWrite { replaceFriends(restored.id, restoredFriends) }
        }

        backup.friendRemovalTombstones?.let { incomingTombstones ->
            val restoredTombstones = incomingTombstones
                .filter { it.friendUid.isNotBlank() }
                .distinctBy { it.friendUid }
                .map { it.toDomain(restored.id) }
            pendingRemovalsByProfile[restored.id] = restoredTombstones
                .associateBy { it.friendUid }
                .toMutableMap()
            _tombstonedUidsByProfile.update {
                it + (restored.id to restoredTombstones.map { t -> t.friendUid }.toSet())
            }
            enqueueProfileWrite { replaceFriendRemovalTombstones(restored.id, restoredTombstones) }
        }

        selectProfile(restored.id)
        if (restored.friendCardId != null) scheduleCardUpsertDebounced()

        return Result.success(restored)
    }

    fun saveDailyActivity(record: DailyActivityRecord) {
        _dailyActivityByProfile.update { map ->
            val currentForProfile = map[record.profileId].orEmpty().toMutableMap()
            currentForProfile[record.calendarDateIso] = record
            map + (record.profileId to currentForProfile)
        }
        enqueueProfileWrite { saveDailyActivity(record) }
    }

    fun logStruggledWord(profileId: String, wordNormalized: String, levelId: String) {
        val now = Clock.System.now().toEpochMilliseconds()
        val dictEntry = _dictionary.value[ForcedAlignmentEngine.normalizeForAlignment(wordNormalized)]
        val syllables = dictEntry?.syllables ?: splitSwedishSyllablesHeuristic(wordNormalized)
        val normLower = wordNormalized.lowercase()
        var savedEntry: StruggledWordLog? = null

        _struggledWordsByProfile.update { map ->
            val currentList = map[profileId].orEmpty().toMutableList()
            val idx = currentList.indexOfFirst { it.wordNormalized == normLower }
            val updated = if (idx >= 0) {
                val existing = currentList[idx]
                existing.copy(
                    encounterCount = existing.encounterCount + 1,
                    lastEncounteredEpochMillis = now,
                    // Struggling again re-opens the word (doc/plans/087).
                    cleanReadCount = 0,
                    masteredAtEpochMillis = null
                ).also { currentList[idx] = it }
            } else {
                StruggledWordLog(
                    id = "sw_${profileId}_$normLower",
                    profileId = profileId,
                    wordNormalized = normLower,
                    syllables = syllables,
                    levelId = levelId,
                    encounterCount = 1,
                    lastEncounteredEpochMillis = now,
                    firstEncounteredEpochMillis = now
                ).also { currentList.add(it) }
            }
            savedEntry = updated
            map + (
                profileId to currentList.sortedWith(
                    compareByDescending<StruggledWordLog> { it.encounterCount }
                        .thenByDescending { it.lastEncounteredEpochMillis }
                )
            )
        }
        savedEntry?.let { entry -> enqueueProfileWrite { saveStruggledWord(entry) } }
    }

    fun logMathError(
        profileId: String,
        problemType: MathProblemType,
        problemPrompt: String,
        wrongAttempts: Int,
        hintsUsed: Int,
        subject: Subject
    ) {
        val now = Clock.System.now().toEpochMilliseconds()
        val entry = MathErrorLog(
            id = "me_${profileId}_$now",
            profileId = profileId,
            problemType = problemType,
            problemPrompt = problemPrompt,
            wrongAttemptsCount = wrongAttempts,
            hintsUsedCount = hintsUsed,
            timestampEpochMillis = now,
            subject = subject
        )
        _mathErrorsByProfile.update { map ->
            val currentList = map[profileId].orEmpty()
            map + (profileId to (listOf(entry) + currentList))
        }
        enqueueProfileWrite { saveMathError(entry) }
    }

    /**
     * The child solved [prompt] on the first try (no wrong attempt, no hint): earlier mistakes with the same
     * subject and prompt now "sitter" (doc/plans/087). No-op when nothing matches.
     */
    fun markPracticeSolvedFirstTry(profileId: String, subject: Subject, prompt: String) {
        val now = Clock.System.now().toEpochMilliseconds()
        var changed: List<MathErrorLog> = emptyList()
        _mathErrorsByProfile.update { map ->
            val current = map[profileId].orEmpty()
            val updatedRows = mutableListOf<MathErrorLog>()
            val newList = current.map { row ->
                if (row.masteredAtEpochMillis == null && row.subject == subject &&
                    row.problemPrompt == prompt && row.timestampEpochMillis <= now
                ) {
                    row.copy(masteredAtEpochMillis = now).also { updatedRows.add(it) }
                } else {
                    row
                }
            }
            changed = updatedRows
            if (updatedRows.isEmpty()) map else map + (profileId to newList)
        }
        changed.forEach { row -> enqueueProfileWrite { saveMathError(row) } }
    }

    /**
     * A reading session ended with these words read fluently (AI mode). Open struggled words gain a clean read and
     * are mastered after [BalanceConfig.PARENT_WORD_MASTERY_CLEAN_READS] of them (doc/plans/087).
     */
    fun recordFluentWords(profileId: String, fluentWordsNormalized: Set<String>) {
        if (fluentWordsNormalized.isEmpty()) return
        val now = Clock.System.now().toEpochMilliseconds()
        var changed: List<StruggledWordLog> = emptyList()
        _struggledWordsByProfile.update { map ->
            val current = map[profileId].orEmpty()
            val updatedRows = mutableListOf<StruggledWordLog>()
            val newList = current.map { row ->
                if (row.masteredAtEpochMillis == null && row.wordNormalized in fluentWordsNormalized) {
                    val clean = row.cleanReadCount + 1
                    row.copy(
                        cleanReadCount = clean,
                        masteredAtEpochMillis = if (clean >= BalanceConfig.PARENT_WORD_MASTERY_CLEAN_READS) now else null
                    ).also { updatedRows.add(it) }
                } else {
                    row
                }
            }
            changed = updatedRows
            if (updatedRows.isEmpty()) {
                map
            } else {
                map + (
                    profileId to newList.sortedWith(
                        compareByDescending<StruggledWordLog> { it.encounterCount }
                            .thenByDescending { it.lastEncounteredEpochMillis }
                    )
                )
            }
        }
        changed.forEach { row -> enqueueProfileWrite { saveStruggledWord(row) } }
    }

    fun lookupDictionaryWord(rawWord: String): DictionaryEntry {
        val cleaned = ForcedAlignmentEngine.normalizeForAlignment(rawWord)
        _dictionary.value[cleaned]?.let { return it }
        val syllables = splitSwedishSyllablesHeuristic(cleaned)
        return DictionaryEntry(
            wordNormalized = cleaned,
            displayWord = rawWord.trim { !it.isLetterOrDigit() },
            syllables = syllables,
            explanationSv = "Lyssna på ordet och läs det i stavelser: $syllables",
            exampleSentenceSv = ""
        )
    }

    /**
     * The same clock [createFriendCode]/[addFriendByCode]/etc. use internally (doc/plans/030 §7),
     * exposed so the UI's invite countdown reads the same time source -- and so instrumented
     * tests that construct this repository with a fake `clockMillis` can fast-forward the
     * countdown deterministically instead of racing a real wall clock.
     */
    fun nowMillis(): Long = clockMillis()

    /**
     * doc/plans/030 §1: the current Firebase Auth uid, signing in anonymously if needed. Cached
     * in [_cloudUid] (and Room, via [ProfileStore.saveCloudUid]) so a failed/offline attempt is
     * retried lazily the next time a friend action needs it, rather than blocking startup.
     * 041 review HIGH 1: also verifies the persisted uid against the real Firebase Auth uid once
     * per process, and resets cloud-bound friend state on a mismatch (see [resetLostCloudIdentity]).
     */
    suspend fun ensureCloudIdentity(): Result<String> {
        // Never resolve the identity before Room is merged: otherwise a fresh sign-in would win the
        // race with loadPersistedProfiles, overwrite the persisted (stale) uid, and leave stale
        // friendCardIds in place with no way to detect the mismatch.
        _profilesLoaded.first { it }
        return cloudIdentityMutex.withLock {
            val cached = _cloudUid.value
            if (cached != null && cloudUidVerified) return@withLock Result.success(cached)
            val result = cloudGateway.ensureSignedIn()
            result.onSuccess { uid ->
                if (cached != null && cached != uid) resetLostCloudIdentity()
                cloudUidVerified = true
                if (cached != uid) {
                    _cloudUid.value = uid
                    enqueueProfileWrite { saveCloudUid(uid) } // AFTER the reset's deletes (FIFO)
                }
            }
            result
        }
    }

    /**
     * 041 review HIGH 1: the persisted cloud uid no longer matches the signed-in Firebase Auth user
     * (Room restored onto a new phone via device transfer, where Auth state is not carried over, or
     * the Auth user was deleted). Firestore rules key every card/reader/tombstone to the old uid, so
     * none of it is usable any more: drop it so [ensureMyCard] creates a fresh card under the real uid.
     * Nicknames are kept (local, generated). Never logs uids. Called only under [cloudIdentityMutex].
     */
    private fun resetLostCloudIdentity() {
        println("LixoProfiles: cloud identity changed; resetting friend cards, friends and tombstones")
        cardUpsertJob?.cancel()
        cardUpsertJob = null
        openInviteByProfile.clear()
        dirtyCardProfileIds.clear()

        val tombstoneKeys = (
            _tombstonedUidsByProfile.value.flatMap { (pid, uids) -> uids.map { pid to it } } +
                pendingRemovalsByProfile.flatMap { (pid, byUid) -> byUid.keys.map { pid to it } }
            ).toSet()
        pendingRemovalsByProfile.clear()
        _tombstonedUidsByProfile.value = emptyMap()
        tombstoneKeys.forEach { (pid, uid) -> enqueueProfileWrite { deleteFriendRemovalTombstone(pid, uid) } }

        val friendKeys = _friendsByProfile.value.flatMap { (pid, list) -> list.map { pid to it.userId } }
        _friendsByProfile.value = emptyMap()
        friendKeys.forEach { (pid, uid) -> enqueueProfileWrite { deleteFriend(pid, uid) } }

        updateProfiles { list -> list.map { if (it.friendCardId != null) it.copy(friendCardId = null) else it } }
    }

    private fun cloudFailure(cause: Throwable): Result<Nothing> =
        Result.failure(cause as? AddFriendException ?: AddFriendException(AddFriendError.NETWORK))

    private fun activeProfileOrNull(): ChildProfile? =
        _activeProfileId.value?.let { id -> _profiles.value.firstOrNull { it.id == id } }

    /**
     * doc/plans/030 §4: lazily creates this profile's friend card (plus a generated nickname, if
     * it doesn't have one yet) and persists `friendCardId`/`nickname` on the profile. A no-op
     * (returns the existing id) once the card exists.
     */
    suspend fun ensureMyCard(): Result<String> = ensureMyCardMutex.withLock {
        // doc/plans/030 review M8: re-read the profile AFTER acquiring the lock. Two concurrent
        // callers (e.g. opening the add-friend sheet re-enters both `createFriendCode` and a
        // deep-link-prefilled `addFriendByCode` at once) would otherwise both observe
        // `friendCardId == null` and each `upsertMyCard(cardId = null, ...)`, creating two cards
        // for the same profile.
        if (activeProfileOrNull() == null) return@withLock Result.failure(IllegalStateException("No active profile"))
        // 041 review HIGH 1: verify identity FIRST -- it may clear a stale (restored) friendCardId.
        ensureCloudIdentity().onFailure { return@withLock cloudFailure(it) }
        val profile = activeProfileOrNull() ?: return@withLock Result.failure(IllegalStateException("No active profile"))
        profile.friendCardId?.let { return@withLock Result.success(it) }

        val nickname = profile.nickname ?: randomNickname(content.active.value.nicknameWords, Random.Default)
        val created = friendCloud.upsertMyCard(cardId = null, nick = nickname, appearance = profile.appearance)
        created.fold(
            onSuccess = { cardId ->
                updateProfiles { list ->
                    list.map { if (it.id == profile.id) it.copy(friendCardId = cardId, nickname = nickname) else it }
                }
                Result.success(cardId)
            },
            onFailure = { cloudFailure(it) }
        )
    }

    /**
     * Opens (or returns the still-open) 10-minute invite window for the active profile's card
     * (doc/plans/030 §4): re-opening the sheet within the window shows the same code.
     */
    suspend fun createFriendCode(): Result<FriendInvite> {
        val activeId = _activeProfileId.value ?: return Result.failure(AddFriendException(AddFriendError.NETWORK))
        openInviteByProfile[activeId]?.let { cached ->
            if (cached.expiresAtEpochMillis > clockMillis()) return Result.success(cached)
        }
        val cardId = ensureMyCard().getOrElse { return cloudFailure(it) }
        return friendCloud.createInvite(cardId).onSuccess { invite -> openInviteByProfile[activeId] = invite }
    }

    /** "Stoppa koden": ends the active profile's open invite window early. */
    suspend fun stopFriendCode() {
        val activeId = _activeProfileId.value ?: return
        val invite = openInviteByProfile.remove(activeId) ?: return
        friendCloud.deleteInvite(invite.code)
    }

    /**
     * Live new friends on *my own* card while the add-friend sheet is open (doc/plans/030 §4): a
     * listener on my card's readers, emitting each newly-seen reader as a [FriendProfile] and
     * inserting it into Room immediately (no accept step).
     */
    fun observeNewFriendsDuring(code: String): Flow<FriendProfile> = flow {
        val activeId = _activeProfileId.value ?: return@flow
        val myCardId = activeProfileOrNull()?.friendCardId ?: return@flow
        val seen = _friendsByProfile.value[activeId].orEmpty().map { it.userId }.toMutableSet()
        friendCloud.observeMyReaders(myCardId).collect { readers ->
            for (reader in readers) {
                if (reader.readerUid in seen) continue
                // doc/plans/030 review M1: a malformed readerCardId (e.g. containing '/') would
                // throw inside `document(...)` deep in the gateway; skip rather than crash.
                if (!isValidFriendCardId(reader.readerCardId)) continue
                seen += reader.readerUid
                val state = friendCloud.observeCard(reader.readerCardId).first()
                val card = (state as? CardState.Present)?.card ?: continue
                val friend = FriendProfile(
                    userId = reader.readerUid,
                    cardId = reader.readerCardId,
                    nick = card.nick,
                    appearance = card.appearance,
                    addedAtEpochMillis = clockMillis(),
                    revealedAtEpochMillis = null
                )
                insertFriendLocally(activeId, friend)
                emit(friend)
            }
        }
    }

    /** Adds a friend from a typed code or a scanned QR payload (doc/plans/030 §4); both go through [parseFriendCode]. */
    suspend fun addFriendByCode(raw: String, fromQr: Boolean): Result<FriendProfile> {
        val code = parseFriendCode(raw) ?: return Result.failure(AddFriendException(AddFriendError.INVALID_QR))
        val activeId = _activeProfileId.value ?: return Result.failure(AddFriendException(AddFriendError.NETWORK))
        val myCardId = ensureMyCard().getOrElse { return cloudFailure(it) }
        val redeemed = friendCloud.redeemInvite(code, myCardId)
        return redeemed.fold(
            onSuccess = { card ->
                val now = clockMillis()
                val friend = FriendProfile(
                    userId = card.ownerUid,
                    cardId = card.cardId,
                    nick = card.nick,
                    appearance = card.appearance,
                    addedAtEpochMillis = now,
                    revealedAtEpochMillis = now
                )
                insertFriendLocally(activeId, friend)
                Result.success(friend)
            },
            onFailure = { cloudFailure(it) }
        )
    }

    /**
     * On Avatar-tab open / app start (doc/plans/030 §4): picks up new readers of my own card
     * (people who redeemed my invite while the sheet was shut) and drops friends whose card the
     * server has confirmed is gone ([CardState.Gone] only -- doc/plans/030 review H5: an offline
     * or otherwise inconclusive read ([CardState.Unknown]) must never delete a friend). Captures
     * the active profile ONCE up front (review M3): previously the `myCardId` lookup after the
     * suspending per-friend loop re-read [activeProfileOrNull], so a profile switch mid-refresh
     * mixed the two profiles' friends. Also retries any still-tombstoned cloud removal (review M2)
     * and any dirty own-card push (review L4).
     */
    suspend fun refreshFriends() {
        _profilesLoaded.first { it }
        // 041 review HIGH 1: verify the (possibly restored) cloud uid before touching any cloud-bound
        // state; on a mismatch this resets friendCardId/friends/tombstones, so re-read them below.
        if (_cloudUid.value != null && ensureCloudIdentity().isFailure) return
        val activeId = _activeProfileId.value ?: return
        val profile = activeProfileOrNull() ?: return
        if (profile.id != activeId) return

        retryDirtyCardIfAny(profile)
        retryPendingFriendRemovals(loadTombstonesFor(activeId))

        val existing = _friendsByProfile.value[activeId].orEmpty()
        for (friend in existing) {
            when (val state = friendCloud.observeCard(friend.cardId).first()) {
                is CardState.Gone -> removeFriendLocally(activeId, friend.userId)
                is CardState.Present -> {
                    val card = state.card
                    if (card.nick != friend.nick || card.appearance != friend.appearance) {
                        updateFriendCardLocally(activeId, friend.userId, card.nick, card.appearance)
                    }
                }
                is CardState.Unknown -> Unit // inconclusive (offline/cache) -- never remove.
            }
            if (activeId != _activeProfileId.value) return // profile switched mid-loop; stop here.
        }

        val myCardId = profile.friendCardId ?: return
        val readers = friendCloud.listMyReaders(myCardId).getOrNull().orEmpty()
        val tombstonedUids = _tombstonedUidsByProfile.value[activeId].orEmpty()
        val knownUids = _friendsByProfile.value[activeId].orEmpty().map { it.userId }.toSet()
        for (reader in readers) {
            if (reader.readerUid in knownUids) continue
            // doc/plans/030 review M2: a uid I just removed (tombstoned) must not be re-added
            // just because its reader doc on my card hasn't been deleted by the cloud yet.
            if (reader.readerUid in tombstonedUids) continue
            if (!isValidFriendCardId(reader.readerCardId)) continue // review M1
            val state = friendCloud.observeCard(reader.readerCardId).first()
            val card = (state as? CardState.Present)?.card ?: continue
            if (activeId != _activeProfileId.value) return
            insertFriendLocally(
                activeId,
                FriendProfile(
                    userId = reader.readerUid,
                    cardId = reader.readerCardId,
                    nick = card.nick,
                    appearance = card.appearance,
                    addedAtEpochMillis = clockMillis(),
                    revealedAtEpochMillis = null
                )
            )
        }
    }

    private fun loadTombstonesFor(profileId: String): List<FriendRemovalTombstone> =
        _tombstonedUidsByProfile.value[profileId].orEmpty().mapNotNull { uid ->
            pendingRemovalsByProfile[profileId]?.get(uid)
        }

    /** In-memory mirror of the tombstone rows, keyed the same way (profileId -> uid -> tombstone). */
    private val pendingRemovalsByProfile = mutableMapOf<String, MutableMap<String, FriendRemovalTombstone>>()

    /**
     * doc/plans/030 review M2: retries the cloud-side [FriendCloud.removeFriend] for every
     * [tombstones] row still present, removing the tombstone (Room + memory) once it succeeds.
     */
    private suspend fun retryPendingFriendRemovals(tombstones: List<FriendRemovalTombstone>) {
        for (tombstone in tombstones) {
            friendCloud.removeFriend(tombstone.myCardId, tombstone.friendUid, tombstone.friendCardId)
                .onSuccess { clearTombstone(tombstone.profileId, tombstone.friendUid) }
        }
    }

    private fun clearTombstone(profileId: String, friendUid: String) {
        pendingRemovalsByProfile[profileId]?.remove(friendUid)
        _tombstonedUidsByProfile.update { current ->
            val set = current[profileId].orEmpty() - friendUid
            current + (profileId to set)
        }
        enqueueProfileWrite { deleteFriendRemovalTombstone(profileId, friendUid) }
    }

    /**
     * Room first, then the gateway (best effort) -- doc/plans/030 §4. doc/plans/030 review M2:
     * records a tombstone BEFORE the fire-and-forget cloud delete, so a crash/offline failure is
     * retried by [refreshFriends] instead of the friend quietly reappearing (replaying the "Ny
     * kompis!" reveal) the next time this device discovers the still-live reader doc.
     */
    fun removeFriend(friendUid: String) {
        val activeId = _activeProfileId.value ?: return
        val profile = activeProfileOrNull()
        val friend = _friendsByProfile.value[activeId]?.firstOrNull { it.userId == friendUid }
        removeFriendLocally(activeId, friendUid)
        val myCardId = profile?.friendCardId
        if (myCardId != null && friend != null) {
            val tombstone = FriendRemovalTombstone(
                profileId = activeId,
                friendUid = friendUid,
                myCardId = myCardId,
                friendCardId = friend.cardId,
                createdAtEpochMillis = clockMillis()
            )
            pendingRemovalsByProfile.getOrPut(activeId) { mutableMapOf() }[friendUid] = tombstone
            _tombstonedUidsByProfile.update { current -> current + (activeId to (current[activeId].orEmpty() + friendUid)) }
            enqueueProfileWrite { saveFriendRemovalTombstone(tombstone) }
            persistScope.launch {
                friendCloud.removeFriend(myCardId, friendUid, friend.cardId)
                    .onSuccess { clearTombstone(activeId, friendUid) }
            }
        }
    }

    /** Room-only, device-local (doc/plans/030 §5): the label never reaches the cloud or a log line. */
    fun setFriendLabel(friendUid: String, label: String?) {
        val activeId = _activeProfileId.value ?: return
        val cleaned = label?.trim()?.take(20)?.ifBlank { null }
        _friendsByProfile.update { current ->
            val list = current[activeId] ?: return@update current
            current + (activeId to list.map { if (it.userId == friendUid) it.copy(label = cleaned) else it })
        }
        enqueueProfileWrite { setFriendLabel(activeId, friendUid, cleaned) }
    }

    /**
     * doc/plans/030 review L1: used to call [ProfileStore.saveFriend] (a `REPLACE` upsert)
     * unconditionally, even when the in-memory guard found the uid already present and left
     * [_friendsByProfile] untouched -- a racing double insert (e.g. [observeNewFriendsDuring] and
     * [refreshFriends] both discovering the same new reader) would then overwrite the
     * already-saved row and wipe its [FriendProfile.label] / [FriendProfile.revealedAtEpochMillis]
     * back to this call's defaults. Only persist when the friend was actually added.
     */
    private fun insertFriendLocally(profileId: String, friend: FriendProfile) {
        // doc/plans/086: an in-flight refresh/observer must not resurrect friends of a deleted profile.
        if (_profiles.value.none { it.id == profileId }) return
        var inserted = false
        _friendsByProfile.update { current ->
            val list = current[profileId].orEmpty()
            if (list.any { it.userId == friend.userId }) {
                current
            } else {
                inserted = true
                current + (profileId to (list + friend))
            }
        }
        if (inserted) {
            enqueueProfileWrite { saveFriend(profileId, friend) }
        }
    }

    private fun removeFriendLocally(profileId: String, friendUid: String) {
        _friendsByProfile.update { current ->
            val list = current[profileId] ?: return@update current
            current + (profileId to list.filterNot { it.userId == friendUid })
        }
        enqueueProfileWrite { deleteFriend(profileId, friendUid) }
    }

    private fun updateFriendCardLocally(profileId: String, friendUid: String, nick: Nickname, appearance: AvatarAppearance) {
        _friendsByProfile.update { current ->
            val list = current[profileId] ?: return@update current
            current + (profileId to list.map { if (it.userId == friendUid) it.copy(nick = nick, appearance = appearance) else it })
        }
        enqueueProfileWrite { updateFriendCard(profileId, friendUid, nick, appearance) }
    }

    /**
     * Live friend cards for [profileId] (doc/plans/030 §6): merges each friend's [FriendCloud.observeCard]
     * flow, writes every change through to Room, and re-emits the updated friend list from
     * [_friendsByProfile] so the UI (reading only from Room/this state) works offline with the
     * last known gear. Triggers [ContentRepository.sync] once per session if a friend is wearing
     * an item this device's content pack doesn't know yet.
     */
    fun observeFriendCards(profileId: String): Flow<List<FriendProfile>> {
        val friends = _friendsByProfile.value[profileId].orEmpty()
        if (friends.isEmpty()) return kotlinx.coroutines.flow.flowOf(emptyList())
        return friends.map { friend ->
            friendCloud.observeCard(friend.cardId).map { state -> friend.userId to state }
        }.merge().onEach { (friendUid, state) ->
            // doc/plans/030 review H4/H5: a friend is only ever dropped on a server-confirmed
            // [CardState.Gone], never on [CardState.Unknown] (offline/cache-miss/other error)
            // while this live listener is running.
            when (state) {
                is CardState.Gone -> removeFriendLocally(profileId, friendUid)
                is CardState.Unknown -> Unit
                is CardState.Present -> {
                    val card = state.card
                    updateFriendCardLocally(profileId, friendUid, card.nick, card.appearance)
                    val hasUnknownItem = card.appearance.equipped.values.any { it !in content.active.value.itemsById }
                    if (hasUnknownItem && !didSyncForUnknownFriendItem) {
                        didSyncForUnknownFriendItem = true
                        persistScope.launch { content.sync() }
                    }
                }
            }
        }.map { _friendsByProfile.value[profileId].orEmpty() }
    }

    /** Friends not yet celebrated with the "Ny kompis!" reveal on this device (doc/plans/030 §7). */
    fun unrevealedFriends(profileId: String): Flow<List<FriendProfile>> =
        _friendsByProfile.map { it[profileId].orEmpty().filter { friend -> friend.revealedAtEpochMillis == null } }

    fun markRevealed(profileId: String, friendUid: String) {
        val now = clockMillis()
        _friendsByProfile.update { current ->
            val list = current[profileId] ?: return@update current
            current + (profileId to list.map { if (it.userId == friendUid) it.copy(revealedAtEpochMillis = now) else it })
        }
        enqueueProfileWrite { markFriendRevealed(profileId, friendUid, now) }
    }

    suspend fun sendEmailSignInLink(email: String): Result<Unit> {
        val cleaned = email.trim()
        val res = cloudGateway.sendSignInLinkToEmail(cleaned)
        return res.onSuccess {
            PendingEmailLinkStorage.saveEmail(cleaned)
            _privacySettings.update {
                it.copy(
                    pendingSignInEmail = cleaned,
                    emailLinkSent = true
                )
            }
        }
    }

    suspend fun completeEmailLinkSignIn(
        link: String,
        emailOverride: String? = null
    ): Result<Unit> {
        val cleanedLink = link.trim()
        if (!cloudGateway.isSignInWithEmailLink(cleanedLink)) {
            return Result.failure(IllegalArgumentException("Ogiltig e-postlänk"))
        }

        val resolvedEmail = emailOverride?.trim()?.takeIf { it.isNotBlank() }
            ?: _privacySettings.value.pendingSignInEmail?.takeIf { it.isNotBlank() }
            ?: PendingEmailLinkStorage.getSavedEmail()?.takeIf { it.isNotBlank() }

        if (resolvedEmail == null) {
            // Link opened on a different device where the email wasn't saved locally;
            // store the incoming link so the user can provide their email to complete sign-in.
            _privacySettings.update {
                it.copy(pendingIncomingEmailLink = cleanedLink)
            }
            return Result.failure(IllegalStateException("Ange e-postadress för att slutföra inloggningen"))
        }

        val res = cloudGateway.signInWithEmailLink(resolvedEmail, cleanedLink)
        return res.map { uid ->
            PendingEmailLinkStorage.clearSavedEmail()
            _privacySettings.update {
                it.copy(
                    isLocalOnlyMode = false,
                    optionalAccountEmail = resolvedEmail,
                    optionalCloudUserId = uid,
                    pendingSignInEmail = null,
                    emailLinkSent = false,
                    pendingIncomingEmailLink = null
                )
            }
        }
    }

    suspend fun connectOptionalEmailAccount(email: String, password: String): Result<Unit> {
        val res = cloudGateway.registerOptionalEmailAccount(email, password)
        return res.map { uid ->
            PendingEmailLinkStorage.clearSavedEmail()
            _privacySettings.update {
                it.copy(
                    isLocalOnlyMode = false,
                    optionalAccountEmail = email.trim(),
                    optionalCloudUserId = uid,
                    pendingSignInEmail = null,
                    emailLinkSent = false,
                    pendingIncomingEmailLink = null
                )
            }
        }
    }

    fun enableLocalOnlyMode() {
        (cloudGateway as? FirebaseSyncService)?.setLocalOnlyMode(true)
        _privacySettings.update {
            it.copy(isLocalOnlyMode = true)
        }
    }

    /**
     * doc/plans/030 review M4: [CloudSyncGateway.deleteAccountAndAllCloudData] never deleted any
     * `friend_cards` document -- every profile's card (plus its readers/invites) was orphaned in
     * Firestore forever. Delete every profile's card FIRST (it needs the still-live auth session
     * to pass the rules' owner checks), then the account itself.
     */
    suspend fun deleteCloudAccountAndSwitchToLocalOnly(): Result<Unit> {
        for (profile in _profiles.value) {
            profile.friendCardId?.let { cardId -> friendCloud.deleteMyCard(cardId) }
        }
        val uid = _privacySettings.value.optionalCloudUserId
        if (uid != null) {
            cloudGateway.deleteAccountAndAllCloudData(uid)
        }
        PendingEmailLinkStorage.clearSavedEmail()
        _privacySettings.update {
            it.copy(
                isLocalOnlyMode = true,
                optionalAccountEmail = null,
                optionalCloudUserId = null,
                pendingSignInEmail = null,
                emailLinkSent = false,
                pendingIncomingEmailLink = null
            )
        }
        return Result.success(Unit)
    }

    fun currentLocalDateIso(): String {
        val now = Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date
        return now.toString()
    }

    /**
     * Loads the previously cached lexicon (dictionary) from the Room-backed [lexiconCache], if any,
     * into memory. Must run before [syncCurriculumFromCloud] so the remote version check has a
     * real local version to compare against instead of `null`.
     */
    suspend fun loadCachedLexicon() {
        val cache = lexiconCache ?: return
        val version: Int?
        val entries: List<DictionaryEntry>
        try {
            version = cache.loadVersion()
            entries = cache.loadEntries()
        } catch (_: Throwable) {
            return
        }
        if (version == null || entries.isEmpty()) return
        _dictionary.value = entries.associateBy { ForcedAlignmentEngine.normalizeForAlignment(it.wordNormalized) }
        lexiconVersion = version
    }

    /**
     * Downloads the lexicon from Firestore (`lexicon/meta` + `lexicon/chunk_N`) when the remote
     * version differs from the locally known one, caches it to Room, and updates in-memory state.
     * Returns true only when a newer lexicon was actually downloaded and applied.
     */
    private suspend fun syncLexiconFromCloud(): Boolean {
        val meta = cloudGateway.fetchLexiconMeta() ?: return false
        if (meta.chunkCount <= 0 || meta.version == lexiconVersion) return false
        val entries = cloudGateway.fetchLexiconEntries(meta.chunkCount)
        if (entries.isEmpty()) return false
        try {
            lexiconCache?.replace(meta.version, entries)
        } catch (_: Throwable) {
            // Cache write failure must not block serving the freshly downloaded lexicon in memory.
        }
        _dictionary.value = entries.associateBy { ForcedAlignmentEngine.normalizeForAlignment(it.wordNormalized) }
        lexiconVersion = meta.version
        return true
    }

    /**
     * Downloads public curriculum content (`courses`, `levels`, `tasks`, `lexicon`) from
     * Firestore using delta version checking (`project.md` §3: "Delta-uppdatering via
     * versionscheck; endast ändrade nivåer hämtas"). Safe no-op fallback if offline. The content
     * pack itself is synced separately (024); this only covers courses/levels/tasks/lexicon.
     */
    suspend fun syncCurriculumFromCloud(): Boolean {
        val lexiconUpdated = syncLexiconFromCloud()

        val remoteCourses = cloudGateway.fetchRemoteCourses()
        if (remoteCourses.isEmpty()) return lexiconUpdated

        val coursesToSync = SyncMergeEngine.selectCoursesNeedingDeltaSync(
            localCourses = _courses.value,
            remoteCourses = remoteCourses
        )
        if (coursesToSync.isNotEmpty()) {
            val mergedCoursesById = _courses.value.associateBy { it.id }.toMutableMap()
            val mergedLevelsById = _levels.value.associateBy { it.id }.toMutableMap()
            val syncedLevelIds = mutableSetOf<String>()

            for (course in coursesToSync) {
                mergedCoursesById[course.id] = course
                val remoteLevels = cloudGateway.fetchLevelsForCourse(course.id)
                for (lvl in remoteLevels) {
                    mergedLevelsById[lvl.id] = lvl
                    syncedLevelIds.add(lvl.id)
                }
            }

            // FirebaseSyncService.fetchTasksForCourse ignores its courseId argument and always
            // returns the full task set, so fetch it exactly once (instead of once per course)
            // and keep only the tasks belonging to the levels we're actually syncing.
            val remoteTasks = sanitizeRemoteFlagTasks(
                cloudGateway.fetchTasksForCourse(coursesToSync.first().id)
                    .filter { it.levelId in syncedLevelIds }
            )

            if (remoteTasks.isNotEmpty()) {
                _tasksById.update { current ->
                    val next = current.toMutableMap()
                    remoteTasks.forEach { task ->
                        // The app owns wardrobe item ids (doc/plans/002); any remote rewardItemId is ignored.
                        val rewardItemId = current[task.id]?.rewardItemId
                            ?: mergedLevelsById[task.levelId]?.order?.let { content.active.value.levelRewardItemId(it) }
                        next[task.id] = task.copy(rewardItemId = rewardItemId)
                    }
                    next
                }
            }

            _courses.value = mergedCoursesById.values.toList()
            _levels.value = mergedLevelsById.values.sortedBy { it.order }
        }

        return coursesToSync.isNotEmpty() || lexiconUpdated
    }

    /**
     * Excludes unsafe geography questions (e.g. bad Firestore data) from remote [HomeworkTask]s
     * before they're merged into [_tasksById] (plan 038 for flags, plan 079 for map questions).
     * Tasks without flag or map questions pass through unchanged. A [TaskType.GEOGRAPHY_FLAGS] or
     * [TaskType.GEOGRAPHY_MAP] task that ends up with zero valid questions is dropped entirely
     * (`mapNotNull` -> `null`) so the merge keeps whatever local task already exists (or nothing,
     * if there is none) instead of replacing it with an unusable one. Any other task just gets
     * its junk questions cleaned, never dropped. A map question is valid when its id is not blank,
     * its country is a known [Country][se.lixo.app.domain.content.GeographyCountries] and its
     * viewport is a known [MapViewport].
     */
    private fun sanitizeRemoteFlagTasks(tasks: List<HomeworkTask>): List<HomeworkTask> {
        val notes = mutableListOf<String>()
        val result = tasks.mapNotNull { task ->
            if (task.type != TaskType.GEOGRAPHY_FLAGS && task.type != TaskType.GEOGRAPHY_MAP &&
                task.flagQuestions.isEmpty() && task.mapQuestions.isEmpty()
            ) {
                return@mapNotNull task
            }
            val totalFlags = task.flagQuestions.size
            val validFlags = GeographyChoices.sanitize(task.flagQuestions)
            val totalMap = task.mapQuestions.size
            val validMap = GeographyMapChoices.sanitize(task.mapQuestions)
            val dropped = (totalFlags - validFlags.size) + (totalMap - validMap.size)
            val total = totalFlags + totalMap
            val unusable = (task.type == TaskType.GEOGRAPHY_FLAGS && validFlags.isEmpty()) ||
                (task.type == TaskType.GEOGRAPHY_MAP && validMap.isEmpty())
            if (unusable) {
                if (dropped > 0) notes.add("${task.id}: $dropped/$total dropped, kept local task")
                return@mapNotNull null
            }
            if (dropped > 0) notes.add("${task.id}: $dropped/$total dropped")
            task.copy(flagQuestions = validFlags, mapQuestions = validMap)
        }
        if (notes.isNotEmpty()) {
            println("LixoCurriculum: WARN invalid geography questions excluded from cloud sync: " + notes.joinToString("; "))
        }
        return result
    }

    companion object {
        const val DEBUG_SAGA_PROFILE_ID = "profile_child_1"

        fun splitSwedishSyllablesHeuristic(word: String): String {
            if (word.length <= 4) return word
            val vowels = setOf('a', 'e', 'i', 'o', 'u', 'y', 'å', 'ä', 'ö')
            val builder = StringBuilder()
            var countSinceBreak = 0
            for (i in word.indices) {
                val ch = word[i]
                builder.append(ch)
                countSinceBreak++
                if (ch.lowercaseChar() in vowels && i < word.length - 2 && countSinceBreak >= 2) {
                    val next1 = word[i + 1].lowercaseChar()
                    val next2 = word[i + 2].lowercaseChar()
                    if (next1 !in vowels && next2 in vowels) {
                        builder.append('-')
                        countSinceBreak = 0
                    } else if (i < word.length - 3 && next1 !in vowels && next2 !in vowels) {
                        builder.append(word[i + 1])
                        builder.append('-')
                        countSinceBreak = 0
                        // Skip the consonant we just appended in next iteration handled via index check
                    }
                }
            }
            // Clean up any double hyphens from heuristic
            return builder.toString().replace("--", "-").trim('-')
        }

        /**
         * Builds the 220 campaign levels + tasks. Swedish (40) and English (20) are interleaved
         * across orders 1..100 (order%5==0 -> English, else even -> math slot, else Swedish);
         * the 100 math levels are built separately from [MathCurriculum] and sit at the even,
         * non-multiple-of-10 orders within 1..100 (n1..n40) plus orders 101..160 (n41..n100). The
         * 30 geography flag levels are built from [GeographyCurriculum] and sit at orders 161..190;
         * the 30 geography map levels from [GeographyMapCurriculum] sit at orders 191..220.
         */
        fun buildSeedCampaignLevelsAndTasks(
            levelRewards: List<LevelReward>
        ): Pair<List<CampaignLevel>, Map<String, HomeworkTask>> {
            val levels = mutableListOf<CampaignLevel>()
            val tasks = mutableMapOf<String, HomeworkTask>()

            val biomes = MathCurriculum.BIOMES

            // Curated reward item id per campaign level order (doc/plans/002), from the content
            // pack's dropRules.levelRewards.
            val levelRewardByOrder = levelRewards.associate { it.level to it.itemId }

            // Ordered by difficulty: 40 unique stories, one per Swedish level (no repeats).
            // 1-14 = course_sv_1 (grade 1), 15-27 = course_sv_2 (grade 2), 28-40 = course_sv_3 (grade 3).
            val swedishStories = listOf(
                "Vid Djungelns Kant" to "Lixo är en nyfiken katt. Billy är hans glada hund. Framför dem står en grön djungel. Här är luften varm och blöt. Det regnar nästan varje dag. Nu går vännerna in bland träden!",
                "Jordens Gröna Lungor" to "Träden i djungeln är jättehöga. Deras gröna blad fångar solens ljus. Av ljus och vatten gör bladen nytt syre. Alla djur på jorden behöver syre för att andas. Billy drar ett djupt andetag. ”Vilken frisk luft!” säger Lixo.",
                "Taket av Löv" to "Lixo och Billy går längre in på stigen. Högst upp bildar grenarna ett tätt tak av löv. Nästan allt solljus stannar där uppe i toppen. Nere på marken är det svalt och skuggigt. Plötsligt slutar den smala stigen!",
                "Ut på Okänd Mark" to "Framför vännerna finns inga fotspår alls. Ingen människa har gått här förut! Djungeln ligger nära jordens mittlinje, ekvatorn. Därför blir det aldrig vinter eller snö här. Lixo viker undan ett stort ormbunksblad. Bakom bladet lyser något blått.",
                "Den Lysande Blomman" to "På en mossig stam växer en okänd blå blomma. Den lyser svagt i skuggan och doftar sött som honung. En stor nattfjäril landar mjukt på kronbladen. Fjärilen bär vidare blommans frömjöl till nästa växt. Billy tittar storögt utan att skälla.",
                "Bladet som Går" to "Billy nosar på ett grönt löv på en gren. Plötsligt reser sig lövet på sex smala ben och går iväg! ”Det är en vandrande insekt!” viskar Lixo glatt. Att likna ett blad kallas kamouflage. Då syns insekten inte för hungriga fåglar.",
                "Grodans Starka Färger" to "Vid en våt rot sitter en pytteliten gul och svart groda. Den gömmer sig inte alls. ”Nosar vi på den?” frågar Billy. ”Nej, stopp!” säger Lixo snabbt. I naturen betyder starka färger ofta varning. Grodans hud har gift som skyddar den.",
                "Jätteträdets Rötter" to "De vandrar ännu djupare in i den vilda regnskogen. Här står ett uråldrigt träd med rötter höga som väggar ovanpå marken. I djungeln ligger näringen ytligt i jorden. Därför breder jätteträden ut breda stödrötter för att inte välta i stormen. Mellan två rötter hörs brusande vatten.",
                "Vattnets Kretslopp" to "Varm ånga stiger från bladen upp mot himlen och bildar nya regnmoln. Det kallas vattnets kretslopp. En klar bäck porlar fram mellan rötterna. Jordens dragningskraft drar alltid vattnet nedåt mot lägre mark och ut mot havet. ”Vi följer bäcken!” föreslår Billy och viftar på svansen.",
                "Ravinens Eko" to "Bäcken leder dem in mot en djup ravin med branta klippor. Billy skäller glatt, och genast svarar klippan: ”Voff, voff!” Billy backar förvånat. Lixo skrattar mjukt och förklarar att ljud färdas som osynliga vågor i luften. När ljudvågorna studsar tillbaka mot berget hör vi ett eko.",
                "Snäckor i Berget" to "Lixo lyser med sin ficklampa mot den våta klippväggen i ravinen. Mitt i den hårda stenen sitter vita avtryck av urgamla snäckor! Det är fossil som är miljontals år gamla. ”Hur kom havssnäckor hit?” undrar Billy. ”Marken här var en gång havets botten”, viskar Lixo häpet.",
                "Bakom Vattenfallet" to "Längst in i ravinen kastar sig bäcken utför ett glittrande vattenfall. Lixo ser en mörk öppning bakom den fallande vattenridån. I tusentals år har vattnet nött bort den mjuka kalkstenen och skapat en hemlig grotta. Med blöta pälsar smyger Lixo och Billy modigt in bakom vattenfallet.",
                "Den Gömda Lagunen" to "Inne i grottan öppnar sig en enorm, turkosblå lagun som ingen annan har upptäckt. Billy smakar på en vattendroppe och grimaserar. ”Det smakar salt!” utbrister han. En bred undervattensport leder härifrån rakt ut till världshavet. Mitt i lagunen guppar en rund, knallgul ubåt av blank metall!",
                "Ubåten Startar" to "Lixo och Billy klättrar in genom luckan på den gamla forskningsubåten. På väggen hänger kartor över djuphavet, och batterierna laddas av vattenfallets ström! Lixo kikar i periskopet, där två speglar vinklar ljuset så man ser över ytan. De stänger luckan, startar propellern och dyker ut mot havet!",
                "Ut i den Blå Världen" to "Den gula ubåten gled ut ur grottunneln och in i ett solbelyst, kristallklart hav. Genom det runda fönstret såg vännerna stim av silverglänsande fiskar. Vid ratten satt en liten jordglob. Lixo läste högt att över sjuttio procent av jordens yta täcks av vatten. ”Från rymden ser jorden ut som en blå glaskula”, sa Lixo medan Billy viftade glatt på svansen.",
                "Korallrevets Städer" to "Strax under ytan bredde ett färgsprakande korallrev ut sig i rött, gult och lila. En havssköldpadda paddlade lugnt förbi fönstret, och små clownfiskar gömde sig bland mjuka anemoner. ”Vilka vackra stenblommor!” utbrast Billy förtjust. Lixo läste på ubåtens skärm att koraller varken är stenar eller växter. De består av tusentals små djur som bygger sina kalkskelett tillsammans som en storstad.",
                "In i Skymningszonen" to "Lixo styrde ubåten längre nedåt, förbi tvåhundra meters djup. Vattnet utanför fönstret skiftade från turkost till mörkblått, eftersom vattnet suger upp solens ljusstrålar. Här nere i skymningszonen kunde inga växter eller alger leva längre. Samtidigt knäppte det svagt i ubåtens tjocka stålväggar. Ju djupare de dök, desto mer vatten vilade ovanför dem och skapade ett väldigt tryck från alla håll.",
                "Sången i Djupet" to "Plötsligt fylldes kabinen av djupa, sjungande toner som fick nosen att kittla på Billy. Utanför gled en enorm kaskelot förbi i halvmörkret! I vatten färdas ljud mer än fyra gånger snabbare än i luften på land. Både valar och ubåtens ekolod skickar ut snabba ljudklick genom mörkret. När ljudet studsar mot klippor kan man höra var alla hinder finns.",
                "Levande Ljus i Mörkret" to "Vid tusen meters djup var havet kolsvart som natten. När Lixo släckte ubåtens strålkastare hände något alldeles magiskt utanför rutan. Runt omkring dem tändes svävande maneter och små lyktfiskar i grönt och blått! Många djur på stora djup tillverkar sitt eget kalla ljus genom bioluminiscens. Vissa lockar till sig mat med en lysande antenn, medan andra skrämmer bort rovfiskar.",
                "Skorstenar på Havets Botten" to "Äntligen nådde de havets botten, där svarta klippformationer reste sig som höga skorstenar. Ur dem bolmade mörka moln av glödhett vatten som värmts upp djupt inuti jorden! Trots det iskalla mörkret levde vita krabbor och långa rörmaskar runt de varma källorna. Plötsligt tystnade en av källorna helt. Ett dovt skalv skakade havsbottnen så att en vass sten träffade ubåten!",
                "Ubåten Läcker!" to "En smal spricka slog upp vid ubåtens golvlucka, och kallt havsvatten började spruta in! Varningslampan blinkade rött medan Billy försökte hålla tassen för läckan. ”Vi måste upp till ytan genast!” ropade Lixo och drog i nödspaken. Stark tryckluft pressade ut det tunga vattnet ur ubåtens ballasttankar. Då blev ubåten lättare än vattnet runt omkring och sköt uppåt som en kork.",
                "Strandade på den Mystiska Ön" to "Med ett väldigt plask bröt den läckande ubåten genom vågorna och gled upp på en strand av kolsvart sand! Vännerna rullade ut i solskenet, blöta men oskadda, och såg sig förundrat omkring. Mitt ur det öde havet reste sig en dimhöljd ö som inte fanns med på kartan. Lixo kände på den svarta sanden av stelnad basalt. Hela ön hade fötts ur en gammal vulkan på havets botten.",
                "Den Nyfikna Apan Koko" to "Lixo tog fram sin kompass för att se var de hade landat, men nålen snurrade bara runt som en visp! Normalt pekar en kompass alltid mot norr tack vare jordens osynliga magnetfält. Då prasslade det uppe i en kokospalm, och en pigg liten apa svingade sig ner i sin svans. ”Hej, jag heter Koko!” kvittrade hon glatt. ”Min kompass snurrar också, för något märkligt händer djupt nere i berget!”",
                "Solurets Långa Skugga" to "Koko vinkade ivrigt med dem uppför en stenig stig till tolv urgamla stenpelare i en cirkel. ”Titta på skuggan från mittstenen”, sa Koko allvarligt. ”Den brukade följa markeringarna exakt under dagen, men nu släpar skuggan efter!” Lixo flämtade när han förstod vad det betydde. Solen står stilla, och vi får dag och natt därför att jorden snurrar ett varv på tjugofyra timmar. Höll jordens rotation på att sakta ner?",
                "Gejsern som Tappade Kraften" to "Längre upp på sluttningen visade Koko en rund klippbassäng där varma gejsrar brukade spruta högt mot himlen. Gejsrar uppstår när vatten under marken hettas upp av jordens inre värme tills ångan trycker upp vattnet som en fontän. Men nu bubblade vattnet bara svagt och ljummet i bassängen. ”Först den kalla källan på havsbottnen, sedan kompassen och nu gejsern”, sa Billy fundersamt. ”Värmen inuti jorden håller på att försvinna!”",
                "Vulkanens Kalla Andetag" to "De tre vännerna klättrade hela vägen upp till kanten av öns mäktiga vulkan, högt ovanför molnen. En vulkan är en öppning i jordskorpan där smält sten brukar tränga upp. Under marken kallas den heta stenen magma, och ovanpå marken kallas den lava. Men ur den här kratern steg ingen rök alls, utan sval vind sögs nedåt i djupet. I kraterväggen pekade Koko mot en slät tunnel av stelnad lava.",
                "Hemligheten i Lavaröret" to "Med ficklamporna tända smög Lixo, Billy och Koko in i det breda lavaröret under kratern. Tunneln hade bildats för tusentals år sedan när ytan på en lavaström stelnade medan den flytande lavan inuti rann bort. Längst in glittrade en rund sal där en klotformad kristallkapsel vilade på magnetiska skenor. På en koppartavla stod det att kapseln byggts av forntida väktare för att färdas ända ner till jordens mitt!",
                "Genom den Tunna Jordskorpan" to "Så snart Koko drog i startspaken slöt sig kristallkapselns kupol ljudlöst, och de sjönk mjukt nedåt genom schaktet under vulkanen. På en lysande väggkarta syntes hela jordklotet i genomskärning, så att vännerna kunde följa sin färd genom jordens fyra lager. Först reste de genom jordskorpan, det hårda men tunna yttersta skalet där alla berg, skogar och världshav vilar. ”Jämfört med hela jorden är jordskorpan inte tjockare än skalet på ett äpple!” läste Lixo förbluffat.",
                "Jordens Vandrande Plattor" to "Nere vid slutet av jordskorpan darrade kristallkapseln till när skenorna passerade en väldig spricka mellan två enorma bergsblock. Väggkartan visade att jordskorpan inte är ett enda helt skal, utan ligger sprucken som ett stort pussel av tektoniska plattor. Plattorna glider sakta runt ovanpå jordens heta inre i samma lugna takt som våra fingernaglar växer. När två plattor krockar eller skaver mot varandra darrar marken i jordbävningar, och höga bergskedjor veckas sakta uppåt.",
                "Mantelns Glödande Hav" to "Plötsligt fylldes kupolen av ett varmt, orangefärgat sken när kristallkapseln lämnade jordskorpan och dök in i manteln, jordens allra tjockaste lager. Här nere var det över tusen grader varmt, men tack vare kapselns diamantsköld höll sig kabinen behagligt sval. Utanför fönstret rörde sig den heta stenen långsamt som seg kola i väldiga strömmar som bar värme underifrån. Billy tryckte nosen mot glaset och märkte genast att strömmarna rörde sig oroväckande trögt.",
                "Diamanternas Kammare" to "Halvvägs genom den nästan tretusen kilometer djupa manteln passerade kristallkapseln en gnistrande bergvägg full av klara stenar som bröt ljuset i regnbågens färger. Koko hoppade jämfota av förtjusning när skärmen visade att kristallerna var äkta diamanter som bildats under miljontals år. Så djupt under marken blir både trycket och hettan ofattbart starka. Då pressas vanligt kol, samma ämne som sitter i en vanlig blyertspenna, samman tills det förvandlas till jordens hårdaste ädelsten.",
                "Det Flytande Järnhavet" to "Efter en hisnande färd nådde vännerna gränsen till jordens yttre kärna, där stenen tog slut och ett gigantiskt hav av flytande järn och nickel tog vid. När detta glödande metallhav virvlar runt fungerar det som en enorm generator som skapar jordens osynliga magnetfält. Utan den magnetiska skölden skulle farlig strålning från solen slita bort atmosfären och luften vi andas! Men nu låg stora delar av järnhavet nästan stilla under mörka, kallnande skuggor.",
                "Jordens Slocknande Hjärta" to "Skenorna ledde fram till en uråldrig brygga precis framför jordens innersta mitt, där den inre kärnan svävade som ett väldigt klot av fast järn. Trots att hettan där inne normalt överstiger femtusen grader, lika varmt som på solens yta, pressar tyngden från hela planeten ihop järnet så att det inte kan smälta. Nu flämtade kärnan svagt som en falnande lägereld, och vännerna insåg att om den slocknade helt skulle jorden sluta rotera!",
                "Om Jorden Stannar" to "Framme vid bryggans kontrollbord läste Lixo högt ur väktarnas loggbok medan Billy och Koko lyssnade med spetsade öron och bultande hjärtan. Om kärnan slocknade och jorden slutade snurra skulle den ena halvan av klotet bada i evig, brännande dag medan den andra halvan frös till is i evig natt. Samtidigt visade kartskärmen orsaken till krisen: tre enorma proppar av avsvalnad slaggsten hade täppt igen strömportarna runt kärnan och kvävt dess livsviktiga glöd.",
                "Tre Vänner, Tre Kunskaper" to "Ingen ensam äventyrare kunde öppna alla tre strömportarna samtidigt, men tillsammans hade vännerna precis de kunskaper från resan som krävdes! Första porten styrdes av tryck och hävstänger som de hade använt i ubåten, och andra porten krävde rätt ljudton för att skaka loss stenen med resonans, precis som ekot i ravinen. Tredje porten låstes upp med magneter där nordpol och sydpol dras mot varandra. ”Billy tar spaken, Koko sköter magnetringarna och jag styr ekotonen!” ropade Lixo.",
                "Kampen vid Strömportarna" to "Medan kärnans sista glöd krympte till en svag röd strimma pressade sig Billy med alla krafter mot den tunga hävstången tills första porten gled upp med ett dån. Högt uppe i ställningen svingade sig Koko blixtsnabbt i svansen mellan kopparringarna och vände magnetblocken så att nordpol mötte sydpol och drog undan nästa hinder. Samtidigt sjöng Lixo in en klar, stadig ton i ljudtratten tills den tredje stenproppen vibrerade i takt och sprack!",
                "Gnistan som Väckte Planeten" to "Genom de tre öppna portarna strömmade det flytande järnet åter fram mot jordens mitt, men kärnan behövde en sista kraftfull gnista för att tändas på nytt. Mitt på kontrollbordet lyste en inskription som bara öppnade gnistkammaren när orden lästes högt och tydligt: ”Skog, hav och glödande kärna hör samman.” Lixo läste meningen med klar röst medan Koko och Billy tryckte ner startknappen tillsammans, och en bländande blixt av ren energi fick kärnan att flamma upp som en sol!",
                "Färden Upp genom Vulkanen" to "Ett mäktigt, tryggt mullrande spred sig genom hela planeten när det flytande järnhavet åter började virvla och jordens rotation fick tillbaka sin jämna takt! Eftersom varm luft och varmt vatten utvidgar sig och stiger uppåt genom konvektion fylldes sidokanalen genast av en väldig uppström. Vännerna rusade in i kristallkapseln i sista stund, och på en mjuk kudde av ånga sköts de upp genom manteln och jordskorpan tills kapseln bröt havsytan i glittrande solsken vid vulkanön!",
                "Norrsken över det Stora Havet" to "Inne på vulkanöns strand snurrade inte Lixos kompass längre, utan pekade stadigt mot norr igen, och skuggan vid stenpelarna vandrade åter i rätt takt. Med seg kåda från träden och tät vulkanlera hjälpte Koko till att laga sprickan i den gula ubåten, innan hon glatt packade en korg bananer för att följa med sina nya vänner hem. När de styrde ut över kvällshavet dansade ett grönt sken på stjärnhimlen, ett vackert bevis på att jordens magnetfält var räddat.",
                "Jordens Tre Väktare" to "Genom den gömda lagunen och ut bakom vattenfallet återvände Lixo, Billy och Koko till djungelns bryn lagom till en gyllene soluppgång. Uppe i sin trädkoja bredde vännerna ut en stor handritad karta över hela äventyret, från regnskogens syrerika lövtak och djuphavets lysande djur till vulkanöns lavarör och jordens glödheta kärna. De hade förstått hur allt på vår planet hänger ihop i ett enda levande kretslopp, och medan jorden snurrade vidare mot en ny klar dag planerade de redan nästa resa."
            )

            // Swedish (40 levels) and English (20 levels) occupy orders 1..100, interleaved with
            // math slots: order%5==0 -> ENGLISH, else even -> MATH (handled separately below),
            // else SWEDISH. Math itself is independent of this loop; see MathCurriculum for its
            // own orders (2,4,6,...,98 for n1..n40, and 101..160 for n41..n100).
            var swedishIdx = 0
            for (order in 1..100) {
                val subject = when {
                    order % 5 == 0 -> Subject.ENGLISH
                    order % 2 == 0 -> continue
                    else -> Subject.SWEDISH
                }
                val biome = biomes[(order - 1) / 20]
                val difficulty = (((order - 1) / 17) + 1).coerceIn(1, 6)

                val courseId = when (subject) {
                    Subject.SWEDISH -> when {
                        order <= 33 -> "course_sv_1"
                        order <= 67 -> "course_sv_2"
                        else -> "course_sv_3"
                    }
                    else -> "course_en_1"
                }
                val levelId = "level_$order"
                val taskId = "task_$order"
                val rewardItemId = levelRewardByOrder[order]
                val refWpm = BalanceConfig.referenceWpmForDifficulty(difficulty)

                val currentStory = if (subject == Subject.SWEDISH) {
                    swedishStories[swedishIdx % swedishStories.size].also { swedishIdx++ }
                } else null

                val englishSpec = if (subject == Subject.ENGLISH) {
                    se.lixo.app.domain.content.EnglishCurriculum.specForOrder(order)
                } else null

                val titleSv = when (subject) {
                    Subject.SWEDISH -> "Bana $order: ${currentStory?.first ?: "Sagan i $biome"}"
                    else -> "Bana $order: ${englishSpec?.titleSv ?: "Glosäventyr i $biome"}"
                }

                levels.add(
                    CampaignLevel(
                        id = levelId,
                        courseId = courseId,
                        order = order,
                        title = titleSv,
                        biomeNameSv = englishSpec?.biomeSv ?: biome,
                        subject = subject,
                        difficulty = englishSpec?.difficulty ?: difficulty,
                        timeRequirementSeconds = englishSpec?.timeRequirementSeconds ?: (45 + (difficulty * 10)),
                        referenceWpm = refWpm,
                        taskId = taskId
                    )
                )

                val task = when (subject) {
                    Subject.SWEDISH -> {
                        HomeworkTask(
                            id = taskId,
                            levelId = levelId,
                            type = TaskType.READING,
                            subject = Subject.SWEDISH,
                            textContent = currentStory?.second,
                            rewardItemId = rewardItemId
                        )
                    }
                    else -> se.lixo.app.domain.content.EnglishCurriculum.buildTask(
                        order = order,
                        levelId = levelId,
                        taskId = taskId,
                        rewardItemId = rewardItemId
                    )
                }
                tasks[taskId] = task
            }

            for (n in 1..MathCurriculum.MATH_LEVEL_COUNT) {
                val spec = MathCurriculum.mathLevelSpec(n)
                val order = spec.order
                val levelId = "level_$order"
                val taskId = "task_$order"
                val rewardItemId = levelRewardByOrder[order]

                levels.add(
                    CampaignLevel(
                        id = levelId,
                        courseId = spec.courseId,
                        order = order,
                        title = spec.title,
                        biomeNameSv = spec.biome,
                        subject = Subject.MATH,
                        difficulty = spec.difficulty,
                        timeRequirementSeconds = spec.timeRequirementSeconds,
                        referenceWpm = spec.referenceWpm,
                        taskId = taskId
                    )
                )

                tasks[taskId] = HomeworkTask(
                    id = taskId,
                    levelId = levelId,
                    type = TaskType.MATH,
                    subject = Subject.MATH,
                    mathProblems = MathCurriculum.buildMathProblems(n, order),
                    rewardItemId = rewardItemId
                )
            }

            for ((level, task) in GeographyCurriculum.buildLevelsAndTasks(levelRewardByOrder)) {
                levels.add(level)
                tasks[task.id] = task
            }

            for ((level, task) in GeographyMapCurriculum.buildLevelsAndTasks()) {
                levels.add(level)
                tasks[task.id] = task
            }

            return levels.sortedBy { it.order } to tasks
        }

        /** Titles for the 10 COLLECT_STARS tiers, keyed by target star count (doc/plans/014). */
        private val STAR_ACHIEVEMENT_TITLES_SV: Map<Int, String> = mapOf(
            5 to "Stjärnglimt",
            10 to "Stjärngnista",
            20 to "Stjärnfrö",
            45 to "Stjärnplockare",
            75 to "Stjärnsamlare",
            120 to "Stjärnjägare",
            175 to "Stjärnväktare",
            250 to "Stjärnkapten",
            350 to "Stjärnmästare",
            480 to "Stjärnlegend (alla stjärnor)"
        )

        /** The 4 handmade legacy tiers keep their original hand-written title/description. */
        private val HANDMADE_ACHIEVEMENTS: Map<String, Pair<String, String>> = mapOf(
            "ach_speed_reader_5" to (
                "Blixtläsaren" to
                    "Klara 5 sagor i AI-läge med full 3-stjärnig referenshastighet."
                ),
            "ach_pronunciation_master_10" to (
                "Kristallklart Uttal" to
                    "Läs 10 sagor högt med AI-läsassistenten utan att hoppa över något ord."
                ),
            "ach_math_clock_money" to (
                "Tid- & Pengamästaren" to
                    "Lös 15 uppgifter med Klockan och Pengar på första försöket."
                ),
            "ach_weekly_streak_7" to (
                "Veckans Hjälte (7-dagars Streak)" to
                    "Klara både läsning och matte 7 kalenderdagar i rad för ett legendariskt helset!"
                )
        )

        /** Every achievement id the app build knows about (doc/plans/014), from [ACHIEVEMENT_LADDERS]. */
        fun seedAchievementIds(): Set<String> =
            ACHIEVEMENT_LADDERS.flatMap { (action, tiers) -> tiers.map { achievementId(action, it) } }.toSet()

        /** Achievement ids that require a fixed item entry in `dropRules.achievementRewards`. */
        fun fixedRewardAchievementIds(): Set<String> =
            ACHIEVEMENT_LADDERS
                .filterKeys { !it.rollsRewardByRarity }
                .flatMap { (action, tiers) -> tiers.map { achievementId(action, it) } }
                .toSet()

        /**
         * Seed the plan-014 ladders (48 tiered achievements, see AchievementLadders.kt). All start
         * at 0 progress / locked: progress and unlocks are tracked per-profile
         * ([ChildProfile.achievementProgress] / [ChildProfile.unlockedAchievementIds]), not in this
         * static list. The 4 handmade legacy tiers ([HANDMADE_ACHIEVEMENTS]) keep their original
         * title/description; every other tier gets its copy from [AchievementStrings]. Reward item
         * ids come from the content pack's `dropRules.achievementRewards`.
         */
        fun buildSeedAchievements(achievementRewards: Map<String, String>): List<Achievement> =
            ACHIEVEMENT_LADDERS.flatMap { (action, tiers) ->
                tiers.mapIndexed { i, tier ->
                    val id = achievementId(action, tier)
                    val tierIndex = i + 1
                    val handmade = HANDMADE_ACHIEVEMENTS[id]
                    val titleSv = when {
                        handmade != null -> handmade.first
                        action == AchievementAction.COLLECT_STARS -> STAR_ACHIEVEMENT_TITLES_SV.getValue(tier.target)
                        else -> AchievementStrings.challengeTitleSv(action, tierIndex)
                    }
                    val descriptionSv = when {
                        handmade != null -> handmade.second
                        action == AchievementAction.COLLECT_STARS -> "Samla ${tier.target} stjärnor i kampanjen."
                        else -> AchievementStrings.challengeShortSv(action, tier.target)
                    }
                    Achievement(
                        id = id,
                        titleSv = titleSv,
                        descriptionSv = descriptionSv,
                        rarity = tier.rarity,
                        requiresAiMode = action.requiresAiMode,
                        targetCount = tier.target,
                        currentCount = 0,
                        isUnlocked = false,
                        rewardItemId = achievementRewards[id].orEmpty(),
                        action = action,
                        tier = tierIndex,
                        shortSv = AchievementStrings.challengeShortSv(action, tier.target),
                        spokenSv = AchievementStrings.challengeSpokenSv(action, tier.target, tier.rarity)
                    )
                }
            }
    }
}
