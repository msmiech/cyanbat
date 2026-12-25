package at.smiech.engine.impl

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

/** Which player a sound half a second long is given, each named by the order it was opened in. */
class SoundCopiesTest {
    private val clock = TestTimeSource()
    private val heard = mutableSetOf<String>()
    private var opened = 0
    private var available = true
    private val copies by lazy {
        SoundCopies({ 500.milliseconds }, clock, { it in heard }) {
            if (available) "player ${++opened}" else null
        }
    }

    @Test
    fun `a sound played over itself takes another player`() {
        assertEquals("player 1", copies.next())
        clock += 499.milliseconds
        assertEquals("player 2", copies.next())
        clock += 1.milliseconds
        assertEquals("player 1", copies.next())
    }

    @Test
    fun `a sound that has been heard out keeps to one player`() {
        repeat(5) {
            assertEquals("player 1", copies.next())
            clock += 500.milliseconds
        }
        assertEquals(1, opened)
    }

    /** The device can be behind the clock, and a player is free only once it is through. */
    @Test
    fun `a player still sounding is left to finish however late it is`() {
        copies.next()
        heard += "player 1"
        clock += 600.milliseconds
        assertEquals("player 2", copies.next())
        clock += 600.milliseconds
        heard.clear()
        assertEquals("player 1", copies.next())
    }

    @Test
    fun `there is an end to the copies`() {
        repeat(SoundCopies.MAX) { assertEquals("player ${it + 1}", copies.next()) }
        assertNull(copies.next())
        clock += 500.milliseconds
        assertEquals("player 1", copies.next())
    }

    @Test
    fun `a player that could not be opened is asked for again`() {
        available = false
        assertNull(copies.next())
        available = true
        assertEquals("player 1", copies.next())
    }

    @Test
    fun `a player that failed is not given out again`() {
        copies.next()
        copies.remove("player 1")
        clock += 500.milliseconds
        assertEquals("player 2", copies.next())
    }

    @Test
    fun `there are no players once closed`() {
        copies.next()
        copies.next()
        assertEquals(listOf("player 1", "player 2"), copies.close())
        clock += 500.milliseconds
        assertNull(copies.next())
        assertEquals(emptyList(), copies.close())
    }
}
