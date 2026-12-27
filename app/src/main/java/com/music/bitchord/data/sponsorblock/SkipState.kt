package com.music.bitchord.data.sponsorblock

/**
 * Pure per-play SponsorBlock skipping state machine.
 *
 * - Position enters a planned segment: emits [Action.SeekTo] or [Action.EndTrack], once.
 * - Listener seeks into a segment manually or taps Undo: that segment is suppressed for this play.
 */
class SkipState(private val segments: List<SponsorBlock.Segment>) {
    sealed interface Action {
        data class SeekTo(val toMs: Long, val segment: SponsorBlock.Segment) : Action
        data class EndTrack(val segment: SponsorBlock.Segment) : Action
    }

    private val leftAlone = HashSet<String>()
    private val skipped = HashSet<String>()

    val parts: List<SponsorBlock.Segment> get() = segments

    fun at(positionMs: Long, durationMs: Long): Action? {
        val part = segments.firstOrNull {
            positionMs >= it.startMs - START_EARLY_MS && positionMs < it.endMs - TOLERANCE_MS
        } ?: return null
        if (part.uuid in leftAlone || part.uuid in skipped) return null
        skipped += part.uuid
        return if (durationMs > 0 && part.endMs >= durationMs - END_SLACK_MS) {
            Action.EndTrack(part)
        } else {
            Action.SeekTo(part.endMs, part)
        }
    }

    fun soughtTo(positionMs: Long) {
        segments.firstOrNull { positionMs >= it.startMs && positionMs < it.endMs - TOLERANCE_MS }
            ?.let { leftAlone += it.uuid }
    }

    fun undo(uuid: String) {
        leftAlone += uuid
    }

    fun startPart(): SponsorBlock.Segment? = segments.firstOrNull { it.startMs <= START_EARLY_MS }

    companion object {
        const val TOLERANCE_MS = 300L
        const val START_EARLY_MS = 150L
        const val END_SLACK_MS = 1_000L

        fun heardMs(fromMs: Long, toMs: Long, skipped: List<SponsorBlock.Segment>): Long {
            if (toMs <= fromMs) return 0L
            val cut = skipped.sumOf { s -> (minOf(toMs, s.endMs) - maxOf(fromMs, s.startMs)).coerceAtLeast(0L) }
            return (toMs - fromMs - cut).coerceAtLeast(0L)
        }
    }
}
