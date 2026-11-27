# 073 — AI reading: subtle countdown bubble from start that transforms into "Jag har läst klart"

**Type**: feature

**Goal**: Start an expected-reading-time countdown from the beginning of every AI-listening story (`ReadingMode.AI_LISTENING`) inside a small, subtle, semi-transparent pill bubble placed at the exact slot where `"Jag har läst klart"` appears. When the countdown reaches `0` — or immediately (`direkt`) if only the last paragraph/word remains unread — transform the bubble into the `"Jag har läst klart"` button so the child can always advance even if the AI listener fails.

## Context

- **Current AI fallback engine logic**: `composeApp/src/commonMain/kotlin/se/lixo/app/domain/engine/ForcedAlignmentEngine.kt:520-589`.
  - `isLastWordMissedCandidate(state, millisSinceLastWordAdvance)` (`:525-532`) currently only returns `true` when stalled on the final unread word for `LAST_WORD_MISSED_FALLBACK_DELAY_MS` (`4.5s`) or stalled at `>= 80%` progress (`LAST_PARAGRAPH_FALLBACK_MIN_PROGRESS`) for `LAST_PARAGRAPH_FALLBACK_DELAY_MS` (`6.0s`).
  - `creditMissedLastWord(state)` (`:541-568`) currently no-ops unless `isOnUnreadLastWord(state)` or `isNearEndFallbackEligible(state)` holds. If the microphone or STT fails earlier in the story (`< 80%` progress), `"Jag har läst klart"` never appears and the child has no way to finish the session without closing back to the map.
  - Note: when `onTick` (`:382-420`) runs for `>= 4.5s` without word progress, it marks the current cursor word `needsPractice = true` and adds it to `struggledWordsNormalized`. However, `creditMissedLastWord` (`:545-563`) already clears `needsPractice`, `heardText`, and `struggledWordsNormalized` for all unread words from `currentWordIndex` onwards while preserving any earlier skipped yellow words (`< currentWordIndex`).
- **Expected reading duration & balance constants**: `composeApp/src/commonMain/kotlin/se/lixo/app/domain/model/BalanceConfig.kt:26-63, 122-139`.
  - Each `CampaignLevel` carries `referenceWpm = BalanceConfig.referenceWpmForDifficulty(difficulty)` (`40..115` WPM across difficulties `1..6`, representing 1.0x reference reading tempo). Across the 40 bundled Swedish stories (`33..91` words in `Repositories.kt:1567-1608` / `seed_campaign_content.json`), `ceil(wordCount * 60.0 / referenceWpm)` yields `~39–62s` (`50s` on `level_1`).
  - All 40 bundled stories are single-block strings without `\n` breaks, while future/cloud stories may contain `\n` / `\n\n` paragraph breaks.
- **Reading UI**: `composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/reading/ReadingActivityScreen.kt:109-181, 359-367, 453-536`.
  - `startSession` is called at `:111` (initial remember) and `:361` (`"STARTA LÄSNING"` click).
  - The `250ms` tick loop (`:158-169`) already increments `sessionState.elapsedMillis` via `alignmentEngine.onTick(...)`.
  - When `sessionState.isCompleted` becomes `true` (AI heard every word), `:170-180` immediately stops STT and shows `LevelCompleteCard` — no extra button tap required.
  - When `sessionState.isAwaitingUnreadWords` is `true` (AI heard to the end of the story, `currentWordIndex >= words.size`, with earlier yellow words remaining), `:453-489` immediately shows the yellow-word banner and `"GÅ VIDARE"` (`READING_CONTINUE_WITH_YELLOW_BTN`).
  - Below `Spacer(Modifier.height(18.dp))` (`:491`), `:494-512` renders `LixoButton(variant = OUTLINE, height = 46.dp)` with `LixoStrings.READING_LAST_WORD_MISSED_BTN` (`"Jag har läst klart"`) when `isLastWordMissedCandidate` is `true`, and renders nothing beforehand.
  - Note: `ProfileSelectAndTutorialScreen.kt:543-570` is the onboarding tutorial and uses `"LÄS NÄSTA ORD"` + `"Hoppa över"` rather than `READING_LAST_WORD_MISSED_BTN`, so UI changes apply to `ReadingActivityScreen.kt`.
