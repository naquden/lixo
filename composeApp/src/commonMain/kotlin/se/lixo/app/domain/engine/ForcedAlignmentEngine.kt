package se.lixo.app.domain.engine

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import se.lixo.app.domain.model.BalanceConfig
import se.lixo.app.domain.model.ReadingMode
import se.lixo.app.platform.RecognizedSpeechToken

data class StoryWordToken(
    val index: Int,
    val displayText: String,
    val normalizedText: String,
    val isCompleted: Boolean = false,
    val needsPractice: Boolean = false,
    val heardText: String? = null,
    val aliases: List<String> = emptyList(),
    val isProperNoun: Boolean = false
)

data class ReadingAlignmentSessionState(
    val mode: ReadingMode,
    val isTimedChallenge: Boolean,
    val words: List<StoryWordToken>,
    val currentWordIndex: Int = 0,
    val isWordStuckSupportVisible: Boolean = false,
    val struggledWordsNormalized: Set<String> = emptySet(),
    val elapsedMillis: Long = 0L,
    val manualModeMinRequiredMillis: Long = 0L,
    val aiExpectedReadingMillis: Long = 0L,
    val lastParagraphStartWordIndex: Int? = null,
    val isCompleted: Boolean = false,
    val isAwaitingUnreadWords: Boolean = false,
    val unmatchedSinceAdvance: List<String> = emptyList(),
    val lastSpokenTokenMatched: Boolean = false,
    val recentlySkippedWordIndices: Set<Int> = emptySet()
) {
    val progressFraction: Float
        get() = if (words.isEmpty()) 1f else (currentWordIndex.toFloat() / words.size.toFloat()).coerceIn(0f, 1f)

    val currentWord: StoryWordToken?
        get() = words.getOrNull(currentWordIndex)

    /** Whole seconds remaining on the AI expected-reading countdown (0 when ready or not AI mode). */
    val aiFallbackRemainingSeconds: Int
        get() {
            if (mode != ReadingMode.AI_LISTENING) return 0
            val remaining = (aiExpectedReadingMillis - elapsedMillis).coerceAtLeast(0L)
            return ((remaining + 999L) / 1000L).toInt()
        }

    /**
     * Manual Reading Mode rule (`project.md` §2):
     * "Knappen inaktiv tills rimlig lästid passerat (baserat på textlängd); synlig 'laddning'"
     * Since 017 the wait is a fixed BalanceConfig.MANUAL_MODE_UNLOCK_SECONDS, not text-length based.
     */
    val manualModeButtonChargeFraction: Float
        get() {
            if (mode != ReadingMode.MANUAL) return 1f
            if (manualModeMinRequiredMillis <= 0L) return 1f
            return (elapsedMillis.toFloat() / manualModeMinRequiredMillis.toFloat()).coerceIn(0f, 1f)
        }

    /** Whole seconds left before the manual "done" button unlocks (0 when ready). */
    val manualModeRemainingSeconds: Int
        get() {
            if (mode != ReadingMode.MANUAL) return 0
            val remaining = (manualModeMinRequiredMillis - elapsedMillis).coerceAtLeast(0L)
            return ((remaining + 999L) / 1000L).toInt()
        }

    val isManualCompleteButtonEnabled: Boolean
        get() = mode == ReadingMode.MANUAL && elapsedMillis >= manualModeMinRequiredMillis

    /**
     * The upcoming unread normalized words from the reading cursor, used as the speech
     * recognizer's "expected phrase" bias hint. Falls back to the unread yellow words when the
     * cursor has reached the end but there are still yellow words to go back and read.
     */
    val upcomingWordsForStt: List<String>
        get() {
            val fromCursor = words.drop(currentWordIndex).filter { !it.isCompleted }.map { it.normalizedText }
            if (fromCursor.isNotEmpty()) return fromCursor
            return words.filter { !it.isCompleted }.map { it.normalizedText }.distinct()
        }

    /** The full expected vocabulary for this story (normalized words, original-case proper nouns, and aliases). */
    val sttExpectedWords: List<String>
        get() = words.flatMap { token ->
            val cleanDisplay = token.displayText.trim { !it.isLetterOrDigit() }
            buildList {
                add(token.normalizedText)
                if (cleanDisplay.isNotBlank() && cleanDisplay != token.normalizedText) {
                    add(cleanDisplay)
                }
                addAll(token.aliases)
            }
        }.filter { it.isNotBlank() }.distinct()
}

data class ReadingScoreResult(
    val starsEarned: Int,
    val achievedWpm: Int,
    val referenceWpm: Int,
    val eligibleForGift: Boolean,
    val eligibleForPronunciationAchievement: Boolean,
    val eligibleForTimedChallengeReward: Boolean,
    val struggledWordsToLog: List<String>,
    /** Total words in the session (doc/plans/087: "ord lästa"). */
    val wordCount: Int = 0,
    /** AI mode only: words read without needing practice, used for "sitter nu" (doc/plans/087). */
    val fluentWordsNormalized: Set<String> = emptySet()
)

/**
 * Forced Alignment Engine (`project.md` §2 "AI-Läsassistent & Realtime Highlighting (Kärn-USP)"):
 * - Matches real-time recognized speech against a known story sequence (not open-ended STT guessing).
 * - Tolerates flaky child STT via phonetic normalization and Levenshtein similarity.
 * - Never harshly fails a child: offers positive support (listen, syllables, dictionary, or skip without penalty)
 *   and logs struggled words locally for the Parent View.
 * - Enforces all Manual Reading Mode rules (mode locked at start, minimum read duration timer, max 1 star,
 *   no gifts, no pronunciation achievements, no timed challenges, no word logs).
 */
