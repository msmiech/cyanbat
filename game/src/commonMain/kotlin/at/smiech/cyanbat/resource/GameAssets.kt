package at.smiech.cyanbat.resource

import at.smiech.cyanbat.resources.Res
import at.smiech.cyanbat.resources.stage_1_name
import at.smiech.cyanbat.resources.stage_2_name
import at.smiech.cyanbat.resources.stage_3_name
import at.smiech.cyanbat.resources.stage_4_name
import at.smiech.cyanbat.resources.stage_5_name
import at.smiech.cyanbat.scenery.Daybreak
import at.smiech.cyanbat.scenery.Daylight
import at.smiech.cyanbat.util.CAVE_AMBIENT
import at.smiech.cyanbat.util.CAVE_GLOW
import at.smiech.cyanbat.util.ENDLESS_NIGHT_GLOW
import at.smiech.cyanbat.util.JUNGLE_AMBIENT
import at.smiech.cyanbat.util.JUNGLE_GLOW
import at.smiech.cyanbat.util.NIGHT_GLOW
import at.smiech.cyanbat.util.ENDLESS_STAGE_ID
import at.smiech.engine.Music
import at.smiech.engine.MusicGrid
import at.smiech.engine.Pixmap
import at.smiech.engine.Sound
import at.smiech.engine.ecs.LightingSystem
import at.smiech.engine.Audio as EngineAudio
import at.smiech.engine.Graphics as EngineGraphics

