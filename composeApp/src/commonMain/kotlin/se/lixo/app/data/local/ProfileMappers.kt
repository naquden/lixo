package se.lixo.app.data.local

import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import se.lixo.app.domain.content.AvatarAppearance
import se.lixo.app.domain.content.DEFAULT_AVATAR_ID
import se.lixo.app.domain.model.ChildProfile
import se.lixo.app.domain.model.DailyActivityRecord
import se.lixo.app.domain.model.EquipmentSlot
import se.lixo.app.domain.model.FriendProfile
import se.lixo.app.domain.model.LevelProgress
import se.lixo.app.domain.model.MathErrorLog
import se.lixo.app.domain.model.MathProblemType
import se.lixo.app.domain.model.StruggledWordLog
import se.lixo.app.domain.model.Subject
import se.lixo.app.domain.model.inferPracticeSubject
import se.lixo.app.domain.social.Nickname

internal const val LEGACY_DEFAULT_PRIMARY_TINT_HEX = 0xFFF5A623L

@Serializable
internal data class LegacyAvatarAppearance(
    val avatarType: String = "CAT",
    val primaryTintHex: Long? = null,
    val eyeExpressionIndex: Int = 0,
    val smileExpressionIndex: Int = 0,
    val equippedItems: Map<EquipmentSlot, String> = emptyMap()
)

private val LEGACY_APPEARANCE_KEYS = listOf(
    "\"avatarType\"",
    "\"equippedItems\"",
    "\"eyeExpressionIndex\"",
    "\"smileExpressionIndex\"",
    "\"primaryTintHex\""
)

internal fun mapLegacyAvatarToken(token: String): String {
    val trimmed = token.trim()
    return when (trimmed.uppercase()) {
        "CAT" -> "avatar_cat"
        "DOG" -> "avatar_dog"
        "KNIGHT" -> "avatar_knight"
        "PRINCESS" -> "avatar_princess"
        "WIZARD" -> "avatar_wizard"
        "WITCH" -> "avatar_witch"
        else -> trimmed
    }
}

internal fun decodeUnlockedAvatarIds(csv: String): Set<String> =
    csv.split(",")
        .map { mapLegacyAvatarToken(it) }
        .filter { it.isNotBlank() }
        .toSet()

internal fun normalizeUnlockedAvatarIdsCsv(csv: String): String =
    decodeUnlockedAvatarIds(csv).joinToString(",")

internal fun decodeAppearanceJson(json: String): AvatarAppearance {
    val isLegacy = "\"avatarId\"" !in json && LEGACY_APPEARANCE_KEYS.any { it in json }
    if (!isLegacy) {
        return profileJson.decodeFromString<AvatarAppearance>(json)
    }
    val legacy = profileJson.decodeFromString<LegacyAvatarAppearance>(json)
    val mappedAvatarId = mapLegacyAvatarToken(legacy.avatarType).ifBlank { DEFAULT_AVATAR_ID }
    return AvatarAppearance(
        avatarId = mappedAvatarId,
        tintHex = legacy.primaryTintHex?.takeIf { it != LEGACY_DEFAULT_PRIMARY_TINT_HEX },
        eyeIndex = legacy.eyeExpressionIndex,
        smileIndex = legacy.smileExpressionIndex,
        equipped = legacy.equippedItems
    )
}

/**
 * Encodes defaults so a later change to [AvatarAppearance]'s defaults (e.g. `primaryTintHex`)
 * never silently re-skins a persisted avatar, and ignores unknown keys so an older row from a
 * previous app version never fails to decode.
 */
internal val profileJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/**
 * Runs [block], falling back to [default] and logging the Throwable if it fails, so a corrupt
 * JSON/CSV field on [field] in profile [id] never blocks the rest of the profile from decoding.
 */
private inline fun <T> ProfileEntity.decodeOr(field: String, default: T, block: () -> T): T =
    runCatching(block).onFailure { println("LixoProfiles: WARN profile $id $field decode failed: $it") }.getOrDefault(default)