class ForcedAlignmentEngine {

    fun startSession(
        storyText: String,
        mode: ReadingMode,
        isTimedChallengeRequested: Boolean,
        wordAliases: Map<String, List<String>> = BalanceConfig.STT_WORD_ALIASES,
        referenceWpm: Int = BalanceConfig.referenceWpmForDifficulty(1)
    ): ReadingAlignmentSessionState {
        // Timed challenges in reading require AI mode (project.md §2 "Tidsuppdrag i läsning kräver AI-läge")
        val effectiveTimedChallenge = isTimedChallengeRequested && mode == ReadingMode.AI_LISTENING

        val tokens = tokenizeStory(storyText, wordAliases)
        val minManualMillis = calculateMinimumManualReadingMillis()
        val expectedAiMillis = if (mode == ReadingMode.AI_LISTENING) {
            calculateExpectedAiReadingMillis(tokens.size, referenceWpm)
        } else {
            0L
        }
        val lastParagraphStartIdx = detectLastParagraphStartWordIndex(storyText)

        return ReadingAlignmentSessionState(
            mode = mode,
            isTimedChallenge = effectiveTimedChallenge,
            words = tokens,
            currentWordIndex = 0,
            isWordStuckSupportVisible = false,
            struggledWordsNormalized = emptySet(),
            elapsedMillis = 0L,
            manualModeMinRequiredMillis = minManualMillis,
            aiExpectedReadingMillis = expectedAiMillis,
            lastParagraphStartWordIndex = lastParagraphStartIdx,
            isCompleted = tokens.isEmpty()
        )
    }

    fun calculateExpectedAiReadingMillis(wordCount: Int, referenceWpm: Int): Long {
        if (wordCount <= 0) return 0L
        val safeWpm = max(1, referenceWpm)
        val expectedSec = ((wordCount * 60 + safeWpm - 1) / safeWpm).coerceIn(
            BalanceConfig.AI_EXPECTED_READING_MIN_SECONDS,
            BalanceConfig.AI_EXPECTED_READING_MAX_SECONDS
        )
        return expectedSec * 1000L
    }

    private fun detectLastParagraphStartWordIndex(storyText: String): Int? {
        val paragraphs = storyText
            .trim()
            .split(Regex("\\n\\s*\\n|\\n"))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (paragraphs.size < 2) return null
        val wordsBeforeLast = paragraphs.dropLast(1).sumOf { para ->
            para.split(Regex("\\s+")).count { it.isNotBlank() }
        }
        return wordsBeforeLast.takeIf { it > 0 }
    }

    fun tokenizeStory(
        storyText: String,
        wordAliases: Map<String, List<String>> = BalanceConfig.STT_WORD_ALIASES
    ): List<StoryWordToken> {
        val raws = storyText
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        return raws.mapIndexed { idx, raw ->
            val norm = normalizeForAlignment(raw)
            StoryWordToken(
                index = idx,
                displayText = raw,
                normalizedText = norm,
                aliases = wordAliases[norm].orEmpty(),
                isProperNoun = isProperNounAt(raws, idx, norm)
            )
        }
    }

    /**
     * True when the raw token at [idx] (already [normalizeForAlignment]d into [norm]) is a proper
     * noun / name: capitalized and not sentence-initial. Used to loosen matching for names and
     * invented words the recognizer can't pronounce (e.g. "Lixo").
     */
    private fun isProperNounAt(raws: List<String>, idx: Int, norm: String): Boolean {
        if (idx == 0) return false
        if (norm.length < 2) return false
        val firstLetter = raws[idx].firstOrNull { it.isLetter() } ?: return false
        if (!firstLetter.isUpperCase()) return false
        val prevNorm = normalizeForAlignment(raws[idx - 1])
        if (prevNorm.isEmpty()) return false
        val prevLastChar = raws[idx - 1].trimEnd { it in "\"'”’»)" }.lastOrNull()
        if (prevLastChar != null && prevLastChar in ".!?…:") return false
        return true
    }

    fun calculateMinimumManualReadingMillis(): Long = BalanceConfig.MANUAL_MODE_UNLOCK_SECONDS * 1000L

