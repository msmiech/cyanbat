package at.smiech.cyanbat.desktop

import at.smiech.cyanbat.Achievement
import at.smiech.cyanbat.AchievementStore
import at.smiech.cyanbat.CyanBatEnvironment
import at.smiech.cyanbat.Difficulty
import at.smiech.cyanbat.HighscoreStore
import at.smiech.cyanbat.StageUnlockStore
import at.smiech.cyanbat.data.AudioSettings
import at.smiech.cyanbat.data.SteeringSettings
import at.smiech.cyanbat.data.StickSensitivity
import at.smiech.cyanbat.data.TouchSteering
import at.smiech.cyanbat.desktop.recorder.RunProbe
import at.smiech.cyanbat.ecs.BossPartComponent
import at.smiech.cyanbat.ecs.ElitePalette
import at.smiech.cyanbat.ecs.EmberComponent
import at.smiech.cyanbat.ecs.FrostComponent
import at.smiech.cyanbat.ecs.FrostSystem
import at.smiech.cyanbat.ecs.OrbComponent
import at.smiech.cyanbat.ecs.RecoilComponent
import at.smiech.cyanbat.ecs.RecoilSystem
import at.smiech.cyanbat.progress.PlayerLoadout
import at.smiech.cyanbat.progress.PlayerProgress
import at.smiech.cyanbat.progress.PowerUp
import at.smiech.cyanbat.resource.GameAssets
import at.smiech.cyanbat.resource.GameText
import at.smiech.cyanbat.resource.SoundEffect
import at.smiech.cyanbat.service.BossKind
import at.smiech.cyanbat.service.CacoImpBrain
import at.smiech.cyanbat.service.EnemyGun
import at.smiech.cyanbat.service.EnemySpecies
import at.smiech.cyanbat.service.EntityFactory
import at.smiech.cyanbat.service.StageProgression
import at.smiech.cyanbat.ui.game.GameOverScreen
import at.smiech.cyanbat.ui.game.GameScreen
import at.smiech.cyanbat.util.BAT_LIGHT_FADE_SECONDS
import at.smiech.cyanbat.util.BOSS_AFTERSHOCK_SECONDS
import at.smiech.cyanbat.util.BOSS_SPRITE_SCALE
import at.smiech.cyanbat.util.BURROW_SHOWING
import at.smiech.cyanbat.util.CACO_IMP_EMBER_RING_COUNT
import at.smiech.cyanbat.util.DAMAGE_PER_HIT
import at.smiech.cyanbat.util.ELITE_EXPERIENCE_FACTOR
import at.smiech.cyanbat.util.ELITE_SCORE_FACTOR
import at.smiech.cyanbat.util.FRAME_BUFFER_HEIGHT
import at.smiech.cyanbat.util.FRAME_BUFFER_WIDTH
import at.smiech.cyanbat.util.FROST_BEAM_INTERVAL_SECONDS
import at.smiech.cyanbat.util.FROST_BRITTLE
import at.smiech.cyanbat.util.FROST_SECONDS
import at.smiech.cyanbat.util.IMPACT_FRAME
import at.smiech.cyanbat.util.IMPACT_FRAME_COUNT
import at.smiech.cyanbat.util.IMPACT_LIGHT_SECONDS
import at.smiech.cyanbat.util.INTERLUDE_MARK_X
import at.smiech.cyanbat.util.INTERLUDE_MARK_Y
import at.smiech.cyanbat.util.MAX_HIT_COOLDOWN_SECONDS
import at.smiech.cyanbat.util.NAGA_PLATE_SHARE
import at.smiech.cyanbat.util.ORB_FRAME
import at.smiech.cyanbat.util.ORB_RADIUS
import at.smiech.cyanbat.util.PLAYER_MAX_HIT_POINTS
import at.smiech.cyanbat.util.POWER_UP_DROP_LIGHT_COLOR
import at.smiech.cyanbat.util.POWER_UP_GRACE_SECONDS
import at.smiech.cyanbat.util.REGEN_PER_SECOND
import at.smiech.cyanbat.util.RESUME_ARMING_SECONDS
import at.smiech.cyanbat.util.SAND_WYRM_PLATE_SHARE
import at.smiech.cyanbat.util.SHOT_FRAME_COUNT
import at.smiech.cyanbat.util.SHOT_FRAME_WIDTH
import at.smiech.cyanbat.util.STAGE_COMPLETE_ARMING_SECONDS
import at.smiech.cyanbat.util.STAGE_COMPLETE_BONUS
import at.smiech.cyanbat.util.STAGE_COMPLETE_DELAY_SECONDS
import at.smiech.cyanbat.util.TICK_INITIAL
import at.smiech.cyanbat.util.WOUND_ROWS
import at.smiech.cyanbat.util.shotFrameHeight
import at.smiech.cyanbat.util.shotFrameWidth
import at.smiech.cyanbat.util.shotScaleAt
import at.smiech.engine.Direction
import at.smiech.engine.GameButton
import at.smiech.engine.GameLoop
import at.smiech.engine.Haptics
import at.smiech.engine.InputMethod
import at.smiech.engine.Sound
import at.smiech.engine.ecs.AnimationComponent
import at.smiech.engine.ecs.AuraComponent
import at.smiech.engine.ecs.CollisionComponent
import at.smiech.engine.ecs.CollisionGroup
import at.smiech.engine.ecs.DitherComponent
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.HealthComponent
import at.smiech.engine.ecs.LightComponent
import at.smiech.engine.ecs.OccluderComponent
import at.smiech.engine.ecs.PaceComponent
import at.smiech.engine.ecs.PierceComponent
import at.smiech.engine.ecs.PlayerControlComponent
import at.smiech.engine.ecs.ScarComponent
import at.smiech.engine.ecs.ShieldComponent
import at.smiech.engine.ecs.SpriteComponent
import at.smiech.engine.ecs.TintComponent
import at.smiech.engine.ecs.TransformComponent
import at.smiech.engine.ecs.VelocityComponent
import at.smiech.engine.ecs.WeaponComponent
import at.smiech.engine.impl.ControlHandler
import at.smiech.engine.math.Rect
import at.smiech.engine.math.Vector2
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * [GameScreen] itself, flown headless on the desktop's own host.
 *
 * The screen needs a live Game and a real asset set, which is why the rest of the game's logic is
 * tested apart from it. The recorder already hosts it this way, and its [RunProbe] is how these
 * tests read the parts of the run the screen keeps to itself.
 */
class GameScreenTest {

    /**
     * The boss goes down partway through a tick's collision pass, and the score moves on after
     * that: the kill itself is counted once the pass has hurt both sides. A record banked as the
     * boss died came out below the score the victory overlay shows it beside.
     */
    @Test
    fun `a stage won on a record banks the score the overlay shows`() {
        val game = DesktopGame(FRAME_BUFFER_WIDTH, FRAME_BUFFER_HEIGHT)
        val assets = GameAssets.load(game.graphics, game.audio)
        val highscores = RecordingHighscores()
        val screen = GameScreen(
            game,
            CyanBatEnvironment(
                assets = assets,
                text = runBlocking { GameText.load() },
                haptics = Haptics.None,
                highscores = highscores,
                stageUnlocks = StageUnlockStore.InMemory(),
                achievements = AchievementStore.InMemory(),
                onExitToMenu = {},
                audioSettings = Silent,
            ),
            CAVE,
        )
        try {
            val probe = RunProbe(screen)
            val world = probe.world

            // Straight to the boss. The stage clock is the generator's, and the boss arrives the
            // moment it reads the boss's minute.
            screen.enmGen.update(StageProgression.forStage(CAVE).bossTimeSeconds)
            val bossId = assertNotNull(screen.enmGen.bossId, "the boss should have arrived")

            // One hit from dead, with one of the bat's shots already inside it, so it goes down in
            // the first collision pass.
            world.getComponent(bossId, HealthComponent::class)!!.hitPoints = 1
            val boss = world.getComponent(bossId, TransformComponent::class)!!.rect
            val shot = assets.graphics.shot
            EntityFactory(world).createShot(
                x = boss.centerX - SHOT_FRAME_WIDTH / 2f,
                y = boss.centerY - shot.height / 2f,
                width = SHOT_FRAME_WIDTH.toFloat(),
                height = shot.height.toFloat(),
                pixmap = shot,
                isPlayer = true,
            )

            // The longest frame the loop hands out, which is two ticks: the one that wins the stage,
            // and one after it that must not move the score on again.
            screen.update(GameLoop.MAX_FRAME_DELTA_SECONDS)

            assertTrue(probe.stageComplete, "the boss should be down")
            assertEquals(probe.score, screen.highscore, "the overlay's highscore against its score")
            assertEquals(probe.score, highscores.saved[CAVE], "the record stored for the stage")
        } finally {
            screen.dispose()
            game.audio.dispose()
        }
    }

    /**
     * The Sand Wyrm's body is ten entities, and only its head carries health: a shot into a plate
     * has to land on the head, or most of the fight's shots would be wasted - but only part of it,
     * because the plates are armor and the head is the place to aim.
     */
    @Test
    fun `a shot into a plate lands part of its damage on the wyrm, and into the head all of it`() =
        wyrmFight {
            val world = probe.world
            val health = world.getComponent(head, HealthComponent::class)!!

            // The tail: the part with the most empty frame around it, so a shot at its middle meets
            // nothing else of the body.
            val tail = world.query(BossPartComponent::class).maxBy {
                world.getComponent(it, CollisionComponent::class)!!.tolerance
            }
            val beforeTail = health.hitPoints
            shootInto(world.getComponent(tail, TransformComponent::class)!!.rect.centerY, at = tail)
            assertEquals(
                (DAMAGE_PER_HIT * SAND_WYRM_PLATE_SHARE).roundToInt(),
                beforeTail - health.hitPoints
            )

            // High on the head, clear of the plate that hangs below it.
            val beforeHead = health.hitPoints
            shootInto(
                world.getComponent(head, TransformComponent::class)!!.rect.top + 12f,
                at = head
            )
            assertEquals(DAMAGE_PER_HIT, beforeHead - health.hitPoints)
        }

    /** One of the bat's shots, just short of [at]'s middle at the height [y], and a tick to land. */
    private fun BodyFight.shootInto(y: Float, at: EntityId? = null) {
        val world = probe.world
        val target = at ?: world.query(BossPartComponent::class).first { it != head }
        val rect = world.getComponent(target, TransformComponent::class)!!.rect
        val shot = assets.graphics.shot
        EntityFactory(world).createShot(
            x = rect.centerX - SHOT_FRAME_WIDTH,
            y = y - shot.height / 2f,
            width = SHOT_FRAME_WIDTH.toFloat(),
            height = shot.height.toFloat(),
            pixmap = shot,
            isPlayer = true,
        )
        screen.update(TICK_INITIAL * 1.5f)
    }

    /**
     * Its body sweeping through the bat is how it hits. Were the bat's own contact damage to land on
     * it for every tick of the overlap, every blow the wyrm landed would cost it a slice of its bar.
     */
    @Test
    fun `the bat flying into the Sand Wyrm hurts the bat and not the wyrm`() = wyrmFight {
        val world = probe.world
        val wyrm = world.getComponent(head, HealthComponent::class)!!
        val bat = world.getComponent(probe.batId, HealthComponent::class)!!
        val wyrmBefore = wyrm.hitPoints
        val batBefore = bat.hitPoints
        val batRect = world.getComponent(probe.batId, TransformComponent::class)!!.rect
        world.getComponent(head, TransformComponent::class)!!.rect =
            Rect.fromLTWH(batRect.left, batRect.top, batRect.width, batRect.height)

        screen.update(TICK_INITIAL * 1.5f)

        assertTrue(bat.hitPoints < batBefore, "the wyrm flew through the bat without hurting it")
        assertEquals(wyrmBefore, wyrm.hitPoints, "the wyrm was hurt by landing a blow")
    }

    /**
     * The Moth Queen and the Caco Imp are under the Sand Wyrm's rule: flying into one is the boss's
     * blow on the bat, and lands nothing on the boss. The bat's own contact damage used to land on it
     * every tick of the overlap, where the bat took a hit once a mercy window - nearly two thousand off
     * the boss's bar in a second.
     */
    @Test
    fun `the bat flying into the Moth Queen hurts the bat and not the queen`() = flight(JUNGLE) {
        ramTheBoss(JUNGLE)
    }

    @Test
    fun `the bat flying into the Caco Imp hurts the bat and not the imp`() = flight(CAVE) {
        ramTheBoss(CAVE)
    }

    /** Holds [stage]'s boss on the bat for a second, and checks which of the two that hurt. */
    private fun Flight.ramTheBoss(stage: Int) {
        holdFire()
        sturdyBat()
        screen.enmGen.update(StageProgression.forStage(stage).bossTimeSeconds)
        val boss = assertNotNull(screen.enmGen.bossId, "the boss should have arrived")
        val bossHealth = probe.world.getComponent(boss, HealthComponent::class)!!
        val batHealth = probe.world.getComponent(probe.batId, HealthComponent::class)!!
        val bossBefore = bossHealth.hitPoints
        val batBefore = batHealth.hitPoints

        repeat((1f / TICK_INITIAL).roundToInt()) {
            clearStrays(keep = setOf(boss))
            pinOn(boss, batRect())
            screen.update(TICK_INITIAL)
        }

        assertTrue(
            batHealth.hitPoints < batBefore,
            "the boss flew through the bat without hurting it"
        )
        assertEquals(
            bossBefore,
            bossHealth.hitPoints,
            "the bat wore the boss down by flying into it"
        )
    }

    /**
     * The body bunches up as it breaches, and one shot can meet several of its plates in a tick. They
     * are all the wyrm, so the shot lands on it once. Landing once a plate, a fan of shots into the
     * bunched body took 900 off its bar in a single tick.
     */
    @Test
    fun `a shot lands on the Sand Wyrm once, however many plates it meets`() = wyrmFight {
        assertEquals((DAMAGE_PER_HIT * SAND_WYRM_PLATE_SHARE).roundToInt(), shotIntoBunchedBody())
    }

    /** The Naga's body is built the way the wyrm's is, and bunches up the same way as it rears. */
    @Test
    fun `a shot lands on the Naga once, however many parts it meets`() = nagaFight {
        assertEquals((DAMAGE_PER_HIT * NAGA_PLATE_SHARE).roundToInt(), shotIntoBunchedBody())
    }

    /** What one shot into four plates bunched up on one spot, clear of the head, takes off the boss. */
    private fun BodyFight.shotIntoBunchedBody(): Int {
        holdFire()
        val health = probe.world.getComponent(head, HealthComponent::class)!!
        val before = health.hitPoints
        for (plate in plates().take(4)) pin(plate, on = BUNCH)
        shotAt(left = BUNCH.centerX - SHOT_FRAME_WIDTH, y = BUNCH.centerY)

        screen.update(TICK_INITIAL * 1.5f)

        return before - health.hitPoints
    }

