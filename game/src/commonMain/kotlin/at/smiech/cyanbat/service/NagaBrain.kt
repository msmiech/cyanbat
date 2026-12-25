package at.smiech.cyanbat.service

import at.smiech.cyanbat.ecs.ShotPattern
import at.smiech.cyanbat.ecs.Volley
import at.smiech.cyanbat.service.NagaBrain.Companion.REARED_HEIGHT
import at.smiech.cyanbat.service.NagaBrain.Companion.RISE_EDGE_MARGIN
import at.smiech.cyanbat.service.NagaBrain.Companion.RISE_LEAST_LEAD
import at.smiech.cyanbat.service.NagaBrain.Companion.RISE_LEFTMOST
import at.smiech.cyanbat.service.NagaBrain.Companion.SWIM_SPIT_SECONDS
import at.smiech.cyanbat.service.NagaBrain.Companion.SWIM_WAVELENGTH
import at.smiech.cyanbat.service.NagaBrain.Companion.SWIM_Y
import at.smiech.cyanbat.util.NAGA_COIL_SECONDS
import at.smiech.cyanbat.util.NAGA_DRAW_UP_SECONDS
import at.smiech.cyanbat.util.NAGA_ENRAGED_COIL_SECONDS
import at.smiech.cyanbat.util.NAGA_ENRAGED_SPIT_SECONDS
import at.smiech.cyanbat.util.NAGA_ENRAGED_SUBMERGED_SECONDS
import at.smiech.cyanbat.util.NAGA_ENRAGED_SWIM_SPEED
import at.smiech.cyanbat.util.NAGA_FRAME
import at.smiech.cyanbat.util.NAGA_PHASE_2_AT
import at.smiech.cyanbat.util.NAGA_PHASE_3_AT
import at.smiech.cyanbat.util.NAGA_PHASE_4_AT
import at.smiech.cyanbat.util.NAGA_PHASE_5_AT
import at.smiech.cyanbat.util.NAGA_REAR_SECONDS
import at.smiech.cyanbat.util.NAGA_RECOIL_SECONDS
import at.smiech.cyanbat.util.NAGA_RING_DAMAGE
import at.smiech.cyanbat.util.NAGA_RISE_SECONDS
import at.smiech.cyanbat.util.NAGA_SHIELD_FRACTION
import at.smiech.cyanbat.util.NAGA_SINK_SECONDS
import at.smiech.cyanbat.util.NAGA_SPACING
import at.smiech.cyanbat.util.NAGA_SPACING_LEAST
import at.smiech.cyanbat.util.NAGA_SPACING_MOST
import at.smiech.cyanbat.util.NAGA_SPIT_DAMAGE
import at.smiech.cyanbat.util.NAGA_SPIT_SECONDS
import at.smiech.cyanbat.util.NAGA_SPRAY_BOLTS
import at.smiech.cyanbat.util.NAGA_SPRAY_GAP
import at.smiech.cyanbat.util.NAGA_SPRAY_SECONDS
import at.smiech.cyanbat.util.NAGA_STRIKE_REACH
import at.smiech.cyanbat.util.NAGA_STRIKE_SPEED
import at.smiech.cyanbat.util.NAGA_SUBMERGED_SECONDS
import at.smiech.cyanbat.util.NAGA_SWIM_SPEED
import at.smiech.cyanbat.util.NAGA_TELL_SECONDS
import at.smiech.engine.Pixmap
import at.smiech.engine.ecs.EntityId
import at.smiech.engine.ecs.HealthComponent
import at.smiech.engine.ecs.ShieldComponent
import at.smiech.engine.ecs.SpriteComponent
import at.smiech.engine.ecs.World
import at.smiech.engine.math.TWO_PI
import at.smiech.engine.math.smoothstep
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * The Naga's fight: a hooded serpent that rears up out of the water, sways and
 * spits, strikes, and dives to surface elsewhere, over five phases at fifths of its
 * health: the longest fight in the game.
 *
 * 1. **Rearing.** The water boils where it will come up (the tell); it rises there, spits fans of
 *    three at the bat, and goes back under. Its first rise is a warning, well ahead of the bat.
 * 2. **The strike.** From four fifths it also strikes: it draws its head back as a warning, lunges
 *    at where the bat was as far as its body reaches, draws back, and throws a ring of spit.
 * 3. **The brood.** From three fifths it calls up its kraits every time it rises, and every other
 *    rise it sprays instead of striking: it draws itself up as high as it goes, shivering, and
 *    sweeps its head down to the water, spitting a slanting curtain of bolts with one gap in it.
 * 4. **The tide.** From two fifths its hood raises a shield, it strikes twice a
 *    rise, and between rises it swims across the frame low over the water, its body
 *    following in humps, spitting as it goes.
 * 5. **Enraged.** From one fifth the shield rises again; it stays under for less time, strikes
 *    twice a rise and then sprays, spits and swims faster, and calls up piranhas with its brood.
 *
 * It uses no engine movement: this places the head every tick and lays the body from it, as the
 * Sand Wyrm's brain lays its plates. Reared, the body runs from where it left the water to the head
 * along a cobra's S, its parts spaced evenly, stretching and gathering a little as the head sways
 * and strikes. Swimming, the body follows the head's path a fixed distance apart. It switches
 * between the two only under water, out of sight. Every part is given the velocity it moved by, so
 * anything forecasting by velocities (the recorder's autopilot) sees where it is going.
 *
 * A hit that crosses several thresholds plays each entrance in order.
 *
 * @param parts the body, from the neck back to the tail. Only this brain moves them, and nothing
 *   culls or kills them, so their ids are safe to hold for the whole fight.
 * @param random where it comes up, within the room it has.
 * @param onSummon called with how many kraits to call up, and whether a school of piranhas comes with
 *   them; the generator is what knows how.
 * @param onPhaseChanged called with the phase it has just entered, 2 to 5, for the screen to announce.
 */
class NagaBrain(
    private val world: World,
    private val factory: EntityFactory,
    private val sheet: Pixmap,
    private val headId: EntityId,
    private val parts: List<EntityId>,
    private val frameWidth: Int,
    private val frameHeight: Int,
    private val random: Random = Random.Default,
    private val onSummon: (kraits: Int, school: Boolean) -> Unit = { _, _ -> },
    private val onPhaseChanged: (Int) -> Unit = {},
) : BossBrain {
    /** The phase it is in, 1 to 5. */
    var phase = 1
        private set

    /** What it is doing; see [Act]. */
    var act = Act.SUBMERGED
        private set

    /** Where it will come up next, as the x where its body leaves the water, once the tell has begun. */
    var riseX = Float.NaN
        private set

    /** Whether its body is following its head's path, swimming, rather than rearing up out of the water. */
    var swimming = false
        private set

    /** The head's center, which everything else is laid from. */
    var headX = frameWidth * 0.7f
        private set
    var headY = frameHeight + BURIED
        private set

    /** Seconds into the current [act]. */
    private var actTime = 0f

    /** Seconds of the fight, which its sway runs on. */
    private var clock = 0f

    /** Seconds until the tell's next splash, and until it surfaces. */
    private var untilSplash = 0f
    private var untilRise = ENTRANCE_SECONDS

    /** How many times it has surfaced, so the first can be the warning. */
    private var rises = 0

    /** How many times it has reared up in this phase, which its sprays go by; see [spraysOn]. */
    private var risesThisPhase = 0

    /** Whether it swims across rather than rearing next time it surfaces. */
    private var nextIsSwim = false

    // Where the body leaves the water while it rears, and the station its head sways about.
    private var baseX = headX
    private var stationX = headX
    private var stationY = REAR_HIGHEST

    // A move from one point to another over the act's time: rising, sinking, coiling, recoiling.
    private var fromX = 0f
    private var fromY = 0f
    private var toX = 0f
    private var toY = 0f

    /** Whether it has a spray still to make this rise. */
    private var sprayLeft = false

    /** The first bolt of the gap in its spray, and how many places in it have come round. */
    private var gapFrom = 0
    private var sprayed = 0

    /** Strikes left this rise, and how far the current strike has lunged. */
    private var strikesLeft = 0
    private var struck = 0f

    /** Seconds until it next spits, and how long it rears before striking or sinking. */
    private var untilSpit = 0f
    private var rearFor = 0f

    /** Where the current swim began, which its humps are measured from. */
    private var swimStartX = 0f

    /** What it spits, a volley at a time, such as a strike's ring after a spit. */
    private val volleys = VolleyQueue(world, headId)

    /** The path the head has swum, which the body follows while it swims. */
    private val trail = BodyTrail(PATH_POINTS, BodyTrail.PastEnd.RIGHT)

    // The rearing body's curve, sampled, and how far along it each sample is.
    private val curveX = FloatArray(CURVE_SAMPLES + 1)
    private val curveY = FloatArray(CURVE_SAMPLES + 1)
    private val curveAt = FloatArray(CURVE_SAMPLES + 1)

    init {
        submerge(headX)
        placeHead(rotation = 0f)
        layBody()
    }

    override fun update(deltaTime: Float) {
        val health = world.getComponent(headId, HealthComponent::class) ?: return
        if (!health.alive) return

        val due = phaseFor(health.fraction)
        while (phase < due) enter(phase + 1, health)

        clock += deltaTime
        actTime += deltaTime
        val lastX = headX
        val lastY = headY
        when (act) {
            Act.SUBMERGED -> waitUnder(deltaTime)
            Act.RISING -> rise()
            Act.REARED -> rear(deltaTime)
            Act.COIL -> coil()
            Act.STRIKE -> strike()
            Act.RECOIL -> recoil()
            Act.DRAW_UP -> drawUp()
            Act.SPRAY -> spray()
            Act.SINKING -> sink()
            Act.SWIM -> swim(deltaTime)
        }
        placeHead(headRotation(lastX, lastY))
        if (swimming) trail.record(headX, headY)
        layBody()
        volleys.update(deltaTime)
    }

    // --- the round -----------------------------------------------------------------------------------

    /** A tick under water: the countdown, the tell, and surfacing when it comes due. */
    private fun waitUnder(deltaTime: Float) {
        untilRise -= deltaTime
        // The spot is picked as the tell starts, as late as possible, so it is placed against where
        // the bat is rather than where it was.
        if (riseX.isNaN() && untilRise <= NAGA_TELL_SECONDS) {
            riseX = if (nextIsSwim) frameWidth - SWIM_TELL_INSET else chooseRise()
            untilSplash = 0f
        }
        if (!riseX.isNaN()) {
            untilSplash -= deltaTime
            if (untilSplash <= 0f) {
                untilSplash += SPLASH_GAP_SECONDS
                factory.createSplash(riseX, frameHeight.toFloat(), sheet)
            }
        }
        if (untilRise > 0f) return
        if (nextIsSwim) startSwim() else startRise()
    }

    /** Surfaces where the tell was, heading for a station level with the bat; summons its brood. */
    private fun startRise() {
        rises++
        swimming = false
        baseX = riseX
        riseX = Float.NaN
        stationX = baseX - STATION_LEAD
        stationY = (world.livingBat()?.centerY ?: (frameHeight * 0.4f))
            .coerceIn(REAR_HIGHEST, REAR_LOWEST)
        moveFrom(stationX, frameHeight + BURIED, stationX, stationY)
        headX = fromX
        headY = fromY
        step(Act.RISING)
        factory.createSplash(baseX, frameHeight.toFloat(), sheet, scale = RISE_SPLASH_SCALE)
        sprayLeft = spraysOn(phase, risesThisPhase)
        strikesLeft = if (phase == 3 && sprayLeft) 0 else strikesFor(phase)
        risesThisPhase++
        rearFor = if (phase == 1) NAGA_REAR_SECONDS else FIRST_STRIKE_AFTER_SECONDS
        untilSpit = FIRST_SPIT_SECONDS
        if (phase >= 3) onSummon(if (phase >= 5) 3 else 2, phase >= 5 && rises % 2 == 0)
    }

    // Every move is eased in and out but the strike, which goes at one speed.

    /** A tick of rising to its station. */
    private fun rise() {
        val t = smoothstep(actTime / NAGA_RISE_SECONDS)
        headX = fromX + (toX - fromX) * t
        headY = fromY + (toY - fromY) * t
        if (actTime >= NAGA_RISE_SECONDS) step(Act.REARED)
    }

    /** A tick reared: swaying and spitting, then coiling to strike or sinking. */
    private fun rear(deltaTime: Float) {
        sway()
        untilSpit -= deltaTime
        if (untilSpit <= 0f) {
            untilSpit += spitSeconds()
            volleys.add(spitFor(phase))
        }
        if (actTime < rearFor) return
        // It strikes only at a bat in front of it, the way its hood faces.
        val bat = world.livingBat()
        val batInFront = bat != null && bat.centerX < headX - STRIKE_LEAST_LEAD
        if (strikesLeft > 0 && batInFront) {
            strikesLeft--
            val back = COIL_BACK
            moveFrom(headX, headY, headX + back, headY - back * 0.4f)
            step(Act.COIL)
        } else if (sprayLeft && batInFront) {
            sprayLeft = false
            moveFrom(headX, headY, headX, SPRAY_HIGHEST)
            step(Act.DRAW_UP)
        } else {
            moveFrom(headX, headY, headX, frameHeight + BURIED)
            step(Act.SINKING)
        }
    }

    /** A tick of coiling back before a strike, then aiming it. */
    private fun coil() {
        val time = coilSeconds()
        val t = smoothstep(actTime / time)
        // A shiver on the way back, so the warning reads as tension rather than a drift.
        val shiver = sin(clock * SHIVER_RATE) * SHIVER * t
        headX = fromX + (toX - fromX) * t + shiver
        headY = fromY + (toY - fromY) * t
        if (actTime < time) return
        // Aimed once as it lets go and never steered, so a strike can always be dodged.
        val bat = world.livingBat()
        var targetX = bat?.centerX ?: (headX - STRIKE_REACH_FALLBACK)
        var targetY = bat?.centerY ?: headY
        val dx = targetX - baseX
        val dy = targetY - frameHeight
        val reach = hypot(dx, dy)
        if (reach > NAGA_STRIKE_REACH) {
            targetX = baseX + dx / reach * NAGA_STRIKE_REACH
            targetY = frameHeight + dy / reach * NAGA_STRIKE_REACH
        }
        moveFrom(headX, headY, targetX, targetY.coerceAtLeast(STRIKE_HIGHEST))
        struck = 0f
        step(Act.STRIKE)
    }

    /** A tick of the lunge, throwing a ring from its end from phase 2. */
    private fun strike() {
        val dx = toX - fromX
        val dy = toY - fromY
        val length = hypot(dx, dy).coerceAtLeast(1f)
        struck = (struck + NAGA_STRIKE_SPEED).coerceAtMost(length)
        headX = fromX + dx / length * struck
        headY = fromY + dy / length * struck
        if (struck < length) return
        // A ring of spit from where it struck, as it draws back.
        if (phase >= 2) volleys.add(ringFor(phase))
        moveFrom(headX, headY, stationX, stationY)
        step(Act.RECOIL)
    }

    /** A tick of drawing back to its station after a strike. */
    private fun recoil() {
        val t = smoothstep(actTime / NAGA_RECOIL_SECONDS)
        headX = fromX + (toX - fromX) * t
        headY = fromY + (toY - fromY) * t
        if (actTime < NAGA_RECOIL_SECONDS) return
        rearFor = if (strikesLeft > 0 || sprayLeft) BETWEEN_STRIKES_SECONDS else LAST_REAR_SECONDS
        untilSpit = untilSpit.coerceAtLeast(SPIT_AFTER_STRIKE_SECONDS)
        step(Act.REARED)
    }

    /** A tick of drawing itself up before a spray, shivering harder as it nears the top. */
    private fun drawUp() {
        val t = smoothstep(actTime / NAGA_DRAW_UP_SECONDS)
        headX = fromX + sin(clock * SHIVER_RATE) * SHIVER * t
        headY = fromY + (toY - fromY) * t
        if (actTime < NAGA_DRAW_UP_SECONDS) return
        // Never the first bolts or the last, so the way through is always inside the frame.
        gapFrom = GAP_FROM_EDGE +
                random.nextInt(NAGA_SPRAY_BOLTS - NAGA_SPRAY_GAP - 2 * GAP_FROM_EDGE + 1)
        sprayed = 0
        moveFrom(fromX, headY, fromX, SPRAY_LOWEST)
        step(Act.SPRAY)
    }

    /** A tick of the spray: down at a steady pace, a bolt at every place but the gap's. */
    private fun spray() {
        val t = (actTime / NAGA_SPRAY_SECONDS).coerceAtMost(1f)
        headX = fromX
        headY = fromY + (toY - fromY) * t
        if (sprayed < NAGA_SPRAY_BOLTS && t >= sprayed / (NAGA_SPRAY_BOLTS - 1f)) {
            if (sprayed !in gapFrom until gapFrom + NAGA_SPRAY_GAP) volleys.fire(SPRAY_BOLT)
            sprayed++
        }
        if (t < 1f) return
        moveFrom(headX, headY, headX, frameHeight + BURIED)
        step(Act.SINKING)
    }

    /** A tick of sinking back under the water. */
    private fun sink() {
        val t = smoothstep(actTime / NAGA_SINK_SECONDS)
        headX = fromX + (toX - fromX) * t
        headY = fromY + (toY - fromY) * t
        if (actTime >= NAGA_SINK_SECONDS && allUnder()) goUnder()
    }

    /** Comes in from the right edge to swim across the frame. */
    private fun startSwim() {
        rises++
        riseX = Float.NaN
        swimStartX = frameWidth + SWIM_ENTRY
        headX = swimStartX
        headY = SWIM_Y
        // Trailing off the frame to the right, the side it comes in from.
        trail.restart(headX, headY, pathLength(), backX = 1f, backY = 0f)
        swimming = true
        untilSpit = FIRST_SPIT_SECONDS
        step(Act.SWIM)
        factory.createSplash(
            frameWidth - SWIM_TELL_INSET,
            frameHeight.toFloat(),
            sheet,
            scale = RISE_SPLASH_SCALE
        )
        if (phase >= 5) onSummon(2, false)
    }

    /** A tick of swimming across, spitting while in the frame. */
    private fun swim(deltaTime: Float) {
        headX -= swimSpeed()
        val along = (swimStartX - headX) / SWIM_WAVELENGTH
        headY = SWIM_Y + sin(along * TWO_PI) * SWIM_AMPLITUDE
        if (headX < frameWidth - NAGA_FRAME && headX > NAGA_FRAME) {
            untilSpit -= deltaTime
            if (untilSpit <= 0f) {
                untilSpit += SWIM_SPIT_SECONDS
                volleys.add(spitFor(phase))
            }
        }
        // Gone once the tail has followed it out past the left edge.
        if (headX < -NAGA_FRAME - NAGA_SPACING * (parts.size + 1)) goUnder()
    }

    /** Goes back under, waiting to surface or, from phase 4, alternately to swim. */
    private fun goUnder() {
        submerge(headX.coerceIn(0f, frameWidth.toFloat()))
        step(Act.SUBMERGED)
        untilRise = if (phase >= 5) NAGA_ENRAGED_SUBMERGED_SECONDS else NAGA_SUBMERGED_SECONDS
        // From the fourth phase it swims across between rises.
        nextIsSwim = phase >= 4 && !nextIsSwim
    }

    // --- phases ------------------------------------------------------------------------------------

    /** Plays the entrance of phase [next]: from phase 4, a fresh shield. */
    private fun enter(next: Int, health: HealthComponent) {
        phase = next
        risesThisPhase = 0
        if (next >= 4) {
            world.getComponent(headId, ShieldComponent::class)
                ?.raise((health.maxHitPoints * NAGA_SHIELD_FRACTION).roundToInt().coerceAtLeast(1))
        }
        onPhaseChanged(next)
    }

    /** Seconds between spits in this phase. */
    private fun spitSeconds(): Float =
        if (phase >= 5) NAGA_ENRAGED_SPIT_SECONDS else NAGA_SPIT_SECONDS

    /** How long a coil lasts in this phase. */
    private fun coilSeconds(): Float =
        if (phase >= 5) NAGA_ENRAGED_COIL_SECONDS else NAGA_COIL_SECONDS

    /** How fast it swims in this phase. */
    private fun swimSpeed(): Float = if (phase >= 5) NAGA_ENRAGED_SWIM_SPEED else NAGA_SWIM_SPEED

    // --- placing it ----------------------------------------------------------------------------------

    /**
     * Where to surface: ahead of the bat by at least [RISE_LEAST_LEAD], or the first time at the
     * frame's right, so the whole of it is seen before anything is aimed at the bat.
     */
    private fun chooseRise(): Float {
        val least = RISE_LEFTMOST
        val most = frameWidth - RISE_EDGE_MARGIN
        if (rises == 0) return most
        val bat = world.livingBat()?.centerX ?: (frameWidth / 3f)
        val from = (bat + RISE_LEAST_LEAD).coerceIn(least, most)
        return from + random.nextFloat() * (most - from)
    }

    /** Its head swaying about its station: a lazy figure eight, the hood bobbing as it goes. */
    private fun sway() {
        val t = clock * SWAY_RATE
        headX = stationX + sin(t) * SWAY_X
        headY = stationY + sin(t * 2f) * SWAY_Y
    }

    /**
     * Upright while it rears, the hood rocking a little as it sways; leaning down the line of a
     * strike; and along its heading while it swims.
     */
    private fun headRotation(lastX: Float, lastY: Float): Float = when (act) {
        Act.STRIKE -> {
            leftFacingRotation(toX - fromX, toY - fromY).coerceIn(-STRIKE_LEAN, STRIKE_LEAN)
        }

        Act.SWIM -> {
            if (lastX == headX && lastY == headY) {
                world.getComponent(headId, SpriteComponent::class)?.rotationDegrees ?: 0f
            } else {
                leftFacingRotation(headX - lastX, headY - lastY)
            }
        }

        else -> sin(clock * SWAY_RATE) * SWAY_LEAN
    }

    /** Down under the water at [x], still, with its body hanging straight down beneath it. */
    private fun submerge(x: Float) {
        headX = x
        headY = frameHeight + BURIED
        baseX = x
        swimming = false
        trail.restart(x, headY, pathLength(), backX = 0f, backY = 1f)
    }

    /** How much path a body put down somewhere out of sight needs behind its head. */
    private fun pathLength(): Float = NAGA_SPACING * (parts.size + 2)

    /** Lays the body for the current act, every part drawn from the head's wound row. */
    private fun layBody() {
        val woundRow = world.getComponent(headId, SpriteComponent::class)?.srcY ?: 0
        if (swimming) layAlongPath() else layAlongCurve()
        for (part in parts) world.getComponent(part, SpriteComponent::class)?.srcY = woundRow
    }

    /** Swimming: each part [NAGA_SPACING] behind the one in front along the head's path. */
    private fun layAlongPath() {
        trail.startWalk(headX, headY)
        for (part in parts) {
            trail.walkOn(NAGA_SPACING)
            world.placeAlong(part, trail.x, trail.y, trail.aheadX, trail.aheadY, FRAME)
        }
    }

    /**
     * Rearing: along a curve from under the hood to where the body leaves the water
     * (down from the hood, leaning back away from the bat, and in again out of the
     * sea), the parts spaced evenly within what the body can stretch or gather to.
     * Whatever is left hangs straight down under the water.
     */
    private fun layAlongCurve() {
        val neckX = headX + NECK_X
        val neckY = headY + NECK_Y
        val baseY = frameHeight + BASE_DEPTH
        // The cobra's S, as a cubic, scaled to the head's height above the water, so a head still
        // under has the whole body under too.
        val height = (baseY - neckY).coerceAtLeast(0f)
        val c1x = neckX + NECK_LEAN_X * (height / REARED_HEIGHT).coerceAtMost(1f)
        val c1y = neckY + NECK_DROP * height
        val c2x = baseX + BODY_LEAN_X * (height / REARED_HEIGHT).coerceAtMost(1f)
        val c2y = baseY - BODY_RISE * height
        var length = 0f
        for (i in 0..CURVE_SAMPLES) {
            val t = i / CURVE_SAMPLES.toFloat()
            val u = 1f - t
            val x =
                u * u * u * neckX + 3f * u * u * t * c1x + 3f * u * t * t * c2x + t * t * t * baseX
            val y =
                u * u * u * neckY + 3f * u * u * t * c1y + 3f * u * t * t * c2y + t * t * t * baseY
            if (i > 0) length += hypot(x - curveX[i - 1], y - curveY[i - 1])
            curveX[i] = x
            curveY[i] = y
            curveAt[i] = length
        }
        val spacing = (length / (parts.size + 0.5f)).coerceIn(NAGA_SPACING_LEAST, NAGA_SPACING_MOST)
        var aheadX = headX
        var aheadY = headY
        var sample = 0
        for ((index, part) in parts.withIndex()) {
            val along = (index + NECK_START) * spacing
            val x: Float
            val y: Float
            if (along >= length) {
                x = baseX
                y = baseY + (along - length)
            } else {
                while (sample < CURVE_SAMPLES - 1 && curveAt[sample + 1] < along) sample++
                val span = (curveAt[sample + 1] - curveAt[sample]).coerceAtLeast(EPSILON)
                val f = ((along - curveAt[sample]) / span).coerceIn(0f, 1f)
                x = curveX[sample] + (curveX[sample + 1] - curveX[sample]) * f
                y = curveY[sample] + (curveY[sample + 1] - curveY[sample]) * f
            }
            world.placeAlong(part, x, y, aheadX, aheadY, FRAME)
            aheadX = x
            aheadY = y
        }
    }

    /** The head where it has got to, turned by [rotation]. */
    private fun placeHead(rotation: Float) {
        world.placeCentered(headId, headX, headY, FRAME)
        world.getComponent(headId, SpriteComponent::class)?.rotationDegrees = rotation
    }

    /** Whether the whole serpent is under the water. */
    private fun allUnder(): Boolean = isUnder(headId) && parts.all { isUnder(it) }

    /** Whether part [id] is wholly under the water. */
    private fun isUnder(id: EntityId): Boolean =
        (world.rectOf(id)?.top ?: Float.MAX_VALUE) > frameHeight + UNDER_MARGIN

    // --- helpers -----------------------------------------------------------------------------------

    /** Moves on to [next]. */
    private fun step(next: Act) {
        act = next
        actTime = 0f
    }

    /** Sets up a move from ([x0], [y0]) to ([x1], [y1]) over the next act. */
    private fun moveFrom(x0: Float, y0: Float, x1: Float, y1: Float) {
        fromX = x0
        fromY = y0
        toX = x1
        toY = y1
    }

    /** What it is doing, round after round. */
    enum class Act {
        /** Under the water between rises, the water boiling where it will come up next. */
        SUBMERGED,

        /** Coming up out of the water to its station. */
        RISING,

        /** Swaying on its station, spitting. */
        REARED,

        /** Drawing its head back before a strike: the warning. */
        COIL,

        /** Lunging straight at where the bat was. */
        STRIKE,

        /** Drawing its head back to its station after a strike. */
        RECOIL,

        /** Drawing itself up before a spray: the warning. */
        DRAW_UP,

        /** Sweeping its head down to the water, spitting a curtain with a gap in it. */
        SPRAY,

        /** Going back down into the water. */
        SINKING,

        /** Swimming across the frame low over the water, from its fourth phase. */
        SWIM,
    }

    companion object {
        private const val FRAME = NAGA_FRAME.toFloat()

        /** How long it stays under when it first arrives, so the banner announcing it can be read. */
        private const val ENTRANCE_SECONDS = 2.4f

        /** How far below the bottom edge the head waits, so none of it shows. */
        private const val BURIED = 60f

        /** How far below the bottom edge a part counts as under. */
        private const val UNDER_MARGIN = 2f

        /**
         * How deep below the bottom edge the body's curve ends: out of sight, so the body comes up
         * out of the sea rather than starting on it.
         */
        private const val BASE_DEPTH = 36f

        /** Seconds between the bursts of the tell, and how much bigger the rise's own is. */
        private const val SPLASH_GAP_SECONDS = 0.16f
        private const val RISE_SPLASH_SCALE = 1.5f

        /** How far in from the right edge a swim's tell boils, and how far past it the swim begins. */
        private const val SWIM_TELL_INSET = 40f
        private const val SWIM_ENTRY = 50f

        /**
         * Where it comes up: never left of [RISE_LEFTMOST] or nearer the right edge than
         * [RISE_EDGE_MARGIN], and at least [RISE_LEAST_LEAD] ahead of the bat where there is room.
         */
        private const val RISE_LEFTMOST = 300f
        private const val RISE_EDGE_MARGIN = 36f
        private const val RISE_LEAST_LEAD = 190f

        /**
         * How far left of where its body leaves the water its head sways, leaning toward the bat.
         */
        private const val STATION_LEAD = 34f

        /** The highest and lowest its head rears to, level with the bat within these. */
        private const val REAR_HIGHEST = 110f
        private const val REAR_LOWEST = 210f

        /** Its sway: a figure eight this wide and tall, at this many radians a second, the hood rocking. */
        private const val SWAY_X = 16f
        private const val SWAY_Y = 9f
        private const val SWAY_RATE = 2.3f
        private const val SWAY_LEAN = 5f

        /** Its first spit after rising and after a strike, so the two do not overlap. */
        private const val FIRST_SPIT_SECONDS = 0.6f
        private const val SPIT_AFTER_STRIKE_SECONDS = 0.7f

        /** How long it rears before its first strike, between strikes, and after its last before it sinks. */
        private const val FIRST_STRIKE_AFTER_SECONDS = 1.5f
        private const val BETWEEN_STRIKES_SECONDS = 0.5f
        private const val LAST_REAR_SECONDS = 0.9f

        /** How far it draws its head back to coil, and how hard it shivers there. */
        private const val COIL_BACK = 26f
        private const val SHIVER = 2f
        private const val SHIVER_RATE = 60f

        /** It strikes only at a bat at least this far in front of its head, and never above this height. */
        private const val STRIKE_LEAST_LEAD = 40f
        private const val STRIKE_HIGHEST = 24f

        /** Where a spray starts and ends, as the height of its head's middle. */
        private const val SPRAY_HIGHEST = 44f
        private const val SPRAY_LOWEST = 296f

        /** How many bolts of a spray there always are above its gap, and below it. */
        private const val GAP_FROM_EDGE = 1

        /** How far ahead a strike aims when there is no bat to aim at. */
        private const val STRIKE_REACH_FALLBACK = 160f

        /** How far its hood may lean down the line of a strike. */
        private const val STRIKE_LEAN = 50f

        /**
         * Its swim: low over the water, rising and dipping this far either side of [SWIM_Y] every
         * [SWIM_WAVELENGTH] pixels, so its humps break the surface, spitting every
         * [SWIM_SPIT_SECONDS] while in the frame.
         */
        private const val SWIM_Y = 318f
        private const val SWIM_AMPLITUDE = 62f
        private const val SWIM_WAVELENGTH = 260f
        private const val SWIM_SPIT_SECONDS = 1.3f

        /**
         * The rearing body's curve, relative to the head's center: where the neck leaves the hood;
         * how far it drops and how far the body rises out of the water, as shares of the head's
         * height above it; and how far each leans at a full rear of [REARED_HEIGHT], the neck
         * slightly toward the bat and the body away from it.
         */
        private const val NECK_X = 4f
        private const val NECK_Y = 18f
        private const val NECK_DROP = 0.34f
        private const val BODY_RISE = 0.52f
        private const val NECK_LEAN_X = 8f
        private const val BODY_LEAN_X = 50f
        private const val REARED_HEIGHT = 200f

        /** How many part-spacings below the neck the first part sits, so it tucks under the hood. */
        private const val NECK_START = 0.6f

        /** How finely the rearing curve is sampled. */
        private const val CURVE_SAMPLES = 48

        /** Enough path for the body at its most strung out, with points at least a pixel apart. */
        private const val PATH_POINTS = 640

        private const val EPSILON = 1e-3f

        /** What it spits while it rears and swims: fans at the bat, wider once it is enraged. */
        private val FAN = Volley(
            ShotPattern.AIMED_FAN,
            count = 3,
            spreadDegrees = 13f,
            speed = 2.7f,
            damageFactor = NAGA_SPIT_DAMAGE,
        )
        private val WIDE_FAN = Volley(
            ShotPattern.AIMED_FAN,
            count = 5,
            spreadDegrees = 11f,
            speed = 2.9f,
            damageFactor = NAGA_SPIT_DAMAGE,
        )

        /** What it throws from the end of a strike: a ring to thread, denser as the fight goes on. */
        private val RING =
            Volley(ShotPattern.RADIAL, count = 10, speed = 2.0f, damageFactor = NAGA_RING_DAMAGE)
        private val DENSE_RING =
            Volley(ShotPattern.RADIAL, count = 14, speed = 2.2f, damageFactor = NAGA_RING_DAMAGE)

        /** One bolt of its spray's curtain, dead ahead. */
        private val SPRAY_BOLT =
            Volley(ShotPattern.STRAIGHT, speed = 2.6f, damageFactor = NAGA_RING_DAMAGE)

        /** The gun it is built with, which the brain loads with one chosen volley at a time. */
        val GUN = EnemyGun(TRIGGERED_INTERVAL, listOf(FAN))

        /** What it spits in [phase]. */
        fun spitFor(phase: Int): Volley = if (phase >= 5) WIDE_FAN else FAN

        /** The ring it throws from a strike in [phase]. */
        fun ringFor(phase: Int): Volley = if (phase >= 3) DENSE_RING else RING

        /** How many times it strikes each time it rises. */
        fun strikesFor(phase: Int): Int = when {
            phase >= 4 -> 2
            phase >= 2 -> 1
            else -> 0
        }

        /**
         * Whether it sprays on this rise, having reared [rises] times in [phase]: on every other
         * rise of the third phase, from the first, and on every rise of the last.
         */
        fun spraysOn(phase: Int, rises: Int): Boolean =
            phase >= 5 || (phase == 3 && rises % 2 == 0)

        /** The phase its health puts it in. */
        fun phaseFor(healthFraction: Float): Int = when {
            healthFraction <= NAGA_PHASE_5_AT -> 5
            healthFraction <= NAGA_PHASE_4_AT -> 4
            healthFraction <= NAGA_PHASE_3_AT -> 3
            healthFraction <= NAGA_PHASE_2_AT -> 2
            else -> 1
        }
    }
}
