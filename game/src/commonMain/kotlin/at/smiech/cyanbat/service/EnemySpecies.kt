package at.smiech.cyanbat.service

import at.smiech.cyanbat.ecs.ShotPattern
import at.smiech.cyanbat.ecs.Volley
import at.smiech.cyanbat.util.SWARM_SPREAD_X
import at.smiech.engine.ecs.EnemyMovementType

/**
 * How a species arrives: alone, or as a group that moves as one.
 *
 * @param cost how many ordinary spawns' worth of time the group buys the player. A
 *   swarm is one spawn event, so the gap after a group is stretched by its cost to
 *   keep the stage's density steady.
 */
enum class Squad(val cost: Float) {
    /** Alone, out of the right-hand edge. */
    SOLO(1f),

    /** A loose flock, spread around a shared path; see [EnemyMovementType.STING] and its like. */
    SWARM(2.6f),

    /** Five in a V, the leader at the point; see [EnemyMovementType.FORMATION]. */
    V_FORMATION(2.4f),

    /**
     * Alone, from under the sand along the bottom edge; see
     * [EnemyMovementType.PORPOISE]. Costed above a loner because its cruise in is the
     * player's warning, and another leaper right behind would arrive inside it.
     */
    BURROW(1.4f),

    /**
     * Alone, from behind: in from the left edge along the waterline with only its fin showing,
     * overtaking the bat; see [EnemySpecies.SHARK]. Costed like [BURROW], for the same reason.
     */
    FROM_BEHIND(1.4f),
}

/**
 * A gun an enemy carries from the moment it spawns.
 *
 * @param interval seconds between volleys.
 * @param volleys what each trigger pull fires, in turn; see [at.smiech.cyanbat.ecs.GunComponent].
 */
data class EnemyGun(val interval: Float, val volleys: List<Volley>)

/**
 * Everything the game knows about one kind of enemy: its sprite, how it flies, how
 * it fights, and how it arrives.
 *
 * Not its strength: health and damage come from the wave that spawns it, which a species only
 * scales, so a species is the same creature in the first minute and the fifth, just tougher.
 *
 * @param strip which type strip of its stage's sheet it animates from, as [EntityFactory.srcXOf]
 *   addresses them. Every stage's sheet counts from zero.
 * @param speedX closing speed in framebuffer pixels per tick, before the wave's multiplier.
 * @param movement how it flies.
 * @param shotVariant the colorway of `shot.png` its bolts are drawn in, matching the sprite.
 * @param squad how it arrives.
 * @param swarmSpread how far a swarm of them is strung out behind its first, in frame pixels.
 * @param hitPointFactor scales the wave's health, so a swarm's members can be weak and a lone tank
 *   strong without a table of their own.
 * @param damageFactor scales the wave's damage likewise.
 * @param collisionTolerance how far inside its frame the hit box sits, so a frame's empty corners
 *   do not turn a visible miss into a hit.
 * @param gun what it fires, for the species that always shoot.
 * @param armable whether a wave's `gunChance` can hand it a gun it would not otherwise carry.
 * @param innateShield a shield it always spawns with, as a fraction of its health. Zero for none.
 * @param shieldRegrowth the fraction of that shield that grows back per second once
 *   the enemy has gone [at.smiech.cyanbat.util.SHIELD_REGROWTH_DELAY_SECONDS]
 *   unhit. Zero for one that stays broken.
 * @param canBeShielded whether a wave's `shieldChance` can give it a shield.
 * @param facesHeading whether its sprite turns to point where it flies, for flights that arc (a
 *   loop, a leap, a weave).
 * @param drawnFacingRight whether its art faces right, unlike every other hostile's: for the one
 *   that comes from behind.
 */
