package se.lixo.app.ios

import se.lixo.app.domain.engine.ForcedAlignmentEngine
import se.lixo.app.domain.model.BalanceConfig
import se.lixo.app.domain.model.ReadingMode
import se.lixo.app.platform.IosSttSegment
import se.lixo.app.platform.SttUtteranceTracker
import se.lixo.app.platform.consumeIosTranscriptions
import se.lixo.app.platform.iosTranscriptionsToTokens
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class IosSttTokensTest {

    @Test
    fun nBest_buildsAlternativesAndAveragedConfidence() {
        val transcripts = listOf(
            listOf("hej" to 0.9f, "sol" to 0.8f),
            listOf("hej" to 0.5f, "sal" to 0.5f)
        )
        val tokens = iosTranscriptionsToTokens(transcripts, alreadyEmitted = 0, timestampMillis = 0L)

        assertEquals(2, tokens.size)
        assertEquals(listOf("sal"), tokens[1].alternatives)
        assertTrue(tokens[0].confidence in 0.84f..0.86f)
    }

    @Test
    fun allZeroConfidences_usesDefaultTokenConfidence() {
        val transcripts = listOf(listOf("ett" to 0f, "två" to 0f))
        val tokens = iosTranscriptionsToTokens(transcripts, alreadyEmitted = 0, timestampMillis = 0L)

        assertTrue(tokens.isNotEmpty())
        tokens.forEach { assertEquals(BalanceConfig.STT_DEFAULT_TOKEN_CONFIDENCE, it.confidence) }
    }

    @Test
    fun alreadyEmitted_dropsLeadingTokens() {
        val transcripts = listOf(listOf("ett" to 0.9f, "två" to 0.9f, "tre" to 0.9f))
        val tokens = iosTranscriptionsToTokens(transcripts, alreadyEmitted = 1, timestampMillis = 0L)

        assertEquals(listOf("två", "tre"), tokens.map { it.rawWord })
    }

    @Test
    fun onlyFirstMaxResultsTranscriptionsAreUsed() {
        val transcripts = (1..6).map { i ->
            if (i == 6) listOf("ett" to 0.9f, "unikt" to 0.9f) else listOf("ett" to 0.9f, "two$i" to 0.9f)
        }
        val tokens = iosTranscriptionsToTokens(transcripts, alreadyEmitted = 0, timestampMillis = 0L)

        assertTrue(transcripts.size > BalanceConfig.STT_MAX_RESULTS)
        assertTrue(tokens.none { it.alternatives.contains("unikt") })
    }

    @Test
    fun emptyInput_returnsEmptyList() {
        assertEquals(emptyList(), iosTranscriptionsToTokens(emptyList(), alreadyEmitted = 0, timestampMillis = 0L))
    }

    @Test
    fun utteranceTracker_partialPrefixGrowsIntoGrenarna_withoutDroppingWord() {
        val engine = ForcedAlignmentEngine()
        var session = engine.startSession(
            storyText = "Högst upp bildar grenarna ett tätt tak.",
            mode = ReadingMode.AI_LISTENING,
            isTimedChallengeRequested = false
        )
        val tracker = SttUtteranceTracker()

        val frames = listOf(
            listOf(IosSttSegment("högst", 0f), IosSttSegment("upp", 0f), IosSttSegment("bildar", 0f), IosSttSegment("gr", 0f)) to false,
            listOf(IosSttSegment("högst", 0f), IosSttSegment("upp", 0f), IosSttSegment("bildar", 0f), IosSttSegment("gren", 0f)) to false,
            listOf(IosSttSegment("högst", 0f), IosSttSegment("upp", 0f), IosSttSegment("bildar", 0f), IosSttSegment("grenarna", 0f)) to false,
            listOf(
                IosSttSegment("högst", 0.9f),
                IosSttSegment("upp", 0.9f),
                IosSttSegment("bildar", 0.9f),
                IosSttSegment("grenarna", 0.9f),
                IosSttSegment("ett", 0f),
                IosSttSegment("ta", 0f)
            ) to false,
            listOf(
                IosSttSegment("högst", 0.9f),
                IosSttSegment("upp", 0.9f),
                IosSttSegment("bildar", 0.9f),
                IosSttSegment("grenarna", 0.9f),
                IosSttSegment("ett", 0.9f),
                IosSttSegment("tätt", 0.9f),
                IosSttSegment("tak", 0.9f)
            ) to true
        )

        for ((segments, isFinal) in frames) {
            val fresh = tracker.consumeIosTranscriptions(listOf(segments), isFinal = isFinal, timestampMillis = 100L)
            session = engine.processRecognizedTokens(session, fresh)
        }

        assertTrue(session.isCompleted)
        assertFalse(session.words[3].needsPractice, "'grenarna' must not be flagged yellow after partial 'gr'")
        assertTrue(session.words.none { it.needsPractice })
    }

    @Test
    fun utteranceTracker_segmentAlternativeSubstrings_andZeroConfidencePartials() {
        val tracker = SttUtteranceTracker()
        val segments = listOf(
            IosSttSegment("en", 0.9f),
            IosSttSegment("hus", 0f, alternatives = listOf("gul")),
            IosSttSegment("stuga", 0f)
        )
        val tokens = tracker.consumeIosTranscriptions(listOf(segments), isFinal = true, timestampMillis = 50L)

        assertEquals(3, tokens.size)
        assertEquals(listOf("gul"), tokens[1].alternatives)
        // Zero-confidence segment falls back to positive average (0.9f), not dragged down by 0f segments.
        assertTrue(tokens[1].confidence >= 0.89f)
    }
}
