package at.smiech.cyanbat.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.concurrent.Volatile

/**
 * Whether creatures bleed.
 *
 * Separate from [SettingsRepository], as [AudioSettings] is, because the game loop reads it at
 * every blow and cannot suspend on a Flow mid-frame.
 */
interface BloodSettings {
    val bloodEnabled: Boolean

    companion object {
        /** For hosts with no settings store of their own. */
        val Default: BloodSettings = object : BloodSettings {
            override val bloodEnabled = true
        }
    }
}

/**
 * [BloodSettings] kept current by collecting a [SettingsRepository], as [ObservedAudioSettings]
 * keeps the sound's.
 *
 * None until the first value arrives, unlike the rest: a player who turned blood off should not be
 * shown any because their settings were slow to read, and nothing bleeds in a run's first moments
 * for anyone else to miss.
 *
 * @param scope canceled by the host when the game goes away.
 */
class ObservedBloodSettings(
    repository: SettingsRepository,
    scope: CoroutineScope,
) : BloodSettings {

    @Volatile
    override var bloodEnabled: Boolean = false
        private set

    init {
        scope.launch { repository.isBloodEnabled.collect { bloodEnabled = it } }
    }
}
