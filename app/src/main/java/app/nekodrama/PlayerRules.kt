package app.nekodrama

val seekOptions = listOf(5, 10, 15, 30)
val captionSizes = listOf(80, 100, 125, 150)
fun interval(value: Int?) = value?.takeIf { it in seekOptions } ?: 10
fun captionScale(value: Int?) = value?.takeIf { it in captionSizes } ?: 100

enum class Phase { Loading, Running, Paused, Finished, Failed }
fun phase(error: Boolean, ended: Boolean, loading: Boolean, running: Boolean) = when {
    error -> Phase.Failed
    ended -> Phase.Finished
    loading -> Phase.Loading
    running -> Phase.Running
    else -> Phase.Paused
}

fun skipTo(position: Long, duration: Long, seconds: Int): Long =
    (position + seconds * 1000L).coerceIn(0L, duration.takeIf { it > 0 } ?: Long.MAX_VALUE)

fun checkpointPosition(state: Phase, position: Long, duration: Long): Long? = when {
    state == Phase.Finished -> 0L
    state == Phase.Failed || duration <= 0 || position < 0 -> null
    else -> resumePoint(position, duration)
}

fun clock(ms: Long): String {
    if (ms < 0) return "–:––"
    val s = ms / 1000
    val m = s / 60
    val h = m / 60
    val minutes = (m % 60).toString().padStart(2, '0')
    return (if (h > 0) "$h:" else "") + minutes + ":" + (s % 60).toString().padStart(2, '0')
}

data class TrackChoice(val group: Int, val index: Int, val label: String, val selected: Boolean)
fun preferredCaption(enabled: Boolean): String? = if (enabled) "en" else null
fun trackLabel(language: String?, label: String?, fallback: String): String =
    listOfNotNull(label, language?.takeUnless { it == "und" }).filter { it.isNotBlank() }
        .distinct().joinToString(" · ").ifEmpty { fallback }

fun canHide(state: Phase, locked: Boolean, menuOpen: Boolean, dragging: Boolean) =
    !menuOpen && !dragging && (state == Phase.Running || locked && state != Phase.Failed && state != Phase.Finished)

fun TrackChoice?.selectionDisablesTrack(isText: Boolean) = isText && this == null

fun renderedRate(before: Int?, after: Int?, elapsedMs: Long): Int? {
    if (before == null || after == null || after < before || elapsedMs <= 0) return null
    return (((after - before) * 1000L + elapsedMs / 2) / elapsedMs).toInt()
}

val bufferNames = listOf("Automatic", "Low", "Balanced", "High")
val bufferWindows = listOf(null, 6_000 to 15_000, 18_000 to 40_000, 40_000 to 90_000)
val captionColors = listOf("White", "Butter", "Pink", "Mint")
val captionPositions = listOf("Low", "Raised", "High")
fun choice(index: Int?, count: Int): Int = index?.takeIf { it in 0 until count } ?: 0
