# 087 — Parent dashboard: redesigned child progress view (subject separation, drill-down, improvement timeline)

## Type
feature

## Goal
Redesign the progress part of the parent dashboard:
1. **Clean subject separation.** Every metric and every mistake/practice entry belongs to exactly one subject: Svenska (läsning), Matematik, Engelska, Geografi (Flaggor & Kartan). Map, flag and English mistakes never show up under math again.
2. **An overview that scales.** A clean at-a-glance overview per subject and overall, plus drill-down per subject (subject chips, category filter, grouping, "Visa fler" pagination, collapsible "sitter nu" list) instead of the unbounded `struggledWords` list and the truncated `mathErrors.take(8)`.
3. **An improvement timeline ("Utveckling")** that sells the learning value to parents. MVP: weekly activity for the last 8 weeks, a growth card (reading speed then vs now, words read, mastered words/problems, levels cleared), and a dated milestone list (streaks, totals, "svåra ord som nu sitter").

## Context

### Current dashboard (`composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/parent/ParentGateAndDashboardScreen.kt`)
- Parameters `:89-115`: `dailyActivity: Map<String, DailyActivityRecord>`, `struggledWords: List<StruggledWordLog>`, `mathErrors: List<MathErrorLog>`. No levels or level progress are passed in.
- Unlocked layout order: title `:267`, sibling chips `:277-302`, name card (050) `:306-408`, **2x2 tiles** `:412-519` (reading min, math problems, streak, stars; English and Geography are missing), daily goals `:523-626`, **struggled words card** `:630-688` (renders every row, unbounded), **math errors card** `:692-742` (`mathErrors.take(8)`, shows flag/map/English rows under "Matteutmaningar"), friends `:746-800`, backup `:803-908`, GDPR `:910-1088`, delete card (086) `:1090-1140`, dialogs `:1144-1230`.
- Root is a `Column(...verticalScroll(...))` `:148-154`. **No `LazyColumn` can be nested inside it.**

### Why subjects get mixed (root cause)
- `MathActivityScreen` (`ui/screens/math/MathActivityScreen.kt`) runs math, English (`TaskType.ENGLISH_VOCAB`), flags and map tasks, plus the **Swedish bonus cloze** (`CourseBonusCurriculum.kt:186-196`: `type = TaskType.MATH, subject = Subject.SWEDISH`).
  - English problems are built with `type = MathProblemType.WORD_PROBLEM` (`MathActivityScreen.kt:147-160`; prompt `"Vad betyder ordet \"$word\"?\n($sentence)"`).
  - Swedish cloze problems are `WORD_PROBLEM` too (`CourseBonusCurriculum.kt:243-246`, prompt `"Vilket ord saknas?\n…"`).
  - Flags are `MathProblemType.FLAG` (`domain/content/GeographyChoices.kt:59`, `"Vilken flagga har X?"`), map is `MAP` (`GeographyMapChoices.kt:35`, `"Klicka på X på kartan!"`).
  - On a correct answer after a wrong attempt or hint, it calls `onLogMathError(type, prompt, wrong, hints)` (`MathActivityScreen.kt:477-486`). There is no subject.
- `LixoApp.kt:402-404` forwards that to `repository.logMathError(...)` (`Repositories.kt:1034-1056`), which stores a `MathErrorLog` (`domain/model/Models.kt:399-407`) with **no subject field**. English rows are indistinguishable from real math word problems, except by prompt prefix.
- Daily activity, `LixoApp.kt:451-462`: anything that is not `Subject.GEOGRAPHY` increments `mathTasksCompleted`/`mathProblemsCompleted`, so **English and the Swedish bonus count as math**. `englishTasksCompleted` is never written by the app. (`ProgressionAndGiftEngine.kt:486-503` builds a correct per-subject record, but only for streak evaluation, and the app does not save it.)
- Reading, `LixoApp.kt:381-386`: only `readingSecondsCompleted`/`readingTasksCompleted` are saved. `wordsReadCount` is **never incremented**, and achieved WPM is not stored per day (only `LevelProgress.bestWpm`, which keeps the best value with no history).
- There is no "mastered" concept. A `StruggledWordLog` (`Models.kt:384-392`) only grows `encounterCount`, and a `MathErrorLog` row is one occurrence.

### Data and persistence
- Models: `Subject` `Models.kt:79-120` (`id`: `swedish|math|english|geography`), `MathProblemType` `:135-146`, `StruggledWordLog` `:384-392`, `MathErrorLog` `:399-407`, `DailyActivityRecord` `:413-423`, `LevelProgress` `:366-377`, `CampaignLevel` `:273-284`.
- Room entities `data/local/Entities.kt`: `DailyActivityEntity` `:101-112`, `StruggledWordEntity` `:118-127`, `MathErrorEntity` `:133-142`. Default-value convention: `@ColumnInfo(defaultValue = "0")`, `"NULL"`, and quoted text `"'{}'"` (`:12-37`, `:110`, `:177`).
- DB `data/local/LixoDatabase.kt:34` is `version = 9` with `exportSchema = true`. Schemas live in `composeApp/schemas/se.lixo.app.data.local.LixoDatabase/{1,8,9}.json`. Migrations are in `data/local/LixoMigrations.kt`: `MIGRATION_8_9` `:45-47`, `LIXO_MIGRATIONS` `:49-58`, `migrateV8ToV9` `:60-71` (a `PRAGMA table_info` guarded `ALTER TABLE` is the pattern to copy), helper `tableColumns` `:82-89`.
- Mappers `data/local/ProfileMappers.kt:218-285`, `resolveMathProblemType` `:262-265`.
- DAO `data/local/Daos.kt`: `upsertStruggledWord` `:142-143` and `insertMathError` `:163-164` are both `REPLACE`, so re-saving a row with the same id updates it. **No DAO or `ProfileStore` interface change is needed.**
- Backup (045/072) `data/local/ProfileBackup.kt`: `BackupDailyActivity` `:100-109`, `BackupStruggledWord` `:111-119`, `BackupMathError` `:121-129`, mappers `:318-380`. The JSON has `ignoreUnknownKeys = true` (`:177-181`), so adding **optional fields with defaults keeps `PROFILE_BACKUP_SCHEMA_VERSION = 1`**: older builds ignore the new keys, and older files decode with defaults.
- Repository `data/repository/Repositories.kt`: flows `:161-171`, load/merge `:337-357`, `buildProfileBackup` `:795-817`, import `:928-949`, `saveDailyActivity` `:987-994`, `logStruggledWord` `:996-1032`, `logMathError` `:1034-1056`, `nowMillis()` `:1077`, `currentLocalDateIso()` `:1572-1575`.
- Reading score: `ReadingScoreResult` `domain/engine/ForcedAlignmentEngine.kt:90-98`, `evaluateSessionScore` `:491-543` (`state.words` tokens have `normalizedText`, `isCompleted`, `needsPractice`; MANUAL mode returns early at `:500-510`).
- App wiring `ui/LixoApp.kt`: `levels`/`levelProgressByProfile` flows `:161-165`, reading finish `:340-387`, math finish `:405-463`, `PARENT_SETTINGS` dashboard call `:636-684`.
- Strings `ui/theme/LixoStrings.kt`: parent strings `:211-230`, `subjectName` `:358-363`, `mathTypeName` `:365-376`.
- Icons `ui/theme/LixoIcons.kt`: `Book`, `Calculator`, `Bulb`, `Globe`, `Flame`, `Star`, `Trophy`, `Check`.

