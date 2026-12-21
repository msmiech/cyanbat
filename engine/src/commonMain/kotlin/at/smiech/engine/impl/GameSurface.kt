package at.smiech.engine.impl

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalWindowInfo
import at.smiech.engine.DisplayMode
import at.smiech.engine.GameLoop

/**
 * Draws the game's frame and drives it from Compose's frame callback: the desktop's and the
 * browser's counterpart of the Canvas in AndroidGameActivity.
 *
 * @param displayMode how the frame is fitted to the window, as the player set it.
 * @param windowFocused whether the player is at the window: Compose's own say, unless the host
 *   knows better, as a page does of being hidden in a background tab.
 */
@Composable
fun GameSurface(
    game: ComposeGame,
    displayMode: DisplayMode,
    windowFocused: Boolean = LocalWindowInfo.current.isWindowFocused,
) {
    val loop = remember(game) { GameLoop(game) }

    // Losing focus - to another window, or in a browser to another tab - is these hosts' onPause:
    // it pauses the run, as Android's does, since nobody is at the controls. It also drops anything
    // held, because the key-up goes to whatever has focus now, and the bat would otherwise fly on a
    // key nobody is pressing. Coming back is their onResume, which leaves a paused run paused.
    LaunchedEffect(windowFocused) {
        if (windowFocused) {
            game.currentScreen?.resume()
        } else {
            game.controlHandler.releaseAll()
            game.currentScreen?.pause()
        }
    }

    // Claimed as soon as the surface exists, and again whenever the window is handed focus back,
    // because the scene's focus owner does not always survive the round trip.
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(game, windowFocused) {
        if (windowFocused) focusRequester.requestFocus()
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // A window dragged to another shape is refitted, the same as a phone's screen is.
        val fit = remember(game, displayMode, constraints.maxWidth, constraints.maxHeight) {
            FrameFit.of(
                displayMode,
                game.frameBufferWidth,
                game.frameBufferHeight,
                constraints.maxWidth,
                constraints.maxHeight,
            )
        }
        val ambientBars = remember(game) { AmbientBars() }

        var frameTrigger by remember { mutableIntStateOf(0) }

        LaunchedEffect(game) {
            while (true) {
                withFrameNanos { loop.frame(it) }
                frameTrigger++
            }
        }

        Canvas(
            modifier = Modifier
                .fillMaxSize()
                // The game surface owns focus for as long as it is on screen. Without this the
                // scene can sit with no focus owner at all (a click on a Compose button does not
                // take focus), and as Compose routes keys through focus, they reach nobody even
                // though the window is plainly in the foreground.
                .focusRequester(focusRequester)
                .focusable()
                // Handled here rather than left to bubble up to the window, so the keys the game
                // claims are consumed before Compose can read them as focus traversal: unclaimed,
                // the arrows move focus instead of the bat.
                .onKeyEvent(game.controlHandler::onComposeKeyEvent)
                .pointerInput(fit) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent()
                            game.controlHandler.onComposePointerUse(event)
                            game.touchHandler.onComposePointerEvent(event, fit)
                        }
                    }
                }
        ) {
            // Reading frameTrigger is what makes Compose redraw once per game frame.
            @Suppress("UNUSED_VARIABLE")
            val trigger = frameTrigger

            drawGameFrame(
                game.graphics,
                fit,
                ambientBars.takeIf { displayMode == DisplayMode.AMBIENT },
            )
        }
    }
}
