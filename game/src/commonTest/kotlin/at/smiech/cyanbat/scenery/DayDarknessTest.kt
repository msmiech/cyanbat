package at.smiech.cyanbat.scenery

import at.smiech.engine.ecs.LightingSystem
import kotlin.test.Test
import kotlin.test.assertEquals

/** How dark the desert and the lagoon are flown as their skies turn. */
class DayDarknessTest {

    /** Exactly daylight, which is what costs the frame nothing. */
    @Test
    fun `by day there is no dark at all`() {
        for (position in listOf(0f, 0.3f, 0.6f)) {
            assertEquals(LightingSystem.DAYLIGHT, Daylight.ambient(position), "desert, $position")
        }
        for (position in listOf(0.4f, 0.7f, 1f)) {
            assertEquals(LightingSystem.DAYLIGHT, Daybreak.ambient(position), "lagoon, $position")
        }
    }

    @Test
    fun `the desert's boss and the lagoon's start are met at the dead of night`() {
        assertEquals(Daylight.nightAmbient, Daylight.ambient(1f))
        assertEquals(Daybreak.nightAmbient, Daybreak.ambient(0f))
    }

    @Test
    fun `night only falls over the desert and only lifts off the lagoon`() {
        val hours = (0..100).map { it / 100f }
        assertEquals(hours.map(Daylight::darkness).sorted(), hours.map(Daylight::darkness))
        assertEquals(
            hours.map(Daybreak::darkness).sortedDescending(),
            hours.map(Daybreak::darkness)
        )
    }
}
