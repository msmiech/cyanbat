package at.smiech.cyanbat.ecs

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** How [ContactCooldownComponent] spaces out a contact weapon's hits. */
class ContactCooldownTest {

    private val cooldown = ContactCooldownComponent()

    @Test
    fun `a weapon lands once and then waits out its rehit time`() {
        assertTrue(cooldown.take(ContactWeapon.ORB, now = 1f, seconds = 0.3f))
        assertFalse(
            cooldown.take(ContactWeapon.ORB, now = 1.1f, seconds = 0.3f),
            "landed again inside the wait"
        )
        assertFalse(cooldown.take(ContactWeapon.ORB, now = 1.29f, seconds = 0.3f))
        assertTrue(cooldown.take(ContactWeapon.ORB, now = 1.3f, seconds = 0.3f))
    }

    /** A refused hit does not push the wait back, or a target held in a weapon would never be hit again. */
    @Test
    fun `a refused hit does not start the wait over`() {
        cooldown.take(ContactWeapon.WAKE, now = 0f, seconds = 0.4f)
        cooldown.take(ContactWeapon.WAKE, now = 0.3f, seconds = 0.4f)

        assertTrue(cooldown.take(ContactWeapon.WAKE, now = 0.4f, seconds = 0.4f))
    }

    /** Asking is not landing: what is looked at and passed over can still be struck. */
    @Test
    fun `asking whether a weapon is ready does not land it`() {
        assertTrue(cooldown.ready(ContactWeapon.LEAP, now = 0f))
        assertTrue(cooldown.take(ContactWeapon.LEAP, now = 0f, seconds = 0.4f))

        assertFalse(cooldown.ready(ContactWeapon.LEAP, now = 0.3f))
        assertTrue(cooldown.ready(ContactWeapon.LEAP, now = 0.4f))
    }

    /** A leap for half must not keep the full shock off an enemy that is in the wake as well. */
    @Test
    fun `a leap does not hold the wake off`() {
        assertTrue(cooldown.take(ContactWeapon.LEAP, now = 0f, seconds = 0.4f))

        assertTrue(cooldown.take(ContactWeapon.WAKE, now = 0.1f, seconds = 0.4f))
    }

    @Test
    fun `each weapon waits on its own`() {
        assertTrue(cooldown.take(ContactWeapon.ORB, now = 0f, seconds = 0.3f))

        assertTrue(
            cooldown.take(ContactWeapon.WAKE, now = 0.1f, seconds = 0.4f),
            "the orb held the wake off"
        )
    }
}