    /**
     * Processes a batch of incoming STT tokens against the active story sequence using
     * a sliding lookahead window (`BalanceConfig.STT_LOOKAHEAD_WINDOW_WORDS`).
     */
    fun processRecognizedTokens(
        state: ReadingAlignmentSessionState,
        spokenTokens: List<RecognizedSpeechToken>,
        confidenceThreshold: Float = BalanceConfig.STT_WORD_MATCH_CONFIDENCE_THRESHOLD
    ): ReadingAlignmentSessionState {
        // Mode switch mid-session is disallowed; Manual mode ignores STT tokens
        if (state.mode != ReadingMode.AI_LISTENING || state.isCompleted) return state

        val workingWords = state.words.toMutableList()
        var cursor = state.currentWordIndex
        var clearedStuck = state.isWordStuckSupportVisible
        var struggled = state.struggledWordsNormalized
        val pending = state.unmatchedSinceAdvance.toMutableList()
        var lastMatched = state.lastSpokenTokenMatched
        var recentlySkipped = state.recentlySkippedWordIndices

        fun removeStruggledIfCleared(norm: String) {
            if (workingWords.none { it.needsPractice && it.normalizedText == norm }) {
                struggled = struggled - norm
            }
        }

        for (spoken in spokenTokens) {
            val spokenNorm = normalizeForAlignment(spoken.normalizedWord.ifBlank { spoken.rawWord })
            if (spokenNorm.isEmpty()) continue

            val candidates = (listOf(spokenNorm) + spoken.alternatives.map { normalizeForAlignment(it) })
                .filter { it.isNotEmpty() }
                .distinct()

            val mergedThreshold = max(confidenceThreshold, BalanceConfig.STT_MERGED_WORDS_THRESHOLD)

            fun matchesPrevPlusCursorMerge(): Boolean {
                if (cursor <= 0 || cursor >= workingWords.size) return false
                val prevWord = workingWords[cursor - 1]
                val currWord = workingWords[cursor]
                if (!prevWord.isCompleted || currWord.isCompleted) return false
                return candidates.any {
                    matchesMergedWords(it, prevWord, currWord, spoken.confidence, mergedThreshold)
                } && !matchesUpcomingStrict(candidates, workingWords, cursor, spoken.confidence, confidenceThreshold)
            }

            var rescueOnly = false
            if (spoken.replacesPreviousCount > 0) {
                val pendingSizeBeforePop = pending.size
                if (!lastMatched) {
                    val toPop = min(spoken.replacesPreviousCount, pending.size)
                    repeat(toPop) { pending.removeAt(pending.lastIndex) }
                    if (cursor < workingWords.size && workingWords[cursor].needsPractice) {
                        workingWords[cursor] = workingWords[cursor].copy(
                            heardText = pending.joinToString(" ").ifBlank { null }
                        )
                    }
                }
                val replacesMatchedTokens = lastMatched || spoken.replacesPreviousCount > pendingSizeBeforePop
                if (replacesMatchedTokens) {
                    if (matchesPrevPlusCursorMerge()) {
                        workingWords[cursor] = workingWords[cursor].copy(isCompleted = true)
                        clearedStuck = false
                        cursor = (cursor + 1 until workingWords.size).firstOrNull { !workingWords[it].isCompleted }
                            ?: workingWords.size
                        pending.clear()
                        recentlySkipped = emptySet()
                        lastMatched = true
                        continue
                    }
                    if (recentlySkipped.isEmpty()) continue
                    rescueOnly = true
                }
            } else if (spoken.isRetroactiveRevision) {
                val hasUnreadYellow = workingWords.any { it.needsPractice && !it.isCompleted }
                if (!hasUnreadYellow && pending.isEmpty()) continue
                rescueOnly = true
            }

            if (rescueOnly) {
                // Retroactive in-utterance rescoring or final N-best enrichment: rescue a skipped
                // yellow word (healing recently-skipped ones cleanly to green) or an unadvanced
                // cursor word, without ever advancing lookahead or double-crediting.
                var rescuedIndex = -1
                val yellowOrder = workingWords.indices.sortedByDescending { it in recentlySkipped }
                rescueLoop@ for (cand in candidates) {
                    for (i in yellowOrder) {
                        val candidateWord = workingWords[i]
                        if (!candidateWord.needsPractice || candidateWord.isCompleted) continue
                        if (matchesWord(cand, candidateWord, spoken.confidence, confidenceThreshold, false)) {
                            rescuedIndex = i
                            break@rescueLoop
                        }
                    }
                }
                if (rescuedIndex != -1) {
                    val target = workingWords[rescuedIndex]
                    if (rescuedIndex in recentlySkipped) {
                        workingWords[rescuedIndex] = target.copy(
                            isCompleted = true,
                            needsPractice = false,
                            heardText = null
                        )
                        recentlySkipped = recentlySkipped - rescuedIndex
                        removeStruggledIfCleared(target.normalizedText)
                    } else {
                        workingWords[rescuedIndex] = target.copy(isCompleted = true)
                    }
                    continue
                }

                if (spoken.isRetroactiveRevision && pending.isNotEmpty()) {
                    val cursorToken = workingWords.getOrNull(cursor)
                    if (cursorToken != null &&
                        candidates.any { matchesWord(it, cursorToken, spoken.confidence, confidenceThreshold, false) }
                    ) {
                        workingWords[cursor] = cursorToken.copy(isCompleted = true)
                        clearedStuck = false
                        cursor = (cursor + 1 until workingWords.size).firstOrNull { !workingWords[it].isCompleted }
                            ?: workingWords.size
                        pending.clear()
                        recentlySkipped = emptySet()
                        lastMatched = true
                    }
                }
                continue
            }

            // 1. The current cursor word takes priority: a child correctly reading the word they're
            // actually on must never be credited to an earlier yellow word just because it repeats
            // elsewhere in the story (e.g. "en", "i", "och"). Also supports 2-token compound joins
            // (e.g. "sol" + "ljus" for "solljus") when STT splits a compound word across tokens.
            val cursorToken = workingWords.getOrNull(cursor)
            val directCursorMatched = cursorToken != null && (
                candidates.any { matchesWord(it, cursorToken, spoken.confidence, confidenceThreshold, false) } ||
                    (
                        candidates.any { matchesWord(it, cursorToken, spoken.confidence, confidenceThreshold, true) } &&
                            !matchesUpcomingStrict(candidates, workingWords, cursor, spoken.confidence, confidenceThreshold)
                        )
                )
            val prevPendingNorm = pending.lastOrNull()?.let { normalizeForAlignment(it) }.orEmpty()
            val compoundThreshold = max(confidenceThreshold, BalanceConfig.STT_COMPOUND_JOIN_THRESHOLD)
            val compoundCursorMatched = !directCursorMatched &&
                cursorToken != null &&
                cursorToken.normalizedText.length >= 4 &&
                prevPendingNorm.length >= 2 &&
                candidates.any { cand ->
                    cand.length >= 2 &&
                        (prevPendingNorm.length + cand.length) <= cursorToken.normalizedText.length + 3 &&
                        matchesWord(prevPendingNorm + cand, cursorToken, spoken.confidence, compoundThreshold, false)
                }

            val prevPlusCursorMergedMatched = !directCursorMatched &&
                !compoundCursorMatched &&
                matchesPrevPlusCursorMerge()

            if (directCursorMatched || compoundCursorMatched || prevPlusCursorMergedMatched) {
                workingWords[cursor] = workingWords[cursor].copy(isCompleted = true)
                clearedStuck = false
                cursor = (cursor + 1 until workingWords.size).firstOrNull { !workingWords[it].isCompleted }
                    ?: workingWords.size
                pending.clear()
                recentlySkipped = emptySet()
                lastMatched = true
                continue
            }

            // Symmetric to compoundCursorMatched: 1 STT token merging 2 consecutive unread story
            // words (e.g. "mjölbladen" or "görbladen" for "gör" + "bladen").
            val forwardTwoWordMergedMatched = cursorToken != null &&
                cursor + 1 < workingWords.size &&
                !workingWords[cursor + 1].isCompleted &&
                candidates.any {
                    matchesMergedWords(it, cursorToken, workingWords[cursor + 1], spoken.confidence, mergedThreshold)
                } &&
                !matchesUpcomingStrict(candidates, workingWords, cursor, spoken.confidence, confidenceThreshold)

            if (forwardTwoWordMergedMatched) {
                workingWords[cursor] = workingWords[cursor].copy(isCompleted = true)
                workingWords[cursor + 1] = workingWords[cursor + 1].copy(isCompleted = true)
                clearedStuck = false
                cursor = (cursor + 2 until workingWords.size).firstOrNull { !workingWords[it].isCompleted }
                    ?: workingWords.size
                pending.clear()
                recentlySkipped = emptySet()
                lastMatched = true
                continue
            }

            // 2. The child can go back and read an earlier yellow (needsPractice, unread) word at any time.
            var yellowMatchedIndex = -1
            outer@ for (cand in candidates) {
                for (i in workingWords.indices) {
                    val candidateWord = workingWords[i]
                    if (!candidateWord.needsPractice || candidateWord.isCompleted) continue
                    if (matchesWord(cand, candidateWord, spoken.confidence, confidenceThreshold, false)) {
                        yellowMatchedIndex = i
                        break@outer
                    }
                }
            }
            if (yellowMatchedIndex != -1) {
                val target = workingWords[yellowMatchedIndex]
                if (yellowMatchedIndex in recentlySkipped && spoken.replacesPreviousCount > 0) {
                    workingWords[yellowMatchedIndex] = target.copy(
                        isCompleted = true,
                        needsPractice = false,
                        heardText = null
                    )
                    recentlySkipped = recentlySkipped - yellowMatchedIndex
                    removeStruggledIfCleared(target.normalizedText)
                } else {
                    // Keep needsPractice so it still shows up (soft yellow) as "read, but was flagged" in review.
                    workingWords[yellowMatchedIndex] = target.copy(isCompleted = true)
                }
                pending.clear()
                lastMatched = true
                continue
            }

            // 3. Lookahead: the child may have skipped ahead past the cursor word.
            var matchedIndex = -1
            if (cursor < workingWords.size) {
                val maxLookaheadIndex = min(
                    workingWords.size - 1,
                    cursor + BalanceConfig.STT_LOOKAHEAD_WINDOW_WORDS - 1
                )

                lookahead@ for (cand in candidates) {
                    for (candidateIdx in (cursor + 1)..maxLookaheadIndex) {
                        if (matchesLookaheadWord(cand, workingWords[candidateIdx], cursorToken, spoken, confidenceThreshold)) {
                            matchedIndex = candidateIdx
                            break@lookahead
                        }
                    }
                }
            }

            if (matchedIndex != -1) {
                // Words between the cursor and the match were skipped over (misread/not heard/swallowed): flag
                // them yellow, but they stay unread (not completed) so the child is never blocked. A short word
                // the recognizer heard nothing for is silently credited instead (B).
                val newlySkipped = mutableSetOf<Int>()
                if (matchedIndex > cursor) {
                    val skipped = matchedIndex - cursor
                    for (i in cursor until matchedIndex) {
                        val off = i - cursor
                        val w = workingWords[i]
                        val heard = if (off == skipped - 1 && pending.size > skipped) {
                            pending.drop(off).joinToString(" ")
                        } else {
                            pending.getOrNull(off)
                        }
                        if (heard == null && !w.needsPractice && w.normalizedText.length <= BalanceConfig.STT_SHORT_WORD_MAX_LETTERS) {
                            workingWords[i] = w.copy(isCompleted = true)
                            continue
                        }
                        if (!w.needsPractice) {
                            newlySkipped.add(i)
                        }
                        workingWords[i] = w.copy(
                            needsPractice = true,
                            heardText = heard ?: w.heardText
                        )
                        struggled = struggled + workingWords[i].normalizedText
                    }
                }
                workingWords[matchedIndex] = workingWords[matchedIndex].copy(isCompleted = true)
                clearedStuck = false
                // Cursor advances to the next word that still needs to be read (skipping already-completed ones).
                cursor = (matchedIndex + 1 until workingWords.size).firstOrNull { !workingWords[it].isCompleted }
                    ?: workingWords.size
                pending.clear()
                recentlySkipped = newlySkipped
                lastMatched = true
            } else {
                // Ignore a late echo/merge of the two already-completed words right before the
                // cursor (e.g. "mjölbladen" after "gör" + "bladen" were already matched) so it
                // never pollutes pending / "Jag hörde" on the next cursor word.
                val isCompletedPairEcho = cursor >= 2 &&
                    workingWords[cursor - 2].isCompleted &&
                    workingWords[cursor - 1].isCompleted &&
                    candidates.any {
                        matchesMergedWords(
                            it,
                            workingWords[cursor - 2],
                            workingWords[cursor - 1],
                            spoken.confidence,
                            mergedThreshold
                        )
                    }
                if (isCompletedPairEcho) continue

                pending.add(spoken.rawWord.trim().ifBlank { spokenNorm })
                while (pending.size > BalanceConfig.STT_HEARD_TEXT_BUFFER_MAX_WORDS) {
                    pending.removeAt(0)
                }
                if (cursor < workingWords.size && workingWords[cursor].needsPractice) {
                    workingWords[cursor] = workingWords[cursor].copy(heardText = pending.joinToString(" "))
                }
                lastMatched = false
            }
        }

        val allCompleted = workingWords.all { it.isCompleted }
        val reachedEnd = cursor >= workingWords.size
        return state.copy(
            words = workingWords,
            currentWordIndex = cursor,
            isWordStuckSupportVisible = if (allCompleted) false else clearedStuck,
            struggledWordsNormalized = struggled,
            isCompleted = allCompleted,
            isAwaitingUnreadWords = reachedEnd && !allCompleted,
            unmatchedSinceAdvance = pending.toList(),
            lastSpokenTokenMatched = lastMatched,
            recentlySkippedWordIndices = if (allCompleted) emptySet() else recentlySkipped
        )
    }