    /**
     * Where plates lie over the head, a shot that meets the head and them lands on the head, whole:
     * the head is drawn over the body, and is the place to aim. The collision pass hands a shot the
     * parts it meets in the order they were made, which is the body first, so landing through the
     * first part met would have landed it as a plate every time.
     */
    @Test
    fun `a shot that meets the wyrm's head and its plates at once lands on the head, whole`() =
        wyrmFight {
            holdFire()
            val world = probe.world
            val health = world.getComponent(head, HealthComponent::class)!!
            val before = health.hitPoints
            val rect = world.getComponent(head, TransformComponent::class)!!.rect
            for (plate in plates().take(3)) pin(plate, on = rect)
            shotAt(left = rect.centerX - SHOT_FRAME_WIDTH, y = rect.centerY)

            screen.update(TICK_INITIAL * 1.5f)

            assertEquals(DAMAGE_PER_HIT, before - health.hitPoints)
        }

    /**
     * A piercing shot goes through a boss's body as through any one enemy: it lands on it once and
     * spends one pierce on it, however many plates it passes through. Spending one a plate, a shot that
     * could pierce two stopped in the third plate it met, having landed on the wyrm three times.
     */
    @Test
    fun `a piercing shot goes through the Sand Wyrm's body for one pierce`() = wyrmFight {
        holdFire()
        val world = probe.world
        val health = world.getComponent(head, HealthComponent::class)!!
        val before = health.hitPoints
        // Strung out along the shot's way, each plate half over the one before, as the body lies in
        // flight.
        val row = plates().take(5).mapIndexed { i, plate ->
            plate to Rect.fromLTWH(
                BUNCH.left - 100f + i * 24f,
                BUNCH.top,
                BUNCH.width,
                BUNCH.height
            )
        }
        val shot =
            shotAt(left = row.first().second.left - SHOT_FRAME_WIDTH, y = BUNCH.centerY, pierce = 2)

        fun pierce() = assertNotNull(
            world.getComponent(shot, PierceComponent::class),
            "the shot stopped in the body"
        )

        // Half a tick in, so that each frame after it is one tick: the wyrm's brain lays its body out
        // again after every tick, and the row is pinned back in place before each.
        screen.update(TICK_INITIAL / 2f)
        var ticks = 0
        while (world.getComponent(
                shot,
                TransformComponent::class
            )!!.rect.left < row.last().second.right
        ) {
            assertTrue(ticks++ < 100, "the shot never got through")
            clearStrays(keep = emptySet())
            for ((plate, at) in row) pin(plate, on = at)
            screen.update(TICK_INITIAL)
            pierce()
        }

        assertEquals(
            (DAMAGE_PER_HIT * SAND_WYRM_PLATE_SHARE).roundToInt(),
            before - health.hitPoints,
            "landed more than once"
        )
        assertEquals(1, pierce().remaining, "pierces left")
    }

    /** Puts [id] centered on [on] and holds it still, so that it is there for the next tick's collisions. */
    private fun Flight.pin(id: EntityId, on: Rect) {
        pinOn(id, on)
        probe.world.getComponent(id, VelocityComponent::class)?.velocity = Vector2.Zero
    }

    /** One of the bat's shots, its tail at [left] and its middle at the height [y], able to [pierce]. */
    private fun Flight.shotAt(left: Float, y: Float, pierce: Int = 0): EntityId {
        val shot = assets.graphics.shot
        return EntityFactory(probe.world).createShot(
            x = left,
            y = y - shot.height / 2f,
            width = SHOT_FRAME_WIDTH.toFloat(),
            height = shot.height.toFloat(),
            pixmap = shot,
            isPlayer = true,
            pierce = pierce,
        )
    }

    /**
     * An ordinary shot is spent on the first enemy it meets. Met on the same tick, a second one
     * overlapping the first was hit in full by the shot already spent, as if it had pierce.
     */
    @Test
    fun `a shot without pierce lands on one of two enemies that overlap`() = flight(CAVE) {
        holdFire()
        clearStrays(keep = emptySet())
        val imps = listOf(1, 2).map { imp(x = 300f, y = 60f, elite = null) }
        val hitPoints = {
            imps.map { probe.world.getComponent(it, HealthComponent::class)!!.hitPoints }
        }
        val before = hitPoints()

        shoot(imps.first())

        val lost = before.zip(hitPoints()) { was, left -> was - left }
        assertEquals(listOf(0, DAMAGE_PER_HIT), lost.sorted(), "what each imp lost")
    }

    /**
     * Every creature's sheet stacks it unhurt, wounded and battered, and a run draws one row of it -
     * the one its health calls for. Drawn whole, the bat would be three bats, one above the other.
     */
    @Test
    fun `the bat is drawn from the row its health calls for, and healing puts it back`() =
        flight(CAVE) {
            val world = probe.world
            val sprite = world.getComponent(probe.batId, SpriteComponent::class)!!
            val health = world.getComponent(probe.batId, HealthComponent::class)!!
            assertEquals(BAT_ROW, sprite.srcHeight, "the bat is drawn a row at a time")
            assertEquals(
                BAT_ROW.toFloat(),
                world.getComponent(probe.batId, TransformComponent::class)!!.rect.height
            )

            health.hitPoints = 50
            screen.update(TICK_INITIAL * 1.5f)
            assertEquals(BAT_ROW, sprite.srcY, "wounded")

            health.hitPoints = 20
            screen.update(TICK_INITIAL * 1.5f)
            assertEquals(2 * BAT_ROW, sprite.srcY, "battered")

            health.hitPoints = health.maxHitPoints
            screen.update(TICK_INITIAL * 1.5f)
            assertEquals(0, sprite.srcY, "healed")
        }

    /**
     * The cave's boss is an imp drawn three times its size: one row of the imps' sheet magnified,
     * not the sheet's three rows - and its box sized off that one row, or the fight changes shape.
     */
    @Test
    fun `the cave's boss is one imp drawn large, and wears its wounds`() = flight(CAVE) {
        screen.enmGen.update(StageProgression.forStage(CAVE).bossTimeSeconds)
        val boss = assertNotNull(screen.enmGen.bossId, "the boss should have arrived")
        val world = probe.world
        val sprite = world.getComponent(boss, SpriteComponent::class)!!
        assertEquals(IMP_ROW, sprite.srcHeight)
        assertEquals(
            IMP_ROW * BOSS_SPRITE_SCALE,
            world.getComponent(boss, TransformComponent::class)!!.rect.height
        )

        val health = world.getComponent(boss, HealthComponent::class)!!
        health.hitPoints = health.maxHitPoints / 4
        screen.update(TICK_INITIAL * 1.5f)

        assertEquals(2 * IMP_ROW, sprite.srcY)
    }

    /**
     * A wounded enemy is a straggler: slower in everything it does, and slower to fire, the worse
     * it is hurt. Checked on the run's own wiring - the wound system's callback into the screen -
     * because that is the part a unit test of the engine cannot see.
     */
    @Test
    fun `a wounded enemy slows down and fires less, the worse it is hurt`() = flight(CAVE) {
        val world = probe.world
        val imp = EntityFactory(world).createEnemy(
            x = 400f, y = 100f, width = 28f, height = IMP_ROW.toFloat(),
            pixmap = assets.stage(CAVE).enemySheet, species = EnemySpecies.STRIKER, hitPoints = 100,
        )
        val health = world.getComponent(imp, HealthComponent::class)!!
        val pace = world.getComponent(imp, PaceComponent::class)!!
        assertEquals(PaceComponent(), pace, "an unhurt enemy goes at its own pace")

        health.hitPoints = 50
        screen.update(TICK_INITIAL * 1.5f)
        assertEquals(PaceComponent(motion = 0.8f, fire = 0.75f), pace, "wounded")

        health.hitPoints = 20
        screen.update(TICK_INITIAL * 1.5f)
        assertEquals(PaceComponent(motion = 0.6f, fire = 0.5f), pace, "battered")
    }

    /**
     * The bosses are special, and hard enough to reach: their wounds show, but never cost them a
     * step or a shot.
     */
    @Test
    fun `a battered boss keeps its pace`() = flight(CAVE) {
        screen.enmGen.update(StageProgression.forStage(CAVE).bossTimeSeconds)
        val boss = assertNotNull(screen.enmGen.bossId, "the boss should have arrived")
        val world = probe.world
        val health = world.getComponent(boss, HealthComponent::class)!!
        val weapon = world.getComponent(boss, WeaponComponent::class)!!
        health.hitPoints = health.maxHitPoints / 4
        screen.update(TICK_INITIAL * 1.5f)
        val before = weapon.timeSinceLastShot

        screen.update(TICK_INITIAL)

        assertNull(
            world.getComponent(boss, PaceComponent::class),
            "the boss was given a pace to slow"
        )
        assertEquals(
            TICK_INITIAL,
            weapon.timeSinceLastShot - before,
            0.0001f,
            "its gun slowed down"
        )
    }

    /**
     * Only the head has health to be wounded by; the plates are drawn from whatever row it is on,
     * so a battered head is never towing a pristine body.
     */
    @Test
    fun `the Sand Wyrm is wounded along its whole body at once`() = wyrmFight {
        val world = probe.world
        val health = world.getComponent(head, HealthComponent::class)!!
        health.hitPoints = health.maxHitPoints / 2

        screen.update(TICK_INITIAL * 1.5f)

        val parts = world.query(BossPartComponent::class)
        assertEquals(10, parts.size, "the head and nine plates")
        for (part in parts) {
            val sprite = world.getComponent(part, SpriteComponent::class)!!
            assertEquals(WYRM_FRAME, sprite.srcHeight)
            assertEquals(WYRM_FRAME, sprite.srcY, "part $part is not drawn wounded")
        }
    }

    /**
     * An elite pays several kills' worth of points and of experience - checked on the run's own
     * wiring, the collision that kills it, against an ordinary imp shot down the same way.
     */
    @Test
    fun `an elite pays out several kills' worth of points and experience`() = flight(CAVE) {
        val (ordinaryPoints, ordinaryExperience) = shootDown(elite = null)
        val (elitePoints, eliteExperience) = shootDown(elite = ElitePalette.SCARLET)

        assertTrue(ordinaryPoints > 0 && ordinaryExperience > 0, "the ordinary imp paid nothing")
        assertEquals(ordinaryPoints * ELITE_SCORE_FACTOR, elitePoints, "points")
        assertEquals(ordinaryExperience * ELITE_EXPERIENCE_FACTOR, eliteExperience, "experience")
    }

    /**
     * What shooting down one imp - an [elite] one, or an ordinary one for null - adds to the run's
     * score and to its experience. One shot from dead, with that shot already inside it.
     */
    private fun Flight.shootDown(elite: ElitePalette?): Pair<Int, Int> {
        val imp = imp(x = 300f, y = 60f, elite = elite, hitPoints = 1)
        val score = probe.score
        val experience = probe.experience
        shoot(imp)
        return (probe.score - score) to (probe.experience - experience)
    }

    /**
     * One of the bat's shots, already inside [target], and a tick for it to land. [size] is how
     * many Heavy Rounds picks bigger it is.
     */
    private fun Flight.shoot(target: EntityId, size: Int = 0) {
        val rect = probe.world.getComponent(target, TransformComponent::class)!!.rect
        val width = shotFrameWidth(size).toFloat()
        val height = shotFrameHeight(size).toFloat()
        EntityFactory(probe.world).createShot(
            x = rect.centerX - width,
            y = rect.centerY - height / 2f,
            width = width,
            height = height,
            pixmap = if (size == 0) assets.graphics.shot else assets.graphics.heavyShot,
            isPlayer = true,
            size = size,
        )
        screen.update(TICK_INITIAL * 1.5f)
    }

    /**
     * Brings the cave's boss in and shoots it down, one hit from dead. On screen, where a boss is
     * fought: it arrives from past the right edge.
     */
    private fun Flight.downBoss() {
        screen.enmGen.update(StageProgression.forStage(CAVE).bossTimeSeconds)
        val boss = assertNotNull(screen.enmGen.bossId, "the boss should have arrived")
        val transform = probe.world.getComponent(boss, TransformComponent::class)!!
        transform.rect = Rect.fromLTWH(300f, 100f, transform.rect.width, transform.rect.height)
        probe.world.getComponent(boss, HealthComponent::class)!!.hitPoints = 1
        shoot(boss)
        assertTrue(probe.stageComplete, "the boss should be down")
    }

    /** Steps the run on through [seconds] of frames, as the game loop would. */
    private fun Flight.fly(seconds: Float) {
        repeat((seconds / FRAME_SECONDS).roundToInt()) { screen.update(FRAME_SECONDS) }
    }

    /**
     * A running stage is drawn part of the way between the last tick and the next; a paused one
     * where everything stands, and so too once it carries on, until a tick has moved it on.
     */
    @Test
    fun `a running stage is drawn between two ticks and a held one where everything stands`() =
        flight(JUNGLE) {
            fun drawnAt(): Float {
                screen.present(0f)
                return probe.world.interpolation
            }
            screen.update(TICK_INITIAL * 0.5f)
            assertEquals(1f, drawnAt(), "no tick has run yet")
            screen.update(TICK_INITIAL)
            assertEquals(0.5f, drawnAt(), 0.001f, "half a tick past the last")

            game.controlHandler.onButtonPress(GameButton.PAUSE)
            screen.update(TICK_INITIAL * 0.25f)
            assertEquals(1f, drawnAt(), "paused")
            fly(RESUME_ARMING_SECONDS + 0.1f)
            game.controlHandler.onButtonPress(GameButton.CONFIRM)
            screen.update(FRAME_SECONDS)

            screen.update(TICK_INITIAL * 0.25f)
            assertEquals(1f, drawnAt(), "carrying on, with no tick since the pause")
            screen.update(TICK_INITIAL * 0.5f)
            assertEquals(0.25f, drawnAt(), 0.001f, "a tick since, and a quarter past it")
        }

    /**
     * Android's back gesture, the second time, on the pause screen: a touch at the edge of the
     * screen that the system cancels as it takes the swipe over, and then Back. The cancel read as a
     * tap and resumed the run, the Back paused it again, and a player on gesture navigation could
     * swipe for as long as they liked without getting out.
     */
    @Test
    fun `a back swipe on the pause screen quits the run rather than resuming it`() {
        var exits = 0
        flight(CAVE, onExit = { exits++ }) {
            game.controlHandler.onButtonPress(GameButton.BACK)
            fly(RESUME_ARMING_SECONDS + 0.1f)
            val clock = screen.enmGen.elapsedSeconds

            game.touchHandler.onPointer(1, 0, 180, pressed = true, previouslyPressed = false)
            screen.update(FRAME_SECONDS)
            game.touchHandler.onPointer(
                1,
                0,
                180,
                pressed = false,
                previouslyPressed = true,
                canceled = true
            )
            fly(0.2f)
            assertEquals(clock, screen.enmGen.elapsedSeconds, "the swipe resumed the run")

            game.controlHandler.onButtonPress(GameButton.BACK)
            screen.update(FRAME_SECONDS)
            assertEquals(1, exits, "Back on the pause screen did not quit")
        }
    }

