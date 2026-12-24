package at.smiech.engine.ecs

import at.smiech.engine.math.Rect
import at.smiech.engine.math.Vector2
import kotlin.math.PI
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val TICK = 0.019f

/**
 * Every movement pattern. Each test drives one the way the game does - behavior, then movement, a
 * fixed tick at a time - and checks what that pattern promises: that it warns before it commits,
 * and that it is not steered once it has.
 */
class EnemyBehaviorSystemTest {

    /** A world with nothing in it but what a test puts there, and what a test asks of it. */
    private class Flight {
        val world = World().apply {
            addSystem(EnemyBehaviorSystem())
            addSystem(MovementSystem())
        }

        fun enemy(
            type: EnemyMovementType,
            x: Float,
            y: Float,
            laneY: Float = y,
            offsetY: Float = 0f,
            phase: Float = 0f,
            holdX: Float = 0f,
            baseSpeedX: Float = -1.5f,
        ): EntityId {
            val id = world.createEntity()
            world.addComponent(id, TransformComponent(Rect.fromLTWH(x, y, 28f, 29f)))
            world.addComponent(id, VelocityComponent(Vector2(baseSpeedX, 0f)))
            world.addComponent(
                id,
                EnemyBehaviorComponent(
                    type,
                    laneY,
                    holdX = holdX,
                    baseSpeedX = baseSpeedX,
                    offsetY = offsetY,
                    phase = phase,
                )
            )
            return id
        }

        fun player(x: Float, y: Float): EntityId {
            val id = world.createEntity()
            world.addComponent(id, TransformComponent(Rect.fromLTWH(x, y, 45f, 40f)))
            world.addComponent(id, PlayerControlComponent())
            world.addComponent(id, HealthComponent(100))
            return id
        }

        /** Puts the player [id] at the height [y], as a player who has seen the warning moves. */
        fun move(id: EntityId, y: Float) {
            val transform = world.getComponent(id, TransformComponent::class)!!
            transform.rect = Rect.fromLTWH(transform.rect.left, y, 45f, 40f)
        }

        fun rectOf(id: EntityId) = world.getComponent(id, TransformComponent::class)!!.rect
        fun velocityOf(id: EntityId) = world.getComponent(id, VelocityComponent::class)!!.velocity
        fun behaviorOf(id: EntityId) = world.getComponent(id, EnemyBehaviorComponent::class)!!
        fun run(seconds: Float) = repeat((seconds / TICK).toInt()) { world.update(TICK, null) }
    }

    /** The flight most tests need only one of. */
    private val flight = Flight()
    private val world = flight.world

    private fun enemy(
        type: EnemyMovementType,
        x: Float,
        y: Float,
        laneY: Float = y,
        offsetY: Float = 0f,
        phase: Float = 0f,
        holdX: Float = 0f,
        baseSpeedX: Float = -1.5f,
    ) = flight.enemy(type, x, y, laneY, offsetY, phase, holdX, baseSpeedX)

    private fun player(x: Float, y: Float) = flight.player(x, y)
    private fun move(id: EntityId, y: Float) = flight.move(id, y)
    private fun rectOf(id: EntityId) = flight.rectOf(id)
    private fun velocityOf(id: EntityId) = flight.velocityOf(id)
    private fun behaviorOf(id: EntityId) = flight.behaviorOf(id)
    private fun run(seconds: Float) = flight.run(seconds)

    // region what every pattern keeps to

    private val hostile = EnemyMovementType.entries - setOf(
        EnemyMovementType.BOSS,
        EnemyMovementType.BOSS_FIGURE_EIGHT,
        EnemyMovementType.GLIDE,
        EnemyMovementType.SWEEP,
    )

    /** One flying [type] as it is spawned: from behind, out of the ground or in from the right. */
    private fun Flight.arrival(type: EnemyMovementType): EntityId = when (type) {
        EnemyMovementType.STALK ->
            enemy(type, x = -30f, y = 340f, holdX = 24f, baseSpeedX = 1.6f)

        EnemyMovementType.LEAP, EnemyMovementType.PORPOISE ->
            enemy(type, x = 640f, y = 340f, holdX = 470f)

        else -> enemy(type, x = 640f, y = 150f, holdX = 440f)
    }

