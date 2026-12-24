package at.smiech.cyanbat.service

import at.smiech.cyanbat.ecs.ElitePalette
import at.smiech.cyanbat.util.BEHIND_HOLD_X_MAX_FRACTION
import at.smiech.cyanbat.util.BEHIND_HOLD_X_MIN_FRACTION
import at.smiech.cyanbat.util.BOSS_BAR_HEIGHT
import at.smiech.cyanbat.util.BOSS_BAR_TOP
import at.smiech.cyanbat.util.BOSS_BAR_WIDTH
import at.smiech.cyanbat.util.BOSS_SPRITE_SCALE
import at.smiech.cyanbat.util.BURROW_SHOWING
import at.smiech.cyanbat.util.ELITE_FIRE_INTERVAL_FACTOR
import at.smiech.cyanbat.util.ELITE_HIT_POINT_FACTOR
import at.smiech.cyanbat.util.FIRST_SHOT_JITTER
import at.smiech.cyanbat.util.FORMATION_RANKS
import at.smiech.cyanbat.util.FORMATION_RANK_SPACING_X
import at.smiech.cyanbat.util.FORMATION_RANK_SPACING_Y
import at.smiech.cyanbat.util.GROUP_EDGE_MARGIN
import at.smiech.cyanbat.util.HOLD_X_MAX_FRACTION
import at.smiech.cyanbat.util.HOLD_X_MIN_FRACTION
import at.smiech.cyanbat.util.NAGA_BODY_DAMAGE
import at.smiech.cyanbat.util.NAGA_FRAME
import at.smiech.cyanbat.util.NAGA_HEAD_DAMAGE
import at.smiech.cyanbat.util.SAND_WYRM_BODY_DAMAGE
import at.smiech.cyanbat.util.SAND_WYRM_FRAME
import at.smiech.cyanbat.util.SAND_WYRM_HEAD_DAMAGE
import at.smiech.cyanbat.util.SKY_VIPER_BODY_DAMAGE
import at.smiech.cyanbat.util.SKY_VIPER_FRAME
import at.smiech.cyanbat.util.SKY_VIPER_HEAD_DAMAGE
import at.smiech.cyanbat.util.SWARM_SIZE
import at.smiech.cyanbat.util.SWARM_SIZE_MAX
import at.smiech.cyanbat.util.SWARM_SIZE_PER_TWO_WAVES
import at.smiech.cyanbat.util.SWARM_SPREAD_Y
import at.smiech.cyanbat.util.WAVE_SHIELD_FRACTION
import at.smiech.cyanbat.util.WOUND_ROWS
import at.smiech.engine.Pixmap
import at.smiech.engine.ecs.EnemyMovementType
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.math.Rect
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * Runs a stage's enemies against its clock.
 *
 * The generator owns only the clock and the dice: what to spawn at a given second is
 * [StageProgression]'s answer, which this turns into entities, so the difficulty curve can be
 * tested without a running game.
 *
 * Time accumulates from the caller's fixed tick rather than a wall clock, so a paused game is a
 * paused stage.
 *
 * @param enemyPixmap the stage's enemy sheet, which every species of that stage is drawn from.
 * @param bossPixmap the sheet of a boss drawn at its own size, for the stages that have one.
 * @param onWaveChanged fired with the new wave whenever the stage crosses a minute boundary, so
 *   the screen can announce it. Not fired for the opening wave, which needs no announcing.
 * @param onBossSpawned fired once, with the boss entity, when the stage's boss arrives.
 * @param onBossPhaseChanged fired when a boss with phases enters a new one.
 * @param onBossWindup fired as the Caco Imp starts to wind up a charge, for the screen to sound it.
 * @param encorePixmap the sheet of the stage's second boss, for a stage with one; see
 *   [StageDesign.encore] and [spawnEncore].
 * @param onEncoreBite fired the moment the second boss's entrance bites the bat.
 * @param onEncoreArrived fired when the second boss has made its entrance and its fight begins.
 * @param sheets the sheet each species is drawn from, for a stage that flies other stages' species
 *   (the endless stage); by default every species is drawn from [enemyPixmap].
 * @param bossSheets the sheet each boss is drawn from, likewise; by default [bossPixmap], and
 *   [encorePixmap] for the second boss.
 */
