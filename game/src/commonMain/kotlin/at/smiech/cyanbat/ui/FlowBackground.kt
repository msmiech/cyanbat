package at.smiech.cyanbat.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import at.smiech.engine.math.TWO_PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Sky, top to bottom: deep teal fading down to near black, darkest where the buttons sit. */
private val SKY = listOf(Color(0xFF0D4B5A), Color(0xFF07313D), Color(0xFF03141B))

/** A soft pool of light behind the wave, so it seems to glow rather than lie on the sky. */
private val WAVE_LIGHT = Color(0x382FC4D8)

/** The strands of light. */
private val STRAND = Color(0xFFE4FCFF)

/** The faint body of a sheet, between its outermost strands. */
private val SHEET_BODY = Color(0xFF9FEFFF)

/** The tint at the edge of a sparkle's white heart. */
private val SPARKLE_TINT = Color(0xFFBFF6FF)

/** Line segments per strand across the screen. The swells are long; more buys nothing visible. */
private const val SAMPLES = 64

/** How far a strand weaves off its place in the sheet, as a fraction of the height. */
private const val RIPPLE = 0.012f

/**
 * How far through its weave the strand at the sheet's edge is ahead of its middle one, in radians.
 */
private const val STRAND_LAG = 2.6f

/** How many sparkles drift along the wave. */
private const val SPARKLE_COUNT = 48

/** Fixed, so the sparkles scatter the same way every time the menu opens. */
private const val SPARKLE_SEED = 0x5EED

/** How far a sparkle's halo reaches, in multiples of its radius. */
private const val HALO = 4f

/** How far a glint reaches either side of its sparkle, in multiples of its radius. */
private const val GLINT = 5f

/** A sparkle's halo, at a radius of one; each sparkle is drawn scaled to its own. */
private val SPARKLE_HALO = Brush.radialGradient(
    0f to Color.White,
    0.2f to SPARKLE_TINT.copy(alpha = 0.55f),
    1f to Color.Transparent,
    center = Offset.Zero,
    radius = HALO,
)

/** A glint's arm across, at a radius of one. */
private val GLINT_ACROSS = Brush.horizontalGradient(
    listOf(Color.Transparent, Color.White, Color.Transparent), startX = -GLINT, endX = GLINT,
)

/** A glint's arm down, likewise. */
private val GLINT_DOWN = Brush.verticalGradient(
    listOf(Color.Transparent, Color.White, Color.Transparent), startY = -GLINT, endY = GLINT,
)

/**
 * One ribbon of the wave: a sheet of fine strands that swells, and twists over on itself as its
 * breadth passes through zero. Where it twists the strands bunch together and brighten, which is
 * most of what makes it read as a folding sheet of light rather than as a bundle of lines.
 *
 * Lengths are fractions of the screen's height, so the wave keeps its shape on any aspect ratio.
 */
private class Sheet(
    /** Where the sheet's middle runs at the left and right edges of the screen. */
    val left: Float,
    val right: Float,
    /** How far the middle swells above and below that line. */
    val swell: Float,
    /** Half the sheet's breadth where it is widest. */
    val breadth: Float,
    /** How many strands the sheet is made of. */
    val strands: Int,
    /** Radians per second the swells roll at. */
    val speed: Float,
    /** Keeps this sheet's swells out of step with the other's. */
    val phase: Float,
    /** Scales every strand's alpha: the sheet behind is the fainter one. */
    val brightness: Float,
) {
    /** The sheet's middle at [u] across the screen (0 to 1), [t] seconds in. */
    fun middle(u: Float, t: Float): Float =
        left + (right - left) * u + swell * (
                0.65f * sin(TWO_PI * 0.75f * u - speed * t + phase) +
                        0.35f * sin(TWO_PI * 1.6f * u + 0.6f * speed * t + 1.7f * phase)
                )

    /** Signed half-breadth: through zero is where the sheet twists over. */
    fun span(u: Float, t: Float): Float =
        breadth * sin(TWO_PI * 0.5f * u - 0.7f * speed * t + 2.3f * phase)

    /**
     * How far through its weave the sheet's middle strand is, in radians. The strands either side
     * of it are ahead and behind by up to [STRAND_LAG], and [Strands] weaves them all from this
     * one.
     */
    fun ripple(u: Float, t: Float): Float = TWO_PI * 1.3f * u - 1.2f * speed * t + phase
}

/**
 * Where [sheet]'s strands run at one moment. What they share, the sheet's middle and breadth and
 * how far through its weave each point is, is worked out once a frame, and each strand from that by
 * arithmetic alone: worked out strand by strand, the sines came to over ten thousand a frame.
 */