    /**
     * Flown by the stick: a thumb put down anywhere, on the bat or not, is the stick's center, and
     * pushing it flies the bat at the stick's speed rather than dragging it to the finger.
     */
    @Test
    fun `a run flown by the stick flies the bat by the push and not to the finger`() =
        flight(JUNGLE, steering = TouchSteering.STICK) {
            val start = batRect()
            val x = start.centerX.roundToInt()
            val y = start.centerY.roundToInt()
            // Down on the bat, which a drag would have grabbed: the stick comes up there, at rest.
            game.touchHandler.onPointer(1, x, y, pressed = true, previouslyPressed = false)
            fly(0.1f)
            assertEquals(start.centerX, batRect().centerX, "the thumb going down moved the bat")

            // Pushed right past the rim: dragged, the bat would be over there at once.
            game.touchHandler.onPointer(1, x + 100, y, pressed = true, previouslyPressed = true)
            fly(0.05f)
            assertTrue(batRect().centerX < start.centerX + 30f, "the bat was dragged to the finger")
            fly(0.3f)
            assertTrue(batRect().centerX > start.centerX + 80f, "the stick did not fly the bat")
            assertEquals(start.centerY, batRect().centerY, 0.5f, "pushed right, it flew off level")
        }

    /** The setting reaches the run: the same push flies the bat slower on a less sensitive stick. */
    @Test
    fun `a less sensitive stick flies the bat slower for the same push`() {
        fun pushed(sensitivity: StickSensitivity): Float {
            var moved = 0f
            flight(JUNGLE, steering = TouchSteering.STICK, sensitivity = sensitivity) {
                val start = batRect()
                game.touchHandler.onPointer(1, 300, 300, pressed = true, previouslyPressed = false)
                screen.update(FRAME_SECONDS)
                game.touchHandler.onPointer(1, 340, 300, pressed = true, previouslyPressed = true)
                fly(0.2f)
                moved = batRect().centerX - start.centerX
            }
            return moved
        }

        val low = pushed(StickSensitivity.LOW)
        val high = pushed(StickSensitivity.HIGH)
        assertTrue(low > 0f, "a push on the low stick did not move the bat")
        assertTrue(low < high * 0.7f, "low moved the bat $low, high $high")
    }

    /** What the cancel must not stop: a tap of the player's own still resumes the run. */
    @Test
    fun `a tap on the pause screen resumes the run`() = flight(CAVE) {
        game.controlHandler.onButtonPress(GameButton.BACK)
        fly(RESUME_ARMING_SECONDS + 0.1f)
        val clock = screen.enmGen.elapsedSeconds

        game.touchHandler.onPointer(1, 320, 180, pressed = true, previouslyPressed = false)
        screen.update(FRAME_SECONDS)
        game.touchHandler.onPointer(1, 320, 180, pressed = false, previouslyPressed = true)
        fly(0.2f)
        assertTrue(screen.enmGen.elapsedSeconds > clock, "the tap did not resume the run")
    }

    /**
     * Where there is no Back (iOS), the pause button pauses the run, and the finger that pressed it
     * does not fly the bat to the corner.
     */
    @Test
    fun `the pause button pauses the run and steers nothing`() = flight(CAVE, pauseButton = true) {
        fly(0.5f)
        val start = batRect()
        game.touchHandler.onPointer(
            1,
            FRAME_BUFFER_WIDTH - 20,
            30,
            pressed = true,
            previouslyPressed = false,
        )
        fly(0.2f)
        val clock = screen.enmGen.elapsedSeconds
        fly(0.5f)
        assertEquals(clock, screen.enmGen.elapsedSeconds, "the button did not pause the run")
        assertEquals(start.centerX, batRect().centerX, "the finger on the button flew the bat")
        assertEquals(start.centerY, batRect().centerY, "the finger on the button flew the bat")
    }

    /** With no Back to quit with, the pause screen's Quit button leaves; a tap elsewhere resumes. */
    @Test
    fun `the pause screen's Quit button leaves for the menu`() {
        var exits = 0
        flight(CAVE, onExit = { exits++ }, pauseButton = true) {
            game.touchHandler.onPointer(
                1,
                FRAME_BUFFER_WIDTH - 20,
                30,
                pressed = true,
                previouslyPressed = false,
            )
            screen.update(FRAME_SECONDS)
            game.touchHandler.onPointer(
                1,
                FRAME_BUFFER_WIDTH - 20,
                30,
                pressed = false,
                previouslyPressed = true,
            )
            fly(RESUME_ARMING_SECONDS + 0.1f)

            game.touchHandler.onPointer(2, 320, 227, pressed = true, previouslyPressed = false)
            screen.update(FRAME_SECONDS)
            game.touchHandler.onPointer(2, 320, 227, pressed = false, previouslyPressed = true)
            screen.update(FRAME_SECONDS)
            assertEquals(1, exits, "the Quit button did not leave")
        }
    }

    /** Without a pause button, a run has none: a finger in the corner flies the bat as anywhere. */
    @Test
    fun `without the pause button the corner steers`() = flight(CAVE) {
        fly(0.5f)
        val clock = screen.enmGen.elapsedSeconds
        game.touchHandler.onPointer(
            1,
            FRAME_BUFFER_WIDTH - 20,
            30,
            pressed = true,
            previouslyPressed = false,
        )
        fly(0.5f)
        assertTrue(screen.enmGen.elapsedSeconds > clock, "a touch in the corner paused the run")
    }

    private fun Flight.hostiles(): List<EntityId> =
        probe.world.query(CollisionComponent::class).filter {
            probe.world.getComponent(it, CollisionComponent::class)?.group in
                    setOf(CollisionGroup.ENEMY, CollisionGroup.ENEMY_PROJECTILE)
        }

    /**
     * The run plays on for a few seconds after its boss, and nothing may be left in them to shoot
     * the bat down: whatever the boss called in goes up with it, and the shots in the air go too.
     */
    @Test
    fun `everything hostile goes down with the boss`() = flight(CAVE) {
        val straggler = imp(x = 300f, y = 60f, elite = null)
        val impRect = probe.world.getComponent(straggler, TransformComponent::class)!!.rect
        val shot = assets.graphics.shot
        EntityFactory(probe.world).createShot(
            x = impRect.left - SHOT_FRAME_WIDTH,
            y = impRect.centerY,
            width = SHOT_FRAME_WIDTH.toFloat(),
            height = shot.height.toFloat(),
            pixmap = shot,
            isPlayer = false,
        )

        downBoss()
        fly(0.1f)

        assertEquals(emptyList(), hostiles(), "left in the stage after its boss")
    }

    /**
     * A bat on its way down has lost the run, whatever its last shot still brings down: it won the
     * stage under the game over's music, and opened the next one.
     */
    @Test
    fun `a dead bat's last shot fells the boss and wins nothing`() {
        val unlocks = StageUnlockStore.InMemory(initial = CAVE)
        val achievements = AchievementStore.InMemory()
        flight(CAVE, stageUnlocks = unlocks, achievements = achievements) {
            holdFire()
            screen.enmGen.update(StageProgression.forStage(CAVE).bossTimeSeconds)
            val boss = assertNotNull(screen.enmGen.bossId, "the boss should have arrived")
            val transform = probe.world.getComponent(boss, TransformComponent::class)!!
            transform.rect =
                Rect.fromLTWH(400f, 100f, transform.rect.width, transform.rect.height)
            probe.world.getComponent(boss, HealthComponent::class)!!.hitPoints = 1
            downBat()
            val score = probe.score

            shoot(boss)

            assertNull(screen.enmGen.bossId, "the boss should be down")
            assertFalse(probe.stageComplete, "a dead bat won the stage")
            assertTrue(probe.score - score < STAGE_COMPLETE_BONUS, "the stage's bonus was banked")
            screen.present(TICK_INITIAL)
            flyToGameOver()
        }
        runBlocking {
            assertEquals(emptyMap(), unlocks.clears.first(), "a clear was recorded")
            assertEquals(CAVE, unlocks.highestUnlocked.first(), "the next stage was opened")
            assertEquals(setOf(Achievement.FIRST_FALL), achievements.unlocked.first())
        }
    }

    /**
     * A shot in the air can still buy a level for a bat that has just died. The offer it opened
     * held the fall until the player had picked something for a run already lost.
     */
    @Test
    fun `a level reached as the bat falls is not offered`() = flight(CAVE) {
        holdFire()
        downBat()
        val level = probe.level
        while (probe.level == level) {
            assertNull(game.currentScreen, "the run ended before a level was reached")
            shoot(imp(x = 500f, y = 60f, elite = ElitePalette.VENOM, hitPoints = 1))
        }

        flyToGameOver()

        assertEquals(emptyList(), probe.offer, "a power-up was offered to a dead bat")
    }

    /** Takes the bat down: a hit from dead, with an enemy's shot already inside it. */
    private fun Flight.downBat() {
        spendGrace()
        val health = probe.world.getComponent(probe.batId, HealthComponent::class)!!
        health.hitPoints = 1
        val bat = batRect()
        val shot = assets.graphics.shot
        EntityFactory(probe.world).createShot(
            x = bat.centerX,
            y = bat.centerY,
            width = SHOT_FRAME_WIDTH.toFloat(),
            height = shot.height.toFloat(),
            pixmap = shot,
            isPlayer = false,
        )
        screen.update(TICK_INITIAL * 1.5f)
        assertFalse(health.alive, "the bat should be dead")
    }

    /** Lets a dead bat fall out of the frame, which ends the run. */
    private fun Flight.flyToGameOver() {
        var left = (3f / FRAME_SECONDS).toInt()
        while (game.currentScreen == null) {
            assertTrue(left-- > 0, "the run never ended")
            screen.update(FRAME_SECONDS)
        }
        assertTrue(game.currentScreen is GameOverScreen, "it ended on ${game.currentScreen}")
    }

    /** The stage select's stars come from here: the stage, and how hard it was won. */
    @Test
    fun `a stage won records its clear on the run's difficulty`() {
        val unlocks = StageUnlockStore.InMemory(initial = CAVE)
        flight(CAVE, difficulty = Difficulty.NORMAL, stageUnlocks = unlocks) {
            downBoss()
        }
        runBlocking {
            assertEquals(mapOf(CAVE to Difficulty.NORMAL), unlocks.clears.first())
            assertEquals(DESERT, unlocks.highestUnlocked.first())
        }
    }

    @Test
    fun `an easier run starts the bat tougher and its shot harder`() =
        flight(CAVE, difficulty = Difficulty.EASY) {
            val health = probe.world.getComponent(probe.batId, HealthComponent::class)!!
            val expected = (PLAYER_MAX_HIT_POINTS * Difficulty.EASY.healthFactor).roundToInt()
            assertEquals(expected, health.maxHitPoints)
            assertEquals(expected, health.hitPoints, "the bar starts full")
            assertEquals(
                (DAMAGE_PER_HIT * Difficulty.EASY.damageFactor).roundToInt(),
                probe.loadout.shotDamage,
            )
        }

    /** Easy's Second Life, held from the start, is spent on the bat's first fall as a picked one is. */
    @Test
    fun `on Easy the bat walks away from its first fall`() =
        flight(CAVE, difficulty = Difficulty.EASY) {
            holdFire()
            val bat = probe.world.getComponent(probe.batId, HealthComponent::class)!!
            bat.hitPoints = 1
            pinOn(imp(x = 0f, y = 0f, elite = null, hitPoints = 100_000), batRect())

            screen.update(TICK_INITIAL * 1.5f)

            assertTrue(bat.alive, "the run ended on the first fall")
            assertTrue(bat.hitPoints > 1, "the bat came back with nothing")
            assertEquals(0, probe.loadout.revives, "the Second Life is still there")
        }

    @Test
    fun `on Normal the bat heals by itself from the start`() =
        flight(CAVE, difficulty = Difficulty.NORMAL) {
            val bat = probe.world.getComponent(probe.batId, HealthComponent::class)!!
            bat.hitPoints = bat.maxHitPoints / 2
            val before = bat.hitPoints

            repeat((2f / TICK_INITIAL).roundToInt()) {
                clearStrays(keep = emptySet())
                screen.update(TICK_INITIAL)
            }

            // Two seconds' worth, give or take the point still owed when the ticks run out.
            val healed = bat.hitPoints - before
            assertTrue(healed in 2 * REGEN_PER_SECOND - 1..2 * REGEN_PER_SECOND, "healed $healed")
        }

    @Test
    fun `on Hard the bat neither heals nor walks away from a fall`() = flight(CAVE) {
        assertEquals(0, probe.loadout.revives)
        assertEquals(0f, probe.loadout.healthRegenPerSecond)
    }

    /** Should anything be left by the boss, a stage won is still won. */
    @Test
    fun `the bat cannot be hurt once the stage is won`() = flight(CAVE) {
        downBoss()
        val health = probe.world.getComponent(probe.batId, HealthComponent::class)!!
        val before = health.hitPoints
        val bat = probe.world.getComponent(probe.batId, TransformComponent::class)!!.rect
        imp(x = bat.left, y = bat.top, elite = null)

        fly(0.5f)

        assertEquals(before, health.hitPoints)
    }

    /**
     * The boss is seen going up, and the fanfare heard coming in, before the overlay takes the
     * player on: a press made while it plays out is not them asking to leave.
     */
    @Test
    fun `the overlay waits for the boss's fall to play out`() = flight(CAVE) {
        downBoss()
        assertEquals("THE CACO IMP FALLS", probe.banner)
        val blasts = {
            probe.world.query(SpriteComponent::class).count {
                probe.world.getComponent(
                    it,
                    SpriteComponent::class
                )?.pixmap === assets.graphics.explosion
            }
        }
        val first = BOSS_AFTERSHOCK_SECONDS.first()
        fly(first + 0.05f)
        assertTrue(blasts() >= 2, "the wreck did not go up again: ${blasts()} blasts")

        game.controlHandler.onButtonPress(GameButton.CONFIRM)
        fly(STAGE_COMPLETE_DELAY_SECONDS + STAGE_COMPLETE_ARMING_SECONDS + 0.1f - (first + 0.05f))
        assertNull(game.currentScreen, "a press made before the overlay was up took the player on")
        assertNull(probe.banner, "left under the overlay")

        game.controlHandler.onButtonPress(GameButton.CONFIRM)
        screen.update(FRAME_SECONDS)
        val next = assertNotNull(
            game.currentScreen as? GameScreen,
            "the overlay did not take the player on"
        )
        try {
            assertEquals(CAVE + 1, next.currentStage.id)
        } finally {
            next.dispose()
        }
    }

