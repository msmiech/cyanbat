package at.smiech.cyanbat.service

import at.smiech.cyanbat.ecs.GunComponent
import at.smiech.cyanbat.util.FRAME_BUFFER_HEIGHT
import at.smiech.cyanbat.util.FRAME_BUFFER_WIDTH
import at.smiech.cyanbat.util.SWARM_SIZE
import at.smiech.cyanbat.util.TICK_INITIAL
import at.smiech.cyanbat.util.WAVE_DURATION_SECONDS
import at.smiech.engine.Pixmap
import at.smiech.engine.ecs.EnemyBehaviorComponent
import at.smiech.engine.ecs.EnemyBehaviorSystem
import at.smiech.engine.ecs.EnemyMovementType
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.HealthComponent
import at.smiech.engine.ecs.LifetimeSystem
import at.smiech.engine.ecs.MovementSystem
import at.smiech.engine.ecs.PlayerControlComponent
import at.smiech.engine.ecs.ShieldComponent
import at.smiech.engine.ecs.TintComponent
import at.smiech.engine.ecs.TransformComponent
import at.smiech.engine.ecs.WeaponComponent
import at.smiech.engine.ecs.World
import at.smiech.engine.math.Rect
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class SheetStub(override val width: Int, override val height: Int) : Pixmap {
    override fun dispose() = Unit
}

/** How the generator turns the jungle's designs into swarms, formations, shields and guns. */
class JungleGeneratorTest {

    private val world = World()
    private val factory = EntityFactory(world)
    private val bossPhases = mutableListOf<Int>()

    /** A stage that sends nothing but [species], for looking at one of them at a time. */
    private fun only(species: EnemySpecies, shieldChance: Float = 0f, gunChance: Float = 0f) =
        StageProgression(
            design = StageDesign(
                waves = listOf(WaveDesign(listOf(species), shieldChance, gunChance)),
                boss = BossKind.MOTH_QUEEN,
            ),
            difficulty = 1.35f,
        )

    private fun generator(progression: StageProgression) = EnemyGenerator(
        xSpawnPosition = FRAME_BUFFER_WIDTH,
        worldHeight = FRAME_BUFFER_HEIGHT,
        factory = factory,
        enemyPixmap = SheetStub(640, 29),
        progression = progression,
        random = Random(20260925),
        bossPixmap = SheetStub(384, 80),
        onBossPhaseChanged = { bossPhases += it },
    )

    private fun EnemyGenerator.run(seconds: Float) {
        repeat((seconds / TICK_INITIAL).toInt()) { update(TICK_INITIAL) }
    }

    /** Runs until the first group has arrived, and no further. */
    private fun EnemyGenerator.firstArrival() {
        while (enemies().isEmpty()) update(TICK_INITIAL)
    }

    private fun enemies(): List<EntityId> = world.query(EnemyBehaviorComponent::class)
    private fun behaviorOf(id: EntityId) = world.getComponent(id, EnemyBehaviorComponent::class)!!
    private fun rectOf(id: EntityId) = world.getComponent(id, TransformComponent::class)!!.rect

    // region groups

    @Test
    fun `wasps arrive as a swarm sharing one path`() {
        generator(only(EnemySpecies.WASP)).firstArrival()

        val swarm = enemies()
        assertTrue(swarm.size >= SWARM_SIZE, "a swarm of ${swarm.size}")
        assertTrue(swarm.all { behaviorOf(it).type == EnemyMovementType.STING })
        assertEquals(
            1,
            swarm.map { behaviorOf(it).initialY }.toSet().size,
            "the swarm has more than one path"
        )
        assertTrue(
            swarm.map { behaviorOf(it).phase }.toSet().size > 1,
            "the swarm buzzes in unison"
        )
    }

    @Test
    fun `wisps arrive as a V of five with the leader at the point`() {
        generator(only(EnemySpecies.WISP)).firstArrival()

        val formation = enemies()
        assertEquals(5, formation.size)
        val leader = formation.minBy { rectOf(it).left }
        val leaderY = rectOf(leader).top
        val wings = formation - leader
        assertEquals(2, wings.count { rectOf(it).top < leaderY }, "the upper wing")
        assertEquals(2, wings.count { rectOf(it).top > leaderY }, "the lower wing")
    }

    /**
     * Regression: a group's trailing members spawn beyond the right edge, and the lifetime cull
     * deleted them on the tick they arrived - in play, only the leader of every group ever flew.
     * Run through the real systems, because the generator alone cannot see it.
     */
    @Test
    fun `every member of a group survives its first moments on the way in`() {
        world.addSystem(EnemyBehaviorSystem())
        world.addSystem(MovementSystem())
        world.addSystem(LifetimeSystem(FRAME_BUFFER_WIDTH, FRAME_BUFFER_HEIGHT))

        for (species in listOf(EnemySpecies.WASP, EnemySpecies.WISP)) {
            val generator = generator(only(species))
            generator.firstArrival()
            val arrived = enemies().size

            repeat(30) { world.update(TICK_INITIAL, null) }

            assertEquals(arrived, enemies().size, "$species lost members on the way in")
            enemies().forEach { world.removeEntity(it) }
            world.update(TICK_INITIAL, null)
        }
    }

