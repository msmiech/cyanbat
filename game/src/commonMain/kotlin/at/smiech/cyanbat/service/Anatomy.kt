package at.smiech.cyanbat.service

import at.smiech.cyanbat.service.Tissue.EYE
import at.smiech.cyanbat.service.Tissue.FLAME
import at.smiech.cyanbat.service.Tissue.FLESH
import at.smiech.cyanbat.service.Tissue.LIMB
import at.smiech.cyanbat.service.Tissue.SHELL
import at.smiech.cyanbat.service.Tissue.VAPOR
import at.smiech.cyanbat.service.Tissue.WING
import at.smiech.engine.ecs.Component
import at.smiech.engine.ecs.SpriteComponent

/**
 * What a creature bleeds: [color] as it flies and lies, and [shade] where it is thick. Insects run
 * green, the cave's imps violet, the worms' and the crab's is a rusty ichor, and what has bones
 * bleeds red. None is the bat's cyan, so nothing of it is taken for a shot of the player's.
 */
enum class Blood(val color: Int, val shade: Int) {
    RED(0xFFC8202C.toInt(), 0xFF6E0E1E.toInt()),
    GREEN(0xFF6CC038.toInt(), 0xFF2C661E.toInt()),
    LIME(0xFFCFDC3C.toInt(), 0xFF76861A.toInt()),
    VIOLET(0xFFAC44E4.toInt(), 0xFF54207E.toInt()),
    AMBER(0xFFE68A22.toInt(), 0xFF8A3E10.toInt()),
}

/** What a part of a creature is, which decides how it comes away; see [Wreckage]. */
enum class Tissue {
    /** Meat: falls, drips and lies where it drops. */
    FLESH,

    /** Shell, horn, claw and beak: hard and heavy, and it skips along the ground. */
    SHELL,

    /** Wings and fins: thrown far, then let down slowly from side to side. */
    WING,

    /** Legs and feelers: light, and spinning. */
    LIMB,

    /** An eye, or anything else round enough to bounce and roll. */
    EYE,

    /** Fire: burns away as it rises. */
    FLAME,

    /** Smoke that was holding a shape. */
    VAPOR,
}

/**
 * One part of a creature, as the line down the middle of it: x and y by turns, in pixels of one
 * frame of its art. [lines] has one for every frame, where the part moves as the creature does, or
 * a single one for all of them; a frame that hides the part has an empty one.
 */
class Section(val tissue: Tissue, private vararg val lines: IntArray) {
    fun line(frame: Int): IntArray = lines[if (lines.size == 1) 0 else frame % lines.size]
}

/**
 * Where a creature comes apart: its parts as they are drawn, so that it breaks into a head, wings,
 * legs and the halves of its shell rather than into squares. The cuts themselves are found in the
 * art, between one part's line and the next's; see [at.smiech.engine.cutUp].
 *
 * The lines are measured on the unhurt row of a creature's sheet, and do for its wounded rows too,
 * which are the same drawing knocked about. Art redrawn in another pose needs its lines measured
 * again, which `AnatomyTest` notices only if a part is left with nothing.
 *
 * @param blood what it bleeds, or null for what has none in it.
 */
