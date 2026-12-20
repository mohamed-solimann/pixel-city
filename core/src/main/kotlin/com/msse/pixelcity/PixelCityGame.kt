package com.msse.pixelcity

import com.badlogic.gdx.Game
import com.msse.pixelcity.screens.GameScreen

/**
 * Pixel City — a top-down pixel-art city you can walk around and drive in.
 *
 * Entry point shared by the Android and desktop launchers. Pass `demo = true`
 * to start the scripted attract mode (used for capturing video).
 */
class PixelCityGame(
    private val demo: Boolean = false,
    private val captureDir: String? = null
) : Game() {

    override fun create() {
        setScreen(GameScreen(demo, captureDir))
    }
}
