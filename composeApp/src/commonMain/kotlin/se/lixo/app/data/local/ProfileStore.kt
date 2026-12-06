package se.lixo.app.data.local

import kotlin.time.Clock
import se.lixo.app.domain.content.AvatarAppearance
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.FriendProfile
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathErrorLog
import se.lixo.app.domain.model.StruggledWordLog
import se.lixo.app.domain.social.Nickname
import se.lixo.app.platform.createPlatformLixoDatabase

/**
 * Local on-device persistence of child profiles, the active profile id, the universal
 * unlocked-item pool, per-level progress, friends and the cloud identity uid. Backed by Room when
 * a platform database is available ([RoomProfileStore]), and absent (`null`) otherwise, in which
 * case [se.lixo.app.data.repository.LixoRepository] stays purely in-memory (same pattern as
 * [LexiconCache] / [createPlatformLexiconCache]).
 */
/** Plain (non-Room) mirror of [FriendRemovalTombstoneEntity] (doc/plans/030 review M2). */
data class FriendRemovalTombstone(
    val profileId: String,
    val friendUid: String,
    val myCardId: String,
    val friendCardId: String,
    val createdAtEpochMillis: Long
)

/** Plain mirror of [UnlockedInventoryEntity], used by profile export/import (doc/plans/045). */
data class UnlockedItemRecord(val itemId: String, val unlockedAtEpochMillis: Long, val source: String)

interface ProfileStore {
    suspend fun loadProfiles(): List<ChildProfile>
    suspend fun loadActiveProfileId(): String?
    suspend fun loadUnlockedItemIds(): Set<String>
    suspend fun loadLevelProgress(): List<LevelProgress>
    suspend fun saveProfile(profile: ChildProfile)
    suspend fun saveActiveProfileId(profileId: String)

    /**
     * doc/plans/086: deletes [profileId]'s profile row and every row it owns (progress, daily
     * activity, struggled words, math errors, friends, tombstones), clears the stored active id if
     * it pointed at it, and, when [clearUnlockedItems], also the universal unlocked pool.
     */
    suspend fun deleteProfileData(profileId: String, clearUnlockedItems: Boolean)

    suspend fun saveUnlockedItem(itemId: String, source: String)
    suspend fun saveLevelProgress(progress: LevelProgress)

    /** Every row in the universal unlocked-item pool, with timestamp/source (doc/plans/045). */
    suspend fun loadUnlockedItems(): List<UnlockedItemRecord>

    /** Insert-ignore: never overwrites an existing row's timestamp/source (doc/plans/045). */
    suspend fun saveUnlockedItems(items: List<UnlockedItemRecord>)

    /** Atomically deletes [profileId]'s level_progress rows, then inserts [progress] (doc/plans/045). */
    suspend fun replaceLevelProgress(profileId: String, progress: List<LevelProgress>)

    /** Local daily activity & pedagogical logs (doc/plans/072). */
    suspend fun loadDailyActivity(): List<DailyActivityRecord>
    suspend fun saveDailyActivity(record: DailyActivityRecord)
    suspend fun replaceDailyActivity(profileId: String, rows: List<DailyActivityRecord>)

    suspend fun loadStruggledWords(): List<StruggledWordLog>
    suspend fun saveStruggledWord(log: StruggledWordLog)
    suspend fun replaceStruggledWords(profileId: String, rows: List<StruggledWordLog>)

    suspend fun loadMathErrors(): List<MathErrorLog>
    suspend fun saveMathError(log: MathErrorLog)
    suspend fun replaceMathErrors(profileId: String, rows: List<MathErrorLog>)

    /** doc/plans/030 §5: every friend, for every profile, keyed by owning profile id. */
    suspend fun loadFriends(): Map<String, List<FriendProfile>>
    suspend fun saveFriend(profileId: String, friend: FriendProfile)
    suspend fun deleteFriend(profileId: String, friendUid: String)
    suspend fun replaceFriends(profileId: String, friends: List<FriendProfile>)