class Anatomy(val blood: Blood?, vararg val sections: Section) {
    companion object {
        private val NONE = IntArray(0)

        private fun at(vararg line: Int): IntArray = line

        private fun part(tissue: Tissue, vararg lines: IntArray) = Section(tissue, *lines)

        /** The anatomy of an ordinary enemy. */
        fun of(species: EnemySpecies): Anatomy = when (species) {
            EnemySpecies.SCOUT, EnemySpecies.WEAVER, EnemySpecies.STRIKER -> IMP
            EnemySpecies.WASP -> WASP
            EnemySpecies.BEETLE -> BEETLE
            EnemySpecies.SPITTER -> SPITTER
            EnemySpecies.OWL -> OWL
            EnemySpecies.WISP -> WISP
            EnemySpecies.LOCUST -> LOCUST
            EnemySpecies.HAWK -> HAWK
            EnemySpecies.WYRMLING -> WYRMLING
            EnemySpecies.DJINN -> DJINN
            EnemySpecies.SCARAB -> SCARAB
            EnemySpecies.PIRANHA -> PIRANHA
            EnemySpecies.CRAB -> CRAB
            EnemySpecies.SHARK -> SHARK
            EnemySpecies.PUFFER -> PUFFER
            EnemySpecies.KRAIT -> KRAIT
        }

        /** The Sand Wyrm's part drawn on [sheetFrame] of its sheet: its head on 0 and 1. */
        fun ofSandWyrm(sheetFrame: Int): Anatomy =
            SAND_WYRM_PARTS[(sheetFrame - 1).coerceAtLeast(0)]

        /** The Naga's, likewise. */
        fun ofNaga(sheetFrame: Int): Anatomy = NAGA_PARTS[(sheetFrame - 1).coerceAtLeast(0)]

        /** The Sky Viper's, likewise, but for its wings, which come between its head and body. */
        fun ofSkyViper(sheetFrame: Int): Anatomy = when {
            sheetFrame < FIRST_WING -> SKY_VIPER_PARTS[0]
            sheetFrame < FIRST_COIL -> SKY_VIPER_WINGS
            else -> SKY_VIPER_PARTS[sheetFrame - FIRST_COIL + 1]
        }

        private const val FIRST_WING = 2
        private const val FIRST_COIL = 6

        /** A thin waist, a banded abdomen and a sting. */
        val WASP = Anatomy(
            blood = Blood.LIME,
            part(FLESH, at(7, 14, 5, 10)), // head
            part(FLESH, at(11, 14, 15, 15)), // thorax
            // wing
            part(WING, at(20, 6, 23, 9), at(21, 8, 26, 11), at(20, 6, 23, 9), at(21, 10, 26, 12)),
            part(FLESH, at(18, 13, 21, 16)), // abdomen
            part(SHELL, at(24, 16, 28, 17)), // sting
            part(LIMB, at(10, 20)), // leg
            part(LIMB, at(14, 20)), // leg
        )

        /** Two wing cases that spring apart along their seam. */
        val BEETLE = Anatomy(
            blood = Blood.GREEN,
            part(SHELL, at(2, 9, 5, 12)), // horn
            part(FLESH, at(5, 16, 5, 19)), // head
            part(SHELL, at(13, 10, 16, 14, 11, 16)), // case
            part(SHELL, at(23, 11, 27, 14)), // case
            part(FLESH, at(12, 20, 17, 20)), // belly
            part(FLESH, at(25, 19, 22, 20)), // belly
            part(WING, at(27, 8), at(27, 6, 29, 9), at(27, 6, 28, 10), at(26, 8)), // wing
            part(LIMB, at(11, 25), at(9, 24), at(11, 26), at(9, 26)), // leg
            part(LIMB, at(14, 24), at(17, 25), at(14, 25), at(17, 26)), // leg
            part(LIMB, at(22, 25), at(20, 24), at(22, 25), at(20, 25)), // leg
        )

        /** A balloon in ribs, under a rotor. */
        val SPITTER = Anatomy(
            blood = Blood.GREEN,
            part(SHELL, at(10, 5, 14, 5)), // rotor
            part(SHELL, at(20, 5, 24, 5)), // rotor
            part(FLESH, at(6, 18, 6, 15)), // snout
            part(EYE, at(12, 15)), // eye
            part(FLESH, at(12, 20, 15, 23)), // lobe
            part(FLESH, at(16, 11, 16, 14)), // lobe
            part(FLESH, at(20, 13, 20, 22)), // lobe
            part(FLESH, at(24, 15, 24, 20)), // lobe
        )

        val OWL = Anatomy(
            blood = Blood.RED,
            part(EYE, at(9, 14)), // eye
            part(FLESH, at(8, 9, 13, 10, 12, 17)), // head
            // wing
            part(
                WING,
                at(18, 4, 20, 10, 24, 6),
                at(20, 11, 23, 9),
                at(19, 10, 22, 13),
                at(20, 12, 23, 11),
            ),
            part(WING, at(28, 4, 28, 14), at(27, 9, 28, 13), NONE, at(27, 11, 28, 14)), // wing
            part(FLESH, at(14, 20, 17, 22)), // belly
            part(FLESH, at(22, 19, 22, 22)), // rump
            part(FLESH, at(28, 22)), // tail
        )

        /** Nothing in it to bleed: it gutters out as fire. */
        val WISP = Anatomy(
            blood = null,
            part(FLAME, at(10, 14, 13, 15)), // face
            part(FLAME, at(9, 9, 15, 9)), // crown
            part(FLAME, at(8, 20, 15, 21)), // belly
            part(FLAME, at(17, 14, 18, 17)), // side
            part(FLAME, at(22, 10), at(22, 11), at(22, 10), at(22, 8)), // tongue
            part(FLAME, at(25, 16), at(26, 14), at(24, 13), at(25, 15)), // tongue
            part(FLAME, at(22, 19), at(22, 18), at(22, 20), at(22, 21)), // tongue
        )

        val LOCUST = Anatomy(
            blood = Blood.LIME,
            part(FLESH, at(6, 15, 3, 10)), // head
            part(FLESH, at(12, 15)), // thorax
            part(FLESH, at(17, 14, 20, 17)), // abdomen
            part(FLESH, at(24, 17, 28, 18)), // tail
            // wing
            part(
                WING,
                at(20, 9, 25, 10),
                at(19, 10, 22, 10, 27, 12),
                at(20, 9, 25, 10),
                at(19, 12, 22, 11, 27, 14),
            ),
            part(LIMB, at(9, 21), at(9, 20), at(9, 21), at(9, 22)), // leg
            part(LIMB, at(13, 21), at(13, 20), at(13, 21), at(13, 22)), // leg
            part(LIMB, at(18, 21), at(19, 20), at(18, 21), at(17, 22)), // leg
        )

        val HAWK = Anatomy(
            blood = Blood.RED,
            part(SHELL, at(2, 15)), // beak
            part(FLESH, at(6, 13, 8, 15)), // head
            part(FLESH, at(10, 18, 13, 19)), // breast
            // wing
            part(
                WING,
                at(18, 5, 18, 8),
                at(23, 11, 25, 10),
                at(20, 20, 22, 21),
                at(21, 12, 23, 11),
            ),
            // wing
            part(
                WING,
                at(15, 10, 16, 13),
                at(16, 12, 15, 16),
                at(13, 16, 13, 20),
                at(16, 12, 15, 16),
            ),
            // back
            part(FLESH, at(21, 16, 20, 18), at(20, 17, 21, 18), at(14, 12, 18, 14), at(21, 18)),
            // tail
            part(
                FLESH,
                at(28, 13, 28, 17),
                at(28, 13, 28, 17),
                at(26, 14, 29, 12),
                at(28, 13, 28, 17),
            ),
        )

        /** Rings, like its elder. */
        val WYRMLING = Anatomy(
            blood = Blood.AMBER,
            part(FLESH, at(3, 17, 5, 21)), // maw
            part(FLESH, at(7, 11, 9, 15)), // skull
            part(FLESH, at(14, 12, 14, 18)), // ring
            part(FLESH, at(18, 13, 18, 18)), // ring
            part(FLESH, at(22, 14, 22, 18)), // ring
            part(FLESH, at(26, 15, 26, 17)), // ring
            part(FLESH, at(30, 15)), // tail
        )

        /** Smoke from the shoulders down. */
        val DJINN = Anatomy(
            blood = null,
            part(FLAME, at(14, 1)), // flame
            part(SHELL, at(10, 4, 13, 6)), // turban
            part(VAPOR, at(10, 9, 13, 10)), // head
            part(VAPOR, at(17, 13, 19, 16)), // arm
            part(VAPOR, at(11, 14, 12, 17)), // torso
            part(VAPOR, at(12, 21, 14, 24)), // tail
            part(VAPOR, at(20, 24)), // tail
            part(VAPOR, at(26, 19), at(28, 18), at(26, 19), at(25, 20)), // tail
        )

        /** It drops the ball it was rolling. */
        val SCARAB = Anatomy(
            blood = Blood.GREEN,
            part(EYE, at(3, 20, 4, 22)), // ball
            part(FLESH, at(6, 14, 7, 18)), // head
            part(SHELL, at(13, 11, 15, 17)), // case
            part(SHELL, at(23, 10, 26, 14)), // case
            part(SHELL, at(13, 21, 16, 21)), // belly
            part(SHELL, at(23, 21)), // belly
            part(WING, at(28, 9), at(28, 6), at(28, 6), at(28, 8)), // wing
            part(LIMB, at(9, 24), at(11, 25), at(9, 25), at(11, 25)), // leg
            part(LIMB, at(16, 25), at(14, 25), at(16, 26), at(14, 25)), // leg
            part(LIMB, at(19, 25), at(22, 25), at(19, 26), at(22, 25)), // leg
        )

        val PIRANHA = Anatomy(
            blood = Blood.RED,
            part(FLESH, at(4, 14, 9, 13)), // head
            part(FLESH, at(5, 18, 9, 19)), // jaw
            part(WING, at(16, 6)), // fin
            part(FLESH, at(13, 11, 14, 13)), // back
            part(FLESH, at(19, 11, 19, 13)), // back
            part(FLESH, at(13, 18)), // belly
            part(FLESH, at(19, 18)), // belly
            // tail
            part(
                FLESH,
                at(27, 10, 26, 14),
                at(27, 10, 26, 14),
                at(25, 14, 27, 20),
                at(26, 13, 27, 20),
            ),
        )

        val CRAB = Anatomy(
            blood = Blood.AMBER,
            part(SHELL, at(7, 10, 2, 9)), // claw
            part(SHELL, at(6, 21, 2, 19)), // claw
            part(LIMB, at(14, 7, 14, 9)), // stalk
            part(LIMB, at(17, 6, 17, 9)), // stalk
            part(FLAME, at(12, 16, 13, 19)), // face
            part(SHELL, at(18, 13, 18, 15)), // shell
            part(SHELL, at(25, 14, 27, 17)), // shell
            part(FLESH, at(17, 20)), // belly
            part(FLESH, at(24, 20)), // belly
            part(LIMB, at(15, 25), at(18, 26), at(15, 25), at(18, 26)), // leg
            part(LIMB, at(22, 26), at(26, 25), at(22, 26), at(26, 25)), // leg
            part(LIMB, at(29, 24), NONE, at(29, 24), NONE), // leg
        )

        /** The only one drawn facing right. */
        val SHARK = Anatomy(
            blood = Blood.RED,
            part(WING, at(16, 3, 16, 10)), // fin
            part(FLESH, at(3, 14, 5, 18, 3, 22)), // tail
            part(FLESH, at(26, 17, 29, 18)), // head
            part(FLESH, at(27, 21, 23, 22)), // jaw
            part(FLESH, at(22, 16, 19, 21)), // gills
            part(FLESH, at(17, 17, 13, 22)), // trunk
            part(FLESH, at(11, 16, 9, 20)), // trunk
            part(WING, at(13, 25)), // fin
        )

        val PUFFER = Anatomy(
            blood = Blood.LIME,
            part(EYE, at(13, 12)), // eye
            part(FLESH, at(9, 15, 8, 12)), // lip
            part(FLESH, at(15, 7, 18, 9)), // top
            part(FLESH, at(22, 13, 22, 9)), // back
            part(FLESH, at(16, 15)), // side
            part(FLESH, at(12, 20)), // belly
            part(FLESH, at(20, 20)), // belly
            part(FLESH, at(28, 14)), // tail
        )

        /** Bands, head to tail. */
        val KRAIT = Anatomy(
            blood = Blood.RED,
            part(FLESH, at(3, 15, 7, 15)), // head
            part(FLESH, at(12, 13), at(12, 17), at(12, 15), at(12, 11)), // coil
            part(FLESH, at(16, 11), at(16, 15), at(16, 17), at(16, 14)), // coil
            part(FLESH, at(20, 14), at(20, 12), at(20, 16), at(20, 18)), // coil
            part(FLESH, at(24, 16), at(24, 14), at(24, 13), at(24, 16)), // coil
            part(FLESH, at(29, 18), at(29, 16), at(29, 12), at(29, 13)), // tail
        )

        /** The cave's three, and the Caco Imp, which is the last of them enlarged. */
        val IMP = Anatomy(
            blood = Blood.VIOLET,
            part(EYE, at(12, 15)), // eye
            part(FLESH, at(10, 12, 15, 11)), // crown
            part(SHELL, at(14, 7), at(14, 6), at(14, 5), at(14, 6)), // horn
            part(SHELL, at(20, 8), at(20, 7), at(20, 6), at(20, 7)), // horn
            // wing
            part(
                WING,
                at(22, 12, 24, 8),
                at(23, 10, 22, 14),
                at(24, 10, 24, 14),
                at(23, 10, 22, 14),
            ),
            part(FLESH, at(11, 19, 14, 20)), // jaw
            part(FLESH, at(18, 16, 18, 20)), // back
            part(LIMB, at(11, 25)), // foot
            part(LIMB, at(16, 25), at(16, 25), at(16, 23), at(15, 25)), // foot
        )

        /** The wings go in panels between their veins, the eyespots whole. */
        val MOTH_QUEEN = Anatomy(
            blood = Blood.GREEN,
            // antennae
            part(
                LIMB,
                at(22, 28, 28, 20),
                at(24, 30, 29, 22),
                at(22, 33, 28, 25),
                at(24, 32, 29, 22),
            ),
            part(
                LIMB,
                at(31, 29, 36, 24),
                at(31, 31, 37, 26),
                at(31, 33, 36, 28),
                at(31, 32, 37, 26),
            ),
            part(EYE, at(12, 41), at(12, 42), at(12, 45), at(12, 43)), // eye
            // head to tail
            part(
                FLESH,
                at(16, 36, 18, 47),
                at(16, 37, 18, 48),
                at(16, 40, 18, 51),
                at(16, 38, 18, 49),
            ),
            part(
                FLESH,
                at(26, 38, 26, 49),
                at(26, 39, 26, 50),
                at(26, 42, 26, 53),
                at(26, 40, 26, 51),
            ),
            part(
                FLESH,
                at(34, 37, 36, 50),
                at(34, 38, 36, 51),
                at(34, 41, 36, 54),
                at(34, 39, 36, 52),
            ),
            part(
                FLESH,
                at(43, 44, 43, 54),
                at(43, 45, 43, 55),
                at(43, 48, 43, 58),
                at(43, 46, 43, 56),
            ),
            part(
                FLESH,
                at(49, 44, 49, 54),
                at(49, 45, 49, 55),
                at(49, 48, 49, 58),
                at(49, 46, 49, 56),
            ),
            part(
                FLESH,
                at(57, 49, 58, 52),
                at(57, 50, 58, 53),
                at(57, 53, 58, 56),
                at(57, 51, 58, 54),
            ),
            // forewing
            part(
                WING,
                at(46, 30, 52, 30),
                at(46, 36, 54, 37),
                at(52, 43, 62, 46),
                at(46, 34, 54, 35),
            ),
            part(WING, at(73, 17), at(76, 39), at(72, 48, 75, 53), at(74, 36)),
            part(
                WING,
                at(62, 20, 66, 34, 74, 30),
                at(66, 32, 66, 42, 68, 50),
                at(36, 62, 38, 70),
                at(64, 29, 66, 38, 66, 48),
            ),
            part(
                WING,
                at(62, 43, 68, 44),
                at(60, 59, 72, 52),
                at(50, 65, 50, 74),
                at(60, 56, 72, 50),
            ),
            part(WING, at(66, 3, 54, 17), at(76, 20, 60, 28), at(63, 64), at(74, 16, 60, 24)),
            part(WING, NONE, NONE, at(70, 58, 70, 66), NONE),
            // hindwing
            part(WING, at(46, 62, 50, 66), at(40, 66, 48, 70), NONE, at(40, 64, 48, 68)),
            part(WING, at(62, 62), at(56, 68), NONE, at(56, 67)),
            part(WING, at(69, 57, 67, 66), at(65, 64, 62, 72), NONE, at(64, 62, 62, 70)),
            part(LIMB, at(20, 58), at(20, 60), at(20, 61), at(20, 60)), // legs
            part(LIMB, at(30, 58), at(30, 60), at(29, 60), at(30, 60)),
        )

        private val SAND_WYRM_PARTS = listOf(
            Anatomy(
                blood = Blood.AMBER,
                part(SHELL, at(3, 12, 11, 12)), // mandibles
                part(SHELL, at(3, 38, 11, 41), at(3, 40, 11, 41)),
                part(FLESH, at(9, 26)), // maw
                part(FLESH, at(17, 16, 17, 36)), // rings
                part(FLESH, at(25, 15, 25, 38)),
                part(FLESH, at(36, 16, 36, 38)),
                part(FLESH, at(44, 20, 43, 34)),
                part(SHELL, at(21, 7)), // spines
                part(SHELL, at(33, 6)),
                part(SHELL, at(41, 9)),
            ),
            Anatomy(
                blood = Blood.AMBER,
                part(SHELL, at(25, 4)), // spine
                part(FLESH, at(11, 18, 10, 26)), // plate
                part(FLESH, at(14, 36)),
                part(FLESH, at(27, 12, 30, 18)),
                part(FLESH, at(28, 28, 33, 30)),
                part(FLESH, at(28, 38)),
                part(FLESH, at(42, 22, 41, 30)),
            ),
            Anatomy(
                blood = Blood.AMBER,
                part(SHELL, at(28, 5)), // spine
                part(FLESH, at(13, 18, 12, 26)), // plate
                part(FLESH, at(14, 35)),
                part(FLESH, at(28, 13, 29, 19)),
                part(FLESH, at(29, 28)),
                part(FLESH, at(29, 36)),
                part(FLESH, at(39, 22, 38, 30)),
            ),
            Anatomy(
                blood = Blood.AMBER,
                part(SHELL, at(28, 9)), // spine
                part(FLESH, at(14, 20, 14, 27)), // plate
                part(FLESH, at(15, 33)),
                part(FLESH, at(27, 18)),
                part(FLESH, at(27, 29)),
                part(FLESH, at(36, 24)),
            ),
            Anatomy(
                blood = Blood.AMBER,
                part(FLESH, at(13, 22, 13, 28)), // tail
                part(FLESH, at(22, 20, 22, 30)),
                part(FLESH, at(29, 24)),
                part(FLESH, at(38, 25, 43, 20)),
            ),
        )

        private val NAGA_PARTS = listOf(
            Anatomy(
                blood = Blood.VIOLET,
                part(FLESH, at(8, 21, 14, 24), at(8, 20, 14, 21)), // snout
                part(EYE, at(18, 19)), // eye
                part(SHELL, at(16, 13)), // crown
                part(SHELL, at(22, 11)),
                part(SHELL, at(27, 13)),
                part(WING, at(36, 10, 42, 13)), // hood
                part(WING, at(34, 19, 44, 22)),
                part(WING, at(36, 28, 45, 32)),
                part(WING, at(38, 37, 44, 40)),
                part(FLESH, at(12, 30, 20, 30), at(12, 34, 20, 35)), // jaw
                part(FLESH, NONE, at(14, 28)),
                part(FLESH, at(27, 34, 30, 44)), // throat
                part(FLESH, at(31, 54, 31, 60)),
                part(FLESH, at(40, 48, 42, 60)),
                part(LIMB, at(2, 27), NONE), // tongue
                part(FLESH, at(26, 20, 28, 25)), // cheek
            ),
            Anatomy(
                blood = Blood.VIOLET,
                part(FLESH, at(8, 24, 10, 32)), // coil
                part(FLESH, at(22, 22, 22, 32)),
                part(FLESH, at(12, 41, 26, 42)),
                part(FLESH, at(42, 22, 42, 32)),
                part(FLESH, at(55, 26, 54, 33)),
                part(FLESH, at(42, 42, 52, 41)),
            ),
            Anatomy(
                blood = Blood.VIOLET,
                part(FLESH, at(10, 26, 11, 32)), // coil
                part(FLESH, at(23, 23, 23, 33)),
                part(FLESH, at(14, 41, 27, 42)),
                part(FLESH, at(42, 23, 42, 33)),
                part(FLESH, at(53, 27, 52, 33)),
                part(FLESH, at(42, 42, 50, 41)),
            ),
            Anatomy(
                blood = Blood.VIOLET,
                part(FLESH, at(14, 27, 15, 32)), // coil
                part(FLESH, at(25, 24, 25, 32)),
                part(FLESH, at(18, 38, 28, 39)),
                part(FLESH, at(40, 24, 41, 32)),
                part(FLESH, at(50, 28, 49, 33)),
                part(FLESH, at(42, 39)),
            ),
            Anatomy(
                blood = Blood.VIOLET,
                part(FLESH, at(20, 30)), // coil
                part(FLESH, at(28, 28)),
                part(FLESH, at(24, 37)),
                part(FLESH, at(38, 28)),
                part(FLESH, at(44, 32)),
                part(FLESH, at(40, 37)),
            ),
            Anatomy(
                blood = Blood.VIOLET,
                part(FLESH, at(9, 30)), // tail
                part(FLESH, at(14, 28, 14, 36)),
                part(FLESH, at(24, 29, 24, 34)),
                part(FLESH, at(34, 29)),
                part(FLESH, at(46, 27, 54, 25)),
            ),
        )

        private val SKY_VIPER_PARTS = listOf(
            Anatomy(
                blood = Blood.GREEN,
                part(WING, at(38, 18, 36, 26)), // crest
                part(WING, at(48, 18, 46, 26)),
                part(WING, at(57, 22, 54, 28)),
                part(FLESH, at(16, 34, 22, 31, 30, 33)), // skull
                part(EYE, at(25, 35)), // eye
                part(FLESH, at(18, 45, 30, 46), at(20, 54, 36, 53)), // jaws and neck
                part(FLESH, at(40, 36, 46, 42), at(24, 47, 34, 46)),
                part(FLESH, at(56, 40), at(42, 36, 46, 42)),
                part(FLESH, at(64, 40), at(56, 40)),
                part(FLESH, at(46, 49), at(64, 40)),
            ),
            Anatomy(
                blood = Blood.GREEN,
                part(FLESH, at(22, 36, 22, 46)), // coil
                part(FLESH, at(31, 33, 31, 40)),
                part(FLESH, at(31, 46)),
                part(FLESH, at(40, 40)),
                part(FLESH, at(50, 33, 50, 40)),
                part(FLESH, at(50, 47)),
                part(FLESH, at(59, 36, 59, 46)),
            ),
            Anatomy(
                blood = Blood.GREEN,
                part(FLESH, at(25, 38)), // coil
                part(FLESH, at(32, 34, 32, 45)),
                part(FLESH, at(40, 40)),
                part(FLESH, at(48, 34, 48, 45)),
                part(FLESH, at(55, 38)),
            ),
            Anatomy(
                blood = Blood.GREEN,
                part(FLESH, at(27, 38)), // coil
                part(FLESH, at(33, 35, 33, 45)),
                part(FLESH, at(40, 40)),
                part(FLESH, at(50, 36, 50, 44)),
            ),
            Anatomy(
                blood = Blood.GREEN,
                part(FLESH, at(30, 40)), // coil
                part(FLESH, at(40, 40)),
                part(FLESH, at(49, 40)),
            ),
            Anatomy(
                blood = Blood.GREEN,
                part(FLESH, at(19, 36, 19, 44)), // tail
                part(FLESH, at(28, 40)),
                part(FLESH, at(36, 40, 40, 40)),
                part(FLESH, at(48, 41)),
                part(FLESH, at(58, 37, 66, 42)),
                part(SHELL, at(61, 47)), // barb
            ),
        )

        val SKY_VIPER_WINGS = Anatomy(
            blood = Blood.GREEN,
            part(SHELL, at(40, 40), at(40, 39), at(40, 39), at(40, 39)), // shoulder
            // membrane
            part(
                WING,
                at(41, 30, 43, 20, 44, 8),
                at(56, 28, 66, 20),
                at(52, 38, 62, 40),
                at(50, 30, 56, 20),
            ),
            part(WING, at(48, 10, 54, 16), at(66, 15, 58, 22), at(70, 43), at(60, 30)),
            part(WING, at(47, 24, 52, 26), at(73, 30, 72, 33), at(52, 46, 58, 52), at(64, 26)),
            part(WING, at(60, 28, 64, 32), at(60, 34), at(60, 63, 58, 58), at(54, 36)),
            part(WING, at(52, 36), at(48, 35), at(66, 54, 66, 50), NONE),
        )
    }
}

/** Gives a creature the [anatomy] it comes apart by. */
class AnatomyComponent(val anatomy: Anatomy) : Component {
    /** The line of each of its parts in the frame [sprite] is showing. */
    fun lines(sprite: SpriteComponent): List<IntArray> {
        val frame = (sprite.srcX - sprite.baseSrcX) / sprite.srcWidth
        return anatomy.sections.map { it.line(frame) }
    }
}