    /**
     * Shared similarity check used by the cursor, yellow-word, and lookahead match passes in
     * [processRecognizedTokens]: true when the spoken token is close enough (raw or confidence-weighted)
     * to the target word.
     */
    private fun isMatch(
        spokenNorm: String,
        targetNorm: String,
        confidence: Float,
        confidenceThreshold: Float,
        lenientShort: Boolean = false
    ): Boolean {
        val similarity = computeSwedishPhoneticSimilarity(spokenNorm, targetNorm)
        val weightedScore = similarity * confidence.coerceIn(0.6f, 1.0f)
        if (similarity >= confidenceThreshold || weightedScore >= confidenceThreshold) return true
        return lenientShort &&
            targetNorm.length <= BalanceConfig.STT_SHORT_WORD_MAX_LETTERS &&
            similarity >= BalanceConfig.STT_SHORT_WORD_LENIENT_THRESHOLD
    }

    /**
     * Matches a spoken (already normalized) word against a story [token], applying the
     * proper-noun threshold, alias list, and (only at the cursor) the loose proper-noun
     * first-letter rule.
     */
    private fun matchesWord(
        spokenNorm: String,
        token: StoryWordToken,
        confidence: Float,
        threshold: Float,
        lenientShort: Boolean
    ): Boolean {
        val effective = if (token.isProperNoun) min(threshold, BalanceConfig.STT_PROPER_NOUN_THRESHOLD) else threshold
        if (isMatch(spokenNorm, token.normalizedText, confidence, effective, lenientShort)) return true
        if (token.aliases.any { isMatch(spokenNorm, it, confidence, effective, false) }) return true
        if (lenientShort && token.isProperNoun && isLooseProperNounMatch(spokenNorm, token.normalizedText)) return true
        return false
    }