    /**
     * The recorder's autopilot copies an enemy's components and flies the copy ahead to see where
     * the enemy will be, so nothing a pattern goes by may be kept anywhere else.
     */
    @Test
    fun `a copy taken midway flies on exactly as the original does`() {
        for (type in hostile) {
            val here = Flight()
            val there = Flight()
            here.player(x = 60f, y = 180f)
            there.player(x = 60f, y = 180f)
            val original = here.arrival(type)
            val ahead = 2.4f
            here.run(ahead)
            val copy = there.world.createEntity()
            val behavior = here.behaviorOf(original)
            there.world.addComponent(copy, TransformComponent(here.rectOf(original)))
            there.world.addComponent(copy, VelocityComponent(here.velocityOf(original)))
            there.world.addComponent(copy, behavior.copy())

            repeat(120) {
                here.world.update(TICK, null)
                there.world.update(TICK, null)
                assertEquals(here.rectOf(original), there.rectOf(copy), "$type's copy strayed")
            }
        }
    }

    @Test
    fun `every pattern gets by without a player and leaves the frame in the end`() {
        for (type in hostile) {
            val flight = Flight()
            val id = flight.arrival(type)
            var gone = false
            repeat((22f / TICK).toInt()) {
                flight.world.update(TICK, null)
                val rect = flight.rectOf(id)
                assertTrue(!rect.left.isNaN() && !rect.top.isNaN(), "$type flew off to nowhere")
                gone = gone || rect.right < 0f || rect.left > 640f || rect.top > 360f
            }
            assertTrue(gone, "$type never leaves")
        }
    }

    /**
     * Wherever the player hugs an edge, what comes stays where it can be seen and shot: only what
     * comes out of the ground goes below the frame, and only what stoops or streams straight on
     * leaves by the top or bottom, once it is past the player.
     */
    @Test
    fun `nothing flies off the top or the bottom before it is past the player`() {
        val grounded =
            setOf(EnemyMovementType.LEAP, EnemyMovementType.PORPOISE, EnemyMovementType.STALK)
        for (type in hostile - grounded) for (hugged in listOf(-10f, 320f)) {
            val flight = Flight()
            flight.player(x = 60f, y = hugged)
            val id = flight.arrival(type)
            repeat((14f / TICK).toInt()) {
                flight.world.update(TICK, null)
                val rect = flight.rectOf(id)
                if (rect.right > 105f) assertTrue(
                    rect.top > -20f && rect.bottom < 380f,
                    "$type left the frame at $rect with the player at $hugged",
                )
            }
        }
    }

    // endregion

    // region the cave's

    @Test
    fun `a bolt slides into the player's lane before it bolts and never leaves it after`() {
        val player = player(x = 60f, y = 220f) // centered at 240
        val bolt = enemy(EnemyMovementType.BOLT, x = 460f, y = 120f, holdX = 440f)
        var before = 0f
        var steps = 0
        while (behaviorOf(bolt).state != 2 && steps++ < 400) {
            before = rectOf(bolt).left
            world.update(TICK, null)
        }
        assertTrue(before - rectOf(bolt).left < 1f, "it did not slow to line up")
        assertEquals(240f, rectOf(bolt).centerY, 4f, "it did not find the player's lane")

        move(player, y = 40f)
        val lane = rectOf(bolt).top
        run(0.6f)
        assertEquals(lane, rectOf(bolt).top, 0.01f, "it steered after it had bolted")
        assertTrue(velocityOf(bolt).x < -2.5f, "it never bolted")
    }

    @Test
    fun `a corkscrew swings back as well as forward`() {
        val id = enemy(EnemyMovementType.CORKSCREW, x = 480f, y = 150f)
        val steps = mutableListOf<Float>()
        val tops = mutableListOf<Float>()
        repeat((4f / TICK).toInt()) {
            val before = rectOf(id).left
            world.update(TICK, null)
            steps += rectOf(id).left - before
            tops += rectOf(id).top
        }
        assertTrue(steps.max() > 0.1f, "it never swung back")
        assertTrue(steps.min() < -2.5f, "it never swung forward")
        assertTrue(tops.max() - tops.min() > 60f, "its coils are flat")
        assertTrue(rectOf(id).left < 200f, "it never got anywhere")
    }

