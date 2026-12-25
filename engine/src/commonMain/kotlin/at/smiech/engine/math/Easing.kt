package at.smiech.engine.math

/** [t] held to 0..1 and eased in and out, so a move along it starts and finishes gently. */
fun smoothstep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}
