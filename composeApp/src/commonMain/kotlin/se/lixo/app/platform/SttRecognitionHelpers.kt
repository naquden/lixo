package se.lixo.app.platform

import se.lixo.app.domain.engine.ForcedAlignmentEngine
import se.lixo.app.domain.model.BalanceConfig

/**
 * Pure speech-recognition helpers shared by the Android and iOS platform layers and their tests.
 * Public (not `internal`) because androidApp's `androidTest` is a separate Gradle module and cannot
 * see `internal` declarations from `composeApp`.
 */

/** Splits [transcript] on whitespace, dropping blank tokens. */
fun tokenizeSttTranscript(transcript: String): List<String> =
    transcript.split(Regex("\\s+")).filter { it.isNotBlank() }

/**
 * Builds the full utterance's [RecognizedSpeechToken] list from N-best [matches] transcripts and
 * (optionally null) [scores], optionally merging per-token [perTokenConfidences] and
 * [perTokenAlternatives] (used by iOS `SFTranscriptionSegment`).
 */
fun buildUtteranceSpeechTokens(
    matches: List<String>,
    scores: FloatArray?,
    timestampMillis: Long = 0L,
    perTokenConfidences: List<Float>? = null,
    perTokenAlternatives: List<List<String>>? = null
): List<RecognizedSpeechToken> {
    if (matches.isEmpty()) return emptyList()
    val transcriptTokens = matches.map { tokenizeSttTranscript(it) }
    val topRaws = transcriptTokens.first()
    if (topRaws.isEmpty()) return emptyList()

    val topNorms = topRaws.map { ForcedAlignmentEngine.normalizeForAlignment(it) }
    val defaultConf = scores?.firstOrNull()?.takeIf { it > 0f } ?: BalanceConfig.STT_DEFAULT_TOKEN_CONFIDENCE

    // Pre-compute localized N-best alternatives even when an alternative transcript split/merged
    // a compound word (differing token count, e.g. "nere på mark en är" vs "nere på marken är").
    val extraAltsByIndex = Array(topRaws.size) { mutableListOf<String>() }
    for (altRaws in transcriptTokens.drop(1)) {
        if (altRaws.isEmpty()) continue
        val altNorms = altRaws.map { ForcedAlignmentEngine.normalizeForAlignment(it) }
        if (altNorms.size == topNorms.size) {
            for (i in topNorms.indices) {
                val cand = altNorms[i]
                if (cand.isNotEmpty() && cand != topNorms[i]) {
                    extraAltsByIndex[i].add(cand)
                }
            }
        } else {
            var lcp = 0
            while (lcp < topNorms.size && lcp < altNorms.size && topNorms[lcp] == altNorms[lcp]) {
                lcp++
            }
            var lcs = 0
            while (
                lcs < (topNorms.size - lcp) &&
                lcs < (altNorms.size - lcp) &&
                topNorms[topNorms.size - 1 - lcs] == altNorms[altNorms.size - 1 - lcs]
            ) {
                lcs++
            }
            val topSpanEnd = topNorms.size - lcs
            val altSpanEnd = altNorms.size - lcs
            val topSpanLen = topSpanEnd - lcp
            val altSpanLen = altSpanEnd - lcp
            if (topSpanLen in 1..2 && altSpanLen in 1..2) {
                val altCandidates = altNorms.subList(lcp, altSpanEnd).filter { it.isNotEmpty() }
                for (i in lcp until topSpanEnd) {
                    for (cand in altCandidates) {
                        if (cand != topNorms[i]) extraAltsByIndex[i].add(cand)
                    }
                }
            }
        }
    }

    return topRaws.mapIndexed { i, raw ->
        val normalizedWord = topNorms[i]
        val segAlts = perTokenAlternatives?.getOrNull(i).orEmpty()
            .map { ForcedAlignmentEngine.normalizeForAlignment(it) }
            .filter { it.isNotEmpty() && it != normalizedWord }
        val alternatives = (extraAltsByIndex[i] + segAlts).distinct()
        val tokenConf = perTokenConfidences?.getOrNull(i)?.takeIf { it > 0f } ?: defaultConf

        RecognizedSpeechToken(
            rawWord = raw,
            normalizedWord = normalizedWord,
            confidence = tokenConf,
            timestampMillis = timestampMillis,
            alternatives = alternatives
        )
    }
}

