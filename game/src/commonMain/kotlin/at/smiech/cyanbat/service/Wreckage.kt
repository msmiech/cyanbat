package at.smiech.cyanbat.service

import at.smiech.cyanbat.resource.Ground
import at.smiech.cyanbat.util.BURST_DRIFT
import at.smiech.cyanbat.util.EMBER_HOT_COLOR
import at.smiech.cyanbat.util.EMBER_WARM_COLOR
import at.smiech.cyanbat.util.FROST_LIGHT_COLOR
import at.smiech.cyanbat.util.SMOKE_COLOR
import at.smiech.cyanbat.util.SMOKE_THIN_COLOR
import at.smiech.cyanbat.util.SMOLDER_SECONDS
import at.smiech.cyanbat.util.TICK_INITIAL
import at.smiech.cyanbat.util.WRECK_BLAST_RADIUS
import at.smiech.cyanbat.util.WRECK_BLAST_SPEED
import at.smiech.engine.EngineColors
import at.smiech.engine.Fragment
import at.smiech.engine.Pixmap
import at.smiech.engine.cutUp
import at.smiech.engine.ecs.CollisionComponent
import at.smiech.engine.ecs.CollisionGroup
import at.smiech.engine.ecs.CrossfadeComponent
import at.smiech.engine.ecs.DebrisMatter
import at.smiech.engine.ecs.DebrisSystem
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.Landing
import at.smiech.engine.ecs.ScarSystem
import at.smiech.engine.ecs.SpriteComponent
import at.smiech.engine.ecs.TransformComponent
import at.smiech.engine.ecs.VelocityComponent
import at.smiech.engine.ecs.World
import at.smiech.engine.ecs.WoundComponent
import at.smiech.engine.math.RADIANS_PER_DEGREE
import at.smiech.engine.math.Rect
import at.smiech.engine.math.TWO_PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * What the run's blows knock loose: chips off whatever a shot strikes, rock coming apart into
 * rubble that falls and lies where it fell, creatures bursting into the parts they are made of,
 * blood, the wounded trailing smoke. It decides what is thrown and how hard; [DebrisSystem] flies
 * it.
 *
 * All of it is for the eye. It reads the run and never changes it: nothing here hurts, blocks or is
 * scored, so a stage plays the same with every piece of it left out.
 *
 * Pieces are cut from the art of the thing itself, a creature's along the joints its [Anatomy]
 * names and a rock's wherever it cracks, and chips are of the color it is where it was struck.
 *
 * @param bleeds whether the player wants to see blood, asked at every blow. Without it creatures
 *   come apart all the same, dry.
 * @param ground what the pieces fall on, asked again every tick, since the endless stage's changes.
 */