enum class EnemySpecies(
    val strip: Int,
    val speedX: Float,
    val movement: EnemyMovementType,
    val shotVariant: Int,
    val squad: Squad = Squad.SOLO,
    val swarmSpread: Float = SWARM_SPREAD_X,
    val hitPointFactor: Float = 1f,
    val damageFactor: Float = 1f,
    val collisionTolerance: Float = 5f,
    val gun: EnemyGun? = null,
    val armable: Boolean = false,
    val innateShield: Float = 0f,
    val shieldRegrowth: Float = 0f,
    val canBeShielded: Boolean = false,
    val facesHeading: Boolean = false,
    val drawnFacingRight: Boolean = false,
) {
    // --- the cave, on `enemies.png` ------------------------------------------------------------

    /** The quick one: slides over into the player's lane, levels out, and bolts down it. */
    SCOUT(strip = 0, speedX = -2.3f, movement = EnemyMovementType.BOLT, shotVariant = 1),

    /** Comes tumbling in coils. */
    WEAVER(
        strip = 1, speedX = -1.5f, movement = EnemyMovementType.CORKSCREW, shotVariant = 2,
        damageFactor = 0.8f,
    ),

    /** Slashes across the player's lane from corner to corner, hanging shuddering at each. */
    STRIKER(
        strip = 2, speedX = -1.2f, movement = EnemyMovementType.SLASH, shotVariant = 3,
        damageFactor = 0.75f,
    ),

    // --- the jungle, on `jungleEnemies.png` ----------------------------------------------------

    /**
     * Comes in swarms, each one weak. The swarm sways in loose, masses into a ball, and stings: one
     * after another, in a stream through where the player was. Massed, it is one target.
     */
    WASP(
        strip = 0, speedX = -1.9f, movement = EnemyMovementType.STING, shotVariant = 2,
        squad = Squad.SWARM, hitPointFactor = 0.45f, damageFactor = 0.6f, collisionTolerance = 8f,
    ),

    /**
     * The tank: slow, lurching, always behind a shield, firing heavy bolts straight ahead, until it
     * lowers its head and rams.
     */
    BEETLE(
        strip = 1, speedX = -1.1f, movement = EnemyMovementType.RAM, shotVariant = 3,
        hitPointFactor = 1.5f, damageFactor = 1.2f,
        gun = EnemyGun(3.2f, listOf(Volley(ShotPattern.STRAIGHT, speed = 2.6f))),
        innateShield = 0.8f,
    ),

    /** Hops on its rotor from perch to perch, above the player and below, shooting at them. */
    SPITTER(
        strip = 2, speedX = -1.6f, movement = EnemyMovementType.SKIRMISH, shotVariant = 4,
        hitPointFactor = 1.0f, damageFactor = 0.8f,
        gun = EnemyGun(1.9f, listOf(Volley(ShotPattern.AIMED, speed = 2.4f))),
        canBeShielded = true,
    ),

    /** Glides in over the player, checks its swing, and swoops down through them and up again. */
    OWL(
        strip = 3, speedX = -1.5f, movement = EnemyMovementType.SWOOP, shotVariant = 2,
        hitPointFactor = 1.1f, damageFactor = 1.3f, armable = true, canBeShielded = true,
    ),

    /**
     * Flies in a V that folds up into a line and opens again the other way up; later in the stage,
     * some of the formation is armed.
     */
    WISP(
        strip = 4, speedX = -1.7f, movement = EnemyMovementType.FORMATION, shotVariant = 5,
        squad = Squad.V_FORMATION, hitPointFactor = 0.7f, damageFactor = 0.8f,
        collisionTolerance = 6f, armable = true, canBeShielded = true,
    ),

    // --- the desert, on `desertEnemies.png` ----------------------------------------------------

    /**
     * The desert's swarm: a rolling cloud of locusts, faster and flimsier than the jungle's wasps,
     * opening up and drawing in as it turns. Better cut through than flown round.
     */
    LOCUST(
        strip = 0, speedX = -2.1f, movement = EnemyMovementType.CLOUD, shotVariant = 5,
        squad = Squad.SWARM, hitPointFactor = 0.36f, damageFactor = 0.55f, collisionTolerance = 8f,
    ),

    /**
     * Makes a loop on its way through and comes out of it stooping at the player, turning to point
     * along it all; later in the day some are armed.
     */
    HAWK(
        strip = 1, speedX = -1.8f, movement = EnemyMovementType.LOOP, shotVariant = 5,
        hitPointFactor = 0.85f, damageFactor = 0.85f, armable = true, canBeShielded = true,
        facesHeading = true,
    ),

    /**
     * The Sand Wyrm's brood. Comes in under the sand with only its ridged back showing, and leaps
     * out at the player's height, twice over; see [EnemyMovementType.PORPOISE].
     */
    WYRMLING(
        strip = 2, speedX = -1.6f, movement = EnemyMovementType.PORPOISE, shotVariant = 3,
        squad = Squad.BURROW, hitPointFactor = 1.0f, damageFactor = 0.8f, collisionTolerance = 6f,
        facesHeading = true,
    ),

    /**
     * Hangs on station, throws fans of three, and fades out to come back somewhere else, on the
     * player's other side.
     *
     * Slower to fire than the spitter, since each volley is three bolts: at the spitter's pace, the
     * djinn on station by dusk filled the frame with fire just as the Sand Wyrm arrived.
     */
    DJINN(
        strip = 3, speedX = -1.5f, movement = EnemyMovementType.BLINK, shotVariant = 4,
        hitPointFactor = 1.0f, damageFactor = 0.8f,
        gun = EnemyGun(
            3.4f,
            listOf(
                Volley(
                    ShotPattern.AIMED_FAN,
                    count = 3,
                    spreadDegrees = 14f,
                    speed = 2.3f,
                    damageFactor = 0.6f
                )
            ),
        ),
        canBeShielded = true,
    ),

    /**
     * The desert's tank: its shield grows back if left alone, and with it broken it backs away
     * until it has, so a scarab is one to finish once started.
     */
    SCARAB(
        strip = 4, speedX = -1.0f, movement = EnemyMovementType.SHELTER, shotVariant = 3,
        hitPointFactor = 1.2f, damageFactor = 0.75f,
        gun = EnemyGun(3.4f, listOf(Volley(ShotPattern.STRAIGHT, speed = 2.6f))),
        innateShield = 0.6f, shieldRegrowth = 0.35f,
    ),

    // --- the lagoon, on `lagoonEnemies.png` ----------------------------------------------------

    /**
     * The lagoon's swarm: a school of piranhas, quicker than the desert's locusts and as flimsy,
     * bounding along one behind another.
     */
    PIRANHA(
        strip = 0, speedX = -2.3f, movement = EnemyMovementType.SCHOOL, shotVariant = 5,
        squad = Squad.SWARM, swarmSpread = 80f, hitPointFactor = 0.38f, damageFactor = 0.45f,
        collisionTolerance = 8f,
    ),

    /**
     * The lagoon's tank: a crab whose shell grows back if left alone, sidling to and fro across the
     * player's lane as it comes, and firing heavy bolts straight ahead.
     */
    CRAB(
        strip = 1, speedX = -1.1f, movement = EnemyMovementType.SIDLE, shotVariant = 3,
        hitPointFactor = 1.15f, damageFactor = 0.9f,
        gun = EnemyGun(3.0f, listOf(Volley(ShotPattern.STRAIGHT, speed = 2.7f))),
        innateShield = 0.55f, shieldRegrowth = 0.3f,
    ),

    /**
     * Comes from behind: in from the left edge along the waterline with only its fin showing,
     * shadowing the bat from below until the fin sinks, and then leaping at its height, turning
     * along its arc. The only enemy that does not come from ahead, so the only one drawn facing
     * right.
     */
    SHARK(
        strip = 2,
        speedX = 1.5f,
        movement = EnemyMovementType.STALK,
        shotVariant = 3,
        squad = Squad.FROM_BEHIND,
        hitPointFactor = 1.4f,
        damageFactor = 1.4f,
        collisionTolerance = 6f,
        facesHeading = true,
        drawnFacingRight = true,
    ),

    /**
     * Floats in and up and down, stops dead, and throws a ring of spines that kicks it back, a
     * boss's pattern in an ordinary enemy. Slow to fire again, since a ring is eight bolts: at the
     * djinn's pace the puffers filled the frame with spines before the Naga rose.
     */
    PUFFER(
        strip = 3, speedX = -1.5f, movement = EnemyMovementType.PUFF, shotVariant = 2,
        hitPointFactor = 1.1f, damageFactor = 0.9f,
        gun = EnemyGun(
            4.4f,
            listOf(Volley(ShotPattern.RADIAL, count = 8, speed = 1.9f, damageFactor = 0.5f))
        ),
        canBeShielded = true,
    ),

    /**
     * The Naga's brood: a sea krait weaving in a wide S that narrows onto the player as it nears,
     * turning along it so it swims rather than slides. Later in the stage some are armed.
     */
    KRAIT(
        strip = 4, speedX = -1.7f, movement = EnemyMovementType.SERPENTINE, shotVariant = 5,
        hitPointFactor = 1.0f, damageFactor = 1.0f, collisionTolerance = 6f,
        armable = true, canBeShielded = true, facesHeading = true,
    ),
    ;

    /**
     * The stage whose enemy sheet it is drawn from, and so which sheet its [strip] counts on. A stage
     * flies only its own species, the endless stage every stage's.
     */
    val home: Int
        get() = when (this) {
            WASP, BEETLE, SPITTER, OWL, WISP -> 1
            SCOUT, WEAVER, STRIKER -> 2
            LOCUST, HAWK, WYRMLING, DJINN, SCARAB -> 3
            PIRANHA, CRAB, SHARK, PUFFER, KRAIT -> 4
        }

    companion object {
        /** The gun a wave hands an [armable] species: slow, straight and infrequent. */
        val ISSUED_GUN = EnemyGun(2.8f, listOf(Volley(ShotPattern.STRAIGHT, speed = 2.4f)))

        /**
         * The gun issued instead to something [drawnFacingRight], which comes from behind: a
         * straight bolt would fly away from the bat, so it aims.
         */
        val ISSUED_AIMED_GUN = EnemyGun(2.8f, listOf(Volley(ShotPattern.AIMED, speed = 2.4f)))
    }
}