/** Every asset a run uses, loaded once by [load] and shared by the screens. */
data class GameAssets(
    val graphics: Graphics,
    val audio: Audio,
    val stages: List<Stage> = emptyList()
) {
    /** The stage with this id, or the first one for an id nothing is registered under. */
    fun stage(id: Int): Stage = stages.firstOrNull { it.id == id } ?: stages.first()

    /** Whether a stage follows [id], and so whether clearing it has anything to unlock. */
    fun hasStageAfter(id: Int): Boolean = stages.any { it.id == id + 1 }

    /** The sprites shared by every stage. */
    data class Graphics(
        /** The bat's wingbeat, in its three wound rows. */
        val bat: Pixmap,
        /** The bat going limp: five frames played once, then held while it tumbles and falls. */
        val batDeath: Pixmap,
        /** The game over screen's artwork. */
        val gameOver: Pixmap,
        /** A blast, for things that burn. */
        val explosion: Pixmap,
        /** Rock coming apart, for an obstacle. */
        val shatter: Pixmap,
        /** Every projectile, one colorway per row. */
        val shot: Pixmap,
        /** The bat's bolt at each size Heavy Rounds gives it, one band per size; see `heavyShotTop`. */
        val heavyShot: Pixmap,
        /** A shot's hit, played where it strikes, in the colorways of [shot] in the same order. */
        val impact: Pixmap,
        /** The orb Guardian Orb sends round the bat: six frames of the energy swirling in it. */
        val orb: Pixmap,
        /** The orb at each size Heavy Rounds gives it, one band per size; see `heavyOrbTop`. */
        val heavyOrb: Pixmap,
        /** The power-up an elite drops: eight frames of a silver plus spinning half a turn. */
        val powerUpDrop: Pixmap,
        /** The Caco Imp's ember: four frames of a coal throbbing. */
        val ember: Pixmap,
    )

    /** The sounds and music shared by every stage. */
    data class Audio(
        val gameOverMusic: Music,
        /**
         * Every [SoundEffect], loaded up front, since loading mid-fight would stall
         * it. Mutable so a test can listen in.
         */
        var effects: Map<SoundEffect, Sound>,
    )

    companion object {
        /**
         * The fanfare a won stage gets, from tools/generate_victory_music.py.
         *
         * Opened by the winning run rather than loaded with the rest: it must play from the top,
         * and a track paused partway resumes from there. The run disposes of it, which also stops
         * it as soon as the player flies on.
         */
        const val VICTORY_MUSIC = "music/victory.wav"

        /**
         * Loads every asset the game uses through the platform's [EngineGraphics] and
         * [EngineAudio], so every host registers the same stages.
         */
        fun load(g: EngineGraphics, a: EngineAudio): GameAssets {
            fun pixmap(name: String) = g.newPixmap(name)
            val jungleEnemies = pixmap("jungleEnemies.png")
            val lagoonMoon = pixmap("lagoonMoon.png")
            val endlessTheme =
                StageMusic("endless", MusicGrid(beatsPerMinute = 126.0, beatsPerBar = 4))

            return GameAssets(
                graphics = Graphics(
                    bat = pixmap("cyanBat.png"),
                    gameOver = pixmap("gameover.png"),
                    batDeath = pixmap("cyanBatDeath.png"),
                    explosion = pixmap("explosion.png"),
                    shatter = pixmap("shatter.png"),
                    shot = pixmap("shot.png"),
                    heavyShot = pixmap("shotHeavy.png"),
                    impact = pixmap("impact.png"),
                    orb = pixmap("orb.png"),
                    heavyOrb = pixmap("orbHeavy.png"),
                    powerUpDrop = pixmap("powerUpDrop.png"),
                    ember = pixmap("ember.png"),
                ),
                audio = Audio(
                    // Generated like the stages' music, by tools/generate_game_over_music.py.
                    gameOverMusic = a.newMusic("music/game_over.wav"),
                    effects = SoundEffect.entries.associateWith { a.newSound(it.file) },
                ),
                stages = listOf(
                    Stage(
                        id = 1,
                        name = Res.string.stage_1_name,
                        backdrop = Backdrop.Strip(pixmap("jungleBackground.png")),
                        topObstacles = arrayOf(
                            pixmap("jungleTopObstacle1.png"),
                            pixmap("jungleTopObstacle2.png"),
                        ),
                        bottomObstacles = arrayOf(
                            pixmap("jungleBottomObstacle1.png"),
                            pixmap("jungleBottomObstacle2.png"),
                        ),
                        music = StageMusic(
                            "jungle",
                            MusicGrid(beatsPerMinute = 98.0, beatsPerBar = 4)
                        ),
                        enemySheet = jungleEnemies,
                        bossSheet = pixmap("jungleBoss.png"),
                        // Under the canopy, in its shade.
                        lighting = StageLighting(ambient = JUNGLE_AMBIENT, glow = JUNGLE_GLOW),
                        ground = Ground(top = 338f, bottom = 356f, dust = 0xFF5E7A5C.toInt()),
                        air = Air.CANOPY,
                    ),
                    Stage(
                        id = 2,
                        name = Res.string.stage_2_name,
                        backdrop = Backdrop.Strip(pixmap("background.png")),
                        topObstacles = arrayOf(
                            pixmap("topObstacle1.png"),
                            pixmap("topObstacle2.png")
                        ),
                        bottomObstacles = arrayOf(
                            pixmap("bottomObstacle1.png"),
                            pixmap("bottomObstacle2.png"),
                        ),
                        // In 12/8: four beats a bar, each a dotted quarter of three rolling eighths.
                        music = StageMusic(
                            "cave",
                            MusicGrid(beatsPerMinute = 63.0, beatsPerBar = 4)
                        ),
                        enemySheet = pixmap("enemies.png"),
                        // Underground, so the one stage flown in the dark, by the bat's own light.
                        lighting = StageLighting(ambient = CAVE_AMBIENT, glow = CAVE_GLOW),
                        ground = Ground(top = 326f, bottom = 356f, dust = 0xFF8C98B4.toInt()),
                        air = Air.CAVERN,
                    ),
                    Stage(
                        id = 3,
                        name = Res.string.stage_3_name,
                        backdrop = Backdrop.Sky(
                            day = Daylight,
                            // The far band barely moves and the near one moves with the rocks on
                            // it, so the three read as three distances.
                            layers = listOf(
                                ParallaxLayer(pixmap("desertFar.png"), top = 192, speed = 0.2f),
                                ParallaxLayer(pixmap("desertMid.png"), top = 254, speed = 0.5f),
                                ParallaxLayer(pixmap("desertNear.png"), top = 304, speed = 1f),
                            ),
                            moon = pixmap("desertMoon.png"),
                            // Level with the far dunes, where the ground takes over from the sky.
                            horizonY = 276,
                        ),
                        // An open sky: nothing hangs in from above; threats come up
                        // out of the sand.
                        topObstacles = emptyArray(),
                        bottomObstacles = arrayOf(
                            pixmap("desertObstacle1.png"),
                            pixmap("desertObstacle2.png"),
                            pixmap("desertObstacle3.png"),
                            pixmap("desertObstacle4.png"),
                        ),
                        music = StageMusic(
                            "desert",
                            MusicGrid(beatsPerMinute = 105.0, beatsPerBar = 4)
                        ),
                        enemySheet = pixmap("desertEnemies.png"),
                        bossSheet = pixmap("desertBoss.png"),
                        lighting = StageLighting(LightingSystem.DAYLIGHT, NIGHT_GLOW),
                        ground = Ground(top = 330f, bottom = 356f, dust = 0xFFD8B070.toInt()),
                        air = Air.SANDS,
                    ),
                    Stage(
                        id = 4,
                        name = Res.string.stage_4_name,
                        backdrop = Backdrop.Sky(
                            day = Daybreak,
                            // High, slow clouds; the open sea from the horizon down; far limestone
                            // islands, then nearer ones; and the water the obstacles stand in. On
                            // the way to the Naga the far islands give way to a temple, the nearer
                            // ones to its ruins, and the water to its moat.
                            layers = listOf(
                                ParallaxLayer(pixmap("lagoonClouds.png"), top = 12, speed = 0.12f),
                                ParallaxLayer(pixmap("lagoonSea.png"), top = 232, speed = 0.45f),
                                ParallaxLayer(
                                    pixmap("lagoonFar.png"), top = 164, speed = 0.2f,
                                    ahead = pixmap("lagoonFarTemple.png"), aheadFrom = 0.5f,
                                    // The sun's path lies on the open sea, under every island nearer than these.
                                    water = 235..302,
                                ),
                                ParallaxLayer(
                                    pixmap("lagoonMid.png"), top = 186, speed = 0.5f,
                                    ahead = pixmap("lagoonMidTemple.png"), aheadFrom = 0.68f,
                                ),
                                ParallaxLayer(
                                    pixmap("lagoonNear.png"), top = 302, speed = 1f,
                                    ahead = pixmap("lagoonNearTemple.png"), aheadFrom = 0.8f,
                                ),
                            ),
                            moon = lagoonMoon,
                            // The sea's horizon, where the far islands stand.
                            horizonY = 232,
                        ),
                        // An open sky, as over the desert: the limestone stands up out of the water.
                        topObstacles = emptyArray(),
                        bottomObstacles = arrayOf(
                            pixmap("lagoonObstacle1.png"),
                            pixmap("lagoonObstacle2.png"),
                            pixmap("lagoonObstacle3.png"),
                            pixmap("lagoonObstacle4.png"),
                        ),
                        // The temple's stones take over from the limestone as its towers come into sight.
                        approach = Approach(
                            from = 0.62f,
                            until = 0.9f,
                            bottomObstacles = arrayOf(
                                pixmap("templeObstacle1.png"),
                                pixmap("templeObstacle2.png"),
                                pixmap("templeObstacle3.png"),
                                pixmap("templeObstacle4.png"),
                            ),
                        ),
                        // The flight to the temple, then a faster piece of the
                        // Naga's own, handed over to as it rises, and played again from
                        // the top for the Sky Viper.
                        music = StageMusic(
                            "lagoon",
                            MusicGrid(beatsPerMinute = 135.0, beatsPerBar = 4),
                            boss = StageMusic(
                                "naga",
                                MusicGrid(beatsPerMinute = 150.0, beatsPerBar = 4)
                            ),
                        ),
                        enemySheet = pixmap("lagoonEnemies.png"),
                        bossSheet = pixmap("lagoonBoss.png"),
                        encoreSheet = pixmap("lagoonViper.png"),
                        lighting = StageLighting(LightingSystem.DAYLIGHT, NIGHT_GLOW),
                        ground = Ground(
                            top = 316f,
                            bottom = 350f,
                            dust = 0xFFD8FAFF.toInt(),
                            water = true
                        ),
                        air = Air.SEA,
                    ),
                    Stage(
                        id = ENDLESS_STAGE_ID,
                        name = Res.string.stage_5_name,
                        backdrop = Backdrop.Endless(moon = lagoonMoon),
                        // The scenery makes its own obstacles, as it makes its own country.
                        topObstacles = emptyArray(),
                        bottomObstacles = emptyArray(),
                        // Its own theme opens the run and comes back every third round; between
                        // its returns the rounds take turns with faster, brighter remixes of every
                        // stage's piece, from tools/generate_endless_remixes.py. A round's boss is
                        // fought to the round's piece, every layer up.
                        music = endlessTheme,
                        playlist = listOf(
                            endlessTheme,
                            StageMusic(
                                "rush_jungle",
                                MusicGrid(beatsPerMinute = 120.0, beatsPerBar = 4)
                            ),
                            StageMusic(
                                "rush_cave",
                                MusicGrid(beatsPerMinute = 75.0, beatsPerBar = 4)
                            ),
                            StageMusic(
                                "rush_desert",
                                MusicGrid(beatsPerMinute = 126.0, beatsPerBar = 4)
                            ),
                            StageMusic(
                                "rush_lagoon",
                                MusicGrid(beatsPerMinute = 150.0, beatsPerBar = 4)
                            ),
                            StageMusic(
                                "rush_naga",
                                MusicGrid(beatsPerMinute = 168.0, beatsPerBar = 4)
                            ),
                        ),
                        // Every species is drawn from its own stage's sheet; see EnemySpecies.home.
                        enemySheet = jungleEnemies,
                        // Flown in the dark only by night: the scenery sets the dark as the sky
                        // turns, and in daylight there is none.
                        lighting = StageLighting(
                            ambient = LightingSystem.DAYLIGHT,
                            glow = ENDLESS_NIGHT_GLOW
                        ),
                    ),
                ),
            )
        }
    }
}