    /**
     * There is nothing to pause on the overlay, but a pause pressed there was left for the next
     * stage to read, which opened behind its own pause screen.
     */
    @Test
    fun `a pause pressed on the overlay does not pause the next stage`() = flight(CAVE) {
        downBoss()
        fly(STAGE_COMPLETE_DELAY_SECONDS + STAGE_COMPLETE_ARMING_SECONDS + 0.1f)
        game.controlHandler.onButtonPress(GameButton.PAUSE)
        screen.update(FRAME_SECONDS)
        game.controlHandler.onButtonPress(GameButton.CONFIRM)
        screen.update(FRAME_SECONDS)

        val next = assertNotNull(
            game.currentScreen as? GameScreen,
            "the overlay did not take the player on"
        )
        try {
            repeat(10) { next.update(FRAME_SECONDS) }
            assertTrue(next.enmGen.elapsedSeconds > 0f, "the next stage opened paused")
        } finally {
            next.dispose()
        }
    }

    /**
     * A fight heard through the run's own wiring: a shot landing, a kill, the bat taking a blow, and
     * the boss going down - which, with all it takes with it, is one sound and not a crowd of them.
     */
    @Test
    fun `the fight is heard`() {
        val heard = mutableListOf<SoundEffect>()
        val sounds = SoundEffect.entries.associateWith { effect ->
            object : Sound {
                override fun play(volume: Float) {
                    heard += effect
                }

                override fun dispose() = Unit
            }
        }
        // The guns are left out: the bat's fires on its own clock, and so might the imps'.
        val fight = { heard.filterNot { it == SoundEffect.SHOT || it == SoundEffect.ENEMY_SHOT } }

        flight(CAVE, sounds) {
            val imp = imp(x = 300f, y = 60f, elite = null)
            shoot(imp)
            assertEquals(listOf(SoundEffect.HIT), fight(), "a shot landing")

            probe.world.getComponent(imp, HealthComponent::class)!!.hitPoints = 1
            shoot(imp)
            assertEquals(listOf(SoundEffect.HIT, SoundEffect.ENEMY_DEATH), fight(), "a kill")

            val bat = probe.world.getComponent(probe.batId, TransformComponent::class)!!.rect
            val shot = assets.graphics.shot
            EntityFactory(probe.world).createShot(
                x = bat.centerX, y = bat.centerY, width = SHOT_FRAME_WIDTH.toFloat(),
                height = shot.height.toFloat(), pixmap = shot, isPlayer = false,
            )
            screen.update(TICK_INITIAL * 1.5f)
            assertEquals(SoundEffect.BAT_HIT, fight().last(), "the bat hit")

            heard.clear()
            imp(x = 300f, y = 200f, elite = null)
            downBoss()
            fly(0.1f)
            assertEquals(
                listOf(SoundEffect.BOSS_DEATH),
                fight(),
                "the boss and its escort going down"
            )
        }
    }

    @Test
    fun `an elite fires in the colors of its glow`() = flight(CAVE) {
        val elite =
            imp(x = 300f, y = 60f, elite = ElitePalette.VENOM, gun = EnemySpecies.ISSUED_GUN)
        val weapon = probe.world.getComponent(elite, WeaponComponent::class)!!
        weapon.timeSinceLastShot = weapon.interval

        screen.update(TICK_INITIAL * 1.5f)

        val shot = enemyShots().single()
        assertEquals(
            ElitePalette.VENOM.shotVariant * SHOT_FRAME_WIDTH * SHOT_FRAME_COUNT,
            probe.world.getComponent(shot, SpriteComponent::class)!!.baseSrcX,
        )
    }

    /**
     * Fire from under the sand would come from where nothing can be seen, and nothing would have
     * warned the player of it. An elite wyrmling is the first thing that cruises in down there armed.
     */
    @Test
    fun `an armed enemy under the sand holds its fire until it comes up`() = flight(DESERT) {
        val world = probe.world
        val sheet = assets.stage(DESERT).enemySheet
        val height = (sheet.height / WOUND_ROWS).toFloat()
        val wyrmling = EntityFactory(world).createEnemy(
            x = 300f,
            y = FRAME_BUFFER_HEIGHT - BURROW_SHOWING,
            width = 28f,
            height = height,
            pixmap = sheet,
            species = EnemySpecies.WYRMLING,
            gun = EnemySpecies.ISSUED_GUN,
            elite = ElitePalette.EMBER,
        )
        val weapon = world.getComponent(wyrmling, WeaponComponent::class)!!

        weapon.timeSinceLastShot = weapon.interval
        screen.update(TICK_INITIAL * 1.5f)
        assertTrue(enemyShots().isEmpty(), "it fired from under the sand")

        world.getComponent(wyrmling, TransformComponent::class)!!.rect =
            Rect.fromLTWH(300f, 150f, 28f, height)
        weapon.timeSinceLastShot = weapon.interval
        screen.update(TICK_INITIAL * 1.5f)
        assertEquals(1, enemyShots().size, "it held its fire once it was up")
    }

    /**
     * The cave's scenery is a sprite like the rest, and it used to be drawn in one pass with them -
     * after the halos, and over every one of them, the bat's included. Read off the drawn frame,
     * because a draw call that is made and then painted over is exactly what a recorded one misses.
     */
    @Test
    fun `a halo shows over the cave's scenery`() = flight(CAVE) {
        val elite = imp(x = 380f, y = 220f, elite = ElitePalette.SCARLET)
        val aura = probe.world.getComponent(elite, AuraComponent::class)!!
        // A few pixels above the imp, inside its glow, where there is nothing but scenery without it.
        val x = 394
        val y = 216

        screen.present(0f)
        val glowing = game.capture()[y * game.frameBufferWidth + x]
        aura.intensity = 0f
        aura.tier = 0
        screen.present(0f)
        val dark = game.capture()[y * game.frameBufferWidth + x]

        val red = { rgb: Int -> (rgb shr 16) and 0xFF }
        assertTrue(
            red(glowing) > red(dark) + 20,
            "the scarlet glow did not show: #%06X with it, #%06X without".format(
                glowing and 0xFFFFFF,
                dark and 0xFFFFFF
            ),
        )
    }

    /**
     * The cave is flown in the dark, by the light the bat carries: the rock beside the bat is lit, and
     * the same rock across the cave is not. Read off the frame in the flat band of rock across the
     * middle of the cave, above the stage's name, before anything has arrived to stand in the way.
     */
    @Test
    fun `the cave is dark but for the light the bat carries`() = flight(CAVE) {
        placeBat()
        screen.update(TICK_INITIAL * 1.5f)
        screen.present(0f)
        val frame = game.capture()

        val beside = frame[ROCK_ROW * FRAME_BUFFER_WIDTH + BAT_MIDDLE_X - 60]
        val across = frame[ROCK_ROW * FRAME_BUFFER_WIDTH + 600]
        assertTrue(
            brightness(beside) > brightness(across) + 30,
            "beside the bat #%06X, across the cave #%06X".format(
                beside and 0xFFFFFF,
                across and 0xFFFFFF
            ),
        )
    }

    /**
     * An imp in the bat's light throws its shadow away from the bat: the rock just behind it is in the
     * dark, where the rock as far from the bat on its other side is lit.
     */
    @Test
    fun `an imp throws a shadow away from the bat`() = flight(CAVE) {
        placeBat()
        EntityFactory(probe.world, lit = true).createEnemy(
            x = 248f, y = ROCK_ROW - IMP_ROW / 2f, width = 28f, height = IMP_ROW.toFloat(),
            pixmap = assets.stage(CAVE).enemySheet, species = EnemySpecies.SCOUT, hitPoints = 1000,
        )
        screen.update(TICK_INITIAL * 1.5f)
        screen.present(0f)
        val frame = game.capture()

        val behind = frame[ROCK_ROW * FRAME_BUFFER_WIDTH + 300]
        val opposite = frame[ROCK_ROW * FRAME_BUFFER_WIDTH + 2 * BAT_MIDDLE_X - 300]
        assertTrue(
            brightness(opposite) > brightness(behind) + 20,
            "behind the imp #%06X, as far off on the other side #%06X"
                .format(behind and 0xFFFFFF, opposite and 0xFFFFFF),
        )
    }

    /**
     * A spent shot leaves its hit at its nose, on the edge of what it struck, and in the dark the hit
     * flares up wider than the shot's own light. Both go once the spark has played.
     */
    @Test
    fun `a spent shot leaves its hit, which flares up in the dark and goes by itself`() =
        flight(CAVE) {
            holdFire()
            val lit = EntityFactory(probe.world, lit = true)
            val imp = lit.createEnemy(
                x = 400f,
                y = 60f,
                width = 28f,
                height = IMP_ROW.toFloat(),
                pixmap = assets.stage(CAVE).enemySheet,
                species = EnemySpecies.SCOUT,
                hitPoints = 1000,
            )
            val rect = probe.world.getComponent(imp, TransformComponent::class)!!.rect
            val shot = assets.graphics.shot
            val shotId = lit.createShot(
                x = rect.centerX - SHOT_FRAME_WIDTH / 2f,
                y = rect.centerY - shot.height / 2f,
                width = SHOT_FRAME_WIDTH.toFloat(),
                height = shot.height.toFloat(),
                pixmap = shot,
                isPlayer = true,
            )
            val shotLight = probe.world.getComponent(shotId, LightComponent::class)!!.radius

            screen.update(TICK_INITIAL * 1.5f)
            val hit = hits().single()
            val light = assertNotNull(
                probe.world.getComponent(hit, LightComponent::class),
                "a hit in the dark is a light"
            )
            assertTrue(
                light.radius > shotLight,
                "the hit's light reaches ${light.radius}, the shot's $shotLight"
            )
            val at = probe.world.getComponent(hit, TransformComponent::class)!!.rect
            assertTrue(
                at.centerX > rect.centerX,
                "the hit went off at ${at.centerX}, short of the shot's nose"
            )
            assertEquals(rect.centerY, at.centerY, 1f)

            fly(IMPACT_LIGHT_SECONDS + 0.05f)
            assertTrue(hits().isEmpty(), "the hit outlived its spark")
        }

    /** Whose shot it was tells in the hit: it is in the colors of the shot that made it. */
    @Test
    fun `a spent shot leaves its hit in its own colors`() = flight(JUNGLE) {
        holdFire()
        val imp = imp(x = 400f, y = 60f, elite = null, hitPoints = 1000)
        val rect = probe.world.getComponent(imp, TransformComponent::class)!!.rect
        val shot = assets.graphics.shot
        EntityFactory(probe.world).createShot(
            x = rect.centerX - SHOT_FRAME_WIDTH / 2f,
            y = rect.centerY - shot.height / 2f,
            width = SHOT_FRAME_WIDTH.toFloat(),
            height = shot.height.toFloat(),
            pixmap = shot,
            isPlayer = true,
            variant = ElitePalette.VENOM.shotVariant,
        )

        screen.update(TICK_INITIAL * 1.5f)
        val hit = hits().single()
        assertEquals(
            ElitePalette.VENOM.shotVariant * IMPACT_FRAME * IMPACT_FRAME_COUNT,
            probe.world.getComponent(hit, SpriteComponent::class)!!.baseSrcX,
        )
    }

    /** A piercing shot goes through what it pierces, but it struck it: it leaves its hit there. */
    @Test
    fun `a piercing shot leaves its hit in what it goes through`() = flight(CAVE) {
        holdFire()
        val imp = imp(x = 400f, y = 60f, elite = null, hitPoints = 1000)
        val rect = probe.world.getComponent(imp, TransformComponent::class)!!.rect
        val shot = assets.graphics.shot
        val shotId = EntityFactory(probe.world).createShot(
            x = rect.centerX - SHOT_FRAME_WIDTH,
            y = rect.centerY - shot.height / 2f,
            width = SHOT_FRAME_WIDTH.toFloat(),
            height = shot.height.toFloat(),
            pixmap = shot,
            isPlayer = true,
            pierce = 1,
        )

        screen.update(TICK_INITIAL * 1.5f)
        assertEquals(1, hits().size, "the pierced imp's hit")
        assertTrue(
            probe.world.getComponent(shotId, HealthComponent::class)!!.alive,
            "the shot should fly on"
        )
    }

    @Test
    fun `the bat's light goes out as it falls`() = flight(CAVE) {
        val world = probe.world
        val light = { world.getComponent(probe.batId, LightComponent::class)!! }
        assertEquals(1f, light().strength)

        world.getComponent(probe.batId, HealthComponent::class)!!.hitPoints = 1
        val bat = world.getComponent(probe.batId, TransformComponent::class)!!.rect
        val shot = assets.graphics.shot
        EntityFactory(world).createShot(
            x = bat.centerX, y = bat.centerY, width = SHOT_FRAME_WIDTH.toFloat(),
            height = shot.height.toFloat(), pixmap = shot, isPlayer = false,
        )
        screen.update(TICK_INITIAL * 1.5f)
        assertFalse(
            world.getComponent(probe.batId, HealthComponent::class)!!.alive,
            "the bat should be dead"
        )
        assertTrue(
            light().strength in 0.5f..<1f,
            "the light, as the bat starts to fall: ${light().strength}"
        )

        fly(BAT_LIGHT_FADE_SECONDS)
        assertEquals(0f, light().strength)
    }

    /** Under the canopy it is dusk: the bat lights what is round it there as in the cave. */
    @Test
    fun `the jungle is flown in the shade by the bat's light`() = flight(JUNGLE) {
        fly(2f)
        assertNotNull(probe.world.getComponent(probe.batId, LightComponent::class))
        assertTrue(
            probe.world.query(OccluderComponent::class).isNotEmpty(),
            "nothing in the jungle throws a shadow"
        )
    }

    /**
     * A blow is shown and not felt twice: the thing struck is marked and drawn knocked back, and
     * its box, which is what the next shot has to hit, stays where it was.
     */
    @Test
    fun `a blow marks what it hits and moves only the picture`() = flight(JUNGLE) {
        holdFire()
        val struck = imp(x = 400f, y = 60f, elite = null, hitPoints = 1000)
        val transform = probe.world.getComponent(struck, TransformComponent::class)!!
        val still = imp(x = 400f, y = 200f, elite = null, hitPoints = 1000)
        val beside = probe.world.getComponent(still, TransformComponent::class)!!

        shoot(struck)

        assertEquals(1, probe.world.getComponent(struck, ScarComponent::class)?.count)
        assertNull(probe.world.getComponent(still, ScarComponent::class))
        assertTrue(transform.drawOffsetX(1f) > 0f, "it was not knocked the way the shot flew")
        assertEquals(beside.rect.left, transform.rect.left, 0.01f, "its box was moved")
        fly(0.5f)
        assertEquals(0f, transform.drawOffsetX(1f), "it never settled back")
    }

