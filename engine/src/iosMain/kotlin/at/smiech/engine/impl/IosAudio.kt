package at.smiech.engine.impl

import at.smiech.engine.Audio
import at.smiech.engine.LayeredMusic
import at.smiech.engine.Music
import at.smiech.engine.MusicGrid
import at.smiech.engine.Sound
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioPlayer
import platform.Foundation.NSData
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_create
import kotlin.time.Duration.Companion.seconds

/**
 * iOS [Audio]: effects through AVAudioPlayer, which plays their WAVs as they are, and music decoded
 * by the shared [StemMixer] and played on the app's one engine
 * ([IosAudioDevice]); see [Audio.newMusic] and [Audio.newLayeredMusic].
 *
 * The effects are played on a serial queue of their own, as a player can wait on the system's audio
 * service to start, and the main thread has the frame to draw; see [QueuedSound].
 */
class IosAudio(
    private val device: IosAudioDevice,
    private val assets: IosAssets,
) : Audio {
    private val effects = dispatch_queue_create("at.smiech.cyanbat.effects", null)
    private val sounds = mutableListOf<Sound>()
    private val layered = mutableListOf<LayeredMusic>()

    override fun newMusic(filename: String): Music = TrackMusic.of(clip(filename), ::play)

    override fun newSound(filename: String): Sound =
        QueuedSound(IosSound(assets.data(filename))) { dispatch_async(effects, it) }
            .also { sounds.add(it) }

    override fun newLayeredMusic(stems: List<String>, grid: MusicGrid): LayeredMusic =
        play(StemMixer(stems.map(::clip), grid))

    override fun dispose() {
        sounds.forEach { it.dispose() }
        // Iterates a copy, because each instance removes itself from the list as it is disposed.
        layered.toList().forEach { it.dispose() }
        sounds.clear()
        layered.clear()
    }

    private fun clip(name: String): ImaAdpcmClip = ImaAdpcmClip.parse(assets.bytes(name))

    private fun play(mixer: StemMixer): LayeredMusic =
        IosLayeredMusic(mixer, device) { layered.remove(it) }.also { layered.add(it) }
}

/**
 * A short effect, played from the start by a player that is not in use: played over itself, it
 * takes another, since a player starting over cuts off what it was playing ([SoundCopies]). Silent
 * if it cannot be decoded.
 *
 * Made on the main thread and played and disposed of on the effects' queue, one after another.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosSound(private val data: NSData) : Sound {
    private val players = SoundCopies<AVAudioPlayer>({ it.duration.seconds }, open = ::open)

    override fun play(volume: Float) {
        val player = players.next() ?: return
        player.volume = volume.coerceIn(0f, 1f)
        player.currentTime = 0.0
        player.play()
    }

    override fun dispose() {
        players.close().forEach { it.stop() }
    }

    private fun open(): AVAudioPlayer? =
        AVAudioPlayer(data = data, error = null).also { it.prepareToPlay() }
}