### Tests that host this screen (must keep compiling and stay green)
- `androidApp/src/androidTest/kotlin/se/lixo/app/verify/ParentRenameProfileTest.kt`: asserts `onAllNodesWithText("Elsa").assertCountEquals(2)`, an exact-match count.
- `.../verify/ParentDeleteProfileTest.kt`: asserts `onAllNodesWithText("Ella").assertCountEquals(2)` / `("Olle").assertCountEquals(0)`. It seeds `MathErrorLog(...)` / `StruggledWordLog(...)` **positionally** (`:126-127`).
- `.../verify/ParentPrivacyLinkTest.kt`, `.../verify/ProfileBackupTest.kt`.
- `.../verify/DatabaseMigrationTest.kt` (v8 to v9 test `:301-356`).
- commonTest: `ProfileStoreTest.kt` (`FakeProfileStore` `:40-193`), `ProfileDeleteTest.kt`, `ProfileImportTest.kt`, `ProfileBackupTest.kt` (old-JSON decode `:180-200`).
- 12 androidTest files call `MathActivityScreen(onLogMathError = { _, _, _, _ -> })`. **Do not change that signature.**

## Design decisions
- **Subject tagging, additive.** Keep the `MathErrorLog` class and the `math_error_log` table (no rename, to avoid churn in backup/delete/tests). Add `subject: Subject` and `masteredAtEpochMillis: Long?`. KDoc it as "practice mistake log for every multiple-choice subject". The subject always comes from the **played level's subject** (`playingLevel.subject`), which correctly covers the Swedish cloze, English, flags, map and math. Legacy rows and old backups are inferred by `inferPracticeSubject(type, prompt)`.
- **Mastery.**
  - A mistake group (same subject and prompt) is "sitter nu" when the same prompt is later solved on the first try (no wrong attempts, no hints). Math, flag, map and English prompts are deterministic per level (`MathCurriculum.buildMathProblems` uses seeded randoms), so replays re-ask them.
  - A struggled word is "sitter nu" after it is read fluently in **2 later AI-mode sessions** (`BalanceConfig.PARENT_WORD_MASTERY_CLEAN_READS = 2`).
  - Struggling again re-opens the item.
- **Timeline data.**
  - Milestones are **derived** from data that already has dates: per-day `DailyActivityRecord` cumulative totals and consecutive-day streaks, `masteredAtEpochMillis`, and `profile.createdAtEpochMillis`.
  - The only new history needed is per-day reading speed: `readingWpmSum` and `readingWpmRuns` on `daily_activity_log`. Also start writing `wordsReadCount`.
  - Level-clear milestones are out of scope because `LevelProgress.updatedAtEpochMillis` is the last replay, not the first clear. Levels appear as a current snapshot instead ("Banor klarade x/y").
- **One Room migration 9 to 10**, additive columns only.
- **All aggregation lives in a pure, unit-testable calculator** (`domain/parent/ParentProgress.kt`). The UI only formats.
- **The progress UI** moves to a new file `ui/screens/parent/ParentProgressSection.kt` with three tabs: **Översikt | Ämnen | Utveckling**. It replaces the old tiles and the two log cards. Settings cards (goals, friends, backup, GDPR, delete) stay below, unchanged.
- **No `LazyColumn`.** Lists are plain `Column`s with pagination (page size 5, "Visa fler" adds 10), so `performScrollTo()` in existing tests keeps working.
- **No new Text node may equal the child's bare display name** (the exact-match counts in 050/086 tests). Use sentences ("Så har Ella utvecklats") or no name at all.

## Steps

### 1. Domain model changes (`domain/model/Models.kt`)
1. After `MathProblemType` add:
   ```kotlin
   /** Prompt prefixes used to recover the subject of legacy practice-mistake rows (doc/plans/087). */
   const val ENGLISH_VOCAB_PROMPT_PREFIX = "Vad betyder ordet"
   const val SWEDISH_CLOZE_PROMPT_PREFIX = "Vilket ord saknas?"

   /** Subject of a pre-087 [MathErrorLog] row that has no stored subject. */
   fun inferPracticeSubject(type: MathProblemType, prompt: String): Subject = when {
       type == MathProblemType.FLAG || type == MathProblemType.MAP -> Subject.GEOGRAPHY
       type == MathProblemType.WORD_PROBLEM && prompt.startsWith(ENGLISH_VOCAB_PROMPT_PREFIX) -> Subject.ENGLISH
       type == MathProblemType.WORD_PROBLEM && prompt.startsWith(SWEDISH_CLOZE_PROMPT_PREFIX) -> Subject.SWEDISH
       else -> Subject.MATH
   }
   ```
   Use these constants where the prompts are built: `MathActivityScreen.kt:153` (English) and `CourseBonusCurriculum.kt:246` (cloze). The rendered text must stay byte-identical.
2. `MathErrorLog`: **append** (so positional test calls still compile) `val subject: Subject = inferPracticeSubject(problemType, problemPrompt)` and `val masteredAtEpochMillis: Long? = null`. Update the KDoc: one row per occurrence of a mistake in any multiple-choice subject; local only.
3. `StruggledWordLog`: append `val firstEncounteredEpochMillis: Long = lastEncounteredEpochMillis`, `val cleanReadCount: Int = 0`, `val masteredAtEpochMillis: Long? = null`.
4. `DailyActivityRecord`: append `val readingWpmSum: Int = 0`, `val readingWpmRuns: Int = 0`.
5. Add a pure helper (in `Models.kt` next to `DailyActivityRecord`, or in the new parent file):
   ```kotlin
   /** Today's record after one finished multiple-choice run (math/English/geography/Swedish bonus), doc/plans/087. */
   fun DailyActivityRecord.afterPracticeRun(subject: Subject, problemCount: Int): DailyActivityRecord = when (subject) {
       Subject.MATH -> copy(mathTasksCompleted = mathTasksCompleted + 1, mathProblemsCompleted = mathProblemsCompleted + problemCount)
       Subject.ENGLISH -> copy(englishTasksCompleted = englishTasksCompleted + 1)
       Subject.GEOGRAPHY -> copy(geographyTasksCompleted = geographyTasksCompleted + 1)
       Subject.SWEDISH -> copy(readingTasksCompleted = readingTasksCompleted + 1)
   }
   ```