    @Test
    fun `a slash hangs at its corner and then cuts across to the player's far side`() {
        player(x = 60f, y = 160f) // centered at 180
        val id = enemy(EnemyMovementType.SLASH, x = 480f, y = 100f)
        while (behaviorOf(id).state != 1) world.update(TICK, null)
        val corner = rectOf(id).top
        run(0.4f)
        assertEquals(corner, rectOf(id).top, 3f, "it did not hang at the corner")
        run(0.9f)
        assertTrue(rectOf(id).centerY > 190f, "it stopped short of the player's lane")
        run(1.2f)
        assertTrue(rectOf(id).centerY < 170f, "it did not cut back across")
    }

    // endregion

    // region groups

    private fun flock(type: EnemyMovementType, size: Int = 6) = List(size) {
        enemy(
            type,
            x = 480f + it * 10f,
            y = 150f,
            offsetY = (it % 3 - 1) * 18f,
            phase = it * 2f * PI.toFloat() / size,
        )
    }

    private fun spreadOf(ids: List<EntityId>): Float =
        ids.maxOf { rectOf(it).top } - ids.minOf { rectOf(it).top }

    @Test
    fun `a swarm masses before it stings and then streams through one place`() {
        val player = player(x = 60f, y = 230f)
        val swarm = flock(EnemyMovementType.STING)
        run(2.4f)
        val loose = spreadOf(swarm)
        run(0.6f)
        assertTrue(spreadOf(swarm) < loose, "it never drew together")
        assertTrue(swarm.all { behaviorOf(it).state == 1 }, "some went without massing")

        val aim = world.getComponent(player, TransformComponent::class)!!.rect
        run(0.3f)
        move(player, y = 20f)
        run(1f)
        assertTrue(swarm.all { behaviorOf(it).state == 2 }, "some never went")
        // Along one line each, through where the player was when they made up their minds.
        for (id in swarm) {
            val rect = rectOf(id)
            val v = velocityOf(id)
            val ticks = (aim.centerX - rect.centerX) / v.x
            assertEquals(aim.centerY, rect.centerY + v.y * ticks, 1f, "one was steered")
        }
    }

    @Test
    fun `a swarm peels off one at a time`() {
        player(x = 60f, y = 230f)
        val swarm = flock(EnemyMovementType.STING)
        run(2.5f + 0.7f + 0.45f)
        val gone = swarm.count { behaviorOf(it).state == 2 }
        assertTrue(gone in 1 until swarm.size, "$gone of ${swarm.size} had gone midway")
    }

    @Test
    fun `a cloud opens up and closes again as it rolls in`() {
        val cloud = flock(EnemyMovementType.CLOUD)
        val sizes = mutableListOf<Float>()
        repeat(40) {
            run(0.1f)
            sizes += spreadOf(cloud)
        }
        val settled = sizes.drop(5)
        assertTrue(settled.max() > settled.min() + 20f, "it kept one size: $settled")
        assertTrue(cloud.all { rectOf(it).left < 400f }, "it never closed")
    }

    @Test
    fun `a school bounds along one after another`() {
        val school = flock(EnemyMovementType.SCHOOL)
        val peaks = school.map { mutableListOf<Float>() }
        repeat((4f / TICK).toInt()) {
            world.update(TICK, null)
            school.forEachIndexed { i, id -> peaks[i] += rectOf(id).top }
        }
        peaks.forEach { assertTrue(it.max() - it.min() > 40f, "one did not bound") }
        val tops = peaks.map { path ->
            path.withIndex().drop(60).take(71).minBy { it.value }.index
        }
        assertTrue(tops.toSet().size >= school.size - 1, "they bound in unison: $tops")
    }