- **Strings**: `composeApp/src/commonMain/kotlin/se/lixo/app/ui/theme/LixoStrings.kt:76-78` (`READING_LAST_WORD_MISSED_BTN = "Jag har läst klart"`).
- **Existing tests affected**:
  - `composeApp/src/androidHostTest/kotlin/se/lixo/app/LixoEnginesTest.kt:2102-2216` (`lastWordMissed_candidateOnlyWhenStalledOnLastWord`, `creditMissedLastWord_noOpWhenNotOnLastWord`, `lastParagraphFallback_requiresMinProgressAndDelay`).
  - `androidApp/src/androidTest/kotlin/se/lixo/app/verify/ReadingLastWordFallbackTest.kt:181-249` (`fallbackHiddenAtStart_removedButtonsGone`, `fallbackAppearsWhenStuckOnLastWord_andFinishes`, `fallbackWithYellowWords_goesToYellowFlow`).

## Steps

1. **`BalanceConfig.kt` (`composeApp/src/commonMain/kotlin/se/lixo/app/domain/model/BalanceConfig.kt`)**:
   - Add `const val AI_EXPECTED_READING_MIN_SECONDS = 5` with KDoc ("Minimum floor in seconds for the expected AI-reading countdown so very short test/custom texts still show a brief countdown before unlocking 'Jag har läst klart'.").
   - Update KDocs on `LAST_PARAGRAPH_FALLBACK_MIN_PROGRESS` (`0.80f`) to note that reaching this progress threshold (or reaching the final paragraph of a multi-paragraph story, or the unread last word) unlocks `"Jag har läst klart"` immediately without waiting for the countdown or a stall delay. Remove or deprecate unused `LAST_WORD_MISSED_FALLBACK_DELAY_MS` / `LAST_PARAGRAPH_FALLBACK_DELAY_MS` if no longer referenced anywhere (check via `grep`).

