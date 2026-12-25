package at.smiech.engine.impl

import java.lang.reflect.Proxy
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.Clip
import javax.sound.sampled.LineUnavailableException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

/**
 * What an effect makes of its clips, and of losing them, with clips that make no sound: a machine
 * running the tests may have no sound device. Which clip is due is [SoundCopies]'s, and its test's.
 */
class DesktopSoundTest {
    private val clock = TestTimeSource()
    private val clips = mutableListOf<FakeClip>()
    private var available = true

    /** Half a second long. */
    private val sound by lazy {
        DesktopSound(
            PcmBuffer(AudioFormat(8000f, 16, 1, true, false), ByteArray(8000)),
            clock,
            newClip = {
                if (!available) throw LineUnavailableException()
                FakeClip().also { clips += it }.clip
            },
        )
    }

    /** What a [Clip] is asked, as far as [DesktopSound] goes. */
    private class FakeClip {
        var starts = 0
        var running = false
        var failing = false
        var closed = false

        val clip = Proxy.newProxyInstance(
            Clip::class.java.classLoader,
            arrayOf(Clip::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "start" -> if (failing) throw IllegalStateException("gone") else starts++
                "stop" -> running = false
                "close" -> closed = true
            }
            when (method.returnType) {
                Boolean::class.javaPrimitiveType -> method.name == "isRunning" && running
                else -> null
            }
        } as Clip
    }

    private fun starts() = clips.map { it.starts }

    @Test
    fun `an effect played over itself takes another clip`() {
        sound.play(1f)
        clock += 100.milliseconds
        sound.play(1f)
        assertEquals(listOf(1, 1), starts())
    }

    /** The device can be behind the clock, and stops the clip only once it is through. */
    @Test
    fun `a clip still running is left to finish`() {
        sound.play(1f)
        clips.single().running = true
        clock += 600.milliseconds
        sound.play(1f)
        assertEquals(listOf(1, 1), starts())
        clips.first().running = false
        sound.play(1f)
        assertEquals(listOf(2, 1), starts())
    }

    @Test
    fun `a clip that fails is replaced`() {
        sound.play(1f)
        clock += 500.milliseconds
        clips.single().failing = true
        sound.play(1f)
        assertEquals(true, clips.single().closed)
        sound.play(1f)
        assertEquals(listOf(1, 1), starts())
    }

    @Test
    fun `without a device a clip is asked for only now and then`() {
        available = false
        sound.play(1f)
        available = true
        clock += DesktopSound.REOPEN - 1.milliseconds
        sound.play(1f)
        assertEquals(emptyList(), starts())
        clock += 1.milliseconds
        sound.play(1f)
        assertEquals(listOf(1), starts())
    }

    @Test
    fun `every clip is stopped and closed with the sound`() {
        sound.play(1f)
        sound.play(1f)
        clips.forEach { it.running = true }
        sound.dispose()
        assertEquals(listOf(true, true), clips.map { it.closed })
        assertEquals(listOf(false, false), clips.map { it.running })
        sound.play(1f)
        assertEquals(listOf(1, 1), starts())
    }
}
