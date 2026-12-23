package at.smiech.cyanbat.resource

/** What hangs in a stage's air and moves through it; drawn by `AtmosphereSystem`. */
enum class Air {
    /** Shafts of sun through the canopy, pollen drifting in and out of them, and falling leaves. */
    CANOPY,

    /** Dust that only a light shows, and water dripping off the roof. */
    CAVERN,

    /** Sand blowing over the dunes, in gusts. */
    SANDS,

    /** Glints on the water: the sun's by day, and by night whatever lives in it. */
    SEA,
}