6. `BalanceConfig`: add `const val PARENT_WORD_MASTERY_CLEAN_READS = 2`.

### 2. Room: entities, mappers, migration 9 to 10
1. `Entities.kt`:
   - `MathErrorEntity` append `@ColumnInfo(defaultValue = "'math'") val subjectId: String = "math"` and `@ColumnInfo(defaultValue = "NULL") val masteredAtEpochMillis: Long? = null`.
   - `StruggledWordEntity` append `@ColumnInfo(defaultValue = "0") val firstEncounteredEpochMillis: Long = 0L`, `@ColumnInfo(defaultValue = "0") val cleanReadCount: Int = 0`, `@ColumnInfo(defaultValue = "NULL") val masteredAtEpochMillis: Long? = null`.
   - `DailyActivityEntity` append `@ColumnInfo(defaultValue = "0") val readingWpmSum: Int = 0`, `@ColumnInfo(defaultValue = "0") val readingWpmRuns: Int = 0`.
2. `ProfileMappers.kt`:
   - Map the new fields both ways. `subjectId = subject.id`.
   - On read: `subject = Subject.entries.firstOrNull { it.id == subjectId } ?: inferPracticeSubject(type, prompt)`.
   - For struggled words, `firstEncounteredEpochMillis = firstEncounteredEpochMillis.takeIf { it > 0 } ?: lastEncounteredEpochMillis`.