    /**
     * A heavy shot drives what it strikes back for good, against one of its kind beside it: an
     * ordinary enemy all the way, an elite half of it, and a boss, which its brain flies, not at
     * all.
     */
    @Test
    fun `a heavy shot bounces an enemy back and an elite half as far`() = flight(CAVE) {
        holdFire()
        sturdyBat()
        val world = probe.world
        fun bounced(elite: ElitePalette?, size: Int): Float {
            val struck = imp(x = 400f, y = 60f, elite = elite, hitPoints = 100_000)
            val beside = imp(x = 400f, y = 200f, elite = elite, hitPoints = 100_000)
            shoot(struck, size)
            fly(0.5f)
            val moved = world.getComponent(struck, TransformComponent::class)!!.rect.left -
                    world.getComponent(beside, TransformComponent::class)!!.rect.left
            world.removeEntity(struck)
            world.removeEntity(beside)
            return moved
        }

        val expected = RecoilSystem.distanceOf(shotScaleAt(3) * shotScaleAt(3))
        assertEquals(0f, bounced(elite = null, size = 0), 0.01f, "a plain shot bounced it")
        assertEquals(expected, bounced(elite = null, size = 3), 0.5f)
        assertEquals(expected / 2f, bounced(elite = ElitePalette.SCARLET, size = 3), 0.5f)
    }

    @Test
    fun `a heavy shot does not bounce a boss`() = impFight {
        shoot(boss, size = 3)

        assertNull(probe.world.getComponent(boss, RecoilComponent::class))
    }

    /**
     * The Caco Imp is alight, and lit by it; gone cold in its fourth phase, its light is out and it
     * is a shape in the dark. Read off the frame, over the imp's own box, with it put back in the
     * same place both times - and with the bat's gun held, since every bolt it fires is a light of
     * its own.
     */
    @Test
    fun `the Caco Imp is seen by its own light, and goes dark when it goes cold`() = impFight {
        fun impBrightness(): Double {
            imp().rect = STATION
            placeBat()
            screen.present(0f)
            val frame = game.capture()
            var total = 0L
            for (y in STATION.top.toInt() until STATION.bottom.toInt()) {
                for (x in STATION.left.toInt() until STATION.right.toInt()) {
                    total += brightness(frame[y * FRAME_BUFFER_WIDTH + x])
                }
            }
            return total.toDouble() / (STATION.width * STATION.height)
        }

        screen.update(TICK_INITIAL * 1.5f)
        val lit = impBrightness()

        wound(0.3f)
        screen.update(TICK_INITIAL * 1.5f)
        probe.world.getComponent(boss, ShieldComponent::class)!!.points = 0
        flyUntil { !brain.burning }
        assertEquals(0f, probe.world.getComponent(boss, LightComponent::class)!!.intensity)
        val dark = impBrightness()

        // Wide of what was measured - about a third brighter lit, since cold it is washed ashen,
        // which the dark dims but does not hide - as the box takes in the rock behind the imp as
        // well as the imp, and the platforms' Skia builds put a frame read on the CPU a few steps
        // apart.
        val measured = "lit %.1f against dark %.1f, of 765".format(lit, dark)
        assertTrue(lit > dark * 1.2, measured)
        assertTrue(lit - dark > 25.0, measured)
        assertTrue(dark > 0.0, "unlit, it is still there to be seen")
    }

    @Test
    fun `the Caco Imp announces each phase of its fight`() = impFight {
        for ((fraction, banner) in listOf(
            0.7f to "THE IMP CHARGES",
            0.5f to "EMBERS FLY",
            0.3f to "WREATHED IN FIRE",
            0.1f to "THE IMP BLAZES",
        )) {
            wound(fraction)
            screen.update(TICK_INITIAL * 1.5f)
            assertEquals(banner, probe.banner)
        }
    }

    /** Its charge is a body blow: a bat that stays where the imp wound up to rush takes the hit. */
    @Test
    fun `the Caco Imp's charge hits a bat that stays in its path`() = impFight {
        wound(0.7f)
        placeBat()
        val bat = probe.world.getComponent(probe.batId, HealthComponent::class)!!
        val before = bat.hitPoints
        flyUntil { brain.move == CacoImpBrain.Move.CHARGE }
        flyUntil(5f) { bat.hitPoints < before || brain.move == CacoImpBrain.Move.RETURN }
        assertTrue(bat.hitPoints < before, "the rush went through the bat and did nothing")
    }

    /**
     * An ember that is left alone bursts into a ring where it hangs: bolts going out from its point
     * every way, in the run, from its own gun.
     */
    @Test
    fun `the Caco Imp's embers hang and burst into rings`() = impFight {
        wound(0.5f)
        // Kept up at the top left, out of the embers' way, so none is spent on the bat.
        probe.world.getComponent(probe.batId, TransformComponent::class)!!.rect =
            Rect.fromLTWH(20f, 10f, 45f, 40f)
        flyUntil { probe.world.query(EmberComponent::class).isNotEmpty() }
        val ember = probe.world.query(EmberComponent::class).first()
        var at = probe.world.getComponent(ember, TransformComponent::class)!!.rect
        flyUntil(5f) {
            val now = probe.world.getComponent(ember, EmberComponent::class) ?: return@flyUntil true
            at = probe.world.getComponent(ember, TransformComponent::class)!!.rect
            now.fuse <= 0f
        }
        screen.update(TICK_INITIAL)
        val ring = probe.world.query(CollisionComponent::class, TransformComponent::class).count {
            val rect = probe.world.getComponent(it, TransformComponent::class)!!.rect
            probe.world.getComponent(it, CollisionComponent::class)!!.group ==
                    CollisionGroup.ENEMY_PROJECTILE &&
                    hypot(rect.centerX - at.centerX, rect.centerY - at.centerY) < 12f
        }
        assertEquals(CACO_IMP_EMBER_RING_COUNT, ring, "the ember burst into $ring bolts")
    }

    /** Burning, its shield takes the bat's shots, and its health is spared until it is down. */
    @Test
    fun `the Caco Imp's fire shield takes the bat's shots`() = impFight {
        wound(0.3f)
        screen.update(TICK_INITIAL * 1.5f)
        assertTrue(brain.burning)
        val shield = probe.world.getComponent(boss, ShieldComponent::class)!!
        val health = probe.world.getComponent(boss, HealthComponent::class)!!
        val before = health.hitPoints
        val full = shield.points
        // The bat level with it, firing.
        probe.world.getComponent(probe.batId, WeaponComponent::class)!!.interval = 0.2f
        probe.world.getComponent(probe.batId, TransformComponent::class)!!.rect =
            Rect.fromLTWH(60f, imp().rect.centerY - 20f, 45f, 40f)
        flyUntil(5f) { shield.points < full }
        assertEquals(before, health.hitPoints, "a shot got through the shield")
    }


    // region the bat's weapons of its own

    /**
     * An orb goes round the bat and hurts what it meets - once as it sweeps through, not on every
     * tick the two overlap - and comes round to hurt it again.
     */
    @Test
    fun `a guardian orb circles the bat and strikes what it meets, once a pass`() = flight(CAVE) {
        pick(PowerUp.GUARDIAN_ORB)
        holdFire()
        val world = probe.world
        val orb = world.query(OrbComponent::class).single()
        assertEquals(
            ORB_RADIUS,
            distanceFromBat(orb),
            0.5f,
            "the orb did not go straight out onto its ring"
        )

        val imp = imp(x = 0f, y = 0f, elite = null, hitPoints = 500)
        val health = world.getComponent(imp, HealthComponent::class)!!
        val onTheOrb = { pinOn(imp, world.getComponent(orb, TransformComponent::class)!!.rect) }

        repeat(10) { onTheOrb(); screen.update(TICK_INITIAL) }
        val oneHit = 500 - health.hitPoints
        assertTrue(oneHit > 0, "the orb went through the imp without hurting it")

        repeat(18) { onTheOrb(); screen.update(TICK_INITIAL) }
        assertEquals(
            2 * oneHit,
            500 - health.hitPoints,
            "an orb held on an imp should land once a rehit, no more"
        )
    }

    /**
     * Read off the run's experience, which only a kill pays: the imp's own id is handed on once it has
     * gone, and the next thing to arrive can come in under it.
     */
    @Test
    fun `a kill an orb makes counts like any other`() = flight(CAVE) {
        pick(PowerUp.GUARDIAN_ORB)
        holdFire()
        val orb = probe.world.query(OrbComponent::class).single()
        val imp = imp(x = 0f, y = 0f, elite = null, hitPoints = 1)
        pinOn(imp, probe.world.getComponent(orb, TransformComponent::class)!!.rect)
        val experience = probe.experience

        screen.update(TICK_INITIAL * 1.5f)

        assertEquals(
            PlayerProgress.experienceForKill(waveIndex = 0),
            probe.experience - experience,
            "the kill paid nothing"
        )
    }

    /** Every pick adds an orb, and the ring spreads out to give each an even share of it. */
    @Test
    fun `orbs share the ring evenly`() = flight(CAVE) {
        repeat(3) { pick(PowerUp.GUARDIAN_ORB) }
        holdFire()
        sturdyBat()

        fly(1.5f)

        val orbs = probe.world.query(OrbComponent::class)
        assertEquals(3, orbs.size)
        val bat = batRect()
        val angles = orbs.map { orb ->
            assertEquals(ORB_RADIUS, distanceFromBat(orb), 0.5f)
            val rect = probe.world.getComponent(orb, TransformComponent::class)!!.rect
            atan2(
                rect.centerY - bat.centerY,
                rect.centerX - bat.centerX
            ).let { if (it < 0f) it + 2 * PI.toFloat() else it }
        }.sorted()
        val gaps =
            angles.zipWithNext { a, b -> b - a } + (angles.first() + 2 * PI.toFloat() - angles.last())
        for (gap in gaps) assertEquals(
            (2 * PI / 3).toFloat(),
            gap,
            0.05f,
            "the orbs are not evenly spaced: $angles"
        )
    }

    @Test
    fun `the orbs go out with the bat`() = flight(CAVE) {
        repeat(2) { pick(PowerUp.GUARDIAN_ORB) }
        holdFire()
        spendGrace()
        probe.world.getComponent(probe.batId, HealthComponent::class)!!.hitPoints = 1
        val bat = batRect()
        imp(x = bat.left, y = bat.top, elite = null)

        screen.update(TICK_INITIAL * 1.5f)

        assertFalse(
            probe.world.getComponent(probe.batId, HealthComponent::class)!!.alive,
            "the bat should be down"
        )
        assertTrue(
            probe.world.query(OrbComponent::class).isEmpty(),
            "an orb went on circling a dead bat"
        )
    }

    /** Heavy Rounds grows the orbs already circling, and their ring widens out to keep them clear. */
    @Test
    fun `heavy rounds grow the orbs and widen their ring`() = flight(CAVE) {
        pick(PowerUp.GUARDIAN_ORB)
        pick(PowerUp.HEAVY_ROUNDS)
        holdFire()
        sturdyBat()

        fly(2f)

        val scale = probe.loadout.shotScale
        assertTrue(scale > 1f)
        val orb = probe.world.query(OrbComponent::class).single()
        val rect = probe.world.getComponent(orb, TransformComponent::class)!!.rect
        val size = (ORB_FRAME * scale).roundToInt().toFloat()
        assertEquals(size, rect.width, 0.01f, "the orb's box did not grow")
        assertEquals(size, rect.height, 0.01f, "the orb's box did not grow")
        // Drawn from art at its size, a pixel of art to a pixel, rather than stretched.
        val sprite = probe.world.getComponent(orb, SpriteComponent::class)!!
        assertEquals(1f, sprite.scale)
        assertEquals(size.roundToInt(), sprite.srcWidth)
        assertEquals(size.roundToInt(), sprite.srcHeight)
        assertEquals(
            size.roundToInt(),
            probe.world.getComponent(orb, AnimationComponent::class)!!.frameWidth,
            "the swirl steps by the small orb's frames"
        )
        assertEquals(ORB_RADIUS * scale, distanceFromBat(orb), 0.5f, "the ring did not widen")

        // One picked up later comes in at the size, on the wider ring.
        pick(PowerUp.GUARDIAN_ORB)
        val newest = probe.world.query(OrbComponent::class).single { it != orb }
        assertEquals(
            size,
            probe.world.getComponent(newest, TransformComponent::class)!!.rect.width,
            0.01f
        )
        assertEquals(ORB_RADIUS * scale, distanceFromBat(newest), 0.5f)
    }

    /** Rapid Fire turns the ring faster along with the gun. */
    @Test
    fun `rapid fire turns the orbs faster`() {
        val plain = orbSweep(rapidFire = false)
        val quickened = orbSweep(rapidFire = true)
        assertTrue(quickened > plain * 1.05f, "the ring swept $quickened rad against $plain")
    }

    /** How far round the bat, in radians, one orb goes in a fifth of a second. */
    private fun orbSweep(rapidFire: Boolean): Float {
        var swept = 0f
        flight(CAVE) {
            pick(PowerUp.GUARDIAN_ORB)
            if (rapidFire) pick(PowerUp.RAPID_FIRE)
            holdFire()
            sturdyBat()
            val orb = probe.world.query(OrbComponent::class).single()
            val angle = {
                val rect = probe.world.getComponent(orb, TransformComponent::class)!!.rect
                val bat = batRect()
                atan2(rect.centerY - bat.centerY, rect.centerX - bat.centerX)
            }
            fly(0.2f)
            val before = angle()
            fly(0.2f)
            swept = (angle() - before).let { if (it < 0f) it + 2 * PI.toFloat() else it }
        }
        return swept
    }

    /** The bat's bolts come out of the gun bigger, their boxes with them. */
    @Test
    fun `heavy rounds fire bigger bolts`() = flight(CAVE) {
        pick(PowerUp.HEAVY_ROUNDS)
        pick(PowerUp.HEAVY_ROUNDS)
        sturdyBat()
        val ownShots = {
            probe.world.query(CollisionComponent::class).filter {
                probe.world.getComponent(
                    it,
                    CollisionComponent::class
                )?.group == CollisionGroup.PLAYER_PROJECTILE
            }
        }

        var left = (3f / FRAME_SECONDS).toInt()
        while (ownShots().isEmpty()) {
            assertTrue(left-- > 0, "the bat never fired")
            screen.update(FRAME_SECONDS)
        }

        val scale = probe.loadout.shotScale
        val shot = ownShots().first()
        val rect = probe.world.getComponent(shot, TransformComponent::class)!!.rect
        assertEquals((SHOT_FRAME_WIDTH * scale).roundToInt().toFloat(), rect.width, 0.01f)
        // Drawn from art at its size, a pixel of art to a pixel, rather than stretched.
        val sprite = probe.world.getComponent(shot, SpriteComponent::class)!!
        assertEquals(1f, sprite.scale)
        assertEquals(rect.width.roundToInt(), sprite.srcWidth)
        assertEquals(rect.height.roundToInt(), sprite.srcHeight)
        val bat = batRect()
        assertEquals(bat.centerY, rect.centerY, 1f, "the bigger bolt left off center")
    }