    @Test
    fun `a group buys the player more time before the next arrival than a loner does`() {
        val swarms = generator(only(EnemySpecies.WASP))
        swarms.run(WAVE_DURATION_SECONDS)
        val swarmEvents = enemies().size / SWARM_SIZE.toFloat()

        enemies().forEach { world.removeEntity(it) }
        world.update(TICK_INITIAL, null)

        generator(only(EnemySpecies.OWL)).run(WAVE_DURATION_SECONDS)
        val loners = enemies().size

        assertTrue(swarmEvents < loners, "$swarmEvents swarms against $loners loners in a minute")
    }

    // endregion

    // region shields and guns

    @Test
    fun `beetles always arrive shielded`() {
        generator(only(EnemySpecies.BEETLE)).run(10f)

        assertTrue(enemies().isNotEmpty())
        enemies().forEach { id ->
            val shield = assertNotNull(
                world.getComponent(id, ShieldComponent::class),
                "an unshielded beetle"
            )
            val health = world.getComponent(id, HealthComponent::class)!!
            assertTrue(shield.isUp)
            assertTrue(
                shield.points < health.hitPoints,
                "a shield tougher than the beetle inside it"
            )
        }
    }

    @Test
    fun `spitters always arrive armed and aim`() {
        generator(only(EnemySpecies.SPITTER)).run(10f)

        assertTrue(enemies().isNotEmpty())
        enemies().forEach { id ->
            assertNotNull(world.getComponent(id, WeaponComponent::class))
            assertNotNull(world.getComponent(id, GunComponent::class))
        }
    }

    @Test
    fun `a wave's shield and gun chances hand out shields and guns`() {
        generator(only(EnemySpecies.OWL, shieldChance = 1f, gunChance = 1f)).run(10f)

        assertTrue(enemies().isNotEmpty())
        enemies().forEach { id ->
            assertNotNull(world.getComponent(id, ShieldComponent::class))
            assertNotNull(world.getComponent(id, GunComponent::class))
        }
    }

    @Test
    fun `nothing is shielded or armed where the wave does not say so`() {
        generator(only(EnemySpecies.OWL)).run(10f)

        assertTrue(enemies().isNotEmpty())
        enemies().forEach { id ->
            assertNull(world.getComponent(id, ShieldComponent::class))
            assertNull(world.getComponent(id, GunComponent::class))
        }
    }

    /** Wasps come six at a time; a shield on each would turn a swarm into a wall. */
    @Test
    fun `wasps never get shields whatever the wave says`() {
        generator(only(EnemySpecies.WASP, shieldChance = 1f)).run(10f)

        enemies().forEach { assertNull(world.getComponent(it, ShieldComponent::class)) }
    }

    @Test
    fun `hoverers and divers each pick a station on screen`() {
        generator(only(EnemySpecies.OWL)).run(20f)

        enemies().forEach { id ->
            val holdX = behaviorOf(id).holdX
            assertTrue(
                holdX in FRAME_BUFFER_WIDTH * 0.4f..FRAME_BUFFER_WIDTH * 0.9f,
                "a station at $holdX"
            )
        }
    }

    // endregion

    // region the Moth Queen

    private fun queenFight(): Pair<EnemyGenerator, EntityId> {
        val generator = generator(StageProgression.forStage(1))
        generator.run(5 * WAVE_DURATION_SECONDS + 1f)
        enemies().filter { it != generator.bossId }.forEach { world.removeEntity(it) }
        world.update(TICK_INITIAL, null)
        return generator to generator.bossId!!
    }

    @Test
    fun `the jungle ends on the Moth Queen flying her figure eight behind a shield not yet raised`() {
        val (_, queen) = queenFight()

        assertEquals(EnemyMovementType.BOSS_FIGURE_EIGHT, behaviorOf(queen).type)
        assertNotNull(world.getComponent(queen, GunComponent::class))
        assertTrue(world.getComponent(queen, ShieldComponent::class)?.isUp == false)
    }

    @Test
    fun `wounding her into phase two raises her shield and brings on the swarms`() {
        val (generator, queen) = queenFight()
        val health = world.getComponent(queen, HealthComponent::class)!!

        health.hitPoints = (health.maxHitPoints * 0.6f).toInt()
        generator.update(TICK_INITIAL)

        assertEquals(listOf(2), bossPhases)
        assertTrue(world.getComponent(queen, ShieldComponent::class)!!.isUp)

        generator.run(4f)
        val wasps = enemies().filter { it != queen }
        assertTrue(wasps.size >= SWARM_SIZE, "no swarm was called in")
        assertTrue(wasps.all { behaviorOf(it).type == EnemyMovementType.STING })
        // At her strength, which the jungle's own waves are eased below.
        val escort = StageProgression.forStage(1).escortWave()
        val expected = (escort.hitPoints * EnemySpecies.WASP.hitPointFactor).roundToInt()
        assertTrue(wasps.all {
            world.getComponent(
                it,
                HealthComponent::class
            )!!.maxHitPoints == expected
        })
    }