class Wreckage(
    private val world: World,
    private val debris: DebrisSystem,
    private val scars: ScarSystem,
    private val random: Random = Random.Default,
    private val bleeds: () -> Boolean = { true },
    private val ground: () -> Ground,
) {
    private val transforms = world.mapper(TransformComponent::class)
    private val sprites = world.mapper(SpriteComponent::class)
    private val collisions = world.mapper(CollisionComponent::class)
    private val wounds = world.mapper(WoundComponent::class)

    /** Until the wounded next give off smoke; see [update]. */
    private var smolder = SMOLDER_SECONDS

    /** Every frame of a creature that has come apart, in its pieces, so each is only cut once. */
    private val dissected = HashMap<Cut, List<Fragment?>>()

    init {
        debris.onLanded = Landing(::land)
        takeGround()
    }

    private fun takeGround() {
        val now = ground()
        debris.groundTop = now.top
        debris.groundBottom = now.bottom
    }

    /** One tick: the wounded smoldering and dripping, the badly wounded more. */
    fun update(deltaTime: Float) {
        takeGround()
        smolder -= deltaTime
        if (smolder > 0f) return
        smolder += SMOLDER_SECONDS
        world.forEach(wounds, sprites) { id ->
            val row = wounds.require(id).row
            if (row == 0 || row == 1 && random.nextFloat() > LIGHTLY_WOUNDED_SMOKES) return@forEach
            val group = collisions[id]?.group
            if (group != CollisionGroup.ENEMY && group != CollisionGroup.PLAYER) return@forEach
            val rect = transforms[id]?.rect ?: return@forEach
            val x = rect.left + rect.width * (0.3f + 0.4f * random.nextFloat())
            val y = rect.top + rect.height * (0.25f + 0.35f * random.nextFloat())
            debris.throwBit(
                SMOKE, x, y, DRIFT + around(10f), -18f - 14f * random.nextFloat(),
                2f + random.nextFloat() * 2f, SMOKE_COLOR, SMOKE_THIN_COLOR
            )
            bloodOf(id)?.let {
                debris.throwBit(
                    BLOOD, x, rect.top + rect.height * 0.6f, DRIFT + around(15f), 20f,
                    if (row >= 2) 2f else 1f, it.color
                )
            }
            // Past the last mark it is burning, and sheds sparks as well.
            if (row >= 2) {
                debris.throwBit(
                    EMBER, x, y, DRIFT + around(40f), -30f * random.nextFloat(), 1f,
                    EMBER_HOT_COLOR, EMBER_WARM_COLOR
                )
            }
        }
    }

    /**
     * [blow] lands on [id]: it burns a mark where it struck and knocks chips of the thing loose,
     * with sparks of the weapon's own [color]. A few come back the way it came; the rest go on with
     * it, as fast as its force drives them, and the harder it lands the more there are.
     * [heavy] is a critical, which digs deeper and knocks off more.
     *
     * What bleeds, bleeds: some of it back at the shooter, more of it out the far side. What is
     * [frozen] chips like the ice it is in.
     *
     * [marks] is off for a blow that did not get through, which only sparks, all of it thrown back.
     */
    fun strike(
        id: EntityId,
        blow: Blow,
        color: Int,
        heavy: Boolean,
        marks: Boolean = true,
        frozen: Boolean = false,
    ) {
        val hot = EngineColors.lerp(color, EngineColors.WHITE, 0.6f)
        val alongX = blow.alongX
        val alongY = blow.alongY
        val solid = scars.strike(
            world, id, blow.x, blow.y, alongX, alongY, if (heavy) 3 else 2, hot, marks
        )
        val x = scars.struckX
        val y = scars.struckY
        // What a blow heavier than a plain shot's knocks off on top.
        val more = (blow.force - 1f).coerceAtLeast(0f)
        if (marks && solid) {
            repeat((if (heavy) 7 else 4) + (2f * more).toInt()) { chip ->
                val push = if (chip % 3 == 0) -(50f + 90f * random.nextFloat())
                else THROUGH * blow.force * (0.5f + random.nextFloat())
                debris.throwBit(
                    CHIP, x, y,
                    DRIFT + alongX * push + around(45f), alongY * push - 45f + around(45f),
                    if (random.nextInt(3) == 0) 3f else 2f,
                    if (frozen && chip % 2 == 0) FROST_LIGHT_COLOR else scars.struckColor
                )
            }
            // The ice cracks off it all round, which is what brittle looks like.
            if (frozen) repeat(6) {
                debris.throwBit(
                    CHIP, x, y,
                    DRIFT + alongX * 60f + around(110f), alongY * 60f - 40f + around(90f),
                    2f + 2f * random.nextFloat(), FROST_LIGHT_COLOR
                )
            }
        }
        if (marks) bloodOf(id)?.let { spurt(it, x, y, alongX, alongY, heavy, blow.force) }
        repeat((if (heavy) 8 else 4) + (2f * more).toInt()) { spark ->
            val push = (90f + 130f * random.nextFloat()) * sqrt(blow.force.coerceAtLeast(1f))
            val way = if (marks && spark % 2 == 0) 1f else -1f
            debris.throwBit(
                SPARK, x, y,
                DRIFT + alongX * way * push + around(80f), alongY * way * push + around(80f),
                if (more > 1f && spark % 3 == 0) 2f else 1f, hot, color
            )
        }
    }

    /**
     * A wound opened at ([x], [y]) by a blow going ([alongX], [alongY]), a length of one, at
     * [force].
     */
    private fun spurt(
        blood: Blood,
        x: Float,
        y: Float,
        alongX: Float,
        alongY: Float,
        heavy: Boolean,
        force: Float = 1f,
    ) {
        val out = 130f * (0.6f + 0.4f * force)
        repeat(if (heavy) 9 else 4) { drop ->
            // Every third comes back out the way the shot went in.
            val push = (if (drop % 3 == 0) -60f else out) * (0.4f + 0.9f * random.nextFloat())
            debris.throwBit(
                BLOOD, x, y, DRIFT + alongX * push + around(35f), alongY * push - 30f + around(40f),
                dropSize(), if (random.nextInt(4) == 0) blood.shade else blood.color
            )
        }
        debris.throwBit(MIST, x, y, DRIFT + alongX * 30f, alongY * 30f, 3f, blood.color)
    }

    /**
     * The sparks a heavy shot leaves in the air behind it, more and brighter the heavier it is.
     * They hang where it has been rather than follow it.
     */
    fun shed(shot: Rect, alongX: Float, alongY: Float, weight: Float, color: Int) {
        if (random.nextFloat() > (weight - 1f) * SHEDS) return
        val back = shot.width * (0.2f + 0.3f * random.nextFloat())
        debris.throwBit(
            MOTE,
            shot.centerX - alongX * back + around(2f),
            shot.centerY - alongY * back + around(shot.height * 0.25f),
            DRIFT + alongX * 60f + around(14f), alongY * 60f + around(26f),
            if (random.nextInt(4) == 0) 2f else 1f,
            EngineColors.lerp(color, EngineColors.WHITE, 0.6f), color
        )
    }

    /**
     * Frost shaken out of the air along a beam from ([fromX], [fromY]) to ([toX], [toY]): flakes
     * that sink off it as it goes.
     */
    fun snow(fromX: Float, fromY: Float, toX: Float, toY: Float) {
        val length = hypot(toX - fromX, toY - fromY)
        repeat((length / FLAKES_APART).toInt()) { flake ->
            val along = (flake + random.nextFloat()) * FLAKES_APART / length
            debris.throwBit(
                FLAKE, fromX + (toX - fromX) * along, fromY + (toY - fromY) * along,
                DRIFT + around(28f), around(30f), if (random.nextInt(3) == 0) 2f else 1f,
                EngineColors.WHITE, FROST_LIGHT_COLOR
            )
        }
    }

    /** The ice breaking off [id] as it comes free. */
    fun thaw(id: EntityId) {
        val rect = world.getComponent(id, TransformComponent::class)?.rect ?: return
        repeat(8) {
            debris.throwBit(
                CHIP, within(rect.left, rect.width), rect.top + rect.height * (0.4f + 0.6f *
                        random.nextFloat()),
                DRIFT + around(45f), -20f + around(30f), 1f + 2f * random.nextFloat(),
                FROST_LIGHT_COLOR
            )
        }
    }

    /** What [id] bleeds; null if there is none in it, or the player would rather not see any. */
    private fun bloodOf(id: EntityId): Blood? =
        if (bleeds()) world.getComponent(id, AnatomyComponent::class)?.anatomy?.blood else null

    /** Mostly small, with a fat one now and then. */
    private fun dropSize(): Float = when (random.nextInt(6)) {
        0 -> 3f
        1, 2, 3 -> 2f
        else -> 1f
    }

    /**
     * [id] crossing into its next wound: bigger bits of it than a blow's chips, from all over it.
     */
    fun tear(id: EntityId) {
        val rect = world.getComponent(id, TransformComponent::class)?.rect ?: return
        val blood = bloodOf(id)
        repeat((5 * sizeOf(rect)).toInt()) {
            val x = within(rect.left, rect.width)
            val y = within(rect.top, rect.height)
            // For the art's color there, whatever it is the bit comes off.
            if (!scars.strike(world, id, x, y, 0f, 0f, 1, 0, marks = false)) return
            debris.throwBit(
                FLESH, scars.struckX, scars.struckY, DRIFT + around(70f), -60f + around(50f),
                3f + 2f * random.nextFloat(), scars.struckColor
            )
            if (blood != null) {
                spurt(blood, scars.struckX, scars.struckY, around(0.6f), -0.8f, heavy = false)
            }
        }
    }

    /**
     * [id] coming apart in a burst: a creature into its parts, blood, sparks and smoke, a rock into
     * blocks and rubble that fall and dust that hangs. The [blow] that broke it carries the pieces
     * on with it, by its force against the weight of the thing: a plain shot leaves a burst that
     * leans the way it flew, and a heavy one blows everything out of the far side.
     *
     * The bigger the thing, the heavier: more of it, thrown wider, and what lies about it is thrown
     * up again by the blast.
     *
     * @param frozen whether it was frozen, and goes to splinters of ice with the rest.
     * @param share how much of its wreckage it throws, for one of many going up at once.
     */
    fun shatter(
        id: EntityId,
        blow: Blow,
        frozen: Boolean = false,
        share: Float = 1f,
    ) {
        val rect = world.getComponent(id, TransformComponent::class)?.rect ?: return
        val drawn = world.getComponent(id, SpriteComponent::class) ?: return
        // Scenery relit by the hour breaks up in the light it is mostly showing.
        val relit = world.getComponent(id, CrossfadeComponent::class)?.takeIf { it.alpha >= 0.5f }
        val sprite = if (relit != null) drawn.copy(srcY = relit.srcY) else drawn
        val carry = CARRY * blow.force / sqrt(sizeOf(rect))
        val alongX = blow.alongX * carry
        val alongY = blow.alongY * carry
        if (world.getComponent(id, CollisionComponent::class)?.group == CollisionGroup.OBSTACLE) {
            crumble(rect, sprite, blow, alongX, alongY)
        } else {
            burst(id, rect, sprite, alongX, alongY, share)
            if (frozen) splinter(rect, alongX, alongY)
        }
    }

    private fun splinter(rect: Rect, alongX: Float, alongY: Float) {
        repeat(16) {
            debris.throwBit(
                CHIP, within(rect.left, rect.width), within(rect.top, rect.height),
                DRIFT + alongX + around(130f), alongY - 40f + around(110f),
                1f + 3f * random.nextFloat(), FROST_LIGHT_COLOR
            )
        }
    }

    private fun burst(
        id: EntityId,
        rect: Rect,
        sprite: SpriteComponent,
        alongX: Float,
        alongY: Float,
        share: Float
    ) {
        // One step of size: 1 for an ordinary creature, about 3 for a boss.
        val size = sizeOf(rect)
        // It had somewhere to be, and some of that goes on without it.
        val going = world.getComponent(id, VelocityComponent::class)?.velocity
        val onX = DRIFT + (going?.x ?: 0f) / TICK_INITIAL * MOMENTUM
        val onY = (going?.y ?: 0f) / TICK_INITIAL * MOMENTUM
        world.getComponent(id, AnatomyComponent::class)?.let { body ->
            dismember(body, rect, sprite, onX, onY, alongX, alongY, speed = 85f + 35f * size)
        }
        bloodOf(id)?.let { gush(it, rect, onX, onY, alongX, alongY, size, share) }
        fire(
            rect.centerX,
            rect.centerY,
            size * share,
            sparks = (10 * size * share).toInt(),
            alongX,
            alongY
        )
    }

    /**
     * Takes a creature apart into the parts of its [body], each starting where it was, turned as
     * the creature was, and flying as what it is: a shell skips off along the ground, a wing comes
     * down after everything else. Those furthest out are thrown the fastest, away from the middle,
     * and all of them on along ([alongX], [alongY]) with the blow, the lightest ahead.
     */
    private fun dismember(
        body: AnatomyComponent,
        rect: Rect,
        sprite: SpriteComponent,
        onX: Float,
        onY: Float,
        alongX: Float,
        alongY: Float,
        speed: Float,
    ) {
        val blood = body.anatomy.blood
        val wet = blood != null && bleeds()
        val cut = Cut(sprite.pixmap, sprite.srcX, sprite.srcY, wet)
        val pieces = dissected.getOrPut(cut) {
            when {
                // Fire and smoke have no edges to show.
                blood == null -> cutFrom(sprite, body.lines(sprite))
                wet -> cutFrom(sprite, body.lines(sprite), blood.shade, blood.color)
                else -> cutFrom(sprite, body.lines(sprite), DRY_CUT_COLOR, DRY_CUT_COLOR)
            }
        }
        val radians = sprite.rotationDegrees * RADIANS_PER_DEGREE
        val cos = cos(radians)
        val sin = sin(radians)
        pieces.forEachIndexed { i, piece ->
            if (piece == null) return@forEachIndexed
            val x = piece.left + piece.width / 2f - sprite.srcWidth / 2f
            val y = piece.top + piece.height / 2f - sprite.srcHeight / 2f
            val offX = (x * cos - y * sin) * sprite.scale
            val offY = (x * sin + y * cos) * sprite.scale
            val tissue = body.anatomy.sections[i].tissue
            // Smaller parts fly further, at up to twice the speed of the trunk they came off.
            val light = 1.5f - minOf(1f, 3f * piece.solid / (sprite.srcWidth * sprite.srcHeight))
            val fling = speed * light * (0.7f + 0.5f * random.nextFloat())
            val carried = (0.4f + 0.7f * light) * (0.8f + 0.4f * random.nextFloat())
            debris.throwFragment(
                matterOf(tissue),
                piece,
                rect.centerX + offX,
                rect.centerY + offY,
                onX + alongX * carried + offX / rect.width * 2f * fling + around(20f),
                onY + alongY * carried + offY / rect.height * 2f * fling - speed * LIFT * light,
                sprite.scale,
                sprite.rotationDegrees,
                around(spinOf(tissue)),
                drip = BLOOD.takeIf { wet && tissue != Tissue.SHELL },
                dripColor = blood?.color ?: 0,
            )
        }
    }

    /** [sprite]'s frame, cut into a piece for each of [lines]; nothing off art with no pixels. */
    private fun cutFrom(
        sprite: SpriteComponent,
        lines: List<IntArray>,
        rim: Int = 0,
        rimLight: Int = 0,
    ): List<Fragment?> {
        val width = sprite.srcWidth
        val height = sprite.srcHeight
        val pixels = IntArray(width * height)
        if (!sprite.pixmap.readPixels(pixels, sprite.srcX, sprite.srcY, width, height)) {
            return emptyList()
        }
        return cutUp(pixels, width, height, lines, rim, rimLight)
    }

    /** What was in a creature, all of it at once: a spray, a cloud, and gobbets of the inside. */
    private fun gush(
        blood: Blood,
        rect: Rect,
        onX: Float,
        onY: Float,
        alongX: Float,
        alongY: Float,
        size: Float,
        share: Float
    ) {
        repeat((18 * size * share).toInt()) {
            val angle = random.nextFloat() * TWO_PI
            val push = (30f + 150f * random.nextFloat()) * sqrt(size)
            // Strung out along the blow, some of it hardly moved and some flung well ahead.
            val carried = 0.3f + 1.3f * random.nextFloat()
            debris.throwBit(
                BLOOD,
                rect.centerX + around(rect.width / 5f),
                rect.centerY + around(rect.height / 5f),
                onX + alongX * carried + cos(angle) * push,
                onY + alongY * carried + sin(angle) * push - 50f,
                dropSize(), if (random.nextInt(3) == 0) blood.shade else blood.color
            )
        }
        repeat((4 * size * share).toInt()) {
            debris.throwBit(
                GOBBET, rect.centerX, rect.centerY,
                onX + alongX + around(100f), onY + alongY - 70f + around(70f),
                3f + random.nextFloat() * size, blood.shade
            )
        }
        repeat((3 * size * share).toInt()) {
            debris.throwBit(
                MIST,
                rect.centerX + around(rect.width / 4f),
                rect.centerY + around(rect.height / 4f),
                onX + alongX + around(40f), onY + alongY + around(40f), 5f + 3f * size, blood.color
            )
        }
    }

    private fun crumble(
        rect: Rect,
        sprite: SpriteComponent,
        blow: Blow,
        alongX: Float,
        alongY: Float
    ) {
        val size = sizeOf(rect)
        val reach = hypot(rect.width, rect.height) / 2f
        // What falls from above is mostly carried down by its own weight.
        val blocks = (11 * size).toInt().coerceAtMost(MOST_BLOCKS)
        for (piece in cutFrom(sprite, cracks(sprite, blocks))) {
            if (piece == null) continue
            val offX = (piece.left + piece.width / 2f) / sprite.srcWidth - 0.5f
            val offY = (piece.top + piece.height / 2f) / sprite.srcHeight - 0.5f
            val fling = 60f * (0.7f + 0.6f * random.nextFloat())
            val x = rect.centerX + offX * rect.width
            val y = rect.centerY + offY * rect.height
            // It is punched out where it was struck; the rest of it mostly just comes down.
            val near = (1.8f - 1.5f * hypot(x - blow.x, y - blow.y) / reach).coerceIn(0.3f, 1.8f)
            debris.throwFragment(
                STONE, piece,
                x, y,
                DRIFT + alongX * near + offX * 2f * fling,
                alongY * near + offY * 2f * fling - 60f * LIFT,
                sprite.scale, 0f, around(120f)
            )
        }
        val color = colorOf(sprite)
        repeat((9 * size).toInt()) {
            debris.throwBit(
                STONE, within(rect.left, rect.width), within(rect.top, rect.height),
                DRIFT + alongX + around(110f), alongY - 70f + around(90f),
                3f + 5f * random.nextFloat(), color
            )
        }
        repeat((5 * size).toInt()) {
            debris.throwBit(
                DUST, within(rect.left, rect.width), within(rect.top, rect.height),
                DRIFT + alongX * 0.4f + around(35f), alongY * 0.4f + around(16f),
                5f + 5f * random.nextFloat(), color
            )
        }
        debris.blast(rect.centerX, rect.centerY, WRECK_BLAST_RADIUS, WRECK_BLAST_SPEED)
    }

    /**
     * Where a rock comes apart: about [blocks] points strewn over it, one in each square of a grid
     * but nowhere in particular in it, so it cracks into blocks no two of a shape. A point that
     * misses the rock starts no block.
     */
    private fun cracks(sprite: SpriteComponent, blocks: Int): List<IntArray> {
        val side = sqrt(sprite.srcWidth * sprite.srcHeight / blocks.coerceAtLeast(1).toFloat())
        val columns = (sprite.srcWidth / side).roundToInt().coerceAtLeast(1)
        val rows = (sprite.srcHeight / side).roundToInt().coerceAtLeast(1)
        return List(columns * rows) {
            intArrayOf(
                ((it % columns + random.nextFloat()) * sprite.srcWidth / columns).toInt(),
                ((it / columns + random.nextFloat()) * sprite.srcHeight / rows).toInt(),
            )
        }
    }

    /**
     * A blast at ([x], [y]), [size] times an ordinary creature's: sparks, coals that bounce, smoke
     * rising off it, and everything loose round about thrown clear. All of it goes on at ([alongX],
     * [alongY]) frame pixels a second with whatever set it off.
     */
    fun fire(
        x: Float,
        y: Float,
        size: Float,
        sparks: Int = (10 * size).toInt(),
        alongX: Float = 0f,
        alongY: Float = 0f,
    ) {
        debris.blast(x, y, WRECK_BLAST_RADIUS * size, WRECK_BLAST_SPEED * sqrt(size))
        repeat(sparks) {
            val angle = random.nextFloat() * TWO_PI
            val push = (60f + 190f * random.nextFloat()) * sqrt(size)
            debris.throwBit(
                SPARK, x, y,
                DRIFT + alongX * 1.5f + cos(angle) * push, alongY * 1.5f + sin(angle) * push,
                if (random.nextInt(4) == 0) 2f else 1f, EMBER_HOT_COLOR, EMBER_WARM_COLOR
            )
        }
        repeat((4 * size).toInt()) {
            debris.throwBit(
                COAL, x, y,
                DRIFT + alongX + around(120f * sqrt(size)),
                alongY - 60f - 90f * random.nextFloat(),
                2f, EMBER_HOT_COLOR, EMBER_WARM_COLOR
            )
        }
        repeat((3 * size).toInt()) {
            debris.throwBit(
                SMOKE, x + around(10f * size), y + around(8f * size),
                DRIFT + alongX * 0.4f + around(18f),
                alongY * 0.4f - 14f - 22f * random.nextFloat(), 4f + 4f * random.nextFloat() * size,
                SMOKE_COLOR, SMOKE_THIN_COLOR
            )
        }
    }

    /**
     * The bat struck: tufts of its own fur and a few of its sparks, off the side it was hit from.
     */
    fun ruffle(id: EntityId, x: Float, y: Float, heavy: Boolean) {
        scars.strike(world, id, x, y, 0f, 0f, 1, 0, marks = false)
        repeat(if (heavy) 12 else 7) {
            debris.throwBit(
                CHIP, scars.struckX, scars.struckY, DRIFT + around(110f), -50f + around(80f),
                2f, scars.struckColor
            )
        }
    }

    /**
     * Something coming down on the ground; true if it was swallowed. See [DebrisSystem.onLanded].
     */
    private fun land(
        matter: DebrisMatter,
        x: Float,
        y: Float,
        speed: Float,
        size: Float,
        color: Int
    ): Boolean {
        val now = ground()
        if (matter.liquid) {
            // A drop in the water is a cloud in it; anywhere else, a stain.
            if (now.water && size >= 2f) {
                debris.throwBit(CLOUD, x, y + 2f, DRIFT, 4f, size, color)
            }
            return now.water
        }
        if (now.water) {
            repeat(if (size >= 4f) 5 else 2) {
                debris.throwBit(
                    DROP, x, y - 1f, DRIFT + around(38f),
                    -speed * (0.2f + 0.3f * random.nextFloat()), 1f, now.dust
                )
            }
            return true
        }
        if (size >= DUSTY_SIZE && speed >= DUSTY_SPEED) {
            debris.throwBit(
                DUST, x, y - 1f, DRIFT + around(20f), -8f, size * 0.7f, now.dust
            )
        }
        return false
    }

    /** The color a rock breaks into: the art's, from its middle. */
    private fun colorOf(sprite: SpriteComponent): Int {
        val pixel = IntArray(1)
        // Down the middle of it from halfway, where even a spire is solid.
        for (step in 0 until 6) {
            val row = sprite.srcY + sprite.srcHeight / 2 + step * sprite.srcHeight / 14
            val column = sprite.srcX + sprite.srcWidth / 2 + step
            if (!sprite.pixmap.readPixels(pixel, column, row, 1, 1)) break
            if (pixel[0] ushr 24 >= 0x80 && luma(pixel[0]) > DARKEST) return pixel[0]
        }
        return ground().dust
    }

    private fun luma(color: Int): Int =
        ((color shr 16) and 0xFF) + ((color shr 8) and 0xFF) + (color and 0xFF)

    private fun sizeOf(rect: Rect): Float =
        (sqrt(rect.width * rect.height) / CREATURE_SIDE).coerceIn(0.6f, 3f)

    private fun matterOf(tissue: Tissue): DebrisMatter = when (tissue) {
        Tissue.FLESH -> FLESH
        Tissue.SHELL -> SHELL
        Tissue.WING -> WING
        Tissue.LIMB -> LIMB
        Tissue.EYE -> EYE
        Tissue.FLAME -> FLAME
        Tissue.VAPOR -> VAPOR
    }

    /** The fastest a part is set turning, in degrees a second. */
    private fun spinOf(tissue: Tissue): Float = when (tissue) {
        Tissue.FLESH -> 260f
        Tissue.SHELL -> 420f
        Tissue.WING -> 150f
        Tissue.LIMB, Tissue.EYE -> 720f
        Tissue.FLAME, Tissue.VAPOR -> 90f
    }

    private fun around(spread: Float): Float = (random.nextFloat() - 0.5f) * 2f * spread
    private fun within(from: Float, length: Float): Float = from + length * random.nextFloat()

    /** A frame of a creature's art, and whether its edges are bloody. */
    private data class Cut(val pixmap: Pixmap, val x: Int, val y: Int, val wet: Boolean)

    companion object {
        /** How fast the scenery drifts, in frame pixels a second, and everything loose with it. */
        const val DRIFT = BURST_DRIFT / TICK_INITIAL

        /**
         * How fast a plain shot carries on the pieces of an ordinary creature it breaks, and drives
         * the chips it knocks off one through it, in frame pixels a second. A harder blow does so
         * in step with its force.
         */
        private const val CARRY = 60f
        private const val THROUGH = 80f

        /** How readily a heavy shot sheds a spark a tick, and how far apart a beam's flakes lie. */
        private const val SHEDS = 0.22f
        private const val FLAKES_APART = 14f

        /** The side of an ordinary creature, about, which sizes are measured by. */
        private const val CREATURE_SIDE = 31f
        private const val MOST_BLOCKS = 26

        /** How much of its own speed a creature's pieces keep. */
        private const val MOMENTUM = 0.4f

        /** How much of its speed a burst throws everything upward with as well. */
        private const val LIFT = 0.3f

        /** The edges of a dry cut: the dark everything in the art is outlined in. */
        private const val DRY_CUT_COLOR = 0xFF1A0E12.toInt()
        private const val LIGHTLY_WOUNDED_SMOKES = 0.35f
        private const val DUSTY_SIZE = 5f
        private const val DUSTY_SPEED = 90f
        private const val DARKEST = 120

        // What everything is made of. Stone is dead weight; chips skip; flesh drops and stays.
        private val STONE = DebrisMatter(gravity = 520f, drag = 0.3f, bounce = 0.28f, seconds = 5f)
        private val CHIP = DebrisMatter(gravity = 430f, drag = 0.8f, bounce = 0.4f, seconds = 2.2f)
        private val FLESH = DebrisMatter(gravity = 440f, drag = 0.6f, bounce = 0.2f, seconds = 2.6f)

        // And what creatures are. A wing is mostly air; a gobbet of the inside is mostly not.
        private val SHELL =
            DebrisMatter(gravity = 470f, drag = 0.5f, bounce = 0.45f, seconds = 3.2f)
        private val WING = DebrisMatter(
            gravity = 110f, drag = 1.9f, bounce = 0f, seconds = 3.6f, flutter = 45f
        )
        private val LIMB = DebrisMatter(gravity = 360f, drag = 1f, bounce = 0.35f, seconds = 2.4f)
        private val EYE = DebrisMatter(gravity = 420f, drag = 0.4f, bounce = 0.6f, seconds = 3f)
        private val GOBBET = DebrisMatter(gravity = 440f, drag = 0.5f, bounce = 0f, seconds = 2.2f)

        // Not one that glows: the creature it was part of stood in the dark and was lit like any
        // other, and its parts would jump to full brightness as it died. Its sparks do glow.
        private val FLAME = DebrisMatter(
            gravity = -60f, drag = 1.8f, bounce = DebrisMatter.FALLS_THROUGH, seconds = 0.6f
        )
        private val VAPOR = DebrisMatter(
            gravity = -30f, drag = 1.6f, bounce = DebrisMatter.FALLS_THROUGH, seconds = 0.9f
        )
        private val BLOOD = DebrisMatter(
            gravity = 470f, drag = 0.4f, bounce = 0f, seconds = 3f, liquid = true
        )
        private val MIST = DebrisMatter(
            gravity = 40f, drag = 3f, bounce = DebrisMatter.FALLS_THROUGH, seconds = 0.35f,
            grows = 8f, opacity = 0.45f
        )
        private val CLOUD = DebrisMatter(
            gravity = 0f, drag = 2f, bounce = DebrisMatter.FALLS_THROUGH, seconds = 1.1f,
            grows = 9f, opacity = 0.5f
        )

        // Fire and air.
        private val SPARK = DebrisMatter(
            gravity = 120f, drag = 3.2f, bounce = 0.5f, seconds = 0.4f, glows = true
        )

        // What a heavy shot leaves in the air, and the frost off a beam.
        private val MOTE = DebrisMatter(
            gravity = 14f, drag = 4f, bounce = DebrisMatter.FALLS_THROUGH, seconds = 0.35f,
            glows = true
        )
        private val FLAKE = DebrisMatter(
            gravity = 42f, drag = 2.2f, bounce = DebrisMatter.FALLS_THROUGH, seconds = 0.9f,
            glows = true, flutter = 12f
        )
        private val COAL = DebrisMatter(
            gravity = 360f, drag = 0.5f, bounce = 0.45f, seconds = 1.8f, glows = true
        )
        private val EMBER = DebrisMatter(
            gravity = -30f, drag = 1.5f, bounce = DebrisMatter.FALLS_THROUGH, seconds = 0.8f,
            glows = true
        )
        private val SMOKE = DebrisMatter(
            gravity = -26f, drag = 1.1f, bounce = DebrisMatter.FALLS_THROUGH, seconds = 0.9f,
            grows = 8f, opacity = 0.4f
        )
        private val DUST = DebrisMatter(
            gravity = -6f, drag = 2.4f, bounce = DebrisMatter.FALLS_THROUGH, seconds = 0.9f,
            grows = 14f, opacity = 0.4f
        )
        private val DROP = DebrisMatter(
            gravity = 420f, drag = 0.2f, bounce = DebrisMatter.FALLS_THROUGH, seconds = 0.5f
        )
    }
}