    /** The wake every run starts with is only a wake; charged, it shocks what lingers in it. */
    @Test
    fun `a charged trail shocks what flies into it, and the plain one does not`() {
        assertEquals(0, flightBehindTheBat(charged = false), "the plain wake hurt an imp")

        val hurt = flightBehindTheBat(charged = true)
        assertTrue(hurt > 0, "the charged wake did not hurt an imp in it")
    }

    /**
     * A second's worth of an imp held in the bat's wake, just behind it, and what that cost the imp.
     * Held there because an imp flies about as fast as the wake drifts, and lingers in it the same way.
     */
    private fun flightBehindTheBat(charged: Boolean): Int {
        var lost = 0
        flight(CAVE) {
            if (charged) pick(PowerUp.CHARGED_TRAIL)
            holdFire()
            val bat = batRect()
            val imp = imp(x = 0f, y = 0f, elite = null, hitPoints = 1000)
            val behind = Rect.fromLTWH(bat.left - 44f, bat.centerY - 2f, 32f, IMP_ROW.toFloat())
            repeat(52) { pinOn(imp, behind); screen.update(TICK_INITIAL) }
            lost = 1000 - probe.world.getComponent(imp, HealthComponent::class)!!.hitPoints
        }
        return lost
    }

    /**
     * The shock leaps on from what it struck to the nearest other enemy, for less, and stops there:
     * the third in the row is in reach of the second and gets nothing, nor does one out of reach.
     */
    @Test
    fun `the wake's shock leaps to one more enemy and no further`() = flight(CAVE) {
        pick(PowerUp.CHARGED_TRAIL)
        holdFire()
        val row = listOf(250f, 330f, 420f, 600f)
        val imps = row.map { imp(x = it, y = 60f, elite = null, hitPoints = 1000) }
        shockAt(250f, 60f)

        screen.update(TICK_INITIAL * 1.5f)

        val charged = PlayerLoadout().apply { chargeWake() }
        assertTrue(charged.leapDamage in 1 until charged.wakeDamage, "a leap is a whole shock")
        assertEquals(
            listOf(charged.wakeDamage, charged.leapDamage, 0, 0),
            imps.map { 1000 - probe.world.getComponent(it, HealthComponent::class)!!.hitPoints }
        )
    }

    /** A boss's fight is tuned to what reaches it, so a shock on its escort does not leap to it. */
    @Test
    fun `the wake's shock never leaps to a boss`() = impFight {
        pick(PowerUp.CHARGED_TRAIL)
        val world = probe.world
        val before = world.getComponent(boss, HealthComponent::class)!!.hitPoints
        clearStrays(keep = setOf(boss))
        val beside = STATION.left - 40f
        val escort = imp(x = beside, y = STATION.centerY, elite = null, hitPoints = 1000)
        shockAt(beside, STATION.centerY)

        screen.update(TICK_INITIAL * 1.5f)

        assertTrue(
            world.getComponent(escort, HealthComponent::class)!!.hitPoints < 1000,
            "the escort was not shocked"
        )
        assertEquals(before, world.getComponent(boss, HealthComponent::class)!!.hitPoints)
    }

    /** A kill the leap makes scores like any other. */
    @Test
    fun `an enemy the leap kills is a kill`() = flight(CAVE) {
        pick(PowerUp.CHARGED_TRAIL)
        holdFire()
        imp(x = 250f, y = 60f, elite = null, hitPoints = 1000)
        imp(x = 330f, y = 60f, elite = null, hitPoints = 1)
        val before = probe.experience
        shockAt(250f, 60f)

        screen.update(TICK_INITIAL * 1.5f)

        assertTrue(probe.experience > before, "the kill was worth nothing")
    }

    /** One charged segment of wake over an imp at ([x], [y]). */
    private fun Flight.shockAt(x: Float, y: Float) {
        EntityFactory(probe.world)
            .createTrail(x + 10f, y + 10f, 8f, 8f, seconds = 1f, charged = true)
    }

    /** The same shock takes half as much again off an imp in ice as off one that is not. */
    @Test
    fun `a frozen enemy is brittle`() {
        fun shocked(frozen: Boolean): Int {
            var lost = 0
            flight(CAVE) {
                pick(PowerUp.CHARGED_TRAIL)
                holdFire()
                val imp = imp(x = 250f, y = 60f, elite = null, hitPoints = 1000)
                if (frozen) FrostSystem.freeze(probe.world, imp, 1f)
                shockAt(250f, 60f)
                screen.update(TICK_INITIAL * 1.5f)
                lost = 1000 - probe.world.getComponent(imp, HealthComponent::class)!!.hitPoints
            }
            return lost
        }

        val shock = PlayerLoadout().apply { chargeWake() }.wakeDamage
        assertEquals(shock, shocked(frozen = false))
        assertEquals(ceil(shock * FROST_BRITTLE).toInt(), shocked(frozen = true))
    }

    /**
     * A shock that reaches the Sand Wyrm through every plate the wake touches lands on it once, not
     * once a plate: its body is one target, and a wake it pours through would otherwise cost it a hit
     * for every plate in it.
     */
    @Test
    fun `the charged trail lands on the Sand Wyrm once, not once a plate`() = wyrmFight {
        pick(PowerUp.CHARGED_TRAIL)
        val world = probe.world
        val health = world.getComponent(head, HealthComponent::class)!!
        val before = health.hitPoints
        val factory = EntityFactory(world)
        // Clear of the head's own box: the plates from the third back.
        val plates = world.query(BossPartComponent::class).filter { it != head }.drop(2)
        for (plate in plates) {
            val rect = world.getComponent(plate, TransformComponent::class)!!.rect
            factory.createTrail(
                rect.centerX - 4f,
                rect.centerY - 4f,
                8f,
                8f,
                seconds = 1f,
                charged = true
            )
        }

        screen.update(TICK_INITIAL * 1.5f)

        val oneShock = before - health.hitPoints
        assertTrue(oneShock > 0, "the wake did not reach the wyrm")
        val charged = PlayerLoadout().apply { chargeWake() }
        assertEquals(
            (charged.wakeDamage * SAND_WYRM_PLATE_SHARE).roundToInt(),
            oneShock,
            "more than one plate's worth landed"
        )
    }

    /**
     * The beam freezes the ordinary enemy it is aimed at and goes through an elite and the boss on the
     * same line without touching them. Frozen, the imp holds still but for the drift of the scenery,
     * keeps the pace of the frost through a wound that would have slowed it, and thaws to that wound's
     * pace when its time is up.
     */
    @Test
    fun `a frost beam freezes ordinary enemies, and never an elite or the boss`() = flight(CAVE) {
        pick(PowerUp.FROST_BEAM)
        holdFire()
        sturdyBat()
        placeBat()
        val world = probe.world
        screen.enmGen.update(StageProgression.forStage(CAVE).bossTimeSeconds)
        val boss = assertNotNull(screen.enmGen.bossId, "the boss should have arrived")
        val line = batRect().centerY
        val imp = imp(x = 420f, y = line - IMP_ROW / 2f, elite = null, hitPoints = 500)
        val elite =
            imp(x = 320f, y = line - IMP_ROW / 2f, elite = ElitePalette.SCARLET, hitPoints = 500)
        val bossOnTheLine =
            Rect.fromLTWH(480f, line - STATION.height / 2f, STATION.width, STATION.height)
        val impOnTheLine = world.getComponent(imp, TransformComponent::class)!!.rect
        val eliteOnTheLine = world.getComponent(elite, TransformComponent::class)!!.rect

        var ticks = ((FROST_BEAM_INTERVAL_SECONDS + 0.5f) / TICK_INITIAL).toInt()
        while (!FrostSystem.isFrozen(world, imp)) {
            assertTrue(ticks-- > 0, "the beam never went off")
            clearStrays(keep = setOf(imp, elite, boss))
            pinOn(imp, impOnTheLine)
            pinOn(elite, eliteOnTheLine)
            pinOn(boss, bossOnTheLine)
            screen.update(TICK_INITIAL)
        }

        assertFalse(FrostSystem.isFrozen(world, elite), "the beam froze an elite")
        assertFalse(FrostSystem.isFrozen(world, boss), "the beam froze the boss")
        assertEquals(
            0,
            (world.getComponent(elite, TintComponent::class)?.color ?: 0) ushr 24,
            "the elite turned blue"
        )
        assertEquals(
            PaceComponent(0f, 0f),
            world.getComponent(imp, PaceComponent::class),
            "the frozen imp kept moving"
        )
        assertTrue(
            (world.getComponent(imp, TintComponent::class)!!.color ushr 24) > 0,
            "the frozen imp is not blue"
        )

        val frozenAt = world.getComponent(imp, TransformComponent::class)!!.rect
        world.getComponent(imp, HealthComponent::class)!!.hitPoints = 250
        screen.update(TICK_INITIAL)
        assertEquals(
            PaceComponent(0f, 0f),
            world.getComponent(imp, PaceComponent::class),
            "a wound thawed it"
        )
        assertTrue(
            world.getComponent(imp, TransformComponent::class)!!.rect.left < frozenAt.left,
            "it hung on the screen"
        )
        assertEquals(
            frozenAt.top,
            world.getComponent(imp, TransformComponent::class)!!.rect.top,
            "it flew on frozen"
        )

        var thawing = (FROST_SECONDS / TICK_INITIAL).toInt() + 5
        while (FrostSystem.isFrozen(world, imp)) {
            assertTrue(thawing-- > 0, "the imp never thawed")
            clearStrays(keep = setOf(imp, elite, boss))
            screen.update(TICK_INITIAL)
        }
        assertEquals(
            PaceComponent(motion = 0.8f, fire = 0.75f),
            world.getComponent(imp, PaceComponent::class),
            "it thawed to the wrong pace"
        )
    }

    /**
     * Frozen, an enemy is harmless: the bat flies through it with nothing landing either way. Thawed,
     * the same enemy in the same place hurts the bat as it always did.
     */
    @Test
    fun `a frozen enemy is harmless until it thaws`() = flight(CAVE) {
        holdFire()
        val world = probe.world
        val bat = world.getComponent(probe.batId, HealthComponent::class)!!
        val imp = imp(x = 0f, y = 0f, elite = null, hitPoints = 500)
        val impHealth = world.getComponent(imp, HealthComponent::class)!!
        FrostSystem.freeze(world, imp, 1f)

        repeat(20) { pinOn(imp, batRect()); screen.update(TICK_INITIAL) }

        assertEquals(bat.maxHitPoints, bat.hitPoints, "a frozen imp hurt the bat")
        assertEquals(500, impHealth.hitPoints, "the bat wore down a frozen imp by flying into it")

        world.getComponent(imp, FrostComponent::class)!!.seconds = TICK_INITIAL / 2f
        repeat(3) { pinOn(imp, batRect()); screen.update(TICK_INITIAL) }

        assertFalse(FrostSystem.isFrozen(world, imp), "the imp should have thawed")
        assertTrue(bat.hitPoints < bat.maxHitPoints, "a thawed imp did not hurt the bat")
    }

    /** Takes [powerUp] the way a player does: off a level up dialog, with Confirm. */
    private fun Flight.pick(powerUp: PowerUp) {
        probe.offer = listOf(powerUp)
        game.controlHandler.onButtonPress(GameButton.CONFIRM)
        screen.update(0f)
        assertTrue(probe.offer.isEmpty(), "the pick did not land")
    }

    /**
     * A pick hands the run back where the dialog froze it, with whatever was bearing down on the bat
     * still there. For a moment nothing can hurt the bat, and it shows: see-through from the frame
     * the dialog closes, never whole while the grace lasts, and whole again once it can be hurt.
     */
    @Test
    fun `a pick gives the bat a moment's grace and shows it`() = flight(CAVE) {
        holdFire()
        val world = probe.world
        val bat = world.getComponent(probe.batId, HealthComponent::class)!!
        val control = world.getComponent(probe.batId, PlayerControlComponent::class)!!
        val dither = world.getComponent(probe.batId, DitherComponent::class)!!
        assertEquals(1f, dither.coverage, "the bat was see-through with nothing keeping it safe")

        pick(PowerUp.HEAVY_ROUNDS)
        assertEquals(POWER_UP_GRACE_SECONDS, control.hitCooldown, "the pick gave no grace")
        assertTrue(dither.coverage < 1f, "the bat came out of the dialog whole")

        // Held on the bat for all but the grace's last few ticks.
        val imp = imp(x = 0f, y = 0f, elite = null, hitPoints = 100_000)
        repeat((POWER_UP_GRACE_SECONDS / TICK_INITIAL).toInt() - 3) {
            assertTrue(dither.coverage < 1f, "the bat turned whole inside its grace")
            clearStrays(keep = setOf(imp))
            pinOn(imp, batRect())
            screen.update(TICK_INITIAL)
        }
        assertEquals(bat.maxHitPoints, bat.hitPoints, "the bat was hurt inside its grace")

        world.removeEntity(imp)
        flyOutCooldown(control, dither)
    }

    /** The mercy after a hit shows the same way, for as long as it lasts. */
    @Test
    fun `the bat shows the mercy after a hit until it can be hurt again`() = flight(CAVE) {
        holdFire()
        sturdyBat()
        val world = probe.world
        val bat = world.getComponent(probe.batId, HealthComponent::class)!!
        val control = world.getComponent(probe.batId, PlayerControlComponent::class)!!
        val dither = world.getComponent(probe.batId, DitherComponent::class)!!
        val imp = imp(x = 0f, y = 0f, elite = null, hitPoints = 100_000)

        pinOn(imp, batRect())
        screen.update(TICK_INITIAL * 1.5f)
        assertTrue(bat.hitPoints < bat.maxHitPoints, "the imp did not hit the bat")
        assertTrue(dither.coverage < 1f, "the hit left the bat whole")

        world.removeEntity(imp)
        flyOutCooldown(control, dither)
    }

    /**
     * Flies the bat, with nothing in its way, to the end of whatever keeps it from harm now, holding
     * it to see-through every tick of that and whole once it is over.
     */
    private fun Flight.flyOutCooldown(control: PlayerControlComponent, dither: DitherComponent) {
        var ticks = (MAX_HIT_COOLDOWN_SECONDS / TICK_INITIAL).roundToInt() + 2
        while (control.hitCooldown > 0f) {
            assertTrue(ticks-- > 0, "the bat never came out of it")
            assertTrue(dither.coverage < 1f, "the bat turned whole while it could not be hurt")
            clearStrays(keep = emptySet())
            screen.update(TICK_INITIAL)
        }
        assertEquals(1f, dither.coverage, "the bat stayed see-through once it could be hurt")
    }

    /** Ends the grace a pick gives the bat, so whatever a test puts on it can land at once. */
    private fun Flight.spendGrace() {
        probe.world.getComponent(probe.batId, PlayerControlComponent::class)!!.hitCooldown = 0f
    }