    /** Nobody steers by anybody else, so the shape has to survive on shared maths alone. */
    @Test
    fun `a formation keeps its ranks and folds up and opens again`() {
        val leader = enemy(EnemyMovementType.FORMATION, x = 480f, y = 150f)
        val upper =
            enemy(EnemyMovementType.FORMATION, x = 502f, y = 133f, laneY = 150f, offsetY = -17f)
        val lower =
            enemy(EnemyMovementType.FORMATION, x = 502f, y = 167f, laneY = 150f, offsetY = 17f)
        val gaps = mutableListOf<Float>()

        repeat(50) {
            run(0.1f)
            assertEquals(22f, rectOf(lower).left - rectOf(leader).left, 0.01f, "ranks drifted")
            val above = rectOf(leader).top - rectOf(upper).top
            val below = rectOf(lower).top - rectOf(leader).top
            assertEquals(above, below, 0.5f, "the wings came apart")
            gaps += below
        }

        assertTrue(gaps.max() > 17f, "it never opened")
        assertTrue(gaps.min() < -17f, "it never folded over")
        assertTrue(rectOf(leader).left < 480f, "it never closed")
    }

    // endregion

    // region the heavy ones

    @Test
    fun `a ram backs off before it charges and charges straight`() {
        val player = player(x = 60f, y = 160f)
        val id = enemy(EnemyMovementType.RAM, x = 460f, y = 150f, holdX = 440f, baseSpeedX = -1f)
        while (behaviorOf(id).state != 1) world.update(TICK, null)
        val station = rectOf(id).left
        run(0.7f)
        assertTrue(rectOf(id).left > station, "it gave no warning")

        while (behaviorOf(id).state != 2) world.update(TICK, null)
        val lane = rectOf(id).top
        move(player, y = 20f)
        run(0.4f)
        assertEquals(lane, rectOf(id).top, 0.01f, "it turned as it charged")
        assertTrue(velocityOf(id).x < -4f, "it never charged")
        run(1.2f)
        assertTrue(velocityOf(id).x > -2f, "it never spent itself")
    }

    @Test
    fun `a sheltering enemy backs away with its shield down and comes on again once it is back`() {
        player(x = 60f, y = 130f)
        val id = enemy(
            EnemyMovementType.SHELTER,
            x = 460f,
            y = 150f,
            holdX = 400f,
            baseSpeedX = -1f,
        )
        // No system here grows it back, so the test does.
        val shield = ShieldComponent(points = 100, regenPerSecond = 40f)
        val weapon = WeaponComponent(interval = 1f)
        world.addComponent(id, shield)
        world.addComponent(id, weapon)
        run(1.5f)
        assertTrue(rectOf(id).left < 460f, "it never came on")

        shield.points = 0
        weapon.timeSinceLastShot = 0.9f
        val broken = rectOf(id)
        run(0.8f)
        assertTrue(rectOf(id).left > broken.left, "it did not back away")
        assertTrue(rectOf(id).top > broken.top + 10f, "it stayed in the player's lane")
        assertEquals(0f, weapon.timeSinceLastShot, "it kept its gun up while it hid")

        shield.points = 80
        run(2f)
        assertEquals(0, behaviorOf(id).state, "it never came back out")
        shield.points = 0
        run(0.5f)
        assertEquals(0, behaviorOf(id).state, "it ran twice")
    }

    @Test
    fun `a sidler goes either across or forward`() {
        player(x = 60f, y = 160f)
        val id = enemy(EnemyMovementType.SIDLE, x = 480f, y = 60f)
        var across = 0
        var forward = 0
        repeat((5f / TICK).toInt()) {
            val before = rectOf(id)
            world.update(TICK, null)
            val dx = abs(rectOf(id).left - before.left)
            val dy = abs(rectOf(id).top - before.top)
            if (dy > dx * 1.5f) across++
            if (dx > 2f && dy < 0.1f) forward++
        }
        assertTrue(across > 40, "it scuttled for $across ticks")
        assertTrue(forward > 40, "it marched for $forward ticks")
    }

    // endregion

    // region the ones that stop to shoot

    @Test
    fun `a skirmisher holds still on perches either side of the player and then leaves`() {
        player(x = 60f, y = 150f) // centered at 170
        val id = enemy(EnemyMovementType.SKIRMISH, x = 460f, y = 150f, holdX = 440f)
        while (behaviorOf(id).state != 2) world.update(TICK, null)
        run(1f)
        val first = rectOf(id).centerY
        run(0.7f)
        assertEquals(first, rectOf(id).centerY, 10f, "it did not hold its perch")
        run(1f)
        val second = rectOf(id).centerY
        assertTrue((first - 170f) * (second - 170f) < 0f, "both perches were on one side")
        run(3f)
        assertTrue(rectOf(id).left < 400f, "it never left")
    }