    @Test
    fun `one blow past both thresholds still plays both phases in order`() {
        val (generator, queen) = queenFight()
        val health = world.getComponent(queen, HealthComponent::class)!!

        health.hitPoints = (health.maxHitPoints * 0.2f).toInt()
        generator.update(TICK_INITIAL)

        assertEquals(listOf(2, 3), bossPhases)
        assertTrue(behaviorOf(queen).tempo > 1f, "enraged, but no faster")
    }

    // endregion

    private fun EnemyGenerator.queen() = bossBrain as MothQueenBrain

    /** A tick as the game runs one, the world and then the stage: her flying is the engine's. */
    private fun EnemyGenerator.fly() {
        world.update(TICK_INITIAL, null)
        update(TICK_INITIAL)
    }

    private fun EnemyGenerator.until(move: MothQueenBrain.Move, seconds: Float = 15f) {
        var left = (seconds / TICK_INITIAL).toInt()
        while (queen().move != move) {
            check(left-- > 0) { "she never got to $move" }
            fly()
        }
    }

    private fun bat(y: Float): EntityId = world.createEntity().also {
        world.addComponent(it, TransformComponent(Rect.fromLTWH(90f, y, 45f, 40f)))
        world.addComponent(it, PlayerControlComponent())
        world.addComponent(it, HealthComponent(100))
    }

    private fun woundQueen(queen: EntityId, fraction: Float) {
        val health = world.getComponent(queen, HealthComponent::class)!!
        health.hitPoints = (health.maxHitPoints * fraction).toInt()
    }

    @Test
    fun `in her second phase she goes from perch to perch and holds her fire on the way`() {
        flying()
        val (generator, queen) = queenFight()
        woundQueen(queen, 0.6f)
        generator.fly()

        val perches = mutableListOf<Rect>()
        repeat(3) {
            generator.until(MothQueenBrain.Move.GLIDING)
            val weapon = world.getComponent(queen, WeaponComponent::class)!!
            while (generator.queen().move == MothQueenBrain.Move.GLIDING) {
                assertTrue(weapon.timeSinceLastShot < weapon.interval, "she fired on the wing")
                generator.fly()
            }
            perches += rectOf(queen)
        }
        for (i in 0 until 3) for (j in 0 until i) assertTrue(
            abs(perches[i].left - perches[j].left) + abs(perches[i].top - perches[j].top) > 40f,
            "two of her perches are one: $perches",
        )
        assertTrue(perches.all { it.top >= 0f && it.bottom <= FRAME_BUFFER_HEIGHT })
    }

    /** The one thing she does that crosses the frame, so it is told, and never steered. */
    @Test
    fun `enraged she comes level with the bat and shows it before she sweeps`() {
        flying()
        val bat = bat(y = 220f)
        val (generator, queen) = queenFight()
        woundQueen(queen, 0.3f)
        generator.fly()
        generator.until(MothQueenBrain.Move.GATHERING)
        var told = 0f
        while (generator.queen().move == MothQueenBrain.Move.GATHERING) {
            generator.fly()
            told += TICK_INITIAL
        }
        assertTrue(told > 0.9f, "she warned for only ${told}s")
        val tint = world.getComponent(queen, TintComponent::class)!!
        assertTrue(tint.color ushr 24 > 0x40, "she did not turn gold")
        assertEquals(240f, rectOf(queen).centerY, 20f, "she did not come level with the bat")

        world.getComponent(bat, TransformComponent::class)!!.rect =
            Rect.fromLTWH(90f, 40f, 45f, 40f)
        val out = mutableListOf<Rect>()
        while (generator.queen().move == MothQueenBrain.Move.SWEEPING) {
            generator.fly()
            out += rectOf(queen)
        }
        assertTrue(out.minOf { it.left } < 60f, "she did not cross the frame")
        assertTrue(out.first().top > 100f, "she turned after the bat")
        assertTrue(out.all { it.top > -20f && it.bottom < FRAME_BUFFER_HEIGHT + 20f })
        assertEquals(MothQueenBrain.Move.EIGHT, generator.queen().move)
        assertEquals(0, tint.color, "she stayed gold")
    }

    /**
     * Puts the engine's flying into this test's world, which the generator's own tests go without.
     */
    private fun flying() {
        world.addSystem(EnemyBehaviorSystem())
        world.addSystem(MovementSystem())
    }
}
