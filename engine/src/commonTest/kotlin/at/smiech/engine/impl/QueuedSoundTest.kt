package at.smiech.engine.impl

import at.smiech.engine.Sound
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

/** What is played, and in what order, when the thread that plays it is slow to get to it. */
class QueuedSoundTest {
    private val heard = mutableListOf<String>()
    private val waiting = mutableListOf<() -> Unit>()
    private val clock = TestTimeSource()

    private fun sound(name: String) = QueuedSound(
        object : Sound {
            override fun play(volume: Float) {
                heard += "$name at $volume"
            }

            override fun dispose() {
                heard += "$name gone"
            }
        },
        clock,
    ) { waiting += it }

    private fun runQueue() {
        waiting.toList().also { waiting.clear() }.forEach { it() }
    }

    @Test
    fun `nothing is played on the thread that asks for it`() {
        sound("hit").play(0.5f)
        assertEquals(emptyList(), heard)
        runQueue()
        assertEquals(listOf("hit at 0.5"), heard)
    }

    @Test
    fun `sounds that waited a moment are played in order`() {
        sound("shot").play(0.25f)
        clock += 40.milliseconds
        sound("hit").play(0.5f)
        clock += 60.milliseconds
        runQueue()
        assertEquals(listOf("shot at 0.25", "hit at 0.5"), heard)
    }

    /** As when a sound device takes most of a second to wake up. */
    @Test
    fun `a sound that waited too long is left out and the next is played`() {
        val shot = sound("shot")
        shot.play(0.25f)
        clock += QueuedSound.LATEST + 1.milliseconds
        shot.play(0.75f)
        runQueue()
        assertEquals(listOf("shot at 0.75"), heard)
    }

    @Test
    fun `a sound is let go of after what was asked of it however late`() {
        val shot = sound("shot")
        shot.play(0.25f)
        shot.dispose()
        assertEquals(emptyList(), heard)
        clock += 50.milliseconds
        runQueue()
        assertEquals(listOf("shot at 0.25", "shot gone"), heard)

        shot.dispose()
        clock += 500.milliseconds
        runQueue()
        assertEquals("shot gone", heard.last())
    }
}
