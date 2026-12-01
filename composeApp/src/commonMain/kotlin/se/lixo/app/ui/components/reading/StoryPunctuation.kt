package se.lixo.app.ui.components.reading

/**
 * Splits a story token's display text into runs for drawing. `true` marks a pause mark ("." or ",")
 * that is drawn larger so the child practises pausing at it.
 *
 * Only "." and "," count, and only inside the token's trailing suffix of non-letter/digit characters:
 * `katten.` → `katten` + `.`, `"Hej."` → `"Hej` + `.` + `"`, `Sen...` → `Sen` + `...`.
 * Mid-token marks (`3,5`, the first dot of `t.ex.`) stay normal. Consecutive runs with the same flag
 * are merged, and joining the runs always gives back [displayText].
 */
fun storyWordSegments(displayText: String): List<Pair<String, Boolean>> {
    if (displayText.isEmpty()) return emptyList()
    val suffixStart = displayText.indexOfLast { it.isLetterOrDigit() } + 1
    val segments = mutableListOf<Pair<String, Boolean>>()
    val current = StringBuilder()
    var currentFlag = false
    displayText.forEachIndexed { i, ch ->
        val isPause = i >= suffixStart && (ch == '.' || ch == ',')
        if (current.isNotEmpty() && isPause != currentFlag) {
            segments += current.toString() to currentFlag
            current.clear()
        }
        currentFlag = isPause
        current.append(ch)
    }
    if (current.isNotEmpty()) segments += current.toString() to currentFlag
    return segments
}