    /** Fades where it is and only then moves, and never comes back in on top of the player. */
    @Test
    fun `a blinker fades out and comes back on the player's other side with room to spare`() {
        player(x = 250f, y = 150f) // centered at 272, 170
        val id = enemy(EnemyMovementType.BLINK, x = 460f, y = 100f, holdX = 440f)
        val dither = DitherComponent()
        world.addComponent(id, dither)
        var jumps = 0
        repeat((9f / TICK).toInt()) {
            val before = rectOf(id)
            world.update(TICK, null)
            val now = rectOf(id)
            if (abs(now.top - before.top) > 20f) {
                jumps++
                assertTrue(dither.coverage < 0.3f, "it jumped in plain sight")
                assertTrue(
                    (before.centerY - 170f) * (now.centerY - 170f) < 0f,
                    "it came back on the same side",
                )
                assertTrue(now.left - 272f >= 160f, "it came back in on top of the player")
            }
        }
        assertEquals(2, jumps)
        assertEquals(1f, dither.coverage, "it never came all the way back")
    }

    @Test
    fun `a puffer stops dead before it fires and is kicked back by its shot`() {
        player(x = 60f, y = 150f)
        val id = enemy(EnemyMovementType.PUFF, x = 460f, y = 150f, holdX = 440f)
        val weapon = WeaponComponent(interval = 2.4f)
        world.addComponent(id, weapon)
        run(1f)
        weapon.timeSinceLastShot = 2f
        world.update(TICK, null)
        assertEquals(0f, velocityOf(id).x, "it did not brace")
        weapon.timeSinceLastShot = 0.05f
        world.update(TICK, null)
        assertTrue(velocityOf(id).x > 1f, "the shot did not kick it back")
    }

    // endregion

    // region the ones that dive

    @Test
    fun `a swoop bottoms out where the player was and climbs away again`() {
        val player = player(x = 60f, y = 210f) // centered at 82, 230
        val id = enemy(EnemyMovementType.SWOOP, x = 460f, y = 80f, holdX = 440f)
        while (behaviorOf(id).state != 1) world.update(TICK, null)
        world.update(TICK, null)
        assertTrue(velocityOf(id).x > 0f, "it gave no warning")
        while (behaviorOf(id).state != 2) world.update(TICK, null)
        move(player, y = 20f)
        val path = mutableListOf<Rect>()
        repeat((4f / TICK).toInt()) {
            world.update(TICK, null)
            path += rectOf(id)
        }
        val lowest = path.maxBy { it.centerY }
        assertEquals(230f, lowest.centerY, 6f, "it missed the player's height")
        assertEquals(82f, lowest.centerX, 14f, "it bottomed out short of the player")
        assertTrue(path.last().centerY < 200f, "it never climbed away")
    }

    // endregion

    // region the krait's

    @Test
    fun `a serpentine narrows as it comes in`() {
        player(x = 60f, y = 150f)
        val id = enemy(EnemyMovementType.SERPENTINE, x = 640f, y = 150f, baseSpeedX = -1.2f)
        val far = mutableListOf<Float>()
        val near = mutableListOf<Float>()
        repeat((9f / TICK).toInt()) {
            world.update(TICK, null)
            val rect = rectOf(id)
            if (rect.left in 400f..600f) far += rect.top
            if (rect.left in 60f..240f) near += rect.top
        }
        assertTrue(
            far.max() - far.min() > (near.max() - near.min()) * 1.4f,
            "it swung ${far.max() - far.min()} far off and ${near.max() - near.min()} near",
        )
    }

    // endregion

    // region figure eight

    @Test
    fun `a figure eight boss closes to its station and then circles it`() {
        val boss = enemy(
            EnemyMovementType.BOSS_FIGURE_EIGHT,
            x = 480f,
            y = 120f,
            holdX = 300f,
            baseSpeedX = 0f
        )

        run(8f)
        assertEquals(1, behaviorOf(boss).state)

        val lefts = mutableListOf<Float>()
        repeat(100) {
            run(0.1f)
            lefts += rectOf(boss).left
        }
        assertTrue(
            lefts.all { it in 240f..360f },
            "it wandered off station: ${lefts.min()}..${lefts.max()}"
        )
        assertTrue(lefts.max() - lefts.min() > 30f, "it held still instead of circling")
    }