internal fun ChildProfile.toEntity(): ProfileEntity = ProfileEntity(
    id = id,
    displayName = displayName,
    nicknameJson = nickname?.let { profileJson.encodeToString(it) },
    friendCardId = friendCardId,
    ageYears = ageYears,
    tutorialCompleted = tutorialCompleted,
    tutorialSkippableByParent = tutorialSkippableByParent,
    appearanceJson = profileJson.encodeToString(appearance),
    unlockedAvatarIdsCsv = unlockedAvatarIds.joinToString(","),
    currentLevelOrder = currentLevelOrder,
    totalStars = totalStars,
    currentStreakDays = currentStreakDays,
    bestStreakDays = bestStreakDays,
    lastStreakDateIso = lastStreakDateIso,
    dailyReadingGoalMinutes = dailyReadingGoalMinutes,
    dailyMathGoalProblems = dailyMathGoalProblems,
    createdAtEpochMillis = createdAtEpochMillis,
    updatedAtEpochMillis = updatedAtEpochMillis,
    chestProgressHalfPoints = chestProgressHalfPoints,
    achievementProgressJson = profileJson.encodeToString(achievementProgress),
    achievementCountedLevelIdsJson = profileJson.encodeToString(achievementCountedLevelIds),
    unlockedAchievementIdsJson = profileJson.encodeToString(unlockedAchievementIds),
    pendingAchievementRewardIdsJson = profileJson.encodeToString(pendingAchievementRewardIds),
    chestsSinceRarePlus = chestsSinceRarePlus,
    chestsSinceEpicPlus = chestsSinceEpicPlus,
    chestsSinceLegendary = chestsSinceLegendary
)

internal fun ProfileEntity.toDomain(): ChildProfile = ChildProfile(
    id = id,
    displayName = displayName,
    nickname = nicknameJson?.let { json ->
        decodeOr("nickname", null as Nickname?) { profileJson.decodeFromString<Nickname>(json) }
    },
    friendCardId = friendCardId,
    ageYears = ageYears,
    tutorialCompleted = tutorialCompleted,
    tutorialSkippableByParent = tutorialSkippableByParent,
    appearance = decodeOr("appearance", AvatarAppearance()) {
        decodeAppearanceJson(appearanceJson)
    },
    unlockedAvatarIds = decodeOr("unlockedAvatarIds", emptySet()) {
        decodeUnlockedAvatarIds(unlockedAvatarIdsCsv)
    },
    currentLevelOrder = currentLevelOrder,
    totalStars = totalStars,
    currentStreakDays = currentStreakDays,
    bestStreakDays = bestStreakDays,
    lastStreakDateIso = lastStreakDateIso,
    dailyReadingGoalMinutes = dailyReadingGoalMinutes,
    dailyMathGoalProblems = dailyMathGoalProblems,
    createdAtEpochMillis = createdAtEpochMillis,
    updatedAtEpochMillis = updatedAtEpochMillis,
    chestProgressHalfPoints = chestProgressHalfPoints,
    achievementProgress = decodeOr("achievementProgress", emptyMap()) {
        profileJson.decodeFromString<Map<String, Int>>(achievementProgressJson)
    },
    achievementCountedLevelIds = decodeOr("achievementCountedLevelIds", emptyMap()) {
        profileJson.decodeFromString<Map<String, Set<String>>>(achievementCountedLevelIdsJson)
    },
    unlockedAchievementIds = decodeOr("unlockedAchievementIds", emptySet()) {
        profileJson.decodeFromString<Set<String>>(unlockedAchievementIdsJson)
    },
    pendingAchievementRewardIds = decodeOr("pendingAchievementRewardIds", emptySet()) {
        profileJson.decodeFromString<Set<String>>(pendingAchievementRewardIdsJson)
    },
    chestsSinceRarePlus = chestsSinceRarePlus,
    chestsSinceEpicPlus = chestsSinceEpicPlus,
    chestsSinceLegendary = chestsSinceLegendary
)

internal fun LevelProgress.toEntity(): LevelProgressEntity = LevelProgressEntity(
    profileId = profileId,
    levelId = levelId,
    levelOrder = levelOrder,
    starsEarned = starsEarned,
    completedInAiMode = completedInAiMode,
    bestTimeSeconds = bestTimeSeconds,
    bestWpm = bestWpm,
    completedTimedChallenge = completedTimedChallenge,
    timesCompleted = timesCompleted,
    updatedAtEpochMillis = updatedAtEpochMillis
)

internal fun LevelProgressEntity.toDomain(): LevelProgress = LevelProgress(
    profileId = profileId,
    levelId = levelId,
    levelOrder = levelOrder,
    starsEarned = starsEarned,
    completedInAiMode = completedInAiMode,
    bestTimeSeconds = bestTimeSeconds,
    bestWpm = bestWpm,
    completedTimedChallenge = completedTimedChallenge,
    timesCompleted = timesCompleted,
    updatedAtEpochMillis = updatedAtEpochMillis
)

/** doc/plans/030 §5: never throws on a corrupt `nickJson`/`appearanceJson` row. */
private inline fun <T> FriendEntity.decodeOr(field: String, default: T, block: () -> T): T =
    runCatching(block)
        .onFailure { println("LixoFriends: WARN friend $friendUid $field decode failed: $it") }
        .getOrDefault(default)

