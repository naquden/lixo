package se.lixo.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import se.lixo.app.domain.engine.ForcedAlignmentEngine
import se.lixo.app.domain.model.BalanceConfig
import se.lixo.app.domain.model.ReadingMode
import se.lixo.app.platform.RecognizedSpeechToken
import se.lixo.app.platform.SttUtteranceTracker
import se.lixo.app.platform.buildBiasStrings
import se.lixo.app.platform.buildUtteranceSpeechTokens
import se.lixo.app.platform.parseSpeechBundle

/**
 * Verifies doc/plans/036-stt-false-struggled-words.md's B (swallowed short words), C (aliases /
 * proper-noun leniency), A (N-best alternatives & real confidence) changes to
 * [ForcedAlignmentEngine], plus the pure helpers in `SttRecognitionHelpers.kt`.
 */
class SttToleranceTest {

    private val alignmentEngine = ForcedAlignmentEngine()

    @Test
    fun shortWordSwallowedByStt_isCompletedNotFlagged() {
        var session = alignmentEngine.startSession(
            storyText = "Bo bor i en gul stuga",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        session = alignmentEngine.processRecognizedTokens(
            session,
            listOf(
                RecognizedSpeechToken("bo", "bo", 0.95f, 100L),
                RecognizedSpeechToken("bor", "bor", 0.95f, 200L),
                RecognizedSpeechToken("gul", "gul", 0.95f, 300L),
                RecognizedSpeechToken("stuga", "stuga", 0.95f, 400L)
            )
        )

        assertTrue(session.words[2].isCompleted, "'i' silently swallowed but credited")
        assertFalse(session.words[2].needsPractice)
        assertTrue(session.words[3].isCompleted, "'en' silently swallowed but credited")
        assertFalse(session.words[3].needsPractice)
        assertTrue(session.isCompleted)

        val score = alignmentEngine.evaluateSessionScore(session, referenceWpm = 40, timeRequirementSeconds = 30)
        assertTrue(score.struggledWordsToLog.isEmpty())
    }

    @Test
    fun shortWordMisheard_isStillFlagged() {
        var session = alignmentEngine.startSession(
            storyText = "Bo bor i en gul stuga",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        session = alignmentEngine.processRecognizedTokens(
            session,
            listOf(
                RecognizedSpeechToken("bo", "bo", 0.95f, 100L),
                RecognizedSpeechToken("bor", "bor", 0.95f, 200L),
                RecognizedSpeechToken("katt", "katt", 0.95f, 250L),
                RecognizedSpeechToken("en", "en", 0.95f, 300L),
                RecognizedSpeechToken("gul", "gul", 0.95f, 400L),
                RecognizedSpeechToken("stuga", "stuga", 0.95f, 500L)
            )
        )

        assertTrue(session.words[2].needsPractice, "'i' misheard as 'katt', must stay flagged")
        assertEquals("katt", session.words[2].heardText)

        val score = alignmentEngine.evaluateSessionScore(session, referenceWpm = 40, timeRequirementSeconds = 30)
        assertTrue(score.struggledWordsToLog.contains("i"))
    }

    @Test
    fun longWordSkipped_isStillFlagged() {
        var session = alignmentEngine.startSession(
            storyText = "solen regnar fint",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        session = alignmentEngine.processRecognizedTokens(
            session,
            listOf(
                RecognizedSpeechToken("solen", "solen", 0.95f, 100L),
                RecognizedSpeechToken("fint", "fint", 0.95f, 200L)
            )
        )

        assertTrue(session.words[1].needsPractice, "'regnar' is long, must stay flagged even unheard")
        assertFalse(session.words[1].isCompleted)

        val score = alignmentEngine.evaluateSessionScore(session, referenceWpm = 40, timeRequirementSeconds = 30)
        assertTrue(score.struggledWordsToLog.contains("regnar"))
    }

    @Test
    fun shortWordLenient_onlyAtCursor() {
        var session = alignmentEngine.startSession(
            storyText = "en katt en hund",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        session = alignmentEngine.processRecognizedTokens(
            session,
            listOf(RecognizedSpeechToken("et", "et", 0.95f, 100L))
        )
        assertTrue(session.words[0].isCompleted, "Lenient short-word rule credits 'et' for 'en' at the cursor")
        assertEquals(1, session.currentWordIndex)

        session = alignmentEngine.processRecognizedTokens(
            session,
            listOf(RecognizedSpeechToken("et", "et", 0.95f, 200L))
        )
        assertFalse(session.words[2].isCompleted, "Lenient rule must not credit the later 'en' from the lookahead pass")
        assertFalse(session.words[1].needsPractice, "'katt' at the cursor must not be flagged by an unrelated 'et'")
        assertEquals(1, session.currentWordIndex, "cursor stays on 'katt'")
    }

    @Test
    fun alias_matchesInventedName() {
        val tokenized = ForcedAlignmentEngine().tokenizeStory(BalanceConfig.TUTORIAL_STORY_SV)
        val lixoIndices = tokenized.filter { it.normalizedText == "lixo" }.map { it.index }
        assertEquals(2, lixoIndices.size)

        listOf("leckso", "lissa").forEach { aliasSpoken ->
            var session = alignmentEngine.startSession(
                storyText = BalanceConfig.TUTORIAL_STORY_SV,
                mode = ReadingMode.AI_LISTENING,
                isTimedChallengeRequested = false
            )
            val tokens = tokenized.map { token ->
                val spoken = if (token.normalizedText == "lixo") aliasSpoken else token.normalizedText
                RecognizedSpeechToken(spoken, spoken, 0.95f, token.index.toLong())
            }
            session = alignmentEngine.processRecognizedTokens(session, tokens)

            lixoIndices.forEach { idx ->
                assertTrue(session.words[idx].isCompleted, "alias '$aliasSpoken' must complete Lixo at idx $idx")
                assertFalse(session.words[idx].needsPractice, "alias match must not flag Lixo at idx $idx")
            }
        }
    }

    @Test
    fun properNoun_lenientMatch() {
        var session = alignmentEngine.startSession(
            storyText = "Där bor Bo.",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        assertTrue(session.words[2].isProperNoun)

        session = alignmentEngine.processRecognizedTokens(
            session,
            listOf(
                RecognizedSpeechToken("där", "där", 0.95f, 100L),
                RecognizedSpeechToken("bor", "bor", 0.95f, 200L),
                RecognizedSpeechToken("bå", "bå", 0.95f, 300L)
            )
        )
        assertTrue(session.words[2].isCompleted, "'bå' loosely matches proper noun 'Bo'")
    }

    @Test
    fun properNoun_thresholdOnlyForNames() {
        var session = alignmentEngine.startSession(
            storyText = "Här sover Sigrid.",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        session = alignmentEngine.processRecognizedTokens(
            session,
            listOf(
                RecognizedSpeechToken("här", "här", 0.95f, 100L),
                RecognizedSpeechToken("sover", "sover", 0.95f, 200L),
                RecognizedSpeechToken("sigge", "sigge", 0.95f, 300L)
            )
        )
        assertTrue(session.words[2].isCompleted, "proper noun threshold applies to 'Sigrid'")

        var session2 = alignmentEngine.startSession(
            storyText = "Sigrid sover.",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        assertFalse(session2.words[0].isProperNoun, "sentence-initial capital is not a name")
        session2 = alignmentEngine.processRecognizedTokens(
            session2,
            listOf(
                RecognizedSpeechToken("sigge", "sigge", 0.95f, 100L),
                RecognizedSpeechToken("sover", "sover", 0.95f, 200L)
            )
        )
        assertTrue(session2.words[0].needsPractice, "sentence-initial 'Sigrid' is not a name, so default threshold applies")
    }

    @Test
    fun sentenceInitialCapital_isNotProperNoun() {
        val tokens = ForcedAlignmentEngine().tokenizeStory("Katten sover. Hunden springer.")
        assertFalse(tokens[0].isProperNoun)
        assertFalse(tokens[2].isProperNoun)

        val tutorialTokens = ForcedAlignmentEngine().tokenizeStory(BalanceConfig.TUTORIAL_STORY_SV)
        assertTrue(tutorialTokens[1].isProperNoun)
        assertEquals(BalanceConfig.STT_WORD_ALIASES.getValue("lixo"), tutorialTokens[1].aliases)
    }

    @Test
    fun nBestAlternative_matchesWhenTopMisses() {
        var session = alignmentEngine.startSession(
            storyText = "en gul stuga",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        session = alignmentEngine.processRecognizedTokens(
            session,
            listOf(RecognizedSpeechToken("en", "en", 0.95f, 0L))
        )
        assertEquals(1, session.currentWordIndex)

        session = alignmentEngine.processRecognizedTokens(
            session,
            listOf(RecognizedSpeechToken("hus", "hus", 0.7f, 0L, alternatives = listOf("gul")))
        )
        assertTrue(session.words[1].isCompleted, "alternative 'gul' must match when the top word 'hus' misses")

        var controlSession = alignmentEngine.startSession(
            storyText = "en gul stuga",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        controlSession = alignmentEngine.processRecognizedTokens(
            controlSession,
            listOf(RecognizedSpeechToken("en", "en", 0.95f, 0L))
        )
        controlSession = alignmentEngine.processRecognizedTokens(
            controlSession,
            listOf(RecognizedSpeechToken("hus", "hus", 0.7f, 0L))
        )
        assertFalse(controlSession.words[1].isCompleted, "without alternatives, 'hus' alone must not match 'gul'")
        assertEquals(listOf("hus"), controlSession.unmatchedSinceAdvance)
    }

    @Test
    fun parseSpeechBundle_nBestAndScores() {
        val matches = listOf("en gul stuga", "en gull stuga", "ett gul stugan")
        val scores = floatArrayOf(0.7f, 0.2f, 0.1f)
        val tokens = parseSpeechBundle(matches, scores, alreadyEmitted = 0)

        assertEquals(3, tokens.size)
        tokens.forEach { assertEquals(0.7f, it.confidence) }
        assertEquals(listOf("ett"), tokens[0].alternatives)
        assertEquals(listOf("gull"), tokens[1].alternatives)
        assertEquals(listOf("stugan"), tokens[2].alternatives)
    }

    @Test
    fun parseSpeechBundle_partialWithoutScores() {
        val tokens = parseSpeechBundle(listOf("en gul"), null, alreadyEmitted = 1)
        assertEquals(1, tokens.size)
        assertEquals("gul", tokens[0].normalizedWord)
        assertEquals(BalanceConfig.STT_DEFAULT_TOKEN_CONFIDENCE, tokens[0].confidence)
        assertTrue(tokens[0].alternatives.isEmpty())
    }

    @Test
    fun buildBiasStrings_tutorialCursorAtHittar() {
        val tokens = ForcedAlignmentEngine().tokenizeStory(BalanceConfig.TUTORIAL_STORY_SV)
        val upcoming = tokens.drop(2).map { it.normalizedText } // cursor at "hittar"
        val expected = tokens.flatMap { listOf(it.normalizedText) + it.aliases }.filter { it.isNotBlank() }.distinct()

        val bias = buildBiasStrings(expected, upcoming)
        assertEquals("hittar en glittrande hatt i skogen hatten lyser med varmt guld när", bias.first())
        assertEquals(bias.distinct(), bias)
        assertTrue(bias.size <= 100)
        BalanceConfig.STT_WORD_ALIASES.getValue("lixo").forEach { alias ->
            assertTrue(bias.contains(alias), "bias must contain alias '$alias'")
        }
        val kattenIndex = bias.indexOf("katten")
        assertTrue(kattenIndex != -1)
        assertTrue(upcoming.all { bias.indexOf(it) < kattenIndex })
    }

    @Test
    fun upcomingWordsForStt_fallsBackToUnreadYellow() {
        var session = alignmentEngine.startSession(
            storyText = BalanceConfig.TUTORIAL_STORY_SV,
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        val tokens = ForcedAlignmentEngine().tokenizeStory(BalanceConfig.TUTORIAL_STORY_SV)
            .filter { it.normalizedText != "lixo" }
            .map { RecognizedSpeechToken(it.displayText, it.normalizedText, 0.95f, 0L) }
        session = alignmentEngine.processRecognizedTokens(session, tokens)

        assertTrue(session.isAwaitingUnreadWords)
        assertEquals(listOf("lixo"), session.upcomingWordsForStt)
    }

    @Test
    fun alias_matchesBillyAndKoko() {
        val story = "Billy och Koko följer Lixo genom djungeln."
        var session = alignmentEngine.startSession(
            storyText = story,
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        session = alignmentEngine.processRecognizedTokens(
            session,
            listOf(
                RecognizedSpeechToken("billi", "billi", 0.90f, 100L),
                RecognizedSpeechToken("och", "och", 0.90f, 200L),
                RecognizedSpeechToken("coco", "coco", 0.90f, 300L),
                RecognizedSpeechToken("följer", "följer", 0.90f, 400L),
                RecognizedSpeechToken("lisso", "lisso", 0.90f, 500L),
                RecognizedSpeechToken("genom", "genom", 0.90f, 600L),
                RecognizedSpeechToken("djungeln", "djungeln", 0.90f, 700L)
            )
        )
        assertTrue(session.isCompleted)
        assertTrue(session.words.none { it.needsPractice })
        assertTrue(session.struggledWordsNormalized.isEmpty())

        var session2 = alignmentEngine.startSession(
            storyText = "Billy ropar på Koko.",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        session2 = alignmentEngine.processRecognizedTokens(
            session2,
            listOf(
                RecognizedSpeechToken("billie", "billie", 0.90f, 100L),
                RecognizedSpeechToken("ropar", "ropar", 0.90f, 200L),
                RecognizedSpeechToken("på", "på", 0.90f, 300L),
                RecognizedSpeechToken("kåko", "kåko", 0.90f, 400L)
            )
        )
        assertTrue(session2.isCompleted)
        assertTrue(session2.words.none { it.needsPractice })
    }

    @Test
    fun slowSteadyReading_partialWordPrefixesAndCompoundMerges_bana7CompletesCleanly() {
        val bana7 =
            "Lixo och Billy går längre in på stigen. Högst upp bildar grenarna ett tätt tak av löv. " +
                "Nästan allt solljus stannar där uppe i toppen. Nere på marken är det svalt och skuggigt. " +
                "Plötsligt slutar den smala stigen!"

        var session = alignmentEngine.startSession(
            storyText = bana7,
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false,
            referenceWpm = 40
        )
        val tracker = SttUtteranceTracker()

        // Simulate realistic slow-reading streaming partial transcripts across the whole story,
        // including onset prefixes ("gr" -> "gren" -> "grenarna", "ta" -> "tätt" before "tak",
        // "sma" -> "smala"), split-then-merge compound ("sol ljus" -> "solljus"), colloquial
        // "-it" for "-igt" ("skuggit", "plötslit"), and alias "likso" for sentence-initial "Lixo".
        val partialFrames = listOf(
            "lik",
            "likso",
            "likso och billy g",
            "likso och billy går längre in på st",
            "likso och billy går längre in på sti",
            "likso och billy går längre in på stigen",
            "likso och billy går längre in på stigen högst upp bildar gr",
            "likso och billy går längre in på stigen högst upp bildar gren",
            "likso och billy går längre in på stigen högst upp bildar grenarna",
            "likso och billy går längre in på stigen högst upp bildar grenarna et",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett ta",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt tak av löv",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt tak av löv nästan allt sol ljus",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt tak av löv nästan allt solljus",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt tak av löv nästan allt solljus stannar där uppe i toppen",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt tak av löv nästan allt solljus stannar där uppe i toppen nere på mar",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt tak av löv nästan allt solljus stannar där uppe i toppen nere på marken är de",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt tak av löv nästan allt solljus stannar där uppe i toppen nere på marken är det sv",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt tak av löv nästan allt solljus stannar där uppe i toppen nere på marken är det svalt och skugg",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt tak av löv nästan allt solljus stannar där uppe i toppen nere på marken är det svalt och skuggit",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt tak av löv nästan allt solljus stannar där uppe i toppen nere på marken är det svalt och skuggit plötslit slutar den sm",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt tak av löv nästan allt solljus stannar där uppe i toppen nere på marken är det svalt och skuggit plötslit slutar den sma",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt tak av löv nästan allt solljus stannar där uppe i toppen nere på marken är det svalt och skuggit plötslit slutar den smala st",
            "likso och billy går längre in på stigen högst upp bildar grenarna ett tätt tak av löv nästan allt solljus stannar där uppe i toppen nere på marken är det svalt och skuggit plötslit slutar den smala stigen"
        )

        partialFrames.forEachIndexed { idx, transcript ->
            val fresh = tracker.consumeBundle(
                matches = listOf(transcript),
                scores = null,
                isFinal = idx == partialFrames.lastIndex,
                timestampMillis = (idx + 1) * 150L
            )
            session = alignmentEngine.processRecognizedTokens(session, fresh)
        }

        assertTrue(session.isCompleted, "Slow steady reading of Bana 7 must complete cleanly")
        assertTrue(
            session.words.none { it.needsPractice },
            "Expected zero yellow words, got: ${session.words.filter { it.needsPractice }.map { "${it.displayText}(heard=${it.heardText})" }}"
        )
        assertTrue(session.struggledWordsNormalized.isEmpty())

        session = session.copy(elapsedMillis = 42_000L)
        val score = alignmentEngine.evaluateSessionScore(session, referenceWpm = 40, timeRequirementSeconds = 55)
        assertEquals(3, score.starsEarned)
        assertTrue(score.struggledWordsToLog.isEmpty())
    }

    @Test
    fun compoundWordSplitByStt_twoTokensMatchCursorCompoundWord() {
        var session = alignmentEngine.startSession(
            storyText = "Nästan allt solljus stannar där.",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        // STT leaves "solljus" split into "sol" + "jus" (silent l in Swedish "ljus").
        val tokens = listOf("nästan", "allt", "sol", "jus", "stannar", "där")
            .mapIndexed { idx, w -> RecognizedSpeechToken(w, w, 0.90f, idx * 100L) }
        session = alignmentEngine.processRecognizedTokens(session, tokens)

        assertTrue(session.isCompleted)
        assertTrue(session.words.none { it.needsPractice })
    }

    @Test
    fun partialPrefixOnCursorWord_doesNotStealShortUpcomingLookaheadWord() {
        var session = alignmentEngine.startSession(
            storyText = "ett tätt tak",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        val tracker = SttUtteranceTracker()

        session = alignmentEngine.processRecognizedTokens(
            session,
            tracker.consumeBundle(listOf("ett"), null, isFinal = false)
        )
        assertEquals(1, session.currentWordIndex)

        // While beginning to pronounce "tätt", STT momentarily emits partial "ett ta".
        // "ta" has 0.67 similarity with "tak" (cursor + 1) — it must NOT skip "tätt"!
        session = alignmentEngine.processRecognizedTokens(
            session,
            tracker.consumeBundle(listOf("ett ta"), null, isFinal = false)
        )
        assertEquals(1, session.currentWordIndex, "Partial 'ta' must not jump ahead to 'tak'")
        assertFalse(session.words[1].needsPractice, "'tätt' must not be flagged yellow")
        assertFalse(session.words[2].isCompleted, "'tak' must not be prematurely completed")

        session = alignmentEngine.processRecognizedTokens(
            session,
            tracker.consumeBundle(listOf("ett tätt"), null, isFinal = false)
        )
        assertTrue(session.words[1].isCompleted)
        assertFalse(session.words[1].needsPractice)
        assertEquals(2, session.currentWordIndex)
    }

    @Test
    fun retroactiveUtteranceRevision_healsRecentlySkippedYellowWord() {
        var session = alignmentEngine.startSession(
            storyText = "nere på marken är det",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        val tracker = SttUtteranceTracker()

        // Frame 1: STT outputs "nere på mar är" ("är" skips "marken" momentarily).
        session = alignmentEngine.processRecognizedTokens(
            session,
            tracker.consumeBundle(listOf("nere på mar är"), null, isFinal = false)
        )
        assertTrue(session.words[2].needsPractice)
        assertFalse(session.words[2].isCompleted)

        // Frame 2: STT LM rescores "mar" -> "marken" once right-context arrives.
        session = alignmentEngine.processRecognizedTokens(
            session,
            tracker.consumeBundle(listOf("nere på marken är det"), null, isFinal = true)
        )
        assertTrue(session.isCompleted)
        assertFalse(session.words[2].needsPractice, "Retroactive STT revision must heal 'marken' cleanly")
        assertNull(session.words[2].heardText)
        assertTrue(session.struggledWordsNormalized.isEmpty())
    }

    @Test
    fun finalNBestAlternativesAfterPartials_rescuesMisheardWord() {
        var session = alignmentEngine.startSession(
            storyText = "en gul stuga",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        val tracker = SttUtteranceTracker()

        // Partial has only top hypothesis ("en hus stuga", no N-best alternatives yet).
        session = alignmentEngine.processRecognizedTokens(
            session,
            tracker.consumeBundle(listOf("en hus stuga"), null, isFinal = false)
        )
        assertTrue(session.words[1].needsPractice)
        assertFalse(session.isCompleted)

        // Final result delivers N-best alternatives where 2nd transcript has "gul".
        session = alignmentEngine.processRecognizedTokens(
            session,
            tracker.consumeBundle(
                matches = listOf("en hus stuga", "en gul stuga"),
                scores = floatArrayOf(0.75f, 0.25f),
                isFinal = true
            )
        )
        assertTrue(session.isCompleted)
        assertFalse(session.words[1].needsPractice)
        assertTrue(session.struggledWordsNormalized.isEmpty())
    }

    @Test
    fun differingLengthNBestAlternative_extractsMergedWord() {
        val tokens = buildUtteranceSpeechTokens(
            matches = listOf("nere på mark en är", "nere på marken är"),
            scores = floatArrayOf(0.7f, 0.3f)
        )
        assertTrue(tokens[2].alternatives.contains("marken"))
    }

    @Test
    fun mergedTwoWords_forwardAtCursor_completesBothWords() {
        val story = "Av ljus och vatten gör bladen nytt syre."
        listOf("mjölbladen", "görbladen").forEach { mergedSpoken ->
            var session = alignmentEngine.startSession(
                storyText = story,
                mode = ReadingMode.AI_LISTENING,
                isTimedChallengeRequested = false
            )
            val tokens = listOf("av", "ljus", "och", "vatten", mergedSpoken, "nytt", "syre")
                .mapIndexed { idx, w -> RecognizedSpeechToken(w, w, 0.90f, idx * 100L) }
            session = alignmentEngine.processRecognizedTokens(session, tokens)

            assertTrue(session.isCompleted, "Expected story to complete cleanly for merged '$mergedSpoken'")
            assertTrue(
                session.words.none { it.needsPractice },
                "Expected zero yellow words for '$mergedSpoken', got: ${session.words.filter { it.needsPractice }.map { it.displayText }}"
            )
            assertTrue(session.struggledWordsNormalized.isEmpty())
        }
    }

    @Test
    fun mergedTwoWords_prevPlusCursorRevision_completesSecondWord() {
        val story = "Av ljus och vatten gör bladen nytt syre."
        var session = alignmentEngine.startSession(
            storyText = story,
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        val tracker = SttUtteranceTracker()
        val frames = listOf(
            "av ljus och vatten gör" to false,
            "av ljus och vatten mjölbladen" to false,
            "av ljus och vatten mjölbladen nytt syre" to true
        )
        frames.forEachIndexed { idx, (transcript, isFinal) ->
            val fresh = tracker.consumeBundle(listOf(transcript), null, isFinal = isFinal, timestampMillis = idx * 150L)
            session = alignmentEngine.processRecognizedTokens(session, fresh)
        }

        assertTrue(session.isCompleted, "Prev+cursor merged revision must complete 'bladen' and finish cleanly")
        assertTrue(session.words.none { it.needsPractice })
        assertTrue(session.struggledWordsNormalized.isEmpty())
    }

    @Test
    fun retroactiveMergeAcrossMatchedAndPending_doesNotPolluteNextWordHeardText() {
        val story = "Av ljus och vatten gör bladen nytt syre. Alla djur"
        var session = alignmentEngine.startSession(
            storyText = story,
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        val tracker = SttUtteranceTracker()
        val frames = listOf(
            "av ljus och vatten gör bladen" to false,
            "av ljus och vatten gör bladen n" to false,
            "av ljus och vatten mjölbladen" to false,
            "av ljus och vatten mjölbladen alla" to true
        )
        frames.forEachIndexed { idx, (transcript, isFinal) ->
            val fresh = tracker.consumeBundle(listOf(transcript), null, isFinal = isFinal, timestampMillis = idx * 150L)
            session = alignmentEngine.processRecognizedTokens(session, fresh)
        }

        val gor = session.words.first { it.normalizedText == "gör" }
        val bladen = session.words.first { it.normalizedText == "bladen" }
        val nytt = session.words.first { it.normalizedText == "nytt" }
        assertTrue(gor.isCompleted && !gor.needsPractice)
        assertTrue(bladen.isCompleted && !bladen.needsPractice)
        assertTrue(nytt.needsPractice)
        assertNull(nytt.heardText, "Retroactive merge 'mjölbladen' must not pollute 'nytt' heardText")
    }

    @Test
    fun completedPairEchoToken_doesNotPolluteNextWordPending() {
        val story = "Av ljus och vatten gör bladen nytt syre."
        var session = alignmentEngine.startSession(
            storyText = story,
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        session = alignmentEngine.processRecognizedTokens(
            session,
            listOf("av", "ljus", "och", "vatten", "gör", "bladen")
                .mapIndexed { idx, w -> RecognizedSpeechToken(w, w, 0.90f, idx * 100L) }
        )
        assertEquals(6, session.currentWordIndex) // cursor on "nytt"

        // Fresh token (replacesPreviousCount = 0) echoing the completed pair "gör" + "bladen".
        session = alignmentEngine.processRecognizedTokens(
            session,
            listOf(RecognizedSpeechToken("mjölbladen", "mjölbladen", 0.90f, 700L))
        )
        assertEquals(6, session.currentWordIndex)
        assertTrue(session.unmatchedSinceAdvance.isEmpty(), "Echo of completed pair must not enter pending")
        assertNull(session.words[6].heardText)
    }

    @Test
    fun skippedFirstWord_singleSecondWordDoesNotTriggerMergedMatch() {
        var session = alignmentEngine.startSession(
            storyText = "gröna bladen nytt",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        session = alignmentEngine.processRecognizedTokens(
            session,
            listOf(
                RecognizedSpeechToken("bladen", "bladen", 0.95f, 100L),
                RecognizedSpeechToken("nytt", "nytt", 0.95f, 200L)
            )
        )

        assertTrue(session.words[0].needsPractice, "Genuinely skipped 'gröna' must stay flagged yellow")
        assertFalse(session.words[0].isCompleted)
        assertTrue(session.words[1].isCompleted)
        assertTrue(session.words[2].isCompleted)
    }
}
