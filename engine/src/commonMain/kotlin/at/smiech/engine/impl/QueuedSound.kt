package at.smiech.engine.impl

import at.smiech.engine.Sound
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeSource

/**
 * [sound], played off the game's thread by whatever [queue] hands its work to: one thread, so that
 * effects start in the order they were asked for.
 *
 * Starting an effect asks the system for an output, and it answers in its own time: a few
 * milliseconds on a phone as a rule and more than a whole frame when it is busy, or most of a second
 * on a desktop whose sound device was asleep. On the game's thread that was a dropped frame wherever
 * a shot hit.
 *
 * An effect still waiting after [LATEST] is not played at all. What it belongs to is long past on
 * screen, and a device that has just woken up would play every one that waited for it at once.
 */
class QueuedSound(
    private val sound: Sound,
    private val clock: TimeSource = TimeSource.Monotonic,
    private val queue: (work: () -> Unit) -> Unit,
) : Sound {
    override fun play(volume: Float) {
        val asked = clock.markNow()
        queue { if (asked.elapsedNow() <= LATEST) sound.play(volume) }
    }

    /** After whatever is queued, which would otherwise play on a sound already let go of. */
    override fun dispose() = queue(sound::dispose)

    companion object {
        /** The longest an effect may wait to be played: about when it would be noticed as late. */
        val LATEST = 100.milliseconds
    }
}
