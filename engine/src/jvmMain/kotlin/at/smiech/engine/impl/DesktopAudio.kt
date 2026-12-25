package at.smiech.engine.impl

import at.smiech.engine.Audio
import at.smiech.engine.LayeredMusic
import at.smiech.engine.Music
import at.smiech.engine.MusicGrid
import at.smiech.engine.Sound
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.FloatControl
import kotlin.math.log10
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Desktop [Audio] built on javax.sound.sampled.
 *
 * Sounds go through AudioSystem, which decodes the effects' plain PCM WAVs itself. Music is decoded
 * by the shared [StemMixer] instead; see [Audio.newMusic] and [Audio.newLayeredMusic].
 *
 * The effects are played on a thread of their own, since a sound device can take most of a second
 * to wake up for the first of them; see [QueuedSound].
 *
 * @param assetStream opens an asset by filename; each call must return a fresh stream, since
 *   decoding consumes it.
 */
class DesktopAudio(private val assetStream: (String) -> InputStream) : Audio {
    /** Plays the effects. Whatever it is asked once this is disposed of is dropped. */
    private val effects = ThreadPoolExecutor(
        1,
        1,
        0L,
        TimeUnit.MILLISECONDS,
        LinkedBlockingQueue(),
        { work -> Thread(work, "cyanbat-effects").apply { isDaemon = true } },
        ThreadPoolExecutor.DiscardPolicy(),
    )
    private val sounds = mutableListOf<Sound>()
    private val layered = mutableListOf<LayeredMusic>()

    override fun newMusic(filename: String): Music = TrackMusic.of(clip(filename), ::play)

    override fun newSound(filename: String): Sound =
        QueuedSound(DesktopSound(decodeToPcm(assetStream(filename)))) { effects.execute(it) }
            .also { sounds.add(it) }

    override fun newLayeredMusic(stems: List<String>, grid: MusicGrid): LayeredMusic =
        play(StemMixer(stems.map(::clip), grid))

    override fun dispose() {
        sounds.forEach { it.dispose() }
        // Iterates a copy, because each instance removes itself from the list as it is disposed.
        layered.toList().forEach { it.dispose() }
        sounds.clear()
        layered.clear()
        // Once it has let go of the sounds.
        effects.shutdown()
    }

    private fun clip(name: String): ImaAdpcmClip =
        ImaAdpcmClip.parse(assetStream(name).use { it.readBytes() })

    private fun play(mixer: StemMixer): LayeredMusic =
        DesktopLayeredMusic(mixer) { layered.remove(it) }.also { layered.add(it) }
}

/** Decoded PCM audio, held in memory. */
internal class PcmBuffer(val format: AudioFormat, val bytes: ByteArray) {
    /** How long it plays. */
    val length: Duration
        get() = (bytes.size / format.frameSize / format.frameRate.toDouble()).seconds
}

/** Reads [source] through the SPI chain and converts it to plain signed PCM. */
internal fun decodeToPcm(source: InputStream): PcmBuffer {
    AudioSystem.getAudioInputStream(source.buffered()).use { encoded ->
        val target = pcmFormatFor(encoded.format)
        AudioSystem.getAudioInputStream(target, encoded).use { decoded ->
            val out = ByteArrayOutputStream()
            decoded.copyTo(out)
            return PcmBuffer(target, out.toByteArray())
        }
    }
}

private fun pcmFormatFor(source: AudioFormat) = AudioFormat(
    AudioFormat.Encoding.PCM_SIGNED,
    source.sampleRate,
    16,
    source.channels,
    source.channels * 2,
    source.sampleRate,
    false
)

/**
 * Applies a linear 0..1 volume to a line.
 *
 * MASTER_GAIN is in decibels, so the mapping is logarithmic. The clamp matters: a FloatControl
 * throws on a value out of its range, where Android's SoundPool clamps silently.
 */
internal fun setLineVolume(control: FloatControl?, volume: Float) {
    val c = control ?: return
    val clamped = volume.coerceIn(0f, 1f)
    val db = if (clamped <= 0f) c.minimum else (20f * log10(clamped)).coerceIn(c.minimum, c.maximum)
    c.value = db
}

/**
 * A short effect, decoded up front and replayed from [Clip]s. Silent while no line is available.
 *
 * Played over itself, it takes another clip ([SoundCopies]). One clip cannot start over while it is
 * heard: it hands a short effect to the device whole, waits for the last of it to sound and then
 * stops, and with it whatever was asked of it in the meantime, which lost every second hit or kill
 * in quick succession.
 *
 * Played one after another on the effects' thread, and nothing a sound device does may throw out of
 * it: a clip that fails, as one can once the system's output has changed under it, is let go of,
 * and another is opened on the next play. Once one could not be opened, whether as the run started
 * or since, the next try is [REOPEN] away.
 *
 * @param newClip a clip on the system's output, yet to be opened.
 */
internal class DesktopSound(
    private val pcm: PcmBuffer,
    private val clock: TimeSource = TimeSource.Monotonic,
    private val newClip: () -> Clip = AudioSystem::getClip,
) : Sound {
    /** When [open] may be tried again; null until it has failed. */
    private var reopenAt: TimeMark? = null

    private val clips = SoundCopies({ pcm.length }, clock, Clip::isRunning, ::open)

    override fun play(volume: Float) {
        val clip = clips.next() ?: return
        try {
            if (clip.isControlSupported(FloatControl.Type.MASTER_GAIN)) {
                val gain = clip.getControl(FloatControl.Type.MASTER_GAIN) as? FloatControl
                setLineVolume(gain, volume)
            }
            clip.framePosition = 0
            clip.start()
        } catch (exc: Exception) {
            System.err.println("CyanBat: sound effect failed, reopening - $exc")
            clip.close()
            clips.remove(clip)
            SoundDevices.lineFailed()
        }
    }

    private fun open(): Clip? {
        if (reopenAt?.hasPassedNow() == false) return null
        var opened: Clip? = null
        return try {
            opened = newClip()
            opened.open(pcm.format, pcm.bytes, 0, pcm.bytes.size)
            opened
        } catch (_: Exception) {
            opened?.close()
            reopenAt = clock.markNow() + REOPEN
            SoundDevices.lineFailed()
            null
        }
    }

    /**
     * Stops what is still heard and gives it a moment before closing it. Closing holds the device's
     * lock while it waits for the clip's thread to end, and a clip cut off mid-sound needs that lock
     * to end: two seconds go by for each, in which nothing else can open a line.
     */
    override fun dispose() {
        val open = clips.close()
        val heard = open.filter { it.isRunning }
        heard.forEach { it.stop() }
        if (heard.isNotEmpty()) Thread.sleep(STOP_MILLIS)
        open.forEach { it.close() }
    }

    companion object {
        /**
         * The least time between two tries at opening a clip, which keeps the other effects waiting.
         */
        val REOPEN = 2.seconds

        /** Long enough for a stopped clip's thread to notice. */
        private const val STOP_MILLIS = 30L
    }
}