private class Strands(val sheet: Sheet) {
    private val middle = FloatArray(SAMPLES + 1)
    private val span = FloatArray(SAMPLES + 1)
    private val rippleSin = FloatArray(SAMPLES + 1)
    private val rippleCos = FloatArray(SAMPLES + 1)

    /** Moves the sheet to [t] seconds in. */
    fun moveTo(t: Float) {
        for (i in 0..SAMPLES) {
            val u = across(i)
            val ripple = sheet.ripple(u, t)
            middle[i] = sheet.middle(u, t)
            span[i] = sheet.span(u, t)
            rippleSin[i] = RIPPLE * sin(ripple)
            rippleCos[i] = RIPPLE * cos(ripple)
        }
    }

    /** Traces the strand at [f] (-1 to 1 across the sheet) into [path] over a screen [size]. */
    fun trace(path: Path, f: Float, size: Size) {
        val lagSin = sin(STRAND_LAG * f)
        val lagCos = cos(STRAND_LAG * f)
        path.moveTo(0f, size.height * height(0, f, lagSin, lagCos))
        for (i in 1..SAMPLES) {
            path.lineTo(across(i) * size.width, size.height * height(i, f, lagSin, lagCos))
        }
    }

    /** Traces the sheet's outline into [path]: along its one edge and back along the other. */
    fun traceOutline(path: Path, size: Size) {
        trace(path, -1f, size)
        val lagSin = sin(STRAND_LAG)
        val lagCos = cos(STRAND_LAG)
        for (i in SAMPLES downTo 0) {
            path.lineTo(across(i) * size.width, size.height * height(i, 1f, lagSin, lagCos))
        }
        path.close()
    }

    /** How far across the screen point [i] of a strand is, 0 to 1. */
    private fun across(i: Int): Float = i / SAMPLES.toFloat()

    /**
     * How far down the screen point [i] of the strand at [f] is, 0 to 1, given the sine and cosine
     * of how far it lags the middle one: the sine of a sum, split up, since the whole strand lags
     * by the same angle.
     */
    private fun height(i: Int, f: Float, lagSin: Float, lagCos: Float): Float =
        middle[i] + f * span[i] + rippleSin[i] * lagCos + rippleCos[i] * lagSin
}

/** The wave's two sheets, back to front. */
private val SHEETS = listOf(
    Sheet(
        left = 0.50f,
        right = 0.74f,
        swell = 0.10f,
        breadth = 0.11f,
        strands = 16,
        speed = 0.22f,
        phase = 0f,
        brightness = 0.6f
    ),
    Sheet(
        left = 0.60f,
        right = 0.62f,
        swell = 0.12f,
        breadth = 0.08f,
        strands = 22,
        speed = 0.30f,
        phase = 2.4f,
        brightness = 1f
    ),
)

/** The sheet the sparkles drift along. */
private val FRONT = SHEETS.last()

/** A sparkle's fixed character; where it is at any moment is worked out from these and the clock. */
private class Sparkle(
    /** Where it starts across the screen, 0 to 1. */
    val start: Float,
    /** Screen widths per second it drifts rightward at. */
    val drift: Float,
    /** Above (-) or below (+) the front sheet's middle, as a fraction of the height. */
    val offset: Float,
    /** Radians per second of its slow bob up and down. */
    val bob: Float,
    /** Radians per second it twinkles at. */
    val twinkle: Float,
    /** Keeps its bob and twinkle out of step with the others'. */
    val phase: Float,
    /** Its radius in dp at its brightest. */
    val radius: Float,
    /** Whether it flares into a four-pointed star when it peaks, or only glows. */
    val glints: Boolean,
)

/** [SPARKLE_COUNT] sparkles, each given its character by [random]. */
private fun scatterSparkles(random: Random): List<Sparkle> = List(SPARKLE_COUNT) {
    Sparkle(
        start = random.nextFloat(),
        drift = 0.008f + 0.02f * random.nextFloat(),
        // The difference of two uniforms: most of them hug the wave, a few stray well off it.
        offset = 0.4f * (random.nextFloat() - random.nextFloat()),
        bob = 0.3f + 0.5f * random.nextFloat(),
        twinkle = 0.8f + 1.6f * random.nextFloat(),
        phase = TWO_PI * random.nextFloat(),
        radius = 0.7f + 1.5f * random.nextFloat(),
        glints = random.nextFloat() < 0.35f,
    )
}

/**
 * The main menu's backdrop: a ribbon of light rolling slowly across a deep teal sky, with sparkles
 * drifting along it.
 *
 * Nothing here is stepped. Every strand and sparkle is a function of the seconds since the menu
 * appeared, so there is no particle state to update or keep: a sparkle is wherever its seed and the
 * clock put it.
 */