    /**
     * Matches a single spoken token against the concatenation of two consecutive story words
     * (e.g. `"mjölbladen"` or `"görbladen"` for `"gör"` + `"bladen"`). Requires the spoken token
     * to be strictly longer than each individual word so a single-word utterance (e.g. `"bladen"`
     * skipping `"gör"`) can never credit both words.
     */
    private fun matchesMergedWords(
        spokenNorm: String,
        first: StoryWordToken,
        second: StoryWordToken,
        confidence: Float,
        threshold: Float
    ): Boolean {
        val firstNorm = first.normalizedText
        val secondNorm = second.normalizedText
        if (firstNorm.isEmpty() || secondNorm.isEmpty()) return false
        val merged = firstNorm + secondNorm
        if (merged.length < 4) return false
        if (spokenNorm.length <= firstNorm.length || spokenNorm.length <= secondNorm.length) return false
        if (spokenNorm.length < merged.length - 2 || spokenNorm.length > merged.length + 3) return false
        return isMatch(spokenNorm, merged, confidence, threshold, lenientShort = false)
    }

    /**
     * Cursor-only loose fallback for proper nouns: same folded first letter and length within 2,
     * e.g. "bå" for "bo". Must never run outside the cursor pass, or it would steal a later
     * occurrence of a name from the word actually being read (see [matchesUpcomingStrict]).
     */
    private fun isLooseProperNounMatch(spoken: String, target: String): Boolean {
        if (spoken.length < 2) return false
        val foldedSpoken = foldSwedishPhonetics(spoken)
        val foldedTarget = foldSwedishPhonetics(target)
        if (foldedSpoken.isEmpty() || foldedTarget.isEmpty()) return false
        if (foldedSpoken[0] != foldedTarget[0]) return false
        return kotlin.math.abs(spoken.length - target.length) <= 2
    }