3. `LixoMigrations.kt`: add `MIGRATION_9_10` calling `migrateV9ToV10(connection)` and append it to `LIXO_MIGRATIONS`. Guard each column with `tableColumns(...)`, the same way as `migrateV8ToV9`:
   ```sql
   ALTER TABLE `math_error_log` ADD COLUMN `subjectId` TEXT NOT NULL DEFAULT 'math'
   ALTER TABLE `math_error_log` ADD COLUMN `masteredAtEpochMillis` INTEGER DEFAULT NULL
   UPDATE `math_error_log` SET `subjectId` = 'geography' WHERE lower(`problemTypeId`) IN ('flag','map')
   UPDATE `math_error_log` SET `subjectId` = 'english' WHERE lower(`problemTypeId`) = 'word_problem' AND `problemPrompt` LIKE 'Vad betyder ordet%'
   UPDATE `math_error_log` SET `subjectId` = 'swedish' WHERE lower(`problemTypeId`) = 'word_problem' AND `problemPrompt` LIKE 'Vilket ord saknas?%'
   ALTER TABLE `struggled_words_log` ADD COLUMN `firstEncounteredEpochMillis` INTEGER NOT NULL DEFAULT 0
   UPDATE `struggled_words_log` SET `firstEncounteredEpochMillis` = `lastEncounteredEpochMillis` WHERE `firstEncounteredEpochMillis` = 0
   ALTER TABLE `struggled_words_log` ADD COLUMN `cleanReadCount` INTEGER NOT NULL DEFAULT 0
   ALTER TABLE `struggled_words_log` ADD COLUMN `masteredAtEpochMillis` INTEGER DEFAULT NULL
   ALTER TABLE `daily_activity_log` ADD COLUMN `readingWpmSum` INTEGER NOT NULL DEFAULT 0
   ALTER TABLE `daily_activity_log` ADD COLUMN `readingWpmRuns` INTEGER NOT NULL DEFAULT 0
   ```
   If a table is missing entirely (shouldn't happen after v8), create it with the full v10 DDL. Run the backfill `UPDATE`s only when `subjectId` was just added, so they are idempotent.
4. `LixoDatabase.kt`: `version = 10`. Update the KDoc ("Schema version 10 (doc/plans/087): …"). Build once so KSP writes `composeApp/schemas/se.lixo.app.data.local.LixoDatabase/10.json`, and **commit that file**. Check that its DDL matches the migration (Room validates column default values).

### 3. Backup / export (072-compatible, schema version stays 1)
`ProfileBackup.kt`:
- `BackupMathError` append `val subject: String? = null` and `val masteredAtEpochMillis: Long? = null`. `toBackup()` writes `subject = subject.id`. `toDomain()` uses `Subject.entries.firstOrNull { it.id == subject } ?: inferPracticeSubject(type, problemPrompt)`.
- `BackupStruggledWord` append `val firstEncounteredEpochMillis: Long = 0L`, `val cleanReadCount: Int = 0`, `val masteredAtEpochMillis: Long? = null`. `toDomain` falls back to `lastEncounteredEpochMillis` when `firstEncounteredEpochMillis == 0L`.
- `BackupDailyActivity` append `val readingWpmSum: Int = 0`, `val readingWpmRuns: Int = 0`, mapped both ways.
- Do **not** bump `PROFILE_BACKUP_SCHEMA_VERSION`.

### 4. Reading score: words read and fluent words (`ForcedAlignmentEngine.kt`)
- `ReadingScoreResult` append `val wordCount: Int = 0` and `val fluentWordsNormalized: Set<String> = emptySet()`.
- `evaluateSessionScore`: set `wordCount = state.words.size` in both branches. In the AI branch only:
  ```kotlin
  fluentWordsNormalized = state.words
      .filter { it.isCompleted && !it.needsPractice }
      .map { it.normalizedText.lowercase() }
      .toSet() - struggledWordsToLog.map { it.lowercase() }.toSet()
  ```
  MANUAL keeps it empty: there is no evidence the word was read.

### 5. Repository (`Repositories.kt`)
1. `logMathError(...)`: add a **required** trailing `subject: Subject` parameter (no default, so every caller is forced to decide). Store it on the entry. Callers as of `5d7452b`:
   - `LixoApp.kt:403`: see step 6.
   - `commonTest/ProfileStoreTest.kt:853`, `commonTest/ProfileImportTest.kt:358,423,432` and `androidTest/verify/ProfileBackupTest.kt:222`: add `subject = Subject.MATH`.
   - `androidTest/screenshots/DummyData.kt:223,225`: the loop runs over all types including FLAG/MAP, so pass `subject = inferPracticeSubject(type, prompt)`.
2. New `fun markPracticeSolvedFirstTry(profileId: String, subject: Subject, prompt: String)`:
   - In `_mathErrorsByProfile.update { }`, for rows with `masteredAtEpochMillis == null && subject == subject && problemPrompt == prompt && timestampEpochMillis < now`, set `masteredAtEpochMillis = now`. Collect the changed rows **inside** the lambda: reset the list at its start, because `update` may retry. This is the same pattern as `savedEntry` in `logStruggledWord`.
   - `enqueueProfileWrite { saveMathError(row) }` for each changed row.
   - No-op when nothing matches.
3. `logStruggledWord`: on an existing word, also set `cleanReadCount = 0, masteredAtEpochMillis = null` (struggling again re-opens it). On a new word, set `firstEncounteredEpochMillis = now`.
4. New `fun recordFluentWords(profileId: String, fluentWordsNormalized: Set<String>)`:
   - For logs of that profile with `masteredAtEpochMillis == null` and `wordNormalized in fluentWordsNormalized`, increment `cleanReadCount`.
   - When it reaches `BalanceConfig.PARENT_WORD_MASTERY_CLEAN_READS`, set `masteredAtEpochMillis = now`.
   - Persist the changed rows with `saveStruggledWord`. Keep the list sort order (`encounterCount` desc, then `last` desc).
5. Use `nowMillis()` (trusted clock) for the new timestamps, unless `logMathError`/`logStruggledWord` keep using `Clock.System`. Be consistent within each function (they use `Clock.System` today; keep that for minimal diff).

### 6. App wiring (`LixoApp.kt`)
1. Reading finish (`:340-387`):
   - After the `logStruggledWord` loop, call `repository.recordFluentWords(activeProfile.id, scoreResult.fluentWordsNormalized)`.
   - Save daily: `wordsReadCount = todayRecord.wordsReadCount + scoreResult.wordCount`.
   - If `scoreResult.eligibleForGift` (AI mode) `&& scoreResult.achievedWpm > 0`, also add `readingWpmSum += achievedWpm, readingWpmRuns += 1`.
2. `MathActivityScreen` call (`:394-404`):
   - `onLogMathError = { type, prompt, wrong, hints -> repository.logMathError(activeProfile.id, type, prompt, wrong, hints, subject = playingLevel.subject) }`.
   - New param `onSolvedFirstTry = { _, prompt -> repository.markPracticeSolvedFirstTry(activeProfile.id, playingLevel.subject, prompt) }`.
3. Math finish daily save (`:451-462`): replace the `if (GEOGRAPHY) … else …` with `todayRecord.afterPracticeRun(playingLevel.subject, scoreResult.totalProblems)`.
4. `PARENT_SETTINGS` (`:636-684`): additionally pass `levels = levels`, `levelProgress = levelProgressByProfile[activeProfile.id].orEmpty()`, `todayIso = repository.currentLocalDateIso()`.

### 7. `MathActivityScreen` (`ui/screens/math/MathActivityScreen.kt`)
- Add the optional param `onSolvedFirstTry: (MathProblemType, String) -> Unit = { _, _ -> }`, placed after `onLogMathError`. Existing call sites stay unchanged.
- In `onChoiceSelected` (`:477-486`): `if (isCorrect)`. If `updatedState.solvedOnFirstTry`, call `onSolvedFirstTry(currentAttempt.problem.type, currentAttempt.problem.promptSv)`. Otherwise call the existing `onLogMathError(...)`.

### 8. Pure insights calculator: new file `composeApp/src/commonMain/kotlin/se/lixo/app/domain/parent/ParentProgress.kt`
No Compose and no strings. Kinds plus numbers only.
```kotlin
enum class PracticeCategory { READING_WORD, SWEDISH_CLOZE, MATH_TYPE, ENGLISH_WORD, FLAG, MAP }

data class PracticeItem(
    val key: String,                 // "word:<norm>" or "<subjectId>:<prompt>"
    val subject: Subject,
    val category: PracticeCategory,
    val mathType: MathProblemType?,  // only for MATH_TYPE
    val title: String,               // word, or first line of the prompt
    val detail: String?,             // syllables, or the remaining prompt lines
    val occurrences: Int,            // struggled encounterCount, or number of mistake rows
    val wrongAttempts: Int,
    val hintsUsed: Int,
    val lastSeenEpochMillis: Long,
    val masteredAtEpochMillis: Long?
)

data class SubjectSummary(
    val subject: Subject,
    val levelsCleared: Int, val levelsTotal: Int, val threeStarLevels: Int, val starsEarned: Int,
    val tasksCompleted: Int,         // SWEDISH readingTasks, MATH mathTasks, ENGLISH englishTasks, GEOGRAPHY geographyTasks
    val readingMinutes: Int,         // SWEDISH only, else 0
    val wordsRead: Int,              // SWEDISH only
    val bestWpm: Int,                // SWEDISH only: max LevelProgress.bestWpm of SWEDISH levels
    val mathProblems: Int,           // MATH only
    val openPractice: List<PracticeItem>,     // sorted occurrences desc, then lastSeen desc
    val masteredPractice: List<PracticeItem>  // sorted masteredAt desc
)

data class WeekActivity(val weekStart: LocalDate, val activeDays: Int, val readingMinutes: Int, val tasks: Int, val avgWpm: Int?)

enum class MilestoneKind { STARTED, STREAK, ACTIVE_DAYS, READING_TASKS, READING_MINUTES, WORDS_READ, MATH_PROBLEMS, ENGLISH_TASKS, GEOGRAPHY_TASKS, WORDS_MASTERED, PROBLEMS_MASTERED }
data class Milestone(val date: LocalDate, val kind: MilestoneKind, val value: Int)

data class GrowthSummary(
    val firstWpm: Int?, val recentWpm: Int?,      // both null unless >= 2 distinct weeks have WPM data
    val totalWordsRead: Int, val totalReadingMinutes: Int, val activeDays: Int,
    val wordsMastered: Int, val problemsMastered: Int, val levelsCleared: Int
)

data class ParentProgressInsights(
    val subjects: List<SubjectSummary>,  // always all 4, in Subject.entries order
    val totalActiveDays: Int, val totalLevelsCleared: Int,
    val weeks: List<WeekActivity>,       // oldest to newest, exactly [weeks] entries, last = current week
    val growth: GrowthSummary,
    val milestones: List<Milestone>      // newest first
)

object ParentProgressCalculator {
    fun build(profile: ChildProfile, dailyActivity: Collection<DailyActivityRecord>, struggledWords: List<StruggledWordLog>,
              mistakes: List<MathErrorLog>, levels: List<CampaignLevel>, levelProgress: Map<String, LevelProgress>,
              today: LocalDate, timeZone: TimeZone, weeks: Int = 8): ParentProgressInsights
}
```
Rules:
- **Active day**: any of `readingSecondsCompleted, readingTasksCompleted, mathTasksCompleted, mathProblemsCompleted, englishTasksCompleted, geographyTasksCompleted` > 0.
- **Levels**: ignore `CourseBonusCurriculum.isBonusLevelId(id)` both in totals and in progress. Cleared means `starsEarned > 0`.
- **Practice items**:
  - Struggled words become `SWEDISH / READING_WORD` (title = word, detail = syllables, `occurrences = encounterCount`).
  - Mistakes are grouped by `(subject, problemPrompt)`. The category comes from the subject and type: GEOGRAPHY + FLAG = FLAG, GEOGRAPHY + MAP = MAP, ENGLISH = ENGLISH_WORD, SWEDISH = SWEDISH_CLOZE, MATH = MATH_TYPE with `mathType`. Use the type of the newest row.
  - Title = first line of the prompt, detail = remaining lines joined with a space (or null).
  - Sum the wrong attempts and hints, and take the max timestamp.
  - A group is mastered only if **every** row has `masteredAtEpochMillis != null`, using the max of them. Otherwise it is open.
- **Weeks**: weeks start on Monday (`date.minus(date.dayOfWeek.isoDayNumber - 1, DateTimeUnit.DAY)`). Build exactly `weeks` buckets ending at the week of `today`. Records outside the window are ignored. `avgWpm` = sum of `readingWpmSum` / sum of `readingWpmRuns` (null if 0 runs).
- **Growth WPM**:
  - Take all weeks (not just the window) with WPM runs, sorted.
  - `firstWpm` = average of the earliest such week. `recentWpm` = average over the latest 2 such weeks combined.
  - Both are null if there are fewer than 2 distinct weeks.
- **Milestones**: iterate daily records sorted by date, keeping running totals. Emit each threshold **once**, on the first date the running total reaches it:
  - READING_TASKS 1, 10, 25, 50, 100, 250, 500
  - READING_MINUTES (`readingSeconds / 60`) 30, 60, 120, 300, 600, 1200
  - WORDS_READ 500, 1000, 2500, 5000, 10000, 25000
  - MATH_PROBLEMS 50, 100, 250, 500, 1000, 2500
  - ENGLISH_TASKS and GEOGRAPHY_TASKS 1, 10, 25, 50, 100
  - ACTIVE_DAYS 7, 30, 50, 100, 200, 365
  - STREAK (consecutive active calendar days; a gap resets the run) 3, 7, 14, 30, 60, 100
  - WORDS_MASTERED and PROBLEMS_MASTERED 1, 5, 10, 25, 50, 100: sort the `masteredAt` instants of the mastered word logs and mastered mistake groups, and take the date (in `timeZone`) of the Nth.
  - STARTED (value 0) on the `profile.createdAtEpochMillis` date when > 0.

  Sort newest first. On the same date, the higher-ranked kind comes first (enum order reversed is fine).

  Keep the thresholds as private `val`s in the object.
- **Performance**: O(n log n) over the inputs. The UI wraps the call in `remember(...)` keyed on every input.

### 9. Strings (`LixoStrings.kt`, parent section)
Replace `PARENT_STRUGGLED_WORDS_TITLE`, `PARENT_STRUGGLED_WORDS_EMPTY`, `PARENT_MATH_PATTERNS_TITLE` and `PARENT_MATH_PATTERNS_EMPTY` (delete them if unused after the UI change) with:
```kotlin
// Progress (doc/plans/087)
const val PARENT_TAB_OVERVIEW = "Översikt"
const val PARENT_TAB_SUBJECTS = "Ämnen"
const val PARENT_TAB_GROWTH = "Utveckling"
const val PARENT_TILE_STARS = "Stjärnor totalt"
const val PARENT_TILE_ACTIVE_DAYS = "Aktiva dagar"
const val PARENT_TILE_LEVELS = "Klarade banor"
fun parentStreakValue(days: Int) = "$days dagar"
fun parentBestStreak(days: Int) = "Bästa: $days dagar"
fun parentSubjectSummaryLine(s: SubjectSummary): String = when (s.subject) {
    Subject.SWEDISH -> "${s.readingMinutes} min läsning · ${s.tasksCompleted} läsuppgifter"
    Subject.MATH -> "${s.mathProblems} tal · ${s.tasksCompleted} övningar"
    Subject.ENGLISH -> "${s.tasksCompleted} glosövningar"
    Subject.GEOGRAPHY -> "${s.tasksCompleted} övningar med flaggor och kartan"
}
fun parentLevelsProgress(cleared: Int, total: Int) = "Banor: $cleared/$total"
fun parentOpenPracticeBadge(n: Int) = "$n att öva"
const val PARENT_SEE_GROWTH_BTN = "Se utvecklingen"
const val PARENT_PRACTICE_TITLE = "Att öva på"
const val PARENT_PRACTICE_EMPTY = "Inget att öva på just nu – bra jobbat!"
const val PARENT_PRACTICE_LOCAL_NOTE = "Övningsloggar sparas enbart lokalt på enheten."
const val PARENT_FILTER_ALL = "Alla"
fun parentShowMore(remaining: Int) = "Visa fler ($remaining kvar)"
fun parentShowMastered(n: Int) = "Visa det som sitter nu ($n)"
const val PARENT_HIDE_MASTERED = "Dölj det som sitter"
fun parentWordStruggled(n: Int) = "Svårt $n ggr"
fun parentMistakeDetail(wrong: Int, hints: Int) = "$wrong fel · $hints ledtrådar"
fun parentMasteredSince(dateLabel: String) = "Sitter sedan $dateLabel"
fun practiceCategoryName(c: PracticeCategory, mathType: MathProblemType?): String = when (c) {
    PracticeCategory.READING_WORD -> "Läsning"
    PracticeCategory.SWEDISH_CLOZE -> "Saknade ord"
    PracticeCategory.MATH_TYPE -> mathTypeName(mathType ?: MathProblemType.ADDITION)
    PracticeCategory.ENGLISH_WORD -> "Glosor"
    PracticeCategory.FLAG -> "Flaggor"
    PracticeCategory.MAP -> "Kartan"
}
fun parentGrowthTitle(name: String) = "Så har $name utvecklats med Lixo"
const val PARENT_WEEKS_TITLE = "Aktivitet senaste 8 veckorna"
fun parentWeekBarA11y(label: String, activeDays: Int) = "Vecka $label: $activeDays aktiva dagar"
fun parentThisWeek(activeDays: Int, tasks: Int) = "Den här veckan: $activeDays aktiva dagar · $tasks uppgifter"
fun parentWpmGrowth(first: Int, recent: Int) = "Läshastighet: $first → $recent ord/min"
fun parentWordsRead(n: Int) = "$n ord lästa"
fun parentMasteredGrowth(words: Int, problems: Int) = "$words svåra ord och $problems svåra uppgifter sitter nu"
const val PARENT_MILESTONES_TITLE = "Milstolpar"
const val PARENT_MILESTONES_EMPTY = "Milstolparna dyker upp här när barnet börjar spela."
fun milestoneText(kind: MilestoneKind, value: Int): String = when (kind) {
    MilestoneKind.STARTED -> "Började med Lixo"
    MilestoneKind.STREAK -> "$value dagar i rad"
    MilestoneKind.ACTIVE_DAYS -> "$value dagar med Lixo"
    MilestoneKind.READING_TASKS -> if (value == 1) "Första läsuppgiften klar" else "$value läsuppgifter klara"
    MilestoneKind.READING_MINUTES -> "$value minuters läsning"
    MilestoneKind.WORDS_READ -> "$value ord lästa"
    MilestoneKind.MATH_PROBLEMS -> "$value mattetal lösta"
    MilestoneKind.ENGLISH_TASKS -> if (value == 1) "Första engelskaövningen" else "$value engelskaövningar"
    MilestoneKind.GEOGRAPHY_TASKS -> if (value == 1) "Första geografiövningen" else "$value geografiövningar"
    MilestoneKind.WORDS_MASTERED -> if (value == 1) "Första svåra ordet sitter" else "$value svåra ord sitter nu"
    MilestoneKind.PROBLEMS_MASTERED -> if (value == 1) "Första svåra uppgiften sitter" else "$value svåra uppgifter sitter nu"
}
/** "6 dec", or "6 dec 2025" when not in [currentYear]. */
fun shortDateSv(date: LocalDate, currentYear: Int): String
```
Months: `jan feb mar apr maj jun jul aug sep okt nov dec`. Week label = `shortDateSv(weekStart)` of the Monday. Keep the "Övningsloggar … lokalt" privacy wording. Proofread all Swedish (thinking model) before commit.

### 10. UI: new `ui/screens/parent/ParentProgressSection.kt` plus dashboard changes
1. `ParentGateAndDashboardScreen`:
   - Add the trailing optional params `levels: List<CampaignLevel> = emptyList()`, `levelProgress: Map<String, LevelProgress> = emptyMap()`, `todayIso: String? = null`. Keep the existing `dailyActivity`/`struggledWords`/`mathErrors` names. KDoc `mathErrors` as "practice mistakes for every subject".
   - Delete the 2x2 tiles block (`:412-519`), the struggled-words card (`:630-688`) and the math-errors card (`:692-742`).
   - Insert, right after the name card's `Spacer(20.dp)`:
     ```kotlin
     ParentProgressSection(profile = activeProfile, dailyActivity = dailyActivity.values, struggledWords = struggledWords,
         mistakes = mathErrors, levels = levels, levelProgress = levelProgress,
         today = todayIso?.let(LocalDate::parse) ?: Clock.System.todayIn(TimeZone.currentSystemDefault()))
     Spacer(Modifier.height(20.dp))
     ```
     Then the daily goals card and the rest, unchanged.
2. `ParentProgressSection` (internal composable):
   - `val insights = remember(profile, dailyActivity, struggledWords, mistakes, levels, levelProgress, today) { ParentProgressCalculator.build(..., TimeZone.currentSystemDefault()) }`.
   - `var tab by remember(profile.id) { mutableStateOf(ParentProgressTab.OVERVIEW) }` and `var subject by remember(profile.id) { mutableStateOf(Subject.SWEDISH) }`.
   - **Tab row**: three equal-weight pills styled like the sibling chips (selected = `LixoColors.Green` with white text). Tags `parent_progress_tab_overview|subjects|growth`.
   - **Översikt** (default):
     - 2x2 `LixoCard` tiles in the existing style: Flame "N dagar" / "Bästa: N dagar"; Star totalStars / "Stjärnor totalt"; Check `totalActiveDays` / "Aktiva dagar"; Trophy `totalLevelsCleared` / "Klarade banor".
     - Then one `LixoCard` holding 4 **subject rows** (tag `parent_subject_row_<subject.id>`). Each row has the subject icon (SWEDISH Book/Blue, MATH Calculator/GreenLip, ENGLISH Bulb/Orange, GEOGRAPHY Globe/Blue), `LixoStrings.subjectName`, `parentSubjectSummaryLine`, `parentLevelsProgress`, and on the right an orange `parentOpenPracticeBadge(open.size)` pill if > 0. Clicking a row sets `subject = it; tab = SUBJECTS`.
     - Then a SECONDARY `LixoButton` `PARENT_SEE_GROWTH_BTN` (tag `parent_see_growth`) that sets `tab = GROWTH`.
   - **Ämnen**:
     - Subject chips row (tags `parent_subject_chip_<id>`).
     - Then a stats card for the selected subject: a 2-column grid of the relevant numbers (levels x/y, three-star levels, stars). For SWEDISH: minutes, words read (if > 0), best WPM (if > 0). For MATH: problems. For ENGLISH/GEOGRAPHY: tasks.
     - Then the **practice card**: title `PARENT_PRACTICE_TITLE`, note `PARENT_PRACTICE_LOCAL_NOTE`.
       - When the subject's open items span ≥ 2 categories, show category filter chips ("Alla" plus the categories present, tags `parent_practice_filter_<category>`, or `..._<mathType.id>` for math).
       - The list (tag `parent_practice_list`) shows `visible` items. Each row has a bold title, the detail in TextSecondary, a small category label (blue `labelSmall`), and on the right `parentWordStruggled(occ)` for words or `parentMistakeDetail(wrong, hints)` for mistakes.
       - `var visible by remember(profile.id, subject, filter) { mutableIntStateOf(5) }`. If more remain, show a GHOST button `parentShowMore(remaining)` (tag `parent_practice_show_more`) that does `visible += 10`.
       - Empty state: `PARENT_PRACTICE_EMPTY`.
       - Below, if mastered items are non-empty, a toggle button `parentShowMastered(n)` / `PARENT_HIDE_MASTERED` (tag `parent_mastered_toggle`) expands a list of the mastered items (green Check icon, title, `parentMasteredSince(shortDateSv(...))`), also paginated the same way.
   - **Utveckling**:
     - **Growth card** (tag `parent_growth_card`): title `parentGrowthTitle(profile.displayName)` (a sentence, never the bare name). Lines, each shown only when meaningful: `parentWpmGrowth` (both non-null and different), `parentWordsRead` (> 0), `parentMasteredGrowth` (any > 0), "Banor: N klarade", "N aktiva dagar".
     - **Weeks card** (tag `parent_timeline_weeks`): title `PARENT_WEEKS_TITLE`. A `Row` of 8 equal-weight columns, each a bar `Box` with height `(activeDays / 7f) * 80.dp` (min 4.dp; Green if > 0, else Border colour), with the label below (`labelSmall`). Bars get `semantics { contentDescription = parentWeekBarA11y(label, activeDays) }` and tag `parent_week_bar_<i>`. Under the row: `parentThisWeek(last.activeDays, last.tasks)`.
     - **Milestones card** (tag `parent_milestone_list`): title `PARENT_MILESTONES_TITLE`. A vertical timeline: each row has a dot plus a thin connector line, `milestoneText(kind, value)` bold, and `shortDateSv(date)` muted. Paginated (8, then `parentShowMore`, tag `parent_milestones_show_more`). Empty: `PARENT_MILESTONES_EMPTY`.
   - Use only `Column`/`Row` (no lazy lists), `LixoCard(cornerRadius = 18.dp, contentPadding = 18.dp)`, and the existing typography and colour tokens.
3. Previews/screenshots: nothing else. `PlayStoreScreenshotTest` does not render this screen.

### 11. Build
`./gradlew :composeApp:testAndroidHostTest :androidApp:assembleDebug :composeApp:compileKotlinIosSimulatorArm64`. KSP must regenerate `10.json`. Commit it.

## Tests / verification

### commonTest (new and updated)
- **New** `composeApp/src/commonTest/kotlin/se/lixo/app/parent/ParentProgressCalculatorTest.kt`, with fixed `today = LocalDate(2026, 12, 6)` and `TimeZone.UTC`:
  - `mistakes_areSeparatedBySubject`: math ADDITION, GEOGRAPHY FLAG and MAP, ENGLISH WORD_PROBLEM and SWEDISH cloze rows land in their own `SubjectSummary.openPractice`. The MATH list has no FLAG/MAP/ENGLISH titles. GEOGRAPHY categories are `{FLAG, MAP}`.
  - `mistakes_groupedByPrompt`: 3 rows with the same prompt give 1 item, with `occurrences = 3`, summed wrong/hints and max lastSeen. The title is the first prompt line; English detail is the sentence line.
  - `mastery_requiresAllRowsMastered`: all rows mastered puts the item in `masteredPractice` with the max date. One unmastered row keeps it open.
  - `weeks_areMondayAligned_andWindowed`: exactly 8 buckets, the last one contains `today` (Sunday 2026-12-06, so week start is 2026-11-30). `activeDays` is correct, and a record 10 weeks ago is ignored.
  - `milestones_cumulativeThresholdsOncePerKind`: reading tasks 1 on day A gives READING_TASKS/1 at A, reaching 10 on day B gives READING_TASKS/10 at B, with no duplicates.
  - `milestones_streakResetsOnGap`: 3 consecutive days, a gap, then 7 consecutive days gives STREAK 3 at day 3 and STREAK 7 at the 7th day of the second run.
  - `milestones_startedAndMastered`: STARTED on the createdAt date. WORDS_MASTERED/1 on the earliest masteredAt date. Sorted newest first.
  - `growth_wpmNeedsTwoWeeks`: one week of WPM gives nulls. Two weeks gives first and recent averages.
  - `levels_excludeBonusAndCountStars`: bonus level ids are ignored. Cleared/total/three-star counts per subject are correct.
  - `englishAndGeography_tilesUseTheirOwnCounters`: `tasksCompleted` comes from `englishTasksCompleted`/`geographyTasksCompleted`.
- **New** `composeApp/src/commonTest/kotlin/se/lixo/app/PracticeSubjectTest.kt`:
  - `inferPracticeSubject` covers all branches.
  - `afterPracticeRun` for all 4 subjects: English does not touch the math counters, Swedish bonus increments `readingTasksCompleted` only.
- **New** `composeApp/src/commonTest/kotlin/se/lixo/app/ParentPracticeLogTest.kt` (FakeProfileStore plus `LixoRepository`, like `ProfileDeleteTest.newRepo`):
  - `logMathError_storesSubject_andPersists`.
  - `markPracticeSolvedFirstTry_mastersOnlySameSubjectAndPrompt`: a GEOGRAPHY row with the same prompt text but a different subject is untouched. After `awaitPendingProfileWrites()` the store row has `masteredAtEpochMillis`.
  - `relogAfterMastery_reopensGroup`: via the calculator, the group is open again.
  - `recordFluentWords_mastersAfterTwoSessions`: one call gives `cleanReadCount = 1` and not mastered. Two calls give mastered and persisted.
  - `struggleAgain_resetsCleanReadsAndMastery`.
  - `logStruggledWord_setsFirstEncounteredOnce`.
- **Update** `ProfileBackupTest.kt` (commonTest):
  - Round trip of `subject`, `masteredAtEpochMillis`, the struggled mastery fields and `readingWpmSum/Runs`.
  - An old JSON `mathErrors` entry with `"problemType":"flag"` and no `subject` decodes to `Subject.GEOGRAPHY`, and one with `"problemType":"word_problem","problemPrompt":"Vad betyder ordet \"dog\"?…"` decodes to `ENGLISH`.
  - Old daily rows without WPM decode to 0.
  - `schemaVersion` is still 1.
- **Update** `androidHostTest/.../LixoEnginesTest.kt`: `evaluateSessionScore_reportsWordCountAndFluentWords` (AI mode: a yellow/struggled word is excluded from `fluentWordsNormalized`, `wordCount == words.size`). MANUAL mode gives an empty fluent set.
- Fix any compile fallout from the required `subject` on `logMathError`. Positional `MathErrorLog(...)`/`StruggledWordLog(...)` calls must still compile unchanged.

### Instrumented Compose tests (Pixel 10 emulator, `emulator-5554`)
**New** `androidApp/src/androidTest/kotlin/se/lixo/app/verify/ParentProgressDashboardTest.kt` (FQCN `se.lixo.app.verify.ParentProgressDashboardTest`), modelled on `ParentDeleteProfileTest`:
- Uses DB `lixo_test_087.db`, deleted in `@Before`/`@After`.
- Seeds through `createAndroidProfileStore(ctx, TEST_DB)` before building the repo:
  - Profile Ella (`profile_ella_087`, `tutorialCompleted = true`, `createdAtEpochMillis` = 2026-10-05).
  - Daily activity across the last 8 weeks before `2026-12-06`, including 7 consecutive days, reading tasks ≥ 10, `readingWpmSum/Runs` giving about 28 wpm in an early week and about 41 in the last two weeks, plus English and geography tasks.
  - 15 open struggled words plus 1 mastered word (`masteredAtEpochMillis` set).
  - Mistakes: MATH ADDITION `"Vad blir 5 + 7?"` ×2, GEOGRAPHY FLAG `"Vilken flagga har Peru?"`, GEOGRAPHY MAP `"Klicka på Peru på kartan!"`, ENGLISH `"Vad betyder ordet \"dog\"?\n(I have a dog.)"`, and one mastered MATH prompt.
  - A few `LevelProgress` rows for `TestContent` levels.
- Host: real repo flows, passing `levels = repo.levels`, `levelProgress`, `todayIso = "2026-12-06"`.
- Screenshots go to `Downloads/lixo_screenshots/087_*.png`. Copy them to `temp/verify/087/`.
1. `overview_showsAllFourSubjectsAndTiles`: unlock the gate. Tags `parent_subject_row_swedish|math|english|geography` exist. Texts "Svenska", "Matematik", "Engelska", "Geografi", `PARENT_TILE_ACTIVE_DAYS` and `parentOpenPracticeBadge(...)` for Svenska exist. Old strings ("Matteutmaningar…") do not exist. Shot `087_overview.png`.
2. `subjects_geographyAndEnglishNotUnderMath`:
   - Click `parent_subject_row_math`; it opens the Ämnen tab with Matematik selected. "Vad blir 5 + 7?" exists. "Vilken flagga har Peru?", "Klicka på Peru på kartan!" and "Vad betyder ordet \"dog\"?" do **not** exist.
   - Chip `parent_subject_chip_geography`: both geo prompts exist, and filter chips "Flaggor" and "Kartan" exist. Clicking "Kartan" hides the flag prompt.
   - Chip English: the English title exists.
   - Shots `087_subject_math.png`, `087_subject_geography.png`.
3. `subjects_paginationAndMastered`:
   - Svenska shows exactly 5 of the 15 words; the 6th most frequent word does not exist.
   - `parent_practice_show_more` has the text `parentShowMore(10)`. Click it, and all 15 exist.
   - `parent_mastered_toggle` shows the mastered word with a `parentMasteredSince(...)` text.
   - Shot `087_subject_swedish.png`.
4. `growth_showsWeeksWpmAndMilestones`:
   - Tab `parent_progress_tab_growth`. `parent_timeline_weeks` exists with 8 `parent_week_bar_*` nodes.
   - `parentWpmGrowth(28, 41)` exists (the seed is chosen to give exactly these values).
   - `milestoneText(STREAK, 7)`, `milestoneText(WORDS_MASTERED, 1)` and `milestoneText(STARTED, 0)` exist, scrolling and using `parent_milestones_show_more` if needed.
   - Shot `087_growth.png`.
5. `flagMistake_fromRealFlagChallenge_landsUnderGeography`:
   - Host `MathActivityScreen` for a geography flag level/task, as in `GeographyFlagChallengeTest`, with **the same lambdas as `LixoApp`**: `onLogMathError = { t, p, w, h -> repo.logMathError(id, t, p, w, h, subject = level.subject) }` and `onSolvedFirstTry = { _, p -> repo.markPracticeSolvedFirstTry(id, level.subject, p) }`.
   - Answer the first question wrong, then right.
   - Swap content (a `mutableStateOf` screen switch) to the dashboard host, unlock, and open Ämnen. Under Geografi/Flaggor the prompt exists; under Matematik it does not.
   - `waitUntil` the store has a row with `subject == GEOGRAPHY`.
6. `existingDashboardTestsStillPass`: covered by running the regression classes below. There is no separate method.

**Update** `.../verify/DatabaseMigrationTest.kt`: add `migrateFromV9_tagsPracticeSubjectsAndAddsMasteryColumns`.
- Build v9 tables (copy the v9 DDL and `identityHash` from `composeApp/schemas/.../9.json`) and insert `math_error_log` rows with `('flag', 'Vilken flagga har Peru?')`, `('map', 'Klicka på Peru på kartan!')`, `('word_problem', 'Vad betyder ordet "dog"?…')`, `('word_problem', 'Vilket ord saknas?…')` and `('addition', 'Vad blir 9 + 6?')`, plus a struggled word and a daily row. Set `PRAGMA user_version = 9`.
- Open with `createAndroidProfileStore` and assert:
  - The subjects are GEOGRAPHY, GEOGRAPHY, ENGLISH, SWEDISH and MATH.
  - `masteredAtEpochMillis == null`, and the struggled word's `firstEncounteredEpochMillis == lastEncounteredEpochMillis`.
  - The daily `readingWpmSum == 0`.
- The existing v1/v7/v8 tests must keep passing through the 9 to 10 chain.

Run (unlock with PIN 111111 first if needed):
```
ANDROID_SERIAL=emulator-5554 ./gradlew :androidApp:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.verify.ParentProgressDashboardTest,se.lixo.app.verify.DatabaseMigrationTest,se.lixo.app.verify.ParentDeleteProfileTest,se.lixo.app.verify.ParentRenameProfileTest,se.lixo.app.verify.ParentPrivacyLinkTest,se.lixo.app.verify.ProfileBackupTest,se.lixo.app.verify.GeographyFlagChallengeTest
```
Host and iOS: `./gradlew :composeApp:testAndroidHostTest :composeApp:compileKotlinIosSimulatorArm64`.

### Manual check (optional)
On a debug build: play a flag level and get one wrong, then play an English level. Open Förälder, unlock, and go to Översikt; all 4 subjects show. Matematik lists no flags or English words. Geografi has the Flaggor/Kartan filters. Replay the flag level and answer that flag right on the first try; under Geografi it moves to "Visa det som sitter nu". Utveckling shows this week's bar and "Första geografiövningen".

## Open questions
- **Historical daily counters can't be split.** Before 087, English and Swedish-bonus runs were added to `mathTasksCompleted`/`mathProblemsCompleted`, and `englishTasksCompleted` stayed 0. The plan leaves old days as they are; only new runs are correct. Mistake *logs* are backfilled by prompt prefix. Acceptable?
- **Mastery thresholds**: 2 fluent AI-mode reads for a word, and 1 first-try solve of the same prompt for a mistake. Tune?
- **Per-subject first-try accuracy trend** ("Matte: 62 % → 85 % rätt första försöket") would sell improvement well, but needs per-day per-subject answered/first-try counters. Left as a follow-up to keep this task shippable.
- **Retention**: `math_error_log` keeps one row per mistake occurrence forever. The UI groups and paginates, so it scales, but a future cap or compaction (e.g. merge rows per prompt) may be wanted.