    /** Updates the card-derived fields only; never touches the device-only [FriendProfile.label]. */
    suspend fun updateFriendCard(profileId: String, friendUid: String, nick: Nickname, appearance: AvatarAppearance)
    suspend fun setFriendLabel(profileId: String, friendUid: String, label: String?)
    suspend fun markFriendRevealed(profileId: String, friendUid: String, revealedAtEpochMillis: Long)

    /** doc/plans/030 review M2: pending cloud-side friend removals, retried by `refreshFriends`. */
    suspend fun loadFriendRemovalTombstones(): List<FriendRemovalTombstone>
    suspend fun saveFriendRemovalTombstone(tombstone: FriendRemovalTombstone)
    suspend fun deleteFriendRemovalTombstone(profileId: String, friendUid: String)
    suspend fun replaceFriendRemovalTombstones(profileId: String, tombstones: List<FriendRemovalTombstone>)

    /** doc/plans/030 §1: the current Firebase Auth uid, cached so it survives an offline restart. */
    suspend fun loadCloudUid(): String?
    suspend fun saveCloudUid(uid: String)
}

class RoomProfileStore(private val dao: LixoDao) : ProfileStore {
    override suspend fun loadProfiles(): List<ChildProfile> = dao.getAllProfiles().map { it.toDomain() }

    override suspend fun loadActiveProfileId(): String? = dao.getAppSettings()?.activeProfileId

    override suspend fun loadUnlockedItemIds(): Set<String> = dao.getUnlockedItemIds().toSet()

    override suspend fun loadLevelProgress(): List<LevelProgress> = dao.getAllLevelProgress().map { it.toDomain() }

    override suspend fun saveProfile(profile: ChildProfile) {
        dao.upsertProfile(profile.toEntity())
    }

    override suspend fun saveActiveProfileId(profileId: String) {
        val now = Clock.System.now().toEpochMilliseconds()
        val existing = dao.getAppSettings()
        dao.upsertAppSettings(
            existing?.copy(activeProfileId = profileId, updatedAtEpochMillis = now)
                ?: AppSettingsEntity(activeProfileId = profileId, updatedAtEpochMillis = now)
        )
    }

    override suspend fun deleteProfileData(profileId: String, clearUnlockedItems: Boolean) {
        dao.deleteAllDataForProfile(profileId, clearUnlockedItems)
    }

    override suspend fun saveUnlockedItem(itemId: String, source: String) {
        val now = Clock.System.now().toEpochMilliseconds()
        dao.insertUnlockedItem(UnlockedInventoryEntity(itemId = itemId, unlockedAtEpochMillis = now, unlockedBySource = source))
    }

    override suspend fun saveLevelProgress(progress: LevelProgress) {
        dao.upsertLevelProgress(progress.toEntity())
    }

    override suspend fun loadUnlockedItems(): List<UnlockedItemRecord> =
        dao.getUnlockedInventory().map { UnlockedItemRecord(it.itemId, it.unlockedAtEpochMillis, it.unlockedBySource) }

    override suspend fun saveUnlockedItems(items: List<UnlockedItemRecord>) {
        dao.insertUnlockedItems(items.map { UnlockedInventoryEntity(it.itemId, it.unlockedAtEpochMillis, it.source) })
    }

    override suspend fun replaceLevelProgress(profileId: String, progress: List<LevelProgress>) {
        dao.replaceLevelProgress(profileId, progress.map { it.toEntity() })
    }

    override suspend fun loadDailyActivity(): List<DailyActivityRecord> =
        dao.getAllDailyActivity().map { it.toDomain() }

    override suspend fun saveDailyActivity(record: DailyActivityRecord) {
        dao.upsertDailyActivity(record.toEntity())
    }

    override suspend fun replaceDailyActivity(profileId: String, rows: List<DailyActivityRecord>) {
        dao.replaceDailyActivity(profileId, rows.map { it.toEntity() })
    }

    override suspend fun loadStruggledWords(): List<StruggledWordLog> =
        dao.getAllStruggledWords().map { it.toDomain() }

    override suspend fun saveStruggledWord(log: StruggledWordLog) {
        dao.upsertStruggledWord(log.toEntity())
    }