    /**
     * Stricter matching gate for lookahead skips (`candidateIdx > cursor`) so mid-word partial
     * prefixes (`"ta"` while starting `"tätt"`, `"et"` before `"ett"`, `"sol"` before `"solljus"`)
     * do not falsely jump onto upcoming short words and flag the cursor word yellow.
     */
    private fun matchesLookaheadWord(
        spokenNorm: String,
        targetToken: StoryWordToken,
        cursorToken: StoryWordToken?,
        spoken: RecognizedSpeechToken,
        baseThreshold: Float
    ): Boolean {
        if (spoken.isPartialTail && cursorToken != null) {
            val foldedSpoken = foldSwedishPhonetics(spokenNorm)
            val foldedCursor = foldSwedishPhonetics(cursorToken.normalizedText)
            if (spokenNorm.length < cursorToken.normalizedText.length &&
                (cursorToken.normalizedText.startsWith(spokenNorm) ||
                    (foldedSpoken.length >= 2 && foldedCursor.startsWith(foldedSpoken)))
            ) {
                return false
            }
        }

        val targetLen = targetToken.normalizedText.length
        if (targetLen <= BalanceConfig.STT_SHORT_WORD_MAX_LETTERS) {
            val shortThreshold = max(baseThreshold, BalanceConfig.STT_LOOKAHEAD_SHORT_WORD_THRESHOLD)
            return matchesWord(spokenNorm, targetToken, spoken.confidence, shortThreshold, lenientShort = false)
        }

        if (spoken.isPartialTail) {
            if (spokenNorm.length < 3) return false
            val tailThreshold = max(baseThreshold, BalanceConfig.STT_LOOKAHEAD_PARTIAL_TAIL_THRESHOLD)
            return matchesWord(spokenNorm, targetToken, spoken.confidence, tailThreshold, lenientShort = false)
        }

        return matchesWord(spokenNorm, targetToken, spoken.confidence, baseThreshold, lenientShort = false)
    }

    /**
     * True when any of [candidates] already strictly matches (non-lenient) one of the upcoming
     * lookahead-window words beyond the cursor. Guards the lenient cursor match from stealing a
     * word that clearly belongs further ahead (e.g. "läser" must not credit a lenient-matched
     * "Lixo" at the cursor when "läser" is really the next story word).
     */
    private fun matchesUpcomingStrict(
        candidates: List<String>,
        words: List<StoryWordToken>,
        cursor: Int,
        confidence: Float,
        threshold: Float
    ): Boolean {
        val maxIdx = min(words.size - 1, cursor + BalanceConfig.STT_LOOKAHEAD_WINDOW_WORDS - 1)
        for (idx in (cursor + 1)..maxIdx) {
            val word = words[idx]
            if (candidates.any { matchesWord(it, word, confidence, threshold, false) }) return true
        }
        return false
    }

    /**
     * Advances timer and checks if the child has hesitated on the current word long enough
     * to surface gentle reading support.
     */
    fun onTick(
        state: ReadingAlignmentSessionState,
        deltaMillis: Long,
        millisSinceLastWordAdvance: Long
    ): ReadingAlignmentSessionState {
        if (state.isCompleted) return state
        val nextElapsed = state.elapsedMillis + max(0L, deltaMillis)
        val showSupport = state.mode == ReadingMode.AI_LISTENING &&
            millisSinceLastWordAdvance >= BalanceConfig.STUCK_WORD_PROMPT_DELAY_MS
        val nextStruggled = if (showSupport && state.currentWord != null) {
            state.struggledWordsNormalized + state.currentWord!!.normalizedText
        } else {
            state.struggledWordsNormalized
        }

        // Hesitation only flags the word yellow (still has to be read); it never skips it.
        val nextWords = if (showSupport && state.currentWord != null) {
            state.words.mapIndexed { idx, word ->
                if (idx == state.currentWordIndex) {
                    word.copy(
                        needsPractice = true,
                        heardText = word.heardText
                            ?: state.unmatchedSinceAdvance.joinToString(" ").ifBlank { null }
                    )
                } else {
                    word
                }
            }
        } else {
            state.words
        }

        return state.copy(
            words = nextWords,
            elapsedMillis = nextElapsed,
            isWordStuckSupportVisible = showSupport || state.isWordStuckSupportVisible,
            struggledWordsNormalized = nextStruggled,
            recentlySkippedWordIndices = if (showSupport) {
                state.recentlySkippedWordIndices - state.currentWordIndex
            } else {
                state.recentlySkippedWordIndices
            }
        )
    }

    /**
     * Completes reading in Manual Mode (`project.md` §2: "Barnet läser själv och trycker 'Jag har läst klart'").
     * Only succeeds once the minimum reading time has elapsed.
     */
    fun tryCompleteManualReading(state: ReadingAlignmentSessionState): ReadingAlignmentSessionState {
        if (state.mode != ReadingMode.MANUAL) return state
        if (!state.isManualCompleteButtonEnabled) return state

        val completedWords = state.words.map { it.copy(isCompleted = true) }
        return state.copy(
            words = completedWords,
            currentWordIndex = completedWords.size,
            isCompleted = true
        )
    }

