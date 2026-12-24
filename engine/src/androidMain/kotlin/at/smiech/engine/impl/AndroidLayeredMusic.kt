package at.smiech.engine.impl

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Process
import android.util.Log
import at.smiech.engine.LayeredMusic
import at.smiech.engine.Quantum
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * [LayeredMusic] on a streaming [AudioTrack]: a thread at audio priority pulls frames from the
 * [StemMixer] and writes them to the track.
 *
 * Structured like the desktop's `DesktopLayeredMusic`: one thread for the music's whole life, a
 * pause that fades out and lets the track drain rather than cutting a waveform mid-cycle, and a new
 * track when the one it plays on dies, as every track does when the system's audio service
 * restarts.
 */
class AndroidLayeredMusic(
    private val mixer: StemMixer,
    /**
     * Called once, on [dispose], so whatever created this can drop it: the next stage's run opens
     * its own music and disposes of this one.
     */
    private val onDisposed: (LayeredMusic) -> Unit = {},
) : LayeredMusic {
    private val lock = ReentrantLock()
    private val wake = lock.newCondition()
    private var thread: Thread? = null

    @Volatile
    private var wantPlaying = false

    @Volatile
    private var disposed = false

    override val layerCount: Int get() = mixer.layerCount
    override val isPlaying: Boolean get() = wantPlaying && !disposed

    override fun play() {
        lock.withLock {
            if (disposed) return
            wantPlaying = true
            if (thread == null) {
                thread = Thread(::pump, "cyanbat-layered-music").apply {
                    isDaemon = true
                    start()
                }
            }
            wake.signalAll()
        }
    }

    override fun pause() {
        wantPlaying = false
    }

    override fun setLayerLevel(layer: Int, level: Float, quantum: Quantum, fadeBeats: Float) =
        mixer.setLayerLevel(layer, level, quantum, fadeBeats)

    override fun setMuffle(amount: Float) = mixer.setMuffle(amount)

    override fun setPump(by: Int, depths: List<Float>) = mixer.setPump(by, depths)

    override fun setVolume(volume: Float) = mixer.setVolume(volume)

    override fun dispose() {
        lock.withLock {
            if (disposed) return
            disposed = true
            wantPlaying = false
            wake.signalAll()
        }
        onDisposed(this)
    }

    private fun pump() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        val pcm = ShortArray(WRITE_FRAMES * 2)
        var track: AudioTrack? = null
        var sounding = false
        // Whether the music has gone without a track since it last had one, so an outage is logged
        // once rather than every retry.
        var lost = false
        try {
            while (!disposed) {
                val open = track
                when {
                    wantPlaying && open == null -> {
                        track = openTrack(retrying = lost)
                        lost = track == null
                        if (lost) idle(whilePlaying = true, RETRY_MILLIS)
                    }

                    wantPlaying && open != null -> {
                        if (!sounding) {
                            mixer.fadeTransport(on = true)
                            open.play()
                            sounding = true
                        }
                        if (write(open, pcm)) {
                            // Music that does not loop stops itself at its end, as if paused there.
                            if (mixer.hasEnded) wantPlaying = false
                        } else {
                            // A dead track never comes back. The music picks up on a new one from
                            // where it had got to, after a moment for the audio service to return.
                            Log.w(TAG, "Layered music lost its track, reopening")
                            open.release()
                            track = null
                            sounding = false
                            lost = true
                            idle(whilePlaying = true, RETRY_MILLIS)
                        }
                    }

                    sounding && open != null -> {
                        mixer.fadeTransport(on = false)
                        // A track that dies here is found dead, and replaced, by the next play.
                        var delivered = true
                        while (delivered && !mixer.isSilenced) delivered = write(open, pcm)
                        // In streaming mode, stop() plays out what was written and then stops.
                        open.stop()
                        sounding = false
                    }

                    else -> idle(whilePlaying = false, IDLE_WAIT_MILLIS)
                }
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        } catch (exc: Exception) {
            Log.w(TAG, "Layered music stopped", exc)
        } finally {
            track?.release()
        }
    }

    /**
     * Sleeps until there is something to do, or [millis] at most: while the music is paused, until
     * it plays, and while it waits for a track, until it is disposed.
     */
    private fun idle(whilePlaying: Boolean, millis: Long) {
        lock.withLock {
            if (wantPlaying == whilePlaying && !disposed) wake.await(millis, TimeUnit.MILLISECONDS)
        }
    }

    /**
     * A track of its own for the music, or null when the system has none to give.
     *
     * @param retrying whether this follows a failure already logged.
     */
    private fun openTrack(retrying: Boolean): AudioTrack? =
        try {
            newTrack().also { if (retrying) Log.i(TAG, "Layered music back on a track") }
        } catch (exc: Exception) {
            // The game plays on in silence, and asks again in a moment.
            if (!retrying) Log.w(TAG, "Layered music unavailable", exc)
            null
        }

    private fun newTrack(): AudioTrack {
        val rate = mixer.sampleRate
        val minimum = AudioTrack.getMinBufferSize(
            rate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT,
        )
        return AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(rate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minimum, BUFFER_FRAMES * BYTES_PER_FRAME))
            .build()
    }

    /**
     * Mixes the next frames and hands them to [track], waiting for room.
     *
     * @return false when the track refuses them, as a dead one does.
     */
    private fun write(track: AudioTrack, pcm: ShortArray): Boolean {
        mixer.render(pcm, WRITE_FRAMES)
        var written = 0
        while (written < pcm.size && !disposed) {
            val result = track.write(pcm, written, pcm.size - written)
            if (result < 0) return false
            written += result
        }
        return true
    }

    private companion object {
        const val TAG = "CyanBat"
        const val BYTES_PER_FRAME = 4

        /** Frames written at a time: about 23 ms at 22.05 kHz. */
        const val WRITE_FRAMES = 512

        /**
         * The track's buffer, about 90 ms: the same trade of latency against
         * underruns as the desktop's.
         */
        const val BUFFER_FRAMES = 2048

        /** How long a paused pump sleeps between checks, should a wake-up be missed. */
        const val IDLE_WAIT_MILLIS = 250L

        /** How long the music goes without a track before it asks for one again. */
        const val RETRY_MILLIS = 1_000L
    }
}
