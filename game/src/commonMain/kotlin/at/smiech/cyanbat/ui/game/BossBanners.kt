package at.smiech.cyanbat.ui.game

import at.smiech.cyanbat.resources.Res
import at.smiech.cyanbat.resources.boss_caco_imp
import at.smiech.cyanbat.resources.boss_caco_imp_blazes
import at.smiech.cyanbat.resources.boss_caco_imp_charges
import at.smiech.cyanbat.resources.boss_caco_imp_embers
import at.smiech.cyanbat.resources.boss_caco_imp_falls
import at.smiech.cyanbat.resources.boss_caco_imp_fire_shield
import at.smiech.cyanbat.resources.boss_moth_queen
import at.smiech.cyanbat.resources.boss_moth_queen_enraged
import at.smiech.cyanbat.resources.boss_moth_queen_falls
import at.smiech.cyanbat.resources.boss_moth_queen_swarm
import at.smiech.cyanbat.resources.boss_naga
import at.smiech.cyanbat.resources.boss_naga_brood
import at.smiech.cyanbat.resources.boss_naga_enraged
import at.smiech.cyanbat.resources.boss_naga_falls
import at.smiech.cyanbat.resources.boss_naga_strikes
import at.smiech.cyanbat.resources.boss_naga_tide
import at.smiech.cyanbat.resources.boss_sand_wyrm
import at.smiech.cyanbat.resources.boss_sand_wyrm_brood
import at.smiech.cyanbat.resources.boss_sand_wyrm_enraged
import at.smiech.cyanbat.resources.boss_sand_wyrm_falls
import at.smiech.cyanbat.resources.boss_sky_viper
import at.smiech.cyanbat.resources.boss_sky_viper_enraged
import at.smiech.cyanbat.resources.boss_sky_viper_falls
import at.smiech.cyanbat.resources.boss_sky_viper_rain
import at.smiech.cyanbat.service.BossKind
import org.jetbrains.compose.resources.StringResource

// What each boss is announced by; the generator and the brains know it only by its kind.

/** What the boss is called, which is the banner it arrives on. */
internal val BossKind.arrivalBanner: StringResource
    get() = when (this) {
        BossKind.MOTH_QUEEN -> Res.string.boss_moth_queen
        BossKind.CACO_IMP -> Res.string.boss_caco_imp
        BossKind.SAND_WYRM -> Res.string.boss_sand_wyrm
        BossKind.NAGA -> Res.string.boss_naga
        BossKind.SKY_VIPER -> Res.string.boss_sky_viper
    }

/**
 * The banner the boss falls under: a whole line rather than its name plus a word, since in some
 * languages the word has to agree with the name.
 */
internal val BossKind.fallBanner: StringResource
    get() = when (this) {
        BossKind.MOTH_QUEEN -> Res.string.boss_moth_queen_falls
        BossKind.CACO_IMP -> Res.string.boss_caco_imp_falls
        BossKind.SAND_WYRM -> Res.string.boss_sand_wyrm_falls
        BossKind.NAGA -> Res.string.boss_naga_falls
        BossKind.SKY_VIPER -> Res.string.boss_sky_viper_falls
    }

/** What the boss announces on entering phase [phase]. */
internal fun BossKind.phaseBanner(phase: Int): StringResource = when (this) {
    BossKind.SKY_VIPER ->
        if (phase >= 3) Res.string.boss_sky_viper_enraged else Res.string.boss_sky_viper_rain

    BossKind.CACO_IMP -> when (phase) {
        2 -> Res.string.boss_caco_imp_charges
        3 -> Res.string.boss_caco_imp_embers
        4 -> Res.string.boss_caco_imp_fire_shield
        else -> Res.string.boss_caco_imp_blazes
    }

    BossKind.MOTH_QUEEN ->
        if (phase >= 3) Res.string.boss_moth_queen_enraged else Res.string.boss_moth_queen_swarm

    BossKind.SAND_WYRM ->
        if (phase >= 3) Res.string.boss_sand_wyrm_enraged else Res.string.boss_sand_wyrm_brood

    BossKind.NAGA -> when (phase) {
        2 -> Res.string.boss_naga_strikes
        3 -> Res.string.boss_naga_brood
        4 -> Res.string.boss_naga_tide
        else -> Res.string.boss_naga_enraged
    }
}