internal fun FriendEntity.toDomain(): FriendProfile = FriendProfile(
    userId = friendUid,
    cardId = friendCardId,
    nick = decodeOr("nick", Nickname(0, 0, 0)) { profileJson.decodeFromString<Nickname>(nickJson) },
    appearance = decodeOr("appearance", AvatarAppearance()) { decodeAppearanceJson(appearanceJson) },
    label = label,
    addedAtEpochMillis = addedAtEpochMillis,
    revealedAtEpochMillis = revealedAtEpochMillis
)

internal fun FriendProfile.toEntity(profileId: String): FriendEntity = FriendEntity(
    profileId = profileId,
    friendUid = userId,
    friendCardId = cardId,
    nickJson = profileJson.encodeToString(nick),
    appearanceJson = profileJson.encodeToString(appearance),
    label = label,
    addedAtEpochMillis = addedAtEpochMillis,
    revealedAtEpochMillis = revealedAtEpochMillis
)

internal fun DailyActivityRecord.toEntity(): DailyActivityEntity = DailyActivityEntity(
    profileId = profileId,
    calendarDateIso = calendarDateIso,
    readingSecondsCompleted = readingSecondsCompleted,
    readingTasksCompleted = readingTasksCompleted,
    mathProblemsCompleted = mathProblemsCompleted,
    mathTasksCompleted = mathTasksCompleted,
    englishTasksCompleted = englishTasksCompleted,
    geographyTasksCompleted = geographyTasksCompleted,
    wordsReadCount = wordsReadCount,
    readingWpmSum = readingWpmSum,
    readingWpmRuns = readingWpmRuns
)

internal fun DailyActivityEntity.toDomain(): DailyActivityRecord = DailyActivityRecord(
    profileId = profileId,
    calendarDateIso = calendarDateIso,
    readingSecondsCompleted = readingSecondsCompleted,
    readingTasksCompleted = readingTasksCompleted,
    mathProblemsCompleted = mathProblemsCompleted,
    mathTasksCompleted = mathTasksCompleted,
    englishTasksCompleted = englishTasksCompleted,
    geographyTasksCompleted = geographyTasksCompleted,
    wordsReadCount = wordsReadCount,
    readingWpmSum = readingWpmSum,
    readingWpmRuns = readingWpmRuns
)

internal fun StruggledWordLog.toEntity(): StruggledWordEntity = StruggledWordEntity(
    id = id,
    profileId = profileId,
    wordNormalized = wordNormalized,
    syllables = syllables,
    levelId = levelId,
    encounterCount = encounterCount,
    lastEncounteredEpochMillis = lastEncounteredEpochMillis,
    firstEncounteredEpochMillis = firstEncounteredEpochMillis,
    cleanReadCount = cleanReadCount,
    masteredAtEpochMillis = masteredAtEpochMillis
)

internal fun StruggledWordEntity.toDomain(): StruggledWordLog = StruggledWordLog(
    id = id,
    profileId = profileId,
    wordNormalized = wordNormalized,
    syllables = syllables,
    levelId = levelId,
    encounterCount = encounterCount,
    lastEncounteredEpochMillis = lastEncounteredEpochMillis,
    firstEncounteredEpochMillis = firstEncounteredEpochMillis.takeIf { it > 0 } ?: lastEncounteredEpochMillis,
    cleanReadCount = cleanReadCount,
    masteredAtEpochMillis = masteredAtEpochMillis
)

internal fun resolveMathProblemType(raw: String): MathProblemType =
    MathProblemType.entries.firstOrNull {
        it.id.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true)
    } ?: MathProblemType.ADDITION

internal fun MathErrorLog.toEntity(): MathErrorEntity = MathErrorEntity(
    id = id,
    profileId = profileId,
    problemTypeId = problemType.id,
    problemPrompt = problemPrompt,
    wrongAttemptsCount = wrongAttemptsCount,
    hintsUsedCount = hintsUsedCount,
    timestampEpochMillis = timestampEpochMillis,
    subjectId = subject.id,
    masteredAtEpochMillis = masteredAtEpochMillis
)

internal fun MathErrorEntity.toDomain(): MathErrorLog {
    val type = resolveMathProblemType(problemTypeId)
    return MathErrorLog(
        id = id,
        profileId = profileId,
        problemType = type,
        problemPrompt = problemPrompt,
        wrongAttemptsCount = wrongAttemptsCount,
        hintsUsedCount = hintsUsedCount,
        timestampEpochMillis = timestampEpochMillis,
        subject = Subject.entries.firstOrNull { it.id == subjectId } ?: inferPracticeSubject(type, problemPrompt),
        masteredAtEpochMillis = masteredAtEpochMillis
    )
}
