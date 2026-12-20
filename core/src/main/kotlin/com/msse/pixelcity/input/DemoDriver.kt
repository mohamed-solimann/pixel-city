package com.msse.pixelcity.input

import com.msse.pixelcity.screens.GameScreen

/**
 * Scripted play used to capture gameplay video and screenshots without a human
 * at the controls: walk to the parked car, get in, drive along the road, get
 * out and walk again.
 */
class DemoDriver(private val screen: GameScreen) {

    var time = 0f
        private set
    private var crashed = false

    fun update(dt: Float) {
        time += dt
        val c: Controls = screen.controls

        when {
            time < 0.7f -> c.forceMove(0.9f, 0.75f)
            time < 0.9f -> c.forceMove(0f, 0f)
            time < 1.0f -> {
                c.forceMove(0f, 0f)
                if (!screen.driving) screen.demoEnterCar()
            }
            time < 8.0f -> {
                val lane = screen.demoLaneY()
                val car = screen.playerCar()
                val correction = if (car == null) 0f else ((lane - car.y) * 0.10f).coerceIn(-0.7f, 0.7f)
                c.forceMove(1f, correction)
            }
            time < 8.2f -> {
                if (!crashed) {
                    crashed = true
                    screen.demoCollision()
                }
                c.forceMove(1f, 0f)
            }
            time < 24f -> {
                val lane = screen.demoLaneY()
                val car = screen.playerCar()
                val correction = if (car == null) 0f else ((lane - car.y) * 0.10f).coerceIn(-0.7f, 0.7f)
                c.forceMove(1f, correction)
            }
            time < 24.4f -> c.forceMove(0f, 0f)
            time < 24.6f -> {
                c.forceMove(0f, 0f)
                if (screen.driving) c.pressButton()
            }
            time < 27f -> c.forceMove(0f, -0.8f)
            else -> c.forceMove(0f, 0f)
        }
    }
}
