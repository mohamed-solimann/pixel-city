package com.msse.pixelcity.desktop

import com.badlogic.gdx.backends.lwjgl3.Lwjgl3Application
import com.badlogic.gdx.backends.lwjgl3.Lwjgl3ApplicationConfiguration
import com.msse.pixelcity.PixelCityGame

/**
 * Desktop build, used for quick testing and for capturing screenshots and
 * gameplay video. Pass `--demo` for the scripted attract mode.
 */
object DesktopLauncher {
    @JvmStatic
    fun main(args: Array<String>) {
        val config = Lwjgl3ApplicationConfiguration()
        config.setTitle("Pixel City")
        config.setWindowedMode(1280, 720)
        config.useVsync(true)
        config.setForegroundFPS(60)
        config.setBackBufferConfig(8, 8, 8, 8, 16, 0, 4)
        Lwjgl3Application(PixelCityGame(args.contains("--demo"), System.getenv("PIXELCITY_CAPTURE")), config)
    }
}