/**
 * Builds [RecognizedSpeechToken]s from a `RecognizerIntent` results bundle's N-best [matches]
 * transcripts and (optionally null) [scores], dropping the first [alreadyEmitted] tokens of the
 * top transcript. Retained for stateless callers and existing tests; live streaming recognizers use
 * [SttUtteranceTracker] so in-place partial revisions and split/merge compounds are never dropped.
 */
fun parseSpeechBundle(
    matches: List<String>,
    scores: FloatArray?,
    alreadyEmitted: Int,
    timestampMillis: Long = 0L
): List<RecognizedSpeechToken> {
    if (matches.isEmpty()) return emptyList()
    val conf = scores?.firstOrNull()?.takeIf { it >= 0f } ?: BalanceConfig.STT_DEFAULT_TOKEN_CONFIDENCE
    val tokens = buildUtteranceSpeechTokens(
        matches = matches,
        scores = floatArrayOf(conf),
        timestampMillis = timestampMillis
    )
    return tokens.drop(alreadyEmitted)
}

/**
 * Stateful per-utterance diff tracker shared by Android (`SpeechRecognizer`) and iOS
 * (`SFSpeechRecognizer`).
 *
 * Streaming STT partial results revise tokens in place as a reader speaks slowly:
 * - trailing onset growth: `["bildar", "gr"]` -> `["bildar", "gren"]` -> `["bildar", "grenarna"]`
 * - compound split-then-merge: `["allt", "sol", "ljus"]` -> `["allt", "solljus"]`
 * - retroactive LM rescoring: `["på", "mar", "är"]` -> `["på", "marken", "är"]`
 * - final N-best enrichment: `onPartialResults` has 1 hypothesis, `onResults` / `isFinal` adds N-best alternatives
 *
 * Unlike count-only `tokens.drop(emittedInUtterance)`, this tracker diffs the normalized token
 * sequence via longest-common-prefix + longest-common-suffix so revised and merged words are
 * always emitted without re-emitting unchanged words.
 */
class SttUtteranceTracker {

    private data class EmittedSlot(
        val normalized: String,
        val alternatives: List<String>,
        val wasPartialTail: Boolean
    )

    private var prev: List<EmittedSlot> = emptyList()

    fun reset() {
        prev = emptyList()
    }

    fun consumeBundle(
        matches: List<String>,
        scores: FloatArray?,
        isFinal: Boolean,
        timestampMillis: Long = 0L,
        perTokenConfidences: List<Float>? = null,
        perTokenAlternatives: List<List<String>>? = null
    ): List<RecognizedSpeechToken> {
        val full = buildUtteranceSpeechTokens(
            matches = matches,
            scores = scores,
            timestampMillis = timestampMillis,
            perTokenConfidences = perTokenConfidences,
            perTokenAlternatives = perTokenAlternatives
        )
        return consumeTokens(full, isFinal)
    }