2. **Expected reading countdown & immediate near-end unlock in `ForcedAlignmentEngine.kt` (`composeApp/src/commonMain/kotlin/se/lixo/app/domain/engine/ForcedAlignmentEngine.kt`)**:
   - Extend `ReadingAlignmentSessionState` (`:21-78`) with:
     - `val aiExpectedReadingMillis: Long = 0L`
     - `val lastParagraphStartWordIndex: Int? = null`
     - Computed property `val aiFallbackRemainingSeconds: Int`:
       ```kotlin
       val aiFallbackRemainingSeconds: Int
           get() {
               if (mode != ReadingMode.AI_LISTENING) return 0
               val remaining = (aiExpectedReadingMillis - elapsedMillis).coerceAtLeast(0L)
               return ((remaining + 999L) / 1000L).toInt()
           }
       ```
   - Add `fun calculateExpectedAiReadingMillis(wordCount: Int, referenceWpm: Int): Long`:
     - If `wordCount <= 0`, return `0L`.
     - Compute expected seconds at `referenceWpm`: `val safeWpm = max(1, referenceWpm)`, `val expectedSec = max(BalanceConfig.AI_EXPECTED_READING_MIN_SECONDS, ((wordCount * 60 + safeWpm - 1) / safeWpm))`, returning `expectedSec * 1000L`.
   - Add helper to detect multi-paragraph final-paragraph boundary in `startSession`:
     - Split `storyText.trim()` on `Regex("\\n\\s*\\n|\\n")` into non-blank paragraph strings, count whitespace-delimited words per paragraph; if `paragraphs.size >= 2`, set `lastParagraphStartWordIndex = paragraphs.dropLast(1).sumOf { countWords(it) }` (when `> 0`), else `null`.
   - Update `startSession` (`:101-124`) with a default parameter `referenceWpm: Int = BalanceConfig.referenceWpmForDifficulty(1)` so all existing callers continue compiling unchanged, and populate `aiExpectedReadingMillis = if (mode == ReadingMode.AI_LISTENING) calculateExpectedAiReadingMillis(tokens.size, referenceWpm) else 0L` and `lastParagraphStartWordIndex`.
   - Add `fun isAiFinishButtonVisible(state: ReadingAlignmentSessionState): Boolean` (and either delegate `isLastWordMissedCandidate` to it or replace callers cleanly):
     - Return `false` if `state.mode != ReadingMode.AI_LISTENING || state.isCompleted || state.isAwaitingUnreadWords || state.words.isEmpty()`.
     - Return `true` when **any** of the following holds:
       1. **Countdown finished**: `state.elapsedMillis >= state.aiExpectedReadingMillis` (`state.aiFallbackRemainingSeconds == 0`).
       2. **Unread last word reached**: `isOnUnreadLastWord(state)` (`currentWordIndex == words.lastIndex && !words.last().isCompleted`).
       3. **Only final paragraph / near-end missed/remaining**:
          - Single- or multi-paragraph progress threshold: `isNearEndFallbackEligible(state)` (`completedCount.toFloat() / words.size >= BalanceConfig.LAST_PARAGRAPH_FALLBACK_MIN_PROGRESS`), OR
          - Explicit final paragraph in multi-paragraph stories: `val lastParaIdx = state.lastParagraphStartWordIndex` is non-null, `lastParaIdx >= state.words.size / 2` (so a short 2-word title line doesn't unlock early), `state.currentWordIndex >= lastParaIdx`, and `state.words.take(lastParaIdx).count { it.isCompleted }.toFloat() / lastParaIdx >= BalanceConfig.LAST_PARAGRAPH_FALLBACK_MIN_PROGRESS`.
   - Update `creditMissedLastWord(state)` (`:541-568`) guard to `if (!isAiFinishButtonVisible(state)) return state`:
     - Keeps the existing loop from `state.currentWordIndex.coerceAtLeast(0)` to `words.lastIndex` that marks remaining words `isCompleted = true, needsPractice = false, heardText = null`, removes those cleared words from `struggledWordsNormalized` (unless an earlier occurrence before `currentWordIndex` still has `needsPractice = true`), and sets `isCompleted = allCompleted` / `isAwaitingUnreadWords = !allCompleted`.
     - Verify that if 0 words were heard (`currentWordIndex == 0`) and word 0 became yellow after the `4.5s` stuck-word prompt, calling `creditMissedLastWord` after `elapsedMillis >= aiExpectedReadingMillis` clears word 0's `needsPractice` and `struggledWordsNormalized`, completing the session cleanly without logging false struggled words.

3. **Strings & test tags in `LixoStrings.kt` (`composeApp/src/commonMain/kotlin/se/lixo/app/ui/theme/LixoStrings.kt`)**:
   - Add `fun readingAiFallbackCountdown(seconds: Int): String = "${seconds}s"` (matching `"0s / 55s"` and `"(15s)"` formatting on `ReadingActivityScreen`).
   - Keep `READING_LAST_WORD_MISSED_BTN = "Jag har läst klart"`.

4. **Subtle transparent countdown bubble & transformation in `ReadingActivityScreen.kt` (`composeApp/src/commonMain/kotlin/se/lixo/app/ui/screens/reading/ReadingActivityScreen.kt`)**:
   - Pass `referenceWpm = level.referenceWpm` to both `alignmentEngine.startSession(...)` calls (`:111` and `:361`).
   - At `:494-513`, when `!sessionState.isCompleted && sessionState.mode == ReadingMode.AI_LISTENING && !sessionState.isAwaitingUnreadWords`:
     - Compute `val showFinishButton = alignmentEngine.isAiFinishButtonVisible(sessionState)`.
     - Render a centered slot container (`Box(modifier = Modifier.fillMaxWidth().heightIn(min = 46.dp), contentAlignment = Alignment.Center)`) at the exact placement of `"Jag har läst klart"`, using `AnimatedContent(targetState = showFinishButton, transitionSpec = { (fadeIn(tween(220)) + scaleIn(initialScale = 0.92f, animationSpec = tween(220))) togetherWith (fadeOut(tween(150)) + scaleOut(targetScale = 0.92f, animationSpec = tween(150))) using SizeTransform(clip = false) })`:
       - When `showFinishButton == false` (counting down, `aiFallbackRemainingSeconds > 0`):
         Render a small, subtle, semi-transparent pill bubble:
         ```kotlin
         Box(
             modifier = Modifier
                 .testTag("reading_ai_countdown_bubble")
                 .clip(CircleShape)
                 .background(LixoColors.TextPrimary.copy(alpha = 0.05f))
                 .border(1.dp, LixoColors.Border.copy(alpha = 0.55f), CircleShape)
                 .padding(horizontal = 12.dp, vertical = 5.dp),
             contentAlignment = Alignment.Center
         ) {
             Text(
                 text = LixoStrings.readingAiFallbackCountdown(sessionState.aiFallbackRemainingSeconds),
                 style = MaterialTheme.typography.labelMedium,
                 color = LixoColors.TextMuted.copy(alpha = 0.85f)
             )
         }
         ```
       - When `showFinishButton == true` (countdown reached `0`, or immediate near-end / last-paragraph / last-word trigger):
         Render the existing `"Jag har läst klart"` `LixoButton`:
         ```kotlin
         LixoButton(
             onClick = {
                 sessionState = alignmentEngine.creditMissedLastWord(sessionState)
                 millisSinceLastWordAdvance = 0L
             },
             variant = LixoButtonVariant.OUTLINE,
             height = 46.dp,
             modifier = Modifier.fillMaxWidth()
         ) {
             Text(
                 text = LixoStrings.READING_LAST_WORD_MISSED_BTN,
                 style = MaterialTheme.typography.labelMedium,
                 color = LixoColors.Blue
             )
         }
         ```
     - Ensure that when `sessionState.isAwaitingUnreadWords == true`, neither the countdown bubble nor `"Jag har läst klart"` is rendered (since `"GÅ VIDARE"` is already shown immediately above).

## Tests / verification

**Host / unit tests** (`composeApp/src/androidHostTest/kotlin/se/lixo/app/LixoEnginesTest.kt`):
- Update existing `lastWordMissed_...`, `creditMissedLastWord_noOpWhenNotOnLastWord`, and `lastParagraphFallback_...` tests (`:2102-2216`) for the new immediate near-end / countdown rules.
- Add unit tests covering:
  1. `aiReadingCountdown_startsFromExpectedDuration_andUnlocksAtZero`: start AI session on a 40-word story with `referenceWpm = 40` -> `aiExpectedReadingMillis == 60_000L`, `aiFallbackRemainingSeconds == 60`, `isAiFinishButtonVisible == false`. After `onTick(59_000L)`, `aiFallbackRemainingSeconds == 1`, still `false` and `creditMissedLastWord` is a no-op. After `onTick(1_000L)` (`elapsedMillis == 60_000L`), `aiFallbackRemainingSeconds == 0`, `isAiFinishButtonVisible == true`.
  2. `aiReadingCountdown_zeroWordsHeard_completesWithoutFalseStruggledWords`: advance past `STUCK_WORD_PROMPT_DELAY_MS` (word 0 becomes yellow from stall) and then to `aiExpectedReadingMillis`; call `creditMissedLastWord` -> `isCompleted == true`, `words.none { it.needsPractice }`, `struggledWordsNormalized.isEmpty()`.
  3. `aiReadingCountdown_showsImmediatelyWhenNearEndOrLastParagraphMissed`:
     - Single-paragraph 10-word story: reading 7/10 words (70%) keeps `isAiFinishButtonVisible == false` while time remains; reading 8/10 words (80%) makes `isAiFinishButtonVisible == true` immediately at `elapsedMillis = 2_000L` (`millisSinceLastWordAdvance = 0L`).
     - Multi-paragraph story (`"Första stycket med sex enkla ord.\n\nAndra stycket med sex nya ord.\n\nSista stycket har sex ord."`, 18 words, `lastParagraphStartWordIndex = 12`, 12/18 = 66.7% < 80%): reading the first two paragraphs (12 words) makes `isAiFinishButtonVisible == true` immediately even though overall progress is 66.7% (< 80%).
- Run `./gradlew :composeApp:testAndroidHostTest` and `./gradlew :composeApp:compileKotlinIosSimulatorArm64`.

**Instrumented UI tests** (`androidApp/src/androidTest/kotlin/se/lixo/app/verify/ReadingLastWordFallbackTest.kt`):
- Update and expand `ReadingLastWordFallbackTest`:
  1. `countdownBubbleVisibleAtStart_andTransformsToFinishButtonAtZero`: start AI reading on `level_1` with silent STT (0 words heard) and `compose.mainClock.autoAdvance = false`. Assert `onNodeWithTag("reading_ai_countdown_bubble")` exists (`"50s"` on `level_1`), and `READING_LAST_WORD_MISSED_BTN`, `"Säg fel ord"`, `"Hoppa över ord"`, `"Läs hela meningen"` do not exist. Capture screenshot `073_ai_countdown_bubble_start`. Advance clock halfway (`25_000ms`) -> bubble now shows `"25s"` (or `"26s"`), button still absent. Advance past full expected duration (`26_000ms` more) -> `onNodeWithTag("reading_ai_countdown_bubble")` does not exist, `onNodeWithText(LixoStrings.READING_LAST_WORD_MISSED_BTN)` exists at the same spot. Capture screenshot `073_ai_countdown_transformed_button`. Click it -> `onFinishReadingSession` is called with `struggledWordsToLog.isEmpty()`.
  2. `finishButtonAppearsImmediatelyWhenOnlyLastWordOrParagraphMissed`: emit tokens for `>= 80%` of `level_1` words (or `f.words.dropLast(1)`), do **not** advance past any stall delay -> assert `onNodeWithTag("reading_ai_countdown_bubble")` is immediately gone and `onNodeWithText(LixoStrings.READING_LAST_WORD_MISSED_BTN)` exists immediately (`visas direkt`). Click it and assert session finishes cleanly.
  3. `fallbackWithYellowWords_goesToYellowFlow_andHidesBubble`: skip one middle word, read to the last word, click `"Jag har läst klart"` immediately -> assert `READING_CONTINUE_WITH_YELLOW_BTN.uppercase()` exists and neither `reading_ai_countdown_bubble` nor `READING_LAST_WORD_MISSED_BTN` exists.
- Run on Pixel 10 emulator (`emulator-5554`, unlock PIN `111111` first if locked):
  `ANDROID_SERIAL=emulator-5554 ./gradlew :androidApp:connectedDebugAndroidTest -Pandroid.injected.androidTest.leaveApksInstalledAfterRun=true -Pandroid.testInstrumentationRunnerArguments.class=se.lixo.app.verify.ReadingLastWordFallbackTest,se.lixo.app.verify.ManualReadingDelayTest,se.lixo.app.verify.HeardWordPopupTest`

## Open questions

- **Expected reading time formula**: The plan computes expected story duration from actual story length and the level's reference reading speed (`ceil(wordCount * 60 / level.referenceWpm)`, ~40–62s across the 40 bundled stories, `50s` on `level_1`). If you instead want the countdown to match `level.timeRequirementSeconds` (`55s..105s`, shown in the top-right `"0s / 55s"` badge), replace `calculateExpectedAiReadingMillis` with `level.timeRequirementSeconds * 1000L`.
- **Stars/rewards when finishing via countdown with `< 80%` AI-heard words**: Tapping `"Jag har läst klart"` after the countdown hits `0` uses the normal AI scoring (`evaluateSessionScore`, so finishing right around `referenceWpm` awards normal AI stars/gifts without punishing the child for a broken mic). If a low-progress countdown skip (`< 80%` heard) should instead cap stars like Manual Mode, clarify before running the task.