    // endregion

    // region leap

    /** Just under the bottom of a 320 high frame, with its back showing above the sand. */
    private fun leaper(holdX: Float = 300f) =
        enemy(EnemyMovementType.LEAP, x = 480f, y = 310f, holdX = holdX, baseSpeedX = -1.6f)

    /** The back cutting through the sand is the warning, so it has to stay at one height. */
    @Test
    fun `a leaper cruises in along the sand before it leaps`() {
        val leaper = leaper()

        run(1.5f)

        assertEquals(310f, rectOf(leaper).top, 0.5f, "it left the sand before its station")
        assertTrue(rectOf(leaper).left < 480f, "it never came in")
        assertEquals(0, behaviorOf(leaper).state)
    }

    @Test
    fun `a leap tops out at the player's height and comes back down`() {
        player(x = 60f, y = 130f) // centered at 150
        val leaper = leaper()
        val centers = mutableListOf<Float>()

        repeat((6f / TICK).toInt()) {
            world.update(TICK, null)
            centers += rectOf(leaper).centerY
        }

        assertEquals(150f, centers.min(), 8f, "the apex missed the player's height")
        assertTrue(centers.last() > 330f, "it never fell back into the sand: ${centers.last()}")
    }

    /** Aimed once, like a dive: the arc is thrown, not steered. */
    @Test
    fun `a leap is not steered once it is thrown`() {
        val player = player(x = 60f, y = 130f)
        val leaper = leaper(holdX = 490f)
        run(0.1f)
        val launched = velocityOf(leaper)

        world.getComponent(player, TransformComponent::class)!!.rect =
            Rect.fromLTWH(60f, 20f, 45f, 40f)
        world.update(TICK, null)

        assertEquals(launched.x, velocityOf(leaper).x, "a thrown leap changed course")
        assertTrue(velocityOf(leaper).y > launched.y, "gravity is not pulling it back")
    }

    @Test
    fun `a leap never reaches past the top of the frame`() {
        player(x = 60f, y = -30f)
        val leaper = leaper()
        var highest = Float.MAX_VALUE

        repeat((6f / TICK).toInt()) {
            world.update(TICK, null)
            highest = minOf(highest, rectOf(leaper).top)
        }

        assertTrue(highest >= 40f, "it cleared the top of the frame: $highest")
    }

    @Test
    fun `a porpoise dives back in and leaps a second time and no more`() {
        player(x = 60f, y = 130f)
        val id = enemy(
            EnemyMovementType.PORPOISE, x = 640f, y = 340f, holdX = 500f, baseSpeedX = -1.6f
        )
        var leaps = 0
        var up = false
        repeat((14f / TICK).toInt()) {
            world.update(TICK, null)
            val out = rectOf(id).top < 250f
            if (out && !up) leaps++
            up = out
        }
        assertEquals(2, leaps)
    }

    /** From behind, so it has to be seen: a fin that keeps pace, and goes under before it comes. */
    @Test
    fun `a stalker shadows the player and sinks before it leaps`() {
        val player = player(x = 220f, y = 130f)
        val id = enemy(
            EnemyMovementType.STALK, x = -30f, y = 340f, holdX = 24f, baseSpeedX = 1.6f
        )
        while (behaviorOf(id).state == 0) world.update(TICK, null)
        run(1.1f)
        assertTrue(rectOf(id).right < 220f, "it caught up with the player")
        assertEquals(340f, rectOf(id).top, 1f, "its fin did not stay up")
        run(0.5f)
        val under = rectOf(id)
        assertTrue(under.top > 343f, "it did not sink")

        while (behaviorOf(id).state != 2) world.update(TICK, null)
        assertEquals(under.left, rectOf(id).left, 4f, "it came up somewhere else")
        val forward = velocityOf(id).x
        move(player, y = 20f)
        run(0.3f)
        assertEquals(forward, velocityOf(id).x, "it was steered")
        assertTrue(forward > 0f, "it leapt backwards")
    }

    // endregion

    // region loop