    /** Holds the bat's gun, which a pick rearms, so nothing but the weapon under test lands. */
    private fun Flight.holdFire() {
        probe.world.getComponent(probe.batId, WeaponComponent::class)!!.interval = Float.MAX_VALUE
    }

    /** A bat that can take whatever a test's few seconds throw at it. */
    private fun Flight.sturdyBat() {
        val health = probe.world.getComponent(probe.batId, HealthComponent::class)!!
        health.maxHitPoints = 100_000
        health.hitPoints = 100_000
    }

    private fun Flight.batRect(): Rect =
        probe.world.getComponent(probe.batId, TransformComponent::class)!!.rect

    private fun Flight.distanceFromBat(id: EntityId): Float {
        val rect = probe.world.getComponent(id, TransformComponent::class)!!.rect
        val bat = batRect()
        return hypot(rect.centerX - bat.centerX, rect.centerY - bat.centerY)
    }

    /** Puts [id]'s box, at its own size, centered on [on]. */
    private fun Flight.pinOn(id: EntityId, on: Rect) {
        val transform = probe.world.getComponent(id, TransformComponent::class)!!
        val rect = transform.rect
        transform.rect = Rect.fromLTWH(
            on.centerX - rect.width / 2f,
            on.centerY - rect.height / 2f,
            rect.width,
            rect.height
        )
    }

    /** Takes away every enemy the stage has sent but [keep], before it can come into the frame. */
    private fun Flight.clearStrays(keep: Set<EntityId>) {
        val world = probe.world
        for (id in world.query(CollisionComponent::class)) {
            val group = world.getComponent(id, CollisionComponent::class)?.group
            if (group == CollisionGroup.ENEMY && id !in keep && !world.hasComponent(
                    id,
                    BossPartComponent::class
                )
            ) {
                world.removeEntity(id)
            }
        }
    }

    // endregion

    // region the lagoon's second boss

    /**
     * The lagoon does not end on the Naga: it goes up as any boss does, and the run plays its
     * interlude, at the end of which the Sky Viper has bitten the bat and its fight begins. That
     * fight is what wins the stage, and the poison lifts once it is won.
     */
    @Test
    fun `the lagoon is won when the Sky Viper falls and not when the Naga does`() = flight(LAGOON) {
        holdFire()
        sturdyBat()
        downNaga()
        assertFalse(probe.stageComplete, "the Naga's fall won the stage")
        assertTrue(probe.inInterlude, "nothing came after the Naga")
        assertEquals("THE NAGA FALLS", probe.banner)

        flyToViper()
        assertEquals(BossKind.SKY_VIPER, screen.enmGen.bossKind)
        assertTrue(probe.poison.poisoned, "the bat came out of the interlude unbitten")
        assertEquals("THE SKY VIPER", probe.banner)

        val viper = assertNotNull(screen.enmGen.bossId, "the viper's fight began without it")
        val transform = probe.world.getComponent(viper, TransformComponent::class)!!
        transform.rect = Rect.fromLTWH(300f, 100f, transform.rect.width, transform.rect.height)
        probe.world.getComponent(viper, HealthComponent::class)!!.hitPoints = 1
        shoot(viper)
        assertTrue(probe.stageComplete, "the viper's fall did not win the stage")
        assertEquals("THE SKY VIPER FALLS", probe.banner)
        assertFalse(probe.poison.poisoned, "the bat is still poisoned")
        fly(3f)
        assertFalse(probe.poison.showing, "the poison never lifted")
    }

    /**
     * The interlude is a cutscene: nothing in it lands on the bat, the bite included, though the
     * viper flies right into it, and the bat fires nothing at a viper whose fight has not begun.
     */
    @Test
    fun `nothing hurts the bat in the interlude and it fires nothing`() = flight(LAGOON) {
        downNaga()
        val health = probe.world.getComponent(probe.batId, HealthComponent::class)!!
        val before = health.hitPoints
        val ownShots = {
            probe.world.query(CollisionComponent::class).count {
                probe.world.getComponent(
                    it,
                    CollisionComponent::class
                )?.group == CollisionGroup.PLAYER_PROJECTILE
            }
        }
        probe.world.query(CollisionComponent::class)
            .filter {
                probe.world.getComponent(
                    it,
                    CollisionComponent::class
                )?.group == CollisionGroup.PLAYER_PROJECTILE
            }
            .forEach { probe.world.removeEntity(it) }
        var fired = 0
        var left = (15f / FRAME_SECONDS).toInt()
        while (probe.inInterlude) {
            assertTrue(left-- > 0, "the Sky Viper's fight never began")
            // The level up the Naga bought is offered here, and taken once the dialog is armed. The
            // card is always Heavy Rounds, which only adds to the gun: a random one could be Vitality,
            // and the health it adds would read as harm. Its grace is spent once it lands, so it is
            // the interlude that keeps the bat whole and not the pick.
            val offered = probe.offer.isNotEmpty()
            if (offered) {
                probe.offer = listOf(PowerUp.HEAVY_ROUNDS)
                game.controlHandler.onButtonPress(GameButton.CONFIRM)
            }
            screen.update(FRAME_SECONDS)
            if (offered && probe.offer.isEmpty()) spendGrace()
            if (probe.inInterlude) fired = maxOf(fired, ownShots())
        }

        assertEquals(before, health.hitPoints, "the bat was hurt in the interlude")
        assertEquals(0, fired, "the bat fired in the interlude")
    }

    /**
     * Out of the player's hands for the bite: held to the right the whole time, the bat is still
     * taken to its mark; given back for the fight, it flies where it is held to.
     */
    @Test
    fun `the bat is taken to its mark for the bite and given back for the fight`() =
        flight(LAGOON) {
            holdFire()
            sturdyBat()
            downNaga()
            game.controlHandler.onDirection(Direction.RIGHT, pressed = true)
            var left = (10f / FRAME_SECONDS).toInt()
            while (!probe.poison.poisoned) {
                assertTrue(left-- > 0, "the bite never landed")
                if (probe.offer.isNotEmpty()) game.controlHandler.onButtonPress(GameButton.CONFIRM)
                screen.update(FRAME_SECONDS)
            }
            assertEquals(
                INTERLUDE_MARK_X,
                batRect().centerX,
                2f,
                "the bat was bitten away from its mark"
            )
            assertEquals(
                INTERLUDE_MARK_Y,
                batRect().centerY,
                2f,
                "the bat was bitten away from its mark"
            )

            flyToViper()
            val x = batRect().centerX
            fly(0.3f)
            assertTrue(
                batRect().centerX > x + 40f,
                "the bat did not take the player's steering back"
            )
        }

    /** Poisoned, the run is washed green: the whole frame is greener than the same moment unpoisoned. */
    @Test
    fun `a poisoned run is drawn greener`() = flight(LAGOON) {
        holdFire()
        sturdyBat()
        downNaga()
        flyToViper()
        fly(1f)
        screen.present(0f)
        // Copied, since the next capture reuses the array.
        val poisoned = game.capture().copyOf()
        // The same moment, the poison run out without the world moving on.
        probe.poison.cure()
        repeat((5f / TICK_INITIAL).roundToInt()) { probe.poison.update(TICK_INITIAL) }
        screen.present(0f)
        val clear = game.capture()

        fun greenness(frame: IntArray): Double = frame.sumOf { argb ->
            val red = (argb shr 16) and 0xFF
            val green = (argb shr 8) and 0xFF
            val blue = argb and 0xFF
            green - (red + blue) / 2.0
        } / frame.size
        assertTrue(
            greenness(poisoned) > greenness(clear) + 4.0,
            "poisoned ${greenness(poisoned)} against ${greenness(clear)}"
        )
    }

    /** Brings the lagoon's Naga in, its escort cleared away, and shoots it down, one hit from dead. */
    private fun Flight.downNaga() {
        screen.enmGen.update(StageProgression.forStage(LAGOON).bossTimeSeconds)
        clearStrays(keep = emptySet())
        val naga = assertNotNull(screen.enmGen.bossId, "the Naga should have arrived")
        val transform = probe.world.getComponent(naga, TransformComponent::class)!!
        transform.rect = Rect.fromLTWH(400f, 100f, transform.rect.width, transform.rect.height)
        probe.world.getComponent(naga, HealthComponent::class)!!.hitPoints = 1
        shoot(naga)
    }

    /** Flies the interlude through to the Sky Viper's fight, taking whatever is offered on the way. */
    private fun Flight.flyToViper() {
        var left = (15f / FRAME_SECONDS).toInt()
        while (probe.inInterlude) {
            assertTrue(left-- > 0, "the Sky Viper's fight never began")
            if (probe.offer.isNotEmpty()) game.controlHandler.onButtonPress(GameButton.CONFIRM)
            screen.update(FRAME_SECONDS)
        }
    }

    // endregion

    // region an elite's drop

    /**
     * An elite shot down leaves a power-up where it went down, and an ordinary imp shot down the
     * same way leaves nothing.
     */
    @Test
    fun `an elite shot down leaves a power-up, and an ordinary enemy nothing`() = flight(JUNGLE) {
        holdFire()
        shoot(imp(x = 300f, y = 60f, elite = null, hitPoints = 1))
        assertTrue(drops().isEmpty(), "an ordinary imp left a drop")

        val elite = imp(x = 300f, y = 60f, elite = ElitePalette.VENOM, hitPoints = 1)
        val where = probe.world.getComponent(elite, TransformComponent::class)!!.rect
        shoot(elite)

        val drop = assertNotNull(drops().singleOrNull(), "the elite left no drop")
        val at = probe.world.getComponent(drop, TransformComponent::class)!!.rect
        assertEquals(where.centerX, at.centerX, 4f, "the drop is not where the elite went down")
        assertEquals(where.centerY, at.centerY, 4f, "the drop is not where the elite went down")
    }

    /** One shot down half past an edge still leaves its drop where the bat can fly to it. */
    @Test
    fun `a drop is left inside the frame`() = flight(JUNGLE) {
        holdFire()
        shoot(
            imp(
                x = 300f,
                y = FRAME_BUFFER_HEIGHT - 8f,
                elite = ElitePalette.EMBER,
                hitPoints = 1
            )
        )

        val drop = assertNotNull(drops().singleOrNull(), "the elite left no drop")
        val at = probe.world.getComponent(drop, TransformComponent::class)!!.rect
        assertTrue(at.bottom <= FRAME_BUFFER_HEIGHT, "the drop hangs off the bottom: $at")
    }

    /**
     * Flying into a drop takes it, there and then: the drop goes, the bat has one power-up more -
     * one, once - and the banner names it as picking it off the dialog would. No dialog asked the
     * player for anything.
     */
    @Test
    fun `flying into a drop takes a power-up, and the banner names it`() = flight(JUNGLE) {
        holdFire()
        val drop = EntityFactory(probe.world).createPowerUpDrop(0f, 0f, assets.graphics.powerUpDrop)
        pinOn(drop, batRect())

        screen.update(TICK_INITIAL * 1.5f)

        assertTrue(drops().isEmpty(), "the drop is still there")
        assertTrue(probe.offer.isEmpty(), "a drop put up a dialog")
        val taken = PowerUp.entries.filter {
            PlayerLoadout().apply { it.applyTo(this) }.stats() == probe.loadout.stats()
        }
        val powerUp = assertNotNull(taken.singleOrNull(), "the bat did not take one power-up")
        val banner = assertNotNull(probe.banner, "the banner said nothing")

        pick(powerUp)
        assertEquals(probe.banner, banner, "the banner did not name $powerUp")
    }

    /** A drop taken is heard, once, though the bat lingers where it was. */
    @Test
    fun `a drop taken is heard`() {
        val heard = mutableListOf<SoundEffect>()
        val sounds = SoundEffect.entries.associateWith { effect ->
            object : Sound {
                override fun play(volume: Float) {
                    heard += effect
                }

                override fun dispose() = Unit
            }
        }
        flight(JUNGLE, sounds) {
            holdFire()
            val drop =
                EntityFactory(probe.world).createPowerUpDrop(0f, 0f, assets.graphics.powerUpDrop)
            pinOn(drop, batRect())
            repeat(5) { screen.update(TICK_INITIAL) }

            assertEquals(1, heard.count { it == SoundEffect.POWER_UP })
        }
    }

    /** Once the stage is won there is nothing left to take a drop for, and it is not taken. */
    @Test
    fun `a drop is not taken once the stage is won`() = flight(CAVE) {
        holdFire()
        downBoss()
        val drop = EntityFactory(probe.world).createPowerUpDrop(0f, 0f, assets.graphics.powerUpDrop)
        val before = probe.loadout.stats()

        repeat(3) { pinOn(drop, batRect()); screen.update(TICK_INITIAL) }

        assertEquals(before, probe.loadout.stats(), "the bat took a power-up after the boss fell")
    }

    /**
     * In the dark a drop is a light, and is seen by it: the rock beside one across the cave from
     * the bat is lit, where the rock further on is not. Read off the frame once the elite's blast
     * has burned out, with nothing else let into the cave to light it or stand in the way.
     */
    @Test
    fun `a drop lights the dark around it`() = flight(CAVE) {
        holdFire()
        placeBat()
        shoot(
            imp(
                x = 480f,
                y = ROCK_ROW - IMP_ROW / 2f,
                elite = ElitePalette.SCARLET,
                hitPoints = 1
            )
        )
        val drop = assertNotNull(drops().singleOrNull(), "the elite left no drop")
        val light = assertNotNull(probe.world.getComponent(drop, LightComponent::class))
        assertEquals(POWER_UP_DROP_LIGHT_COLOR, light.color)

        repeat((0.6f / TICK_INITIAL).roundToInt()) {
            clearStrays(keep = emptySet())
            placeBat()
            screen.update(TICK_INITIAL)
        }
        screen.present(0f)
        val frame = game.capture()

        val x = probe.world.getComponent(drop, TransformComponent::class)!!.rect.centerX.toInt()
        val beside = frame[ROCK_ROW * FRAME_BUFFER_WIDTH + x + 20]
        val further = frame[ROCK_ROW * FRAME_BUFFER_WIDTH + 630]
        assertTrue(
            brightness(beside) > brightness(further) + 30,
            "beside the drop #%06X, further on #%06X".format(
                beside and 0xFFFFFF,
                further and 0xFFFFFF
            ),
        )
    }

    private fun Flight.drops(): List<EntityId> =
        probe.world.query(CollisionComponent::class).filter {
            probe.world.getComponent(it, CollisionComponent::class)?.group == CollisionGroup.PICKUP
        }

    /** Everything a power-up can change about the bat, to tell two loadouts apart by. */
    private fun PlayerLoadout.stats(): List<Any> = listOf(
        shotIntervalSeconds, extraShots, shotDamage, criticalChance, maxHitPoints,
        hitCooldownSeconds, damageTaken, healthRegenPerSecond, experienceMultiplier,
        scoreMultiplier, revives, flatDamageReduction, shotPierce, shotBounce, shotSizeLevel, orbs,
        wakeLevel, frostLevel,
    )

