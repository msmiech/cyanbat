package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.resource.GameText
import at.smiech.cyanbat.resources.Res
import at.smiech.cyanbat.resources.combo_blaze
import at.smiech.cyanbat.resources.combo_cold
import at.smiech.cyanbat.resources.combo_comet
import at.smiech.cyanbat.resources.combo_firestorm
import at.smiech.cyanbat.resources.combo_flame
import at.smiech.cyanbat.resources.combo_spark
import at.smiech.cyanbat.resources.combo_star
import at.smiech.cyanbat.resources.combo_supernova
import at.smiech.cyanbat.resources.combo_wildfire
import at.smiech.cyanbat.util.COMBO_KILL_FLARE
import at.smiech.cyanbat.util.TICK_INITIAL
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** How [ComboMeter] pops, flares and douses the readout. */
class ComboMeterTest {

    private val meter = ComboMeter(Random(3))
    private val g = RectRecordingGraphics()

    /** The ladder's titles in English, which is all of the game's text the meter reads. */
    private val text = GameText(
        mapOf(
            Res.string.combo_cold to "Combo:",
            Res.string.combo_spark to "SPARK",
            Res.string.combo_flame to "FLAME",
            Res.string.combo_blaze to "BLAZE",
            Res.string.combo_wildfire to "WILDFIRE",
            Res.string.combo_firestorm to "FIRESTORM",
            Res.string.combo_comet to "COMET",
            Res.string.combo_star to "STAR",
            Res.string.combo_supernova to "SUPERNOVA",
        )
    )

    /** One frame the way the screen runs it: a tick, then a draw. */
    private fun frame(streak: Int, multiplier: Int = 1 + streak / 3) {
        meter.update(TICK_INITIAL, streak, multiplier)
        meter.draw(g, X, BASELINE, text)
    }

    /** Kills three ticks apart, from the streak after [from] up to [to]. */
    private fun killsTo(to: Int, from: Int = 0) {
        for (streak in from + 1..to) repeat(3) { frame(streak) }
    }

    @Test
    fun `cold it draws as one plain line`() {
        frame(streak = 0)
        assertFalse(meter.burning)
        assertEquals(listOf("Combo: x1"), g.strings.distinct())
        assertTrue(g.rects.isEmpty(), "nothing is burning yet")
    }

    @Test
    fun `a step pops the count and flares the fire`() {
        frame(streak = 2)
        assertEquals(0f, meter.popTime)

        frame(streak = 3)

        assertTrue(meter.burning)
        assertTrue(meter.popTime > 0f)
        assertTrue(meter.flare > 0.9f)
    }

    @Test
    fun `a kill between steps fans the fire without a pop`() {
        killsTo(3)
        // Long enough for the step's pop and flare to have settled.
        repeat(60) { frame(streak = 3) }
        assertEquals(0f, meter.popTime)
        assertEquals(0f, meter.flare)

        frame(streak = 4)

        assertEquals(0f, meter.popTime, "a kill that earns no step is no pop")
        assertTrue(meter.flare > 0f && meter.flare <= COMBO_KILL_FLARE)
    }

    @Test
    fun `a hit douses it and the fire gutters out`() {
        killsTo(15)
        assertTrue(meter.fireLit)
        val burningColors = g.rects.map { it.color }.toSet()

        g.rects.clear()
        frame(streak = 0)

        assertFalse(meter.burning)
        assertEquals(0f, meter.popTime)
        assertEquals(0f, meter.flare)
        assertTrue(g.rects.isNotEmpty(), "the fire should still be going out")
        assertTrue(
            g.rects.all { it.color in burningColors },
            "the dying fire should keep the colors it burned in, not turn the cold readout's cyan",
        )
        // The fire's grid is forty-two cells tall, and it goes out in as many ticks as it is tall.
        repeat(42) { frame(streak = 0) }
        assertFalse(meter.fireLit)
    }

    /** The flames, rather than the pips, which are three pixels tall, or a spark, one cell wide. */
    private fun RectRecordingGraphics.flames() = rects.filter { it.height == 2 && it.width > 2 }

    @Test
    fun `the fire burns all round the letters and stays off the score above when it is small`() {
        killsTo(30)
        repeat(20) { frame(streak = 30) }
        g.rects.clear()
        repeat(20) { frame(streak = 30) }
        val fire = g.flames()
        assertTrue(fire.any { it.y >= BASELINE }, "nothing licks out under the letters")
        assertTrue(fire.any { it.y < BASELINE - 25 }, "no flames stand over them")

        val small = ComboMeter(Random(3))
        repeat(60) {
            small.update(TICK_INITIAL, 3, 2)
            small.draw(g, X, BASELINE, text)
        }
        g.rects.clear()
        repeat(60) {
            small.update(TICK_INITIAL, 3, 2)
            small.draw(g, X, BASELINE, text)
        }
        assertTrue(g.flames().all { it.y > 20 }, "a first step's fire reached the score")
    }

    @Test
    fun `the fire stands taller the longer the streak`() {
        fun height(multiplier: Int): Float {
            val meter = ComboMeter(Random(3))
            val g = RectRecordingGraphics()
            var total = 0
            repeat(160) {
                g.rects.clear()
                meter.update(TICK_INITIAL, (multiplier - 1) * 3, multiplier)
                meter.draw(g, X, BASELINE, text)
                if (it >= 60) total += BASELINE - g.flames().minOf { rect -> rect.y }
            }
            return total / 100f
        }

        val heights = listOf(2, 6, 13, 35).map(::height)
        assertTrue(heights.zipWithNext().all { (a, b) -> b > a + 3f }, "they stood $heights tall")
    }

    @Test
    fun `each kill toward the next step lights a pip`() {
        killsTo(6)
        repeat(60) { frame(streak = 6) }
        fun lit(streak: Int): Int {
            g.rects.clear()
            frame(streak)
            // The three pips are drawn last, after their backing.
            val pips = g.rects.filter { it.height == 3 }.takeLast(3)
            assertEquals(3, pips.size)
            return pips.count { (it.color shr 8 and 0xFF) > 0x70 }
        }
        assertEquals(0, lit(6))
        assertEquals(1, lit(7))
        assertEquals(2, lit(8))
        assertEquals(3, lit(9), "a step lands with all of them lit")
    }

    private companion object {
        const val X = 5
        const val BASELINE = 74
    }
}