class EnemyGenerator(
    private val xSpawnPosition: Int,
    private val worldHeight: Int,
    private val factory: EntityFactory,
    private val enemyPixmap: Pixmap,
    progression: StageProgression,
    private val random: Random = Random.Default,
    private val onWaveChanged: (EnemyWave) -> Unit = {},
    private val onBossSpawned: (EntityId) -> Unit = {},
    private val bossPixmap: Pixmap? = null,
    private val onBossPhaseChanged: (Int) -> Unit = {},
    private val onBossWindup: () -> Unit = {},
    private val encorePixmap: Pixmap? = null,
    private val onEncoreBite: () -> Unit = {},
    private val onEncoreArrived: () -> Unit = {},
    private val sheets: ((EnemySpecies) -> Pixmap)? = null,
    private val bossSheets: ((BossKind) -> Pixmap?)? = null,
) {
    /**
     * What the stage is running: its waves and boss, or on the endless stage the current round's;
     * see [beginRound].
     */
    var progression: StageProgression = progression
        private set

    /** One picture of an enemy: the sheet stacks each of them unhurt, wounded and battered. */
    private val realEnemyHeight = enemyPixmap.height / WOUND_ROWS

    /** Seconds of play into the current stage. Everything else is derived from it. */
    var elapsedSeconds = 0f
        private set

    /** The stage clock when the current round began: zero for a stage, which is one round. */
    private var roundStart = 0f

    /** Seconds into the current round, which its waves and boss are timed by. */
    val roundSeconds: Float
        get() = elapsedSeconds - roundStart

    /** The wave in force, refreshed every tick until the boss is due. */
    var currentWave: EnemyWave = progression.waveAt(0f)
        private set

    /** The stage's boss, once it has arrived. Null until then, and after it has been destroyed. */
    var bossId: EntityId? = null
        private set

    /** True from the moment the boss arrives, whether or not it is still alive. */
    var bossSpawned = false
        private set

    /**
     * The boss's own logic; see [CacoImpBrain], [MothQueenBrain], [SandWyrmBrain], [NagaBrain] and
     * [SkyViperBrain].
     */
    var bossBrain: BossBrain? = null
        private set

    /** True from the moment the stage's second boss comes; see [spawnEncore]. */
    var encoreSpawned = false
        private set

    /**
     * Whether the stage has a second boss still to come once the one now fighting falls: the stage
     * is not won until it has. See [StageDesign.encore].
     */
    val encoreDue: Boolean
        get() = progression.design.encore != null && !encoreSpawned

    /** Which boss the stage is on: its boss, and once that has fallen and it has come, its second. */
    val bossKind: BossKind
        get() = progression.design.encore?.takeIf { encoreSpawned } ?: progression.design.boss

    /** Seconds until the next spawn. */
    private var timeUntilNextSpawn = progression.nextSpawnDelay(0f, random)

    /**
     * Advances the stage clock by one tick and spawns whatever has come due.
     *
     * Ordinary enemies stop once the boss is due, so the boss fight stays readable; what a boss
     * calls in comes through its brain.
     */
    fun update(deltaTime: Float) {
        elapsedSeconds += deltaTime

        // Checked before the wave advances, so the boss's minute announces the boss rather than a
        // wave that will never arrive.
        if (progression.isBossDue(roundSeconds)) {
            spawnBossOnce()
            bossBrain?.update(deltaTime)
            return
        }

        advanceWave()

        timeUntilNextSpawn -= deltaTime
        if (timeUntilNextSpawn > 0f) return

        // The gap after a group is stretched by its cost; see [Squad.cost]. A burst waits on its
        // most expensive group.
        var cost = 0f
        repeat(currentWave.burstSize) { cost = maxOf(cost, spawnGroup(currentWave)) }
        timeUntilNextSpawn += progression.nextSpawnDelay(roundSeconds, random) * cost
    }

    /** The boss has been destroyed; forget it so nothing keeps tracking a recycled id. */
    fun clearBoss() {
        bossId = null
        bossBrain = null
    }

    /**
     * Starts the endless stage's next round on [next], once the last round's boss has fallen and
     * been cleared ([clearBoss]): its waves from the first, announced, then its boss. The stage
     * clock runs on; only the round's own is started over.
     */
    fun beginRound(next: StageProgression) {
        progression = next
        roundStart = elapsedSeconds
        bossSpawned = false
        encoreSpawned = false
        bossId = null
        bossBrain = null
        currentWave = next.waveAt(0f)
        timeUntilNextSpawn = next.nextSpawnDelay(0f, random)
        onWaveChanged(currentWave)
    }

    /** Moves to the wave in force now, announcing it if it is a new one. */
    private fun advanceWave() {
        val wave = progression.waveAt(roundSeconds)
        if (wave.index == currentWave.index) {
            // Same wave, but the spawn interval inside it has moved on.
            currentWave = wave
            return
        }
        currentWave = wave
        onWaveChanged(wave)
    }

    /**
     * Picks a species from [wave] and sends it in however it travels, returning the group's cost.
     *
     * Whether the group brings an elite is rolled once for the whole group here (see
     * [WaveDesign.eliteChance]); it falls to the group's first member, one of a swarm or a
     * formation's leader.
     */
    private fun spawnGroup(wave: EnemyWave): Float {
        val species = wave.enemyTypes[random.nextInt(wave.enemyTypes.size)]
        // Only rolled where the wave sends elites, so waves without them draw the
        // same dice as before.
        val elite = wave.eliteChance > 0f && random.nextFloat() < wave.eliteChance
        when (species.squad) {
            Squad.SOLO -> spawnSolo(species, wave, elite)
            Squad.SWARM -> spawnSwarm(species, wave, elite = elite)
            Squad.V_FORMATION -> spawnFormation(species, wave, elite)
            Squad.BURROW -> spawnBurrowed(species, wave, elite = elite)
            Squad.FROM_BEHIND -> spawnBehind(species, wave, elite)
        }
        return species.squad.cost
    }

    /** One enemy in from the right, in a random lane away from the top and bottom. */
    private fun spawnSolo(species: EnemySpecies, wave: EnemyWave, elite: Boolean) {
        val y = 100f + random.nextInt(worldHeight - 200)
        // Its phase is which side its pattern starts from, and where in its bob it comes in.
        val phase = random.nextFloat() * TWO_PI
        spawn(
            species, wave, x = xSpawnPosition.toFloat(), laneY = y, phase = phase, elite = elite,
        )
    }

    /**
     * A flock around a shared path: all members spawn on this tick, so they share a clock and a
     * path, each scattered a little round it. Their phases go evenly round a turn, in the order
     * they trail in, which is what puts them round a wheel, or one behind another.
     *
     * @param centerY the path's lane, or null for a random one.
     * @param elite whether one of them is an elite.
     */
    private fun spawnSwarm(
        species: EnemySpecies,
        wave: EnemyWave,
        centerY: Float? = null,
        elite: Boolean = false
    ) {
        val size =
            (SWARM_SIZE + wave.index / 2 * SWARM_SIZE_PER_TWO_WAVES).coerceAtMost(SWARM_SIZE_MAX)
        val laneY = (centerY ?: groupLane()) - realEnemyHeight / 2f
        repeat(size) { member ->
            spawn(
                species, wave,
                x = xSpawnPosition +
                        (member + random.nextFloat()) / size * species.swarmSpread,
                laneY = laneY,
                offsetY = (random.nextFloat() * 2f - 1f) * SWARM_SPREAD_Y,
                phase = TWO_PI * member / size,
                elite = elite && member == 0,
            )
        }
    }

    /**
     * Five in a V, the leader at the point and two ranks trailing it on either side.
     *
     * @param elite whether the leader is an elite.
     */
    private fun spawnFormation(species: EnemySpecies, wave: EnemyWave, elite: Boolean) {
        val laneY = groupLane() - realEnemyHeight / 2f
        spawn(species, wave, x = xSpawnPosition.toFloat(), laneY = laneY, elite = elite)
        for (rank in 1..FORMATION_RANKS) {
            for (side in SIDES) {
                spawn(
                    species, wave,
                    x = xSpawnPosition + rank * FORMATION_RANK_SPACING_X,
                    laneY = laneY,
                    offsetY = side * rank * FORMATION_RANK_SPACING_Y,
                )
            }
        }
    }

    /**
     * In along the bottom edge from the right, under the sand with only its back showing, to leap
     * from its station; see [EnemyMovementType.PORPOISE].
     */
    private fun spawnBurrowed(
        species: EnemySpecies,
        wave: EnemyWave,
        x: Float = xSpawnPosition.toFloat(),
        elite: Boolean = false,
    ) {
        spawn(species, wave, x = x, laneY = worldHeight - BURROW_SHOWING, elite = elite)
    }

    /**
     * In along the bottom edge from the left, behind the bat, with only its fin above the water, to
     * leap forward from its station; see [EnemySpecies.SHARK].
     */
    private fun spawnBehind(species: EnemySpecies, wave: EnemyWave, elite: Boolean) {
        spawn(
            species,
            wave,
            x = -ENEMY_COLLISION_WIDTH,
            laneY = worldHeight - BURROW_SHOWING,
            elite = elite
        )
    }

    /** A center for a group's path, far enough from the edges that its sway stays on screen. */
    private fun groupLane(): Float =
        GROUP_EDGE_MARGIN + random.nextFloat() * (worldHeight - 2f * GROUP_EDGE_MARGIN)

    /**
     * One enemy of [species] at [wave]'s strength, with whatever shield and gun the dice give it.
     *
     * Dice are only rolled for what a species can have, so a stage whose enemies
     * never carry shields or guns draws the same random sequence until an elite
     * turns up, and only an elite rolls for its colors.
     *
     * @param elite whether it is an elite: tougher, quicker to fire, armed whatever its kind, and
     *   in colors of its own; see [ElitePalette].
     */
    private fun spawn(
        species: EnemySpecies,
        wave: EnemyWave,
        x: Float,
        laneY: Float,
        offsetY: Float = 0f,
        phase: Float = 0f,
        elite: Boolean = false,
    ) {
        val ordinaryHitPoints =
            (wave.hitPoints * species.hitPointFactor).roundToInt().coerceAtLeast(1)
        val hitPoints =
            if (elite) (ordinaryHitPoints * ELITE_HIT_POINT_FACTOR).roundToInt() else ordinaryHitPoints
        val damage = (wave.damage * species.damageFactor).roundToInt().coerceAtLeast(1)

        // Sized from an ordinary one of its kind: an elite is tougher inside its
        // shell, not behind a bigger one.
        val shieldPoints = when {
            species.innateShield > 0f -> (ordinaryHitPoints * species.innateShield).roundToInt()
            species.canBeShielded && wave.shieldChance > 0f && random.nextFloat() < wave.shieldChance ->
                (ordinaryHitPoints * WAVE_SHIELD_FRACTION).roundToInt()

            else -> 0
        }
        val issued = species.gun ?: EnemySpecies.ISSUED_GUN.takeIf {
            species.armable && wave.gunChance > 0f && random.nextFloat() < wave.gunChance
        }
        val gun = if (elite) eliteGun(issued, species) else issued
        val palette =
            if (elite) ElitePalette.entries[random.nextInt(ElitePalette.entries.size)] else null
        val holdX = when {
            // Behind the bat for something coming from behind, so its leap tops out near the bat.
            species.squad == Squad.FROM_BEHIND ->
                xSpawnPosition * (BEHIND_HOLD_X_MIN_FRACTION + random.nextFloat() * (BEHIND_HOLD_X_MAX_FRACTION - BEHIND_HOLD_X_MIN_FRACTION))

            species.movement in HOLDING ->
                xSpawnPosition * (HOLD_X_MIN_FRACTION + random.nextFloat() * (HOLD_X_MAX_FRACTION - HOLD_X_MIN_FRACTION))

            else -> 0f
        }

        factory.createEnemy(
            x = x,
            y = laneY + offsetY,
            width = ENEMY_COLLISION_WIDTH,
            height = realEnemyHeight.toFloat(),
            pixmap = sheetOf(species),
            species = species,
            hitPoints = hitPoints,
            damage = damage,
            speedMultiplier = wave.speedMultiplier,
            laneY = laneY,
            offsetY = offsetY,
            phase = phase,
            holdX = holdX,
            shieldPoints = shieldPoints,
            // Only an innate shell grows back; a shield the wave handed out stays broken.
            shieldRegrowth = if (species.innateShield > 0f) species.shieldRegrowth else 0f,
            gun = gun,
            firstShotDelay = gun?.let { it.interval * FIRST_SHOT_JITTER * random.nextFloat() }
                ?: 0f,
            elite = palette,
        )
    }

    /**
     * What an elite fires: its kind's own gun, or the issued one for a kind that carries none
     * (aimed, for a kind that comes from behind), on a shorter cadence either way; see
     * [ELITE_FIRE_INTERVAL_FACTOR].
     */
    private fun eliteGun(gun: EnemyGun?, species: EnemySpecies): EnemyGun {
        val base = gun
            ?: if (species.drawnFacingRight) EnemySpecies.ISSUED_AIMED_GUN else EnemySpecies.ISSUED_GUN
        return base.copy(interval = base.interval * ELITE_FIRE_INTERVAL_FACTOR)
    }

    /** Spawns the stage's boss and its brain, the first time it is called. */
    private fun spawnBossOnce() {
        if (bossSpawned) return
        bossSpawned = true

        val wave = progression.bossWave()
        val id = when (progression.design.boss) {
            BossKind.CACO_IMP -> factory.createBoss(
                // Level with the edge it enters from, so it slides in rather than appearing in place.
                x = xSpawnPosition.toFloat(),
                // Centered, so its weave has the same room above it as below.
                y = (worldHeight - realEnemyHeight * BOSS_SPRITE_SCALE) / 2f,
                holdX = xSpawnPosition * BOSS_HOLD_X_FRACTION,
                // The cave's own kind, magnified.
                pixmap = sheetOf(EnemySpecies.STRIKER),
                scale = BOSS_SPRITE_SCALE,
                hitPoints = wave.hitPoints,
                damage = wave.damage,
                gun = CacoImpBrain.SMOULDERING_GUN,
                bar = pinnedBar(),
            ).also { imp ->
                bossBrain = CacoImpBrain(
                    factory.world,
                    imp,
                    frameWidth = xSpawnPosition,
                    frameHeight = worldHeight,
                    onSummon = ::summonImps,
                    onPhaseChanged = onBossPhaseChanged,
                    onWindup = onBossWindup,
                )
            }

            BossKind.MOTH_QUEEN -> {
                val sheet =
                    requireNotNull(bossSheet(BossKind.MOTH_QUEEN)) { "The Moth Queen needs her own sheet" }
                factory.createMothQueen(
                    x = xSpawnPosition.toFloat(),
                    y = (worldHeight - sheet.height / WOUND_ROWS) / 2f,
                    holdX = xSpawnPosition * BOSS_HOLD_X_FRACTION,
                    pixmap = sheet,
                    hitPoints = wave.hitPoints,
                    damage = wave.damage,
                    gun = MothQueenBrain.OPENING_GUN,
                ).also { queen ->
                    bossBrain = MothQueenBrain(
                        factory.world,
                        queen,
                        onSummon = ::summonSwarm,
                        onPhaseChanged = onBossPhaseChanged,
                    )
                }
            }

            BossKind.SAND_WYRM -> {
                val sheet =
                    requireNotNull(bossSheet(BossKind.SAND_WYRM)) { "The Sand Wyrm needs its own sheet" }
                val ids = factory.createSandWyrm(
                    // Under the sand to the right of the frame's middle; its brain buries it
                    // properly and picks where it first comes up.
                    x = xSpawnPosition * 0.7f,
                    y = worldHeight + SAND_WYRM_FRAME.toFloat(),
                    pixmap = sheet,
                    hitPoints = wave.hitPoints,
                    damage = (wave.damage * SAND_WYRM_HEAD_DAMAGE).roundToInt().coerceAtLeast(1),
                    bodyDamage = (wave.damage * SAND_WYRM_BODY_DAMAGE).roundToInt()
                        .coerceAtLeast(1),
                    gun = SandWyrmBrain.HUNTING_GUN,
                    bar = pinnedBar(),
                )
                bossBrain = SandWyrmBrain(
                    factory.world,
                    factory,
                    sheet,
                    headId = ids.first(),
                    parts = ids.drop(1),
                    frameWidth = xSpawnPosition,
                    frameHeight = worldHeight,
                    onSummon = ::summonWyrmlings,
                    onPhaseChanged = onBossPhaseChanged,
                )
                ids.first()
            }

            BossKind.SKY_VIPER -> spawnSkyViper(wave)

            BossKind.NAGA -> {
                val sheet =
                    requireNotNull(bossSheet(BossKind.NAGA)) { "The Naga needs its own sheet" }
                val ids = factory.createNaga(
                    // Under the water; its brain buries it properly and picks where it first comes up.
                    x = xSpawnPosition * 0.7f,
                    y = worldHeight + NAGA_FRAME.toFloat(),
                    pixmap = sheet,
                    hitPoints = wave.hitPoints,
                    damage = (wave.damage * NAGA_HEAD_DAMAGE).roundToInt().coerceAtLeast(1),
                    bodyDamage = (wave.damage * NAGA_BODY_DAMAGE).roundToInt().coerceAtLeast(1),
                    gun = NagaBrain.GUN,
                    bar = pinnedBar(),
                )
                bossBrain = NagaBrain(
                    factory.world,
                    factory,
                    sheet,
                    headId = ids.first(),
                    parts = ids.drop(1),
                    frameWidth = xSpawnPosition,
                    frameHeight = worldHeight,
                    random = random,
                    onSummon = ::summonBrood,
                    onPhaseChanged = onBossPhaseChanged,
                )
                ids.first()
            }
        }
        bossId = id
        onBossSpawned(id)
    }

    /**
     * Brings on the stage's second boss, once its first has fallen (see [clearBoss]), for a stage
     * with one: it makes its own entrance, and fires [onEncoreArrived] when its fight begins. Called
     * by the screen, which plays the interlude between the two; only once.
     */
    fun spawnEncore() {
        val kind = progression.design.encore ?: return
        if (encoreSpawned) return
        encoreSpawned = true
        val wave = progression.encoreWave()
        bossId = when (kind) {
            BossKind.SKY_VIPER -> spawnSkyViper(wave)
            else -> error("$kind has no entrance of its own to come on as a second boss with")
        }
    }

    /**
     * The Sky Viper, its whole body out of sight above the frame, where its brain starts its
     * entrance; see [SkyViperBrain].
     */
    private fun spawnSkyViper(wave: EnemyWave): EntityId {
        val sheet =
            requireNotNull(bossSheet(BossKind.SKY_VIPER)) { "The Sky Viper needs its own sheet" }
        val ids = factory.createSkyViper(
            x = xSpawnPosition * 0.62f,
            y = -2f * SKY_VIPER_FRAME,
            pixmap = sheet,
            hitPoints = wave.hitPoints,
            damage = (wave.damage * SKY_VIPER_HEAD_DAMAGE).roundToInt().coerceAtLeast(1),
            bodyDamage = (wave.damage * SKY_VIPER_BODY_DAMAGE).roundToInt().coerceAtLeast(1),
            gun = SkyViperBrain.GUN,
            bar = pinnedBar(),
        )
        bossBrain = SkyViperBrain(
            factory.world,
            headId = ids[0],
            wingsId = ids[1],
            parts = ids.drop(2),
            frameWidth = xSpawnPosition,
            frameHeight = worldHeight,
            random = random,
            onBite = onEncoreBite,
            onArrived = onEncoreArrived,
            onPhaseChanged = onBossPhaseChanged,
        )
        return ids[0]
    }

    /** The sheet [species] is drawn from; see [sheets]. */
    private fun sheetOf(species: EnemySpecies): Pixmap = sheets?.invoke(species) ?: enemyPixmap

    /** The sheet [kind] is drawn from; see [bossSheets]. */
    private fun bossSheet(kind: BossKind): Pixmap? = bossSheets?.invoke(kind)
        ?: if (kind == progression.design.encore) encorePixmap else bossPixmap

    /**
     * Where a boss's health bar is pinned, for bosses that spend part of their fight out of sight:
     * centered under the stage timer.
     */
    private fun pinnedBar(): Rect = Rect.fromLTWH(
        (xSpawnPosition - BOSS_BAR_WIDTH) / 2f,
        BOSS_BAR_TOP.toFloat(),
        BOSS_BAR_WIDTH.toFloat(),
        BOSS_BAR_HEIGHT.toFloat(),
    )

    /**
     * A wasp swarm the Moth Queen has called in, at her escort's strength (see
     * [StageProgression.escortWave]), in a lane high or low, since she holds the middle and a swarm
     * spawned inside her would arrive unseen.
     *
     * Nothing a boss calls up is ever elite: the fight is the boss's.
     */
    private fun summonSwarm() {
        val high = random.nextBoolean()
        val centerY = if (high) GROUP_EDGE_MARGIN else worldHeight - GROUP_EDGE_MARGIN
        spawnSwarm(EnemySpecies.WASP, progression.escortWave(), centerY)
    }

    /**
     * Two of the Caco Imp's own kind, strikers, at its escort's strength: one in a
     * lane above it and one below.
     */
    private fun summonImps() {
        val escort = progression.escortWave()
        for (laneY in floatArrayOf(GROUP_EDGE_MARGIN, worldHeight - GROUP_EDGE_MARGIN)) {
            spawn(
                EnemySpecies.STRIKER,
                escort,
                x = xSpawnPosition.toFloat(),
                laneY = laneY - realEnemyHeight / 2f
            )
        }
    }

    /**
     * Wyrmlings the Sand Wyrm has called up, at its escort's strength, coming in under the sand
     * spaced out so each one's back is its own warning.
     */
    private fun summonWyrmlings(count: Int) {
        val escort = progression.escortWave()
        repeat(count) {
            spawnBurrowed(
                EnemySpecies.WYRMLING,
                escort,
                x = xSpawnPosition + it * SUMMON_SPACING
            )
        }
    }

    /**
     * The Naga's brood, at its escort's strength: [kraits] kraits in from the right in spread
     * lanes, and with [school] a school of piranhas low over the water.
     */
    private fun summonBrood(kraits: Int, school: Boolean) {
        val escort = progression.escortWave()
        val lanes = worldHeight - 2f * GROUP_EDGE_MARGIN
        repeat(kraits) {
            val laneY = GROUP_EDGE_MARGIN + lanes * (it + 0.5f) / kraits
            spawn(
                EnemySpecies.KRAIT, escort,
                x = xSpawnPosition + it * SUMMON_SPACING * 0.5f,
                laneY = laneY - realEnemyHeight / 2f,
            )
        }
        if (school) spawnSwarm(EnemySpecies.PIRANHA, escort, worldHeight - GROUP_EDGE_MARGIN)
    }

    private companion object {
        /** The movements that begin their pattern at a station on screen, and so pick where. */
        val HOLDING = setOf(
            EnemyMovementType.BOLT,
            EnemyMovementType.RAM,
            EnemyMovementType.SKIRMISH,
            EnemyMovementType.SWOOP,
            EnemyMovementType.LOOP,
            EnemyMovementType.PORPOISE,
            EnemyMovementType.BLINK,
            EnemyMovementType.SHELTER,
            EnemyMovementType.PUFF,
        )

        /** How far apart, along the sand, wyrmlings called up together start out. */
        const val SUMMON_SPACING = 90f

        /**
         * An enemy's collision box, a little narrower than its 32px frame so a near miss is a miss.
         */
        const val ENEMY_COLLISION_WIDTH = 28f

        /**
         * Where the boss holds station, as a fraction of the framebuffer width: far enough in that
         * the player must come to it, far enough back that the bat has room to dodge.
         */
        const val BOSS_HOLD_X_FRACTION = 0.62f

        const val TWO_PI = (2.0 * PI).toFloat()

        /** Above and below the leader, for the two wings of a V. */
        val SIDES = floatArrayOf(-1f, 1f)
    }
}
