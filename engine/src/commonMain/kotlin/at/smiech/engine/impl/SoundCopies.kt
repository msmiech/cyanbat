package at.smiech.engine.impl

import kotlin.time.Duration
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * The players of one effect, for a platform whose player plays one sound at a time: as many as the
 * effect is heard over itself, so that its copies stack as they do on Android and in the browser.
 * The first is opened up front, the others as they are needed, and all are kept.
 *
 * @param lengthOf how long the effect a player holds is.
 * @param isHeard whether a player is still sounding, on a device that can fall behind [clock].
 * @param open opens another player, or gives null when there is none to be had.
 */
internal class SoundCopies<T : Any>(
    private val lengthOf: (T) -> Duration,
    private val clock: TimeSource = TimeSource.Monotonic,
    private val isHeard: (T) -> Boolean = { false },
    private val open: () -> T?,
) {
    /** A player, and when its last play is over; null before the first. */
    private class Copy<T>(val player: T) {
        var over: TimeMark? = null
    }

    private val copies = mutableListOf<Copy<T>>()
    private var closed = false

    init {
        add()
    }

    /**
     * A player that is not being heard, to be started at once: it counts as taken from here on for
     * the length of the effect. Null if there is none to be had, or [MAX] are heard already.
     */
    fun next(): T? {
        if (closed) return null
        val copy = copies.firstOrNull { it.over?.hasPassedNow() != false && !isHeard(it.player) }
            ?: (if (copies.size < MAX) add() else null)
            ?: return null
        copy.over = clock.markNow() + lengthOf(copy.player)
        return copy.player
    }

    /** Forgets [player], which has failed. */
    fun remove(player: T) {
        copies.removeAll { it.player == player }
    }

    /** Hands back every player, to be let go of. There is no [next] after this. */
    fun close(): List<T> {
        closed = true
        return copies.map { it.player }.also { copies.clear() }
    }

    private fun add(): Copy<T>? = open()?.let { player -> Copy(player).also { copies += it } }

    companion object {
        /** More copies of one effect than can be told apart; one more is left out. */
        const val MAX = 8
    }
}