    /**
     * Evaluates stars and rewards at the end of a completed reading session (`project.md` §2):
     * - 3 stars: AI mode at >= 1.0x reference WPM
     * - 2 stars: AI mode at >= 0.5x reference WPM
     * - 1 star: Completed reading regardless of time
     * - AI mode penalty: yellow (needsPractice) words lower the WPM-based star count. Read yellow
     *   words weigh 1, unread yellow words weigh `BalanceConfig.READING_YELLOW_UNREAD_WEIGHT`. The
     *   weighted share of the story's words determines the penalty (0/1/2 stars), but the result
     *   never drops below 1 star.
     * - Manual mode: capped at 1 star, no gift, no pronunciation achievement, no word log, no timed challenge
     */
    fun evaluateSessionScore(
        state: ReadingAlignmentSessionState,
        referenceWpm: Int,
        timeRequirementSeconds: Int
    ): ReadingScoreResult {
        val safeSeconds = max(1f, state.elapsedMillis / 1000f)
        val wordCount = max(1, state.words.size)
        val achievedWpm = ((wordCount / safeSeconds) * 60f).roundToInt()

        if (state.mode == ReadingMode.MANUAL) {
            return ReadingScoreResult(
                starsEarned = BalanceConfig.MANUAL_MODE_MAX_STARS,
                achievedWpm = achievedWpm,
                referenceWpm = referenceWpm,
                eligibleForGift = false,
                eligibleForPronunciationAchievement = false,
                eligibleForTimedChallengeReward = false,
                struggledWordsToLog = emptyList(),
                wordCount = state.words.size
            )
        }

        val wpmRatio = achievedWpm.toFloat() / max(1, referenceWpm).toFloat()
        val wpmStars = when {
            wpmRatio >= BalanceConfig.READING_THREE_STAR_WPM_RATIO -> 3
            wpmRatio >= BalanceConfig.READING_TWO_STAR_WPM_RATIO -> 2
            else -> 1
        }

        val readYellowCount = state.words.count { it.needsPractice && it.isCompleted }
        val unreadYellow = state.words.filter { it.needsPractice && !it.isCompleted }
        val yellowWeight = readYellowCount.toFloat() + unreadYellow.size * BalanceConfig.READING_YELLOW_UNREAD_WEIGHT
        val yellowRatio = yellowWeight / wordCount.toFloat()
        val yellowPenalty = when {
            yellowRatio < BalanceConfig.READING_YELLOW_ONE_STAR_PENALTY_RATIO -> 0
            yellowRatio < BalanceConfig.READING_YELLOW_TWO_STAR_PENALTY_RATIO -> 1
            else -> 2
        }
        val stars = max(1, wpmStars - yellowPenalty)

        val noStruggledWords = state.words.none { it.needsPractice }
        val beatTimeChallenge = state.isTimedChallenge && safeSeconds <= timeRequirementSeconds
        val struggledWordsToLog = (state.struggledWordsNormalized + unreadYellow.map { it.normalizedText }).toList()

        return ReadingScoreResult(
            starsEarned = stars,
            achievedWpm = achievedWpm,
            referenceWpm = referenceWpm,
            eligibleForGift = true,
            eligibleForPronunciationAchievement = noStruggledWords,
            eligibleForTimedChallengeReward = beatTimeChallenge,
            struggledWordsToLog = struggledWordsToLog,
            wordCount = state.words.size,
            fluentWordsNormalized = state.words
                .filter { it.isCompleted && !it.needsPractice }
                .map { it.normalizedText.lowercase() }
                .toSet() - struggledWordsToLog.map { it.lowercase() }.toSet()
        )
    }

    /**
     * Lets the child end an AI-Listening session without reading the remaining yellow
     * (skipped, needs-practice) words ("Gå vidare"). No-op outside of the "awaiting unread
     * words" state; otherwise marks the session completed while leaving `words` untouched so
     * the unread yellow words are still counted as unread in [evaluateSessionScore].
     */
    fun finishWithUnreadWords(state: ReadingAlignmentSessionState): ReadingAlignmentSessionState {
        if (state.mode != ReadingMode.AI_LISTENING || state.isCompleted || !state.isAwaitingUnreadWords) {
            return state
        }
        return state.copy(
            isCompleted = true,
            isAwaitingUnreadWords = false,
            isWordStuckSupportVisible = false
        )
    }

    /**
     * True when the `"Jag har läst klart"` button should replace the subtle AI countdown bubble
     * (`doc/plans/073-ai-reading-countdown-fallback.md`):
     * 1. Expected reading countdown reached `0` (`elapsedMillis >= aiExpectedReadingMillis`), OR
     * 2. Only the final unread word remains (`isOnUnreadLastWord`), OR
     * 3. Near-end / final paragraph reached (`>= 80%` overall progress, or cursor is in the final
     *    paragraph of a multi-paragraph story with `>= 80%` of earlier words completed).
     */
    fun isAiFinishButtonVisible(state: ReadingAlignmentSessionState): Boolean {
        if (state.mode != ReadingMode.AI_LISTENING ||
            state.isCompleted ||
            state.isAwaitingUnreadWords ||
            state.words.isEmpty()
        ) {
            return false
        }
        if (state.elapsedMillis >= state.aiExpectedReadingMillis) return true
        if (isOnUnreadLastWord(state)) return true
        if (isNearEndFallbackEligible(state)) return true

        val lastParaIdx = state.lastParagraphStartWordIndex
        if (lastParaIdx != null &&
            lastParaIdx >= state.words.size / 2 &&
            state.currentWordIndex >= lastParaIdx
        ) {
            val completedBeforeLast = state.words.take(lastParaIdx).count {
                isCompletedForFallbackProgress(it, state.currentWordIndex)
            }
            if (completedBeforeLast.toFloat() / lastParaIdx.toFloat() >= BalanceConfig.LAST_PARAGRAPH_FALLBACK_MIN_PROGRESS) {
                return true
            }
        }
        return false
    }