    @Test
    fun `a looper stoops at where the player was`() {
        val player = player(x = 60f, y = 230f)
        val looper =
            enemy(EnemyMovementType.LOOP, x = 330f, y = 150f, holdX = 320f, baseSpeedX = -1.7f)
        while (behaviorOf(looper).state != 2) world.update(TICK, null)
        move(player, y = 20f)
        run(0.5f)
        val stoop = velocityOf(looper)
        assertTrue(stoop.y > 0.5f, "it did not stoop at the player")
        run(0.3f)
        assertEquals(stoop, velocityOf(looper), "it was steered")
    }

    @Test
    fun `a looper comes out of its loop where it went in and flies on`() {
        val looper =
            enemy(EnemyMovementType.LOOP, x = 330f, y = 150f, holdX = 320f, baseSpeedX = -1.7f)
        run(0.2f)
        assertEquals(1, behaviorOf(looper).state, "it never started its loop")
        val entry = rectOf(looper)
        val tops = mutableListOf<Float>()

        repeat((1.8f / TICK).toInt()) {
            world.update(TICK, null)
            tops += rectOf(looper).top
        }

        assertTrue(entry.top - tops.min() > 60f, "it never climbed over the top of a loop")
        assertEquals(entry.top, rectOf(looper).top, 6f, "it came out of the loop on another line")
        assertEquals(entry.left, rectOf(looper).left, 6f, "it came out of the loop somewhere else")

        run(0.5f)
        assertEquals(2, behaviorOf(looper).state)
        assertTrue(rectOf(looper).left < entry.left - 40f, "it did not carry on out")
    }

    // endregion

    // region glide

    /** Toward its station in a straight line, whichever way that is - right and up included. */
    @Test
    fun `a glider flies straight to its station and settles there`() {
        val glider = enemy(
            EnemyMovementType.GLIDE,
            x = 300f,
            y = 200f,
            laneY = 80f,
            holdX = 460f,
            baseSpeedX = 1.7f
        )
        val path = mutableListOf<Rect>()

        repeat((6f / TICK).toInt()) {
            world.update(TICK, null)
            path += rectOf(glider)
        }

        assertEquals(460f, rectOf(glider).left, 0.01f)
        assertEquals(80f, rectOf(glider).top, 0.01f)
        assertEquals(1, behaviorOf(glider).state, "it never said it had arrived")
        assertEquals(Vector2.Zero, velocityOf(glider))
        // On the line between where it set out and where it was sent: 160 across for every 120 up.
        path.forEach { assertEquals(200f - (it.left - 300f) * 0.75f, it.top, 0.5f) }
    }

    @Test
    fun `a glider goes no faster than its speed and eases in at the end`() {
        val glider =
            enemy(EnemyMovementType.GLIDE, x = 500f, y = 150f, holdX = 200f, baseSpeedX = 1.7f)
        val steps = mutableListOf<Float>()

        repeat((5f / TICK).toInt()) {
            val before = rectOf(glider).left
            world.update(TICK, null)
            steps += before - rectOf(glider).left
        }

        assertTrue(steps.all { it <= 1.7f + 1e-4f }, "faster than it was sent")
        assertEquals(1.7f, steps.first(), 1e-4f)
        val arriving = steps.filter { it > 0f }.takeLast(10)
        assertTrue(
            arriving.zipWithNext().all { (a, b) -> b <= a + 1e-4f },
            "it did not ease in: $arriving"
        )
        assertTrue(arriving.last() < 1f, "it stopped dead")
    }

    // endregion

    // region sweep

    @Test
    fun `a sweep goes out as far as it was told and comes back at its new height`() {
        val id = enemy(EnemyMovementType.SWEEP, x = 480f, y = 60f, offsetY = 120f, baseSpeedX = 4f)
        behaviorOf(id).aimX = 300f
        var leftmost = Float.MAX_VALUE
        var steps = 0
        while (behaviorOf(id).state == 0 && steps++ < 1000) {
            world.update(TICK, null)
            leftmost = minOf(leftmost, rectOf(id).left)
        }
        assertEquals(180f, leftmost, 3f)
        assertEquals(480f, rectOf(id).left, 6f)
        assertEquals(180f, rectOf(id).top, 3f)
        run(0.5f)
        assertEquals(Vector2.Zero, velocityOf(id), "it did not stop")
    }

    // endregion
}
