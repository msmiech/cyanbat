package at.smiech.cyanbat.data

import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ObservedBloodSettingsTest {

    @Test
    fun `follows the player's setting as it changes`() = runTest {
        val repository = FakeSettingsRepository()
        val settings = ObservedBloodSettings(repository, backgroundScope)
        yield()
        assertTrue(settings.bloodEnabled)

        repository.setBloodEnabled(false)
        yield()

        assertFalse(settings.bloodEnabled)
    }

    /** The other way round from the sound: a slow read must not show blood to who turned it off. */
    @Test
    fun `shows none before the setting has been read`() = runTest {
        val settings = ObservedBloodSettings(FakeSettingsRepository(), backgroundScope)
        assertFalse(settings.bloodEnabled)
    }

    @Test
    fun `a host with no settings of its own shows it`() {
        assertTrue(BloodSettings.Default.bloodEnabled)
    }
}