    // endregion

    // region Achievements

    /**
     * An achievement is kept with the frame the player saw as it was earned: the bat going down,
     * here, drawn at the frame's own size and with nothing over it yet that says what it earned.
     */
    @Test
    fun `the bat going down earns its first fall, with a picture of the moment`() {
        val achievements = AchievementStore.InMemory()
        flight(CAVE, achievements = achievements) {
            holdFire()
            clearStrays(keep = emptySet())
            placeBat()
            probe.world.getComponent(probe.batId, HealthComponent::class)!!.hitPoints = 1
            val bat = batRect()
            imp(x = bat.centerX - 14f, y = bat.centerY - IMP_ROW / 2f, elite = null)
            screen.update(GameLoop.MAX_FRAME_DELTA_SECONDS)
            screen.present(TICK_INITIAL)

            assertEquals(
                setOf(Achievement.FIRST_FALL),
                runBlocking { achievements.unlocked.first() })
            val png = assertNotNull(runBlocking { achievements.screenshot(Achievement.FIRST_FALL) })
            val picture = ImageIO.read(ByteArrayInputStream(png))
            assertEquals(FRAME_BUFFER_WIDTH, picture.width)
            assertEquals(FRAME_BUFFER_HEIGHT, picture.height)
            // The cave, not a blank: its rock and the bat's light make more than a handful of colors.
            val colors = (0 until picture.height step 4).flatMap { y ->
                (0 until picture.width step 4).map { x -> picture.getRGB(x, y) }
            }.toSet()
            assertTrue(colors.size > 20, "the picture has only ${colors.size} colors")
        }
    }

    @Test
    fun `a stage won untouched with nothing getting away earns both, besides its clear`() {
        val achievements = AchievementStore.InMemory()
        flight(CAVE, difficulty = Difficulty.EASY, achievements = achievements) {
            winTheStage()
            assertEquals(
                setOf(Achievement.STAGE_2, Achievement.UNTOUCHABLE, Achievement.NOTHING_GETS_PAST),
                runBlocking { achievements.unlocked.first() },
            )
        }
    }

    @Test
    fun `the jungle won on Hard earns its Easy and Normal clears too`() {
        val achievements = AchievementStore.InMemory()
        flight(JUNGLE, achievements = achievements) {
            winTheStage()
            val earned = runBlocking { achievements.unlocked.first() }
            assertTrue(
                earned.containsAll(
                    listOf(
                        Achievement.STAGE_1_EASY,
                        Achievement.STAGE_1_NORMAL,
                        Achievement.STAGE_1_HARD
                    )
                ),
                "earned $earned",
            )
        }
    }

    @Test
    fun `an enemy getting away, or a hit on the bat, is remembered to the end of the stage`() {
        val achievements = AchievementStore.InMemory()
        flight(CAVE, achievements = achievements) {
            holdFire()
            sturdyBat()
            clearStrays(keep = emptySet())
            placeBat()
            // Gone out past the left edge, alive: it got past the bat.
            imp(x = -60f, y = 40f, elite = null)
            // And one into the bat.
            val bat = batRect()
            imp(x = bat.centerX - 14f, y = bat.centerY - IMP_ROW / 2f, elite = null)
            screen.update(GameLoop.MAX_FRAME_DELTA_SECONDS)
            screen.present(TICK_INITIAL)

            winTheStage()
            val earned = runBlocking { achievements.unlocked.first() }
            assertTrue(Achievement.STAGE_2 in earned, "earned $earned")
            assertFalse(Achievement.UNTOUCHABLE in earned, "earned $earned")
            assertFalse(Achievement.NOTHING_GETS_PAST in earned, "earned $earned")
        }
    }

    /**
     * Frozen partway through a loop, an enemy can be headed back into the frame as the scenery
     * carries it out: gone past the bat like any other, though the lifetime cull never sees it go.
     */
    @Test
    fun `an enemy that drifts away frozen got away too`() {
        val achievements = AchievementStore.InMemory()
        flight(CAVE, achievements = achievements) {
            holdFire()
            clearStrays(keep = emptySet())
            val imp = imp(x = -27f, y = 40f, elite = null)
            probe.world.getComponent(imp, VelocityComponent::class)!!.velocity = Vector2(3f, 0f)
            FrostSystem.freeze(probe.world, imp, FROST_SECONDS)
            repeat(5) { screen.update(TICK_INITIAL) }
            assertNull(probe.world.getComponent(imp, FrostComponent::class), "still in the stage")

            winTheStage()
            val earned = runBlocking { achievements.unlocked.first() }
            assertTrue(Achievement.UNTOUCHABLE in earned, "earned $earned")
            assertFalse(Achievement.NOTHING_GETS_PAST in earned, "earned $earned")
        }
    }

    /**
     * Brings the stage's boss on and down with one shot, as the first test here does, and draws the
     * frame it went down on.
     */
    private fun Flight.winTheStage() {
        val world = probe.world
        clearStrays(keep = emptySet())
        screen.enmGen.update(screen.enmGen.progression.bossTimeSeconds)
        val bossId = assertNotNull(screen.enmGen.bossId, "the boss should have arrived")
        world.getComponent(bossId, HealthComponent::class)!!.hitPoints = 1
        val boss = world.getComponent(bossId, TransformComponent::class)!!.rect
        val shot = assets.graphics.shot
        EntityFactory(world).createShot(
            x = boss.centerX - SHOT_FRAME_WIDTH / 2f,
            y = boss.centerY - shot.height / 2f,
            width = SHOT_FRAME_WIDTH.toFloat(),
            height = shot.height.toFloat(),
            pixmap = shot,
            isPlayer = true,
        )
        screen.update(GameLoop.MAX_FRAME_DELTA_SECONDS)
        screen.present(TICK_INITIAL)
        assertTrue(probe.stageComplete, "the boss should be down")
    }

    // endregion

    /** Puts the bat at the same place every time, its middle on [BAT_MIDDLE_X] and [ROCK_ROW]. */
    private fun Flight.placeBat() {
        probe.world.getComponent(probe.batId, TransformComponent::class)!!.rect =
            Rect.fromLTWH(BAT_MIDDLE_X - 22.5f, ROCK_ROW - BAT_ROW / 2f, 45f, BAT_ROW.toFloat())
    }

    private fun brightness(argb: Int): Int =
        ((argb shr 16) and 0xFF) + ((argb shr 8) and 0xFF) + (argb and 0xFF)

    /** One of the cave's scouts at ([x], [y]), as an [elite] or an ordinary one for null. */
    private fun Flight.imp(
        x: Float,
        y: Float,
        elite: ElitePalette?,
        hitPoints: Int = 100,
        gun: EnemyGun? = null,
    ): EntityId = EntityFactory(probe.world).createEnemy(
        x = x,
        y = y,
        width = 28f,
        height = IMP_ROW.toFloat(),
        pixmap = assets.stage(CAVE).enemySheet,
        species = EnemySpecies.SCOUT,
        hitPoints = hitPoints,
        gun = gun,
        elite = elite,
    )

    /** Every hit on screen: what shots have left where they struck. */
    private fun Flight.hits(): List<EntityId> = probe.world.query(SpriteComponent::class).filter {
        probe.world.getComponent(it, SpriteComponent::class)!!.pixmap == assets.graphics.impact
    }

    private fun Flight.enemyShots(): List<EntityId> =
        probe.world.query(CollisionComponent::class).filter {
            probe.world.getComponent(
                it,
                CollisionComponent::class
            )?.group == CollisionGroup.ENEMY_PROJECTILE
        }

    /**
     * A run of one stage: the screen, what the probe reads of it, the assets it was built from, and
     * the host that draws its frames.
     */
    private open class Flight(
        val screen: GameScreen,
        val probe: RunProbe,
        val assets: GameAssets,
        val game: DesktopGame
    )

    /**
     * A run of [stage] on [difficulty] on the desktop's own host, disposed of when [test] is done
     * with it: silent, or with its effects played through [sounds] for a test that listens to it.
     * [onExit] is the way back to the menu, and [stageUnlocks] where its clear is recorded. A
     * finger flies the bat by [steering], a stick at [sensitivity], and [pauseButton] puts iOS's
     * pause button on the run.
     */
    private fun flight(
        stage: Int,
        sounds: Map<SoundEffect, Sound>? = null,
        onExit: () -> Unit = {},
        difficulty: Difficulty = Difficulty.HARD,
        stageUnlocks: StageUnlockStore = StageUnlockStore.InMemory(),
        achievements: AchievementStore = AchievementStore.InMemory(),
        steering: TouchSteering = TouchSteering.DRAG,
        sensitivity: StickSensitivity = StickSensitivity.DEFAULT,
        pauseButton: Boolean = false,
        test: Flight.() -> Unit,
    ) {
        // A run with the pause button is an iPhone's, touched, as its host starts it.
        val method = if (pauseButton) InputMethod.TOUCH else InputMethod.KEYBOARD_MOUSE
        val game = DesktopGame(FRAME_BUFFER_WIDTH, FRAME_BUFFER_HEIGHT, ControlHandler(method))
        val assets = GameAssets.load(game.graphics, game.audio)
        if (sounds != null) assets.audio.effects = sounds
        val screen = GameScreen(
            game,
            CyanBatEnvironment(
                assets = assets,
                text = runBlocking { GameText.load() },
                haptics = Haptics.None,
                highscores = RecordingHighscores(),
                stageUnlocks = stageUnlocks,
                achievements = achievements,
                onExitToMenu = onExit,
                audioSettings = if (sounds != null) SoundsOnly else Silent,
                steeringSettings = object : SteeringSettings {
                    override val touchSteering = steering
                    override val stickSensitivity = sensitivity
                },
                pauseButton = pauseButton,
            ),
            stage,
            difficulty,
        )
        try {
            Flight(screen, RunProbe(screen), assets, game).test()
        } finally {
            screen.dispose()
            game.audio.dispose()
        }
    }

    /** A cave run at its boss: a [Flight], the Caco Imp, and its brain. */
    private class ImpFight(flight: Flight, val boss: EntityId, val brain: CacoImpBrain) :
        Flight(flight.screen, flight.probe, flight.assets, flight.game) {
        fun imp(): TransformComponent = probe.world.getComponent(boss, TransformComponent::class)!!

        fun wound(fraction: Float) {
            val health = probe.world.getComponent(boss, HealthComponent::class)!!
            health.hitPoints = (health.maxHitPoints * fraction).toInt()
        }

        fun flyUntil(limitSeconds: Float = 20f, done: () -> Boolean) {
            var left = (limitSeconds / TICK_INITIAL).toInt()
            while (!done()) {
                assertTrue(left-- > 0, "it never came round")
                screen.update(TICK_INITIAL)
            }
        }
    }

    /** A cave run straight at its boss, on its station, with the bat's gun held. */
    private fun impFight(test: ImpFight.() -> Unit) = flight(CAVE) {
        probe.world.getComponent(probe.batId, WeaponComponent::class)!!.interval = Float.MAX_VALUE
        screen.enmGen.update(StageProgression.forStage(CAVE).bossTimeSeconds)
        val boss = assertNotNull(screen.enmGen.bossId, "the imp should have arrived")
        probe.world.getComponent(boss, TransformComponent::class)!!.rect = STATION
        ImpFight(this, boss, screen.enmGen.bossBrain as CacoImpBrain).test()
    }

    /** A run at a boss with a body - the Sand Wyrm, the Naga: a [Flight], and the boss's head. */
    private class BodyFight(flight: Flight, val head: EntityId) :
        Flight(flight.screen, flight.probe, flight.assets, flight.game) {
        /** Every part of the body but the head. */
        fun plates(): List<EntityId> =
            probe.world.query(BossPartComponent::class).filter { it != head }
    }

    /** A desert run straight at its boss, with the escort cleared away. */
    private fun wyrmFight(test: BodyFight.() -> Unit) = bodyFight(DESERT, test)

    /** A lagoon run straight at its boss, with the escort cleared away. */
    private fun nagaFight(test: BodyFight.() -> Unit) = bodyFight(LAGOON, test)

    private fun bodyFight(stage: Int, test: BodyFight.() -> Unit) = flight(stage) {
        screen.enmGen.update(StageProgression.forStage(stage).bossTimeSeconds)
        val head = assertNotNull(screen.enmGen.bossId, "the boss should have arrived")
        val world = probe.world
        for (id in world.query(CollisionComponent::class)) {
            val group = world.getComponent(id, CollisionComponent::class)?.group
            if (group == CollisionGroup.ENEMY && !world.hasComponent(
                    id,
                    BossPartComponent::class
                )
            ) world.removeEntity(id)
        }
        BodyFight(this, head).test()
    }

    private companion object {
        const val JUNGLE = 1
        const val CAVE = 2
        const val DESERT = 3
        const val LAGOON = 4

        /**
         * Where a test bunches a boss's body up, as it bunches as it breaches or rears: high in the
         * frame and right of its middle, clear of the bat and of the head under the sand or the water.
         */
        val BUNCH = Rect.fromLTWH(400f, 40f, 48f, 48f)

        /** Where the Caco Imp holds station: at 62% of the frame across, centered up and down. */
        val STATION = Rect.fromLTWH(396.8f, 136.5f, 96f, 87f)

        /**
         * A row of the flat band of rock across the middle of the cave, clear of the stage's name, and
         * where the light tests put the middle of the bat on it.
         */
        const val ROCK_ROW = 140
        const val BAT_MIDDLE_X = 222

        /**
         * One row of each sheet, spelled out rather than read off the code, for the reason
         * `SpriteSheetTest` gives: a test that derived them the way the game does would agree with it
         * about a sheet that had changed underneath both.
         */
        const val BAT_ROW = 40
        const val IMP_ROW = 29
        const val WYRM_FRAME = 48

        /** A frame of a 60 Hz display, which is what the game loop hands a screen at a time. */
        const val FRAME_SECONDS = 1f / 60
    }
}

/** Keeps the highest value banked for each stage, the way every real store does. */
private class RecordingHighscores : HighscoreStore {
    val saved = mutableMapOf<Int, Int>()

    /**
     * Never emits, so the screen's read of the stored record never comes back - as a slow disk's
     * might not before a run is over. The screen makes that read on the Swing thread, and an
     * answer would race this test's thread for the screen's highscore.
     */
    override val byStage: Flow<Map<Int, Int>> = flow { awaitCancellation() }

    override fun saveAsync(stageId: Int, value: Int) {
        saved[stageId] = maxOf(saved[stageId] ?: 0, value)
    }
}

private object Silent : AudioSettings {
    override val musicEnabled = false
    override val soundsEnabled = false
}

/** No music, which no test listens to and every run would otherwise start a thread to play. */
private object SoundsOnly : AudioSettings {
    override val musicEnabled = false
    override val soundsEnabled = true
}