    fun consumeTokens(
        utteranceTokens: List<RecognizedSpeechToken>,
        isFinal: Boolean
    ): List<RecognizedSpeechToken> {
        val curr = utteranceTokens.filter { it.normalizedWord.isNotEmpty() }
        if (curr.isEmpty()) {
            return emptyList()
        }

        var lcp = 0
        while (lcp < prev.size && lcp < curr.size && prev[lcp].normalized == curr[lcp].normalizedWord) {
            lcp++
        }

        var lcs = 0
        while (
            lcs < (prev.size - lcp) &&
            lcs < (curr.size - lcp) &&
            prev[prev.size - 1 - lcs].normalized == curr[curr.size - 1 - lcs].normalizedWord
        ) {
            lcs++
        }

        val emitted = mutableListOf<RecognizedSpeechToken>()

        // 1. Check unchanged prefix (excluding the very last token if the entire utterance is unchanged)
        // for newly-arrived N-best alternatives (common when `isFinal` arrives after partial results).
        val prefixLimit = if (lcp == prev.size && lcp == curr.size) lcp - 1 else lcp
        for (i in 0 until prefixLimit) {
            val newAlts = curr[i].alternatives.filter { it !in prev[i].alternatives }
            if (newAlts.isNotEmpty()) {
                emitted.add(
                    curr[i].copy(
                        rawWord = newAlts.first(),
                        normalizedWord = newAlts.first(),
                        alternatives = newAlts.drop(1),
                        replacesPreviousCount = 0,
                        isRetroactiveRevision = true,
                        isPartialTail = false
                    )
                )
            }
        }

        val prevChangedCount = prev.size - lcp - lcs
        val currChangedEnd = curr.size - lcs

        if (lcs == 0) {
            // Change extends to the tail of the utterance.
            if (lcp == prev.size && lcp == curr.size) {
                // Normalized words are identical to `prev`; check if the tail finalized or gained alternatives.
                val tailIdx = curr.lastIndex
                val prevTail = prev[tailIdx]
                val currTail = curr[tailIdx]
                val newAlts = currTail.alternatives.filter { it !in prevTail.alternatives }
                if ((isFinal && prevTail.wasPartialTail) || newAlts.isNotEmpty()) {
                    emitted.add(
                        currTail.copy(
                            replacesPreviousCount = 1,
                            isRetroactiveRevision = false,
                            isPartialTail = !isFinal
                        )
                    )
                }
            } else {
                // If pure append (`prevChangedCount == 0`) and the previous tail was only seen as a
                // partial tail, promote that previous tail to non-partial first so any lookahead
                // match deferred while it was mid-word can resolve before the new words run.
                if (prevChangedCount == 0 && lcp > 0 && prev[lcp - 1].wasPartialTail) {
                    emitted.add(
                        curr[lcp - 1].copy(
                            replacesPreviousCount = 1,
                            isRetroactiveRevision = false,
                            isPartialTail = false
                        )
                    )
                }
                for (i in lcp until curr.size) {
                    val isFirstChanged = (i == lcp)
                    val isTail = (i == curr.lastIndex)
                    emitted.add(
                        curr[i].copy(
                            replacesPreviousCount = if (isFirstChanged) prevChangedCount else 0,
                            isRetroactiveRevision = false,
                            isPartialTail = !isFinal && isTail
                        )
                    )
                }
            }
        } else {
            // Interior retroactive edit (`lcs > 0`): tokens before an unchanged suffix were rescored.
            for (i in lcp until currChangedEnd) {
                emitted.add(
                    curr[i].copy(
                        replacesPreviousCount = 0,
                        isRetroactiveRevision = true,
                        isPartialTail = false
                    )
                )
            }
            // Check unchanged suffix for new N-best alternatives and tail finalization.
            val suffixStartCurr = curr.size - lcs
            val suffixStartPrev = prev.size - lcs
            for (offset in 0 until lcs) {
                val currIdx = suffixStartCurr + offset
                val prevIdx = suffixStartPrev + offset
                val isTail = (currIdx == curr.lastIndex)
                val newAlts = curr[currIdx].alternatives.filter { it !in prev[prevIdx].alternatives }
                if (isTail && ((isFinal && prev[prevIdx].wasPartialTail) || newAlts.isNotEmpty())) {
                    emitted.add(
                        curr[currIdx].copy(
                            replacesPreviousCount = 1,
                            isRetroactiveRevision = false,
                            isPartialTail = !isFinal
                        )
                    )
                } else if (!isTail && newAlts.isNotEmpty()) {
                    emitted.add(
                        curr[currIdx].copy(
                            rawWord = newAlts.first(),
                            normalizedWord = newAlts.first(),
                            alternatives = newAlts.drop(1),
                            replacesPreviousCount = 0,
                            isRetroactiveRevision = true,
                            isPartialTail = false
                        )
                    )
                }
            }
        }

        prev = curr.mapIndexed { idx, tok ->
            EmittedSlot(
                normalized = tok.normalizedWord,
                alternatives = tok.alternatives,
                wasPartialTail = !isFinal && idx == curr.lastIndex
            )
        }

        return emitted
    }
}

/**
 * Builds the recognizer's `EXTRA_BIASING_STRINGS` list: the upcoming phrase (as one string) first,
 * then the distinct upcoming words, then the rest of the story's expected words, capped at
 * [BalanceConfig.STT_BIAS_MAX_STRINGS] entries with no duplicates.
 */
fun buildBiasStrings(expectedWords: List<String>, upcomingWords: List<String>): List<String> {
    val up = upcomingWords.filter { it.isNotBlank() }
    val phrase = up.take(BalanceConfig.STT_BIAS_PHRASE_MAX_WORDS).joinToString(" ")

    val result = mutableListOf<String>()
    if (phrase.isNotBlank()) result.add(phrase)
    result.addAll(up)
    result.addAll(expectedWords.filter { it.isNotBlank() })

    return result.distinct().take(BalanceConfig.STT_BIAS_MAX_STRINGS)
}