@Composable
fun FlowBackground(modifier: Modifier = Modifier) {
    val seconds = rememberSeconds()
    val sparkles = remember { scatterSparkles(Random(SPARKLE_SEED)) }
    Spacer(
        modifier
            // Its own layer, so repainting the sky every frame does not repaint the menu over it.
            .graphicsLayer()
            .drawWithCache {
                val sky = Brush.verticalGradient(SKY)
                val light = Brush.radialGradient(
                    listOf(WAVE_LIGHT, Color.Transparent),
                    center = Offset(size.width * 0.5f, size.height * 0.62f),
                    radius = size.maxDimension * 0.6f,
                )
                val hairline = Stroke(width = 1.dp.toPx())
                val edgeLine = Stroke(width = 1.5.dp.toPx())
                val edgeHalo = Stroke(width = 6.dp.toPx())
                val path = Path()
                val sheets = SHEETS.map(::Strands)
                onDrawBehind {
                    // Read here and only here, so a new frame redraws without recomposing.
                    val t = seconds.floatValue
                    drawRect(sky)
                    drawRect(light)
                    for (sheet in sheets) {
                        sheet.moveTo(t)
                        drawSheet(sheet, path, hairline, edgeLine, edgeHalo)
                    }
                    for (sparkle in sparkles) drawSparkle(sparkle, t)
                }
            }
    )
}

/** Seconds since this first composed, ticking once per frame. */
@Composable
private fun rememberSeconds(): FloatState {
    val seconds = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        val start = withFrameNanos { it }
        while (true) {
            withFrameNanos { seconds.floatValue = (it - start) / 1_000_000_000f }
        }
    }
    return seconds
}

/** Draws the sheet [strands] stands for: its faint body, then its strands, the edges brightest. */
private fun DrawScope.drawSheet(
    strands: Strands,
    path: Path,
    hairline: Stroke,
    edgeLine: Stroke,
    edgeHalo: Stroke,
) {
    val sheet = strands.sheet
    // A faint body between the outermost strands, so the sheet has substance between its lines.
    path.reset()
    strands.traceOutline(path, size)
    drawPath(path, SHEET_BODY, alpha = 0.05f * sheet.brightness)

    for (s in 0 until sheet.strands) {
        val f = -1f + 2f * s / (sheet.strands - 1)
        // The outermost strands are the sheet's edges, far brighter than its inside, like glass
        // catching the light along its rims.
        val f2 = f * f
        val edge = f2 * f2 * f2 * f2
        val alpha = (0.07f + 0.43f * edge) * sheet.brightness
        path.reset()
        strands.trace(path, f, size)
        if (edge > 0.5f) {
            drawPath(path, STRAND, alpha = 0.07f * sheet.brightness, style = edgeHalo)
            drawPath(path, STRAND, alpha = alpha, style = edgeLine)
        } else {
            drawPath(path, STRAND, alpha = alpha, style = hairline)
        }
    }
}

/** Draws [sparkle] where [t] seconds of drifting have carried it, at its current twinkle. */
private fun DrawScope.drawSparkle(sparkle: Sparkle, t: Float) {
    val u = (sparkle.start + sparkle.drift * t) % 1f
    // Fade in and out at the screen's edges, so wrapping around from right to left is never seen.
    val edgeFade = minOf(1f, u / 0.06f, (1f - u) / 0.06f)
    val glow = 0.5f + 0.5f * sin(sparkle.twinkle * t + sparkle.phase)
    // Squared, so a sparkle is mostly dim and peaks only briefly: a twinkle, not a pulse.
    val alpha = glow * glow * edgeFade
    if (alpha < 0.01f) return

    val x = u * size.width
    val y = size.height * (
            FRONT.middle(u, t) + sparkle.offset + 0.03f * sin(sparkle.bob * t + sparkle.phase)
            )
    val radius = sparkle.radius.dp.toPx() * (0.6f + 0.4f * glow)
    // Drawn in units of the sparkle's radius, so the brushes above serve every sparkle unchanged.
    withTransform({
        translate(x, y)
        scale(radius, radius, Offset.Zero)
    }) {
        drawCircle(SPARKLE_HALO, radius = HALO, center = Offset.Zero, alpha = alpha)
        if (sparkle.glints) {
            val glint = alpha * glow
            drawLine(
                GLINT_ACROSS,
                Offset(-GLINT, 0f),
                Offset(GLINT, 0f),
                strokeWidth = 0.35f,
                alpha = glint
            )
            drawLine(
                GLINT_DOWN,
                Offset(0f, -GLINT),
                Offset(0f, GLINT),
                strokeWidth = 0.35f,
                alpha = glint
            )
        }
    }
}