    override suspend fun replaceStruggledWords(profileId: String, rows: List<StruggledWordLog>) {
        dao.replaceStruggledWords(profileId, rows.map { it.toEntity() })
    }

    override suspend fun loadMathErrors(): List<MathErrorLog> =
        dao.getAllMathErrors().map { it.toDomain() }

    override suspend fun saveMathError(log: MathErrorLog) {
        dao.insertMathError(log.toEntity())
    }

    override suspend fun replaceMathErrors(profileId: String, rows: List<MathErrorLog>) {
        dao.replaceMathErrors(profileId, rows.map { it.toEntity() })
    }

    override suspend fun loadFriends(): Map<String, List<FriendProfile>> =
        dao.getAllFriends().groupBy({ it.profileId }, { it.toDomain() })

    override suspend fun saveFriend(profileId: String, friend: FriendProfile) {
        dao.insertFriend(friend.toEntity(profileId))
    }

    override suspend fun deleteFriend(profileId: String, friendUid: String) {
        dao.deleteFriend(profileId, friendUid)
    }

    override suspend fun replaceFriends(profileId: String, friends: List<FriendProfile>) {
        dao.replaceFriends(profileId, friends.map { it.toEntity(profileId) })
    }

    override suspend fun updateFriendCard(profileId: String, friendUid: String, nick: Nickname, appearance: AvatarAppearance) {
        dao.updateFriendCard(
            profileId = profileId,
            friendUid = friendUid,
            nickJson = profileJson.encodeToString(nick),
            appearanceJson = profileJson.encodeToString(appearance)
        )
    }

    override suspend fun setFriendLabel(profileId: String, friendUid: String, label: String?) {
        dao.setLabel(profileId, friendUid, label)
    }

    override suspend fun markFriendRevealed(profileId: String, friendUid: String, revealedAtEpochMillis: Long) {
        dao.markRevealed(profileId, friendUid, revealedAtEpochMillis)
    }

    override suspend fun loadFriendRemovalTombstones(): List<FriendRemovalTombstone> =
        dao.getAllFriendRemovalTombstones().map {
            FriendRemovalTombstone(it.profileId, it.friendUid, it.myCardId, it.friendCardId, it.createdAtEpochMillis)
        }

    override suspend fun saveFriendRemovalTombstone(tombstone: FriendRemovalTombstone) {
        dao.insertFriendRemovalTombstone(
            FriendRemovalTombstoneEntity(
                profileId = tombstone.profileId,
                friendUid = tombstone.friendUid,
                myCardId = tombstone.myCardId,
                friendCardId = tombstone.friendCardId,
                createdAtEpochMillis = tombstone.createdAtEpochMillis
            )
        )
    }

    override suspend fun deleteFriendRemovalTombstone(profileId: String, friendUid: String) {
        dao.deleteFriendRemovalTombstone(profileId, friendUid)
    }

    override suspend fun replaceFriendRemovalTombstones(profileId: String, tombstones: List<FriendRemovalTombstone>) {
        dao.replaceFriendRemovalTombstones(
            profileId,
            tombstones.map {
                FriendRemovalTombstoneEntity(
                    profileId = profileId,
                    friendUid = it.friendUid,
                    myCardId = it.myCardId,
                    friendCardId = it.friendCardId,
                    createdAtEpochMillis = it.createdAtEpochMillis
                )
            }
        )
    }

    override suspend fun loadCloudUid(): String? = dao.getAppSettings()?.cloudUid

    override suspend fun saveCloudUid(uid: String) {
        val now = Clock.System.now().toEpochMilliseconds()
        val existing = dao.getAppSettings()
        dao.upsertAppSettings(
            existing?.copy(cloudUid = uid, updatedAtEpochMillis = now)
                ?: AppSettingsEntity(activeProfileId = null, cloudUid = uid, updatedAtEpochMillis = now)
        )
    }
}

fun createPlatformProfileStore(): ProfileStore? =
    createPlatformLixoDatabase()?.let { RoomProfileStore(it.lixoDao()) }