    fun isLastWordMissedCandidate(
        state: ReadingAlignmentSessionState,
        @Suppress("UNUSED_PARAMETER") millisSinceLastWordAdvance: Long = 0L
    ): Boolean = isAiFinishButtonVisible(state)

    /**
     * Credits remaining unread words from the reading cursor onwards ("Jag har läst klart",
     * `doc/plans/073`). No-op unless [isAiFinishButtonVisible] holds. Earlier yellow words
     * (`< currentWordIndex`) stay unread so the session either completes cleanly or moves to
     * "awaiting unread words".
     */
    fun creditMissedLastWord(state: ReadingAlignmentSessionState): ReadingAlignmentSessionState {
        if (!isAiFinishButtonVisible(state)) return state
        val words = state.words.toMutableList()
        val clearedNormalized = mutableSetOf<String>()
        for (i in state.currentWordIndex.coerceAtLeast(0) until words.size) {
            val w = words[i]
            if (!w.isCompleted) {
                clearedNormalized += w.normalizedText
                words[i] = w.copy(isCompleted = true, needsPractice = false, heardText = null)
            }
        }
        val remainingStruggled = words
            .filter { it.needsPractice }
            .map { it.normalizedText }
            .toSet()
        val allCompleted = words.all { it.isCompleted }
        return state.copy(
            words = words,
            currentWordIndex = words.size,
            isWordStuckSupportVisible = false,
            struggledWordsNormalized = state.struggledWordsNormalized.filterTo(mutableSetOf()) {
                it !in clearedNormalized || it in remainingStruggled
            },
            isCompleted = allCompleted,
            isAwaitingUnreadWords = !allCompleted,
            unmatchedSinceAdvance = emptyList()
        )
    }

    private fun isOnUnreadLastWord(state: ReadingAlignmentSessionState): Boolean =
        state.mode == ReadingMode.AI_LISTENING &&
            !state.isCompleted &&
            !state.isAwaitingUnreadWords &&
            state.words.isNotEmpty() &&
            state.currentWordIndex == state.words.lastIndex &&
            !state.words.last().isCompleted

    private fun isNearEndFallbackEligible(state: ReadingAlignmentSessionState): Boolean {
        if (state.mode != ReadingMode.AI_LISTENING ||
            state.isCompleted ||
            state.isAwaitingUnreadWords ||
            state.words.isEmpty()
        ) {
            return false
        }
        val completedCount = state.words.count {
            isCompletedForFallbackProgress(it, state.currentWordIndex)
        }
        val progress = completedCount.toFloat() / state.words.size.toFloat()
        return progress >= BalanceConfig.LAST_PARAGRAPH_FALLBACK_MIN_PROGRESS
    }

    /**
     * Yellow (skipped / misheard) words the cursor has already passed still count as progressed
     * toward the near-end / last-paragraph fallback threshold so a child isn't trapped waiting
     * out the countdown near the end of a story. The currently stuck word (`index == currentWordIndex`)
     * is excluded so stalling on word 0 never counts as progress.
     */
    private fun isCompletedForFallbackProgress(token: StoryWordToken, currentWordIndex: Int): Boolean =
        token.isCompleted || (token.needsPractice && token.index < currentWordIndex)

    companion object {
        fun normalizeForAlignment(raw: String): String {
            return raw
                .lowercase()
                .trim { !it.isLetterOrDigit() }
        }

        /**
         * Computes phonetic-aware similarity in [0.0..1.0] for Swedish & English child speech,
         * folding common Swedish homophones (`sj`/`skj`/`stj`, `tj`/`kj`, double consonants)
         * before computing normalized Levenshtein similarity.
         */
        fun computeSwedishPhoneticSimilarity(spoken: String, target: String): Float {
            if (spoken.isEmpty() || target.isEmpty()) return 0f
            if (spoken == target) return 1.0f

            val pSpoken = foldSwedishPhonetics(spoken)
            val pTarget = foldSwedishPhonetics(target)
            if (pSpoken == pTarget) return 0.96f

            val dist = levenshteinDistance(pSpoken, pTarget)
            val maxLen = max(pSpoken.length, pTarget.length)
            return (1f - (dist.toFloat() / maxLen.toFloat())).coerceIn(0f, 1f)
        }

        private fun foldSwedishPhonetics(input: String): String {
            var s = input.lowercase()
            if (s.startsWith("dj") || s.startsWith("lj") || s.startsWith("gj") || s.startsWith("hj")) {
                s = s.substring(1)
            }
            s = s.replace("skj", "sj")
                .replace("stj", "sj")
                .replace("sch", "sj")
                .replace("kj", "tj")
                .replace("ck", "k")
            if (s.length >= 4 && s.endsWith("igt")) {
                s = s.dropLast(3) + "it"
            }
            // Collapse repeated consecutive characters (e.g. "katten" vs "katen")
            val collapsed = StringBuilder()
            for (c in s) {
                if (collapsed.isEmpty() || collapsed.last() != c) {
                    collapsed.append(c)
                }
            }
            return collapsed.toString()
        }

        private fun levenshteinDistance(a: String, b: String): Int {
            val dp = IntArray(b.length + 1) { it }
            for (i in 1..a.length) {
                var prev = dp[0]
                dp[0] = i
                for (j in 1..b.length) {
                    val temp = dp[j]
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    dp[j] = minOf(
                        dp[j] + 1,
                        dp[j - 1] + 1,
                        prev + cost
                    )
                    prev = temp
                }
            }
            return dp[b.length]
        }
    }
}
