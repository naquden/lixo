package se.lixo.app.platform

import platform.Speech.SFTranscription
import se.lixo.app.domain.model.BalanceConfig

/**
 * Pure value representation of one iOS `SFTranscriptionSegment` so segment-level confidence and
 * `alternativeSubstrings` can be unit-tested directly in `iosTest` without `SFTranscription` mocks.
 */
data class IosSttSegment(
    val substring: String,
    val confidence: Float,
    val alternatives: List<String> = emptyList()
)

/**
 * Pure helper converting SFSpeechRecognizer's N-best [transcripts] (each inner list is one
 * `SFTranscription`'s segments as `(substring, confidence)` pairs) into [RecognizedSpeechToken]s,
 * via the shared [parseSpeechBundle]. Kept pure (no `SFTranscription` types) so it is directly
 * unit-testable from `iosTest`.
 */
fun iosTranscriptionsToTokens(
    transcripts: List<List<Pair<String, Float>>>,
    alreadyEmitted: Int,
    timestampMillis: Long
): List<RecognizedSpeechToken> {
    val used = transcripts.take(BalanceConfig.STT_MAX_RESULTS)
    val matches = used
        .map { segs -> segs.joinToString(" ") { it.first.trim() }.trim() }
        .filter { it.isNotBlank() }
    val positiveConf = used.firstOrNull()?.map { it.second }?.filter { it > 0f }.orEmpty()
    val scores = if (positiveConf.isEmpty()) {
        null
    } else {
        floatArrayOf(positiveConf.average().toFloat())
    }
    return parseSpeechBundle(matches, scores, alreadyEmitted, timestampMillis)
}

/**
 * Feeds an iOS `SFSpeechRecognitionResult`'s N-best segment lists through [SttUtteranceTracker],
 * preserving per-segment confidences, `SFTranscriptionSegment.alternativeSubstrings`, in-place
 * partial word growth (`"gr"` -> `"grenarna"`), and compound merges (`"sol ljus"` -> `"solljus"`).
 */
fun SttUtteranceTracker.consumeIosTranscriptions(
    transcripts: List<List<IosSttSegment>>,
    isFinal: Boolean,
    timestampMillis: Long
): List<RecognizedSpeechToken> {
    val used = transcripts.take(BalanceConfig.STT_MAX_RESULTS)
    val matches = used
        .map { segs -> segs.joinToString(" ") { it.substring.trim() }.trim() }
        .filter { it.isNotBlank() }
    if (matches.isEmpty()) return emptyList()

    val topSegs = used.first()
    val positiveConf = topSegs.map { it.confidence }.filter { it > 0f }
    val scores = if (positiveConf.isEmpty()) {
        null
    } else {
        floatArrayOf(positiveConf.average().toFloat())
    }

    val perTokenConfidences = mutableListOf<Float>()
    val perTokenAlternatives = mutableListOf<List<String>>()
    for (seg in topSegs) {
        val subTokens = tokenizeSttTranscript(seg.substring)
        if (subTokens.isEmpty()) continue
        if (subTokens.size == 1) {
            perTokenConfidences.add(seg.confidence)
            perTokenAlternatives.add(
                seg.alternatives.filter { tokenizeSttTranscript(it).size == 1 }
            )
        } else {
            for (idx in subTokens.indices) {
                perTokenConfidences.add(seg.confidence)
                perTokenAlternatives.add(
                    seg.alternatives.mapNotNull { alt ->
                        tokenizeSttTranscript(alt).takeIf { it.size == subTokens.size }?.get(idx)
                    }
                )
            }
        }
    }

    return consumeBundle(
        matches = matches,
        scores = scores,
        isFinal = isFinal,
        timestampMillis = timestampMillis,
        perTokenConfidences = perTokenConfidences,
        perTokenAlternatives = perTokenAlternatives
    )
}

/**
 * This [SFTranscription]'s segments as `(substring, confidence)` pairs, or a single
 * `(formattedString, 0f)` pair when there are no segments (e.g. very short partial results).
 */
fun SFTranscription.toSegmentPairs(): List<Pair<String, Float>> {
    val segs = segments
    if (segs.isEmpty()) return listOf(formattedString to 0f)
    return segs.map { seg ->
        val s = seg as platform.Speech.SFTranscriptionSegment
        s.substring to s.confidence
    }
}

/**
 * This [SFTranscription]'s segments including per-segment `alternativeSubstrings`, or a single
 * `(formattedString, 0f)` fallback segment when `segments` is empty.
 */
fun SFTranscription.toSttSegments(): List<IosSttSegment> {
    val segs = segments
    if (segs.isEmpty()) return listOf(IosSttSegment(formattedString, 0f))
    return segs.map { seg ->
        val s = seg as platform.Speech.SFTranscriptionSegment
        val alts = s.alternativeSubstrings.mapNotNull { raw ->
            (raw as? String)?.trim()?.takeIf { it.isNotEmpty() }
        }
        IosSttSegment(
            substring = s.substring,
            confidence = s.confidence,
            alternatives = alts
        )
    }
}
