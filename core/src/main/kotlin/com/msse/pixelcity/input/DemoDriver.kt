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
    private var jammed = false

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
            time < 10.0f -> {
                val leg = (time / 3.5f).toInt() % 4
                val dir = when (leg) {
                    0 -> floatArrayOf(1f, 0f)
                    1 -> floatArrayOf(0f, 1f)
                    2 -> floatArrayOf(-1f, 0f)
                    else -> floatArrayOf(0f, -1f)
                }
                c.forceMove(dir[0], dir[1])
            }
            time < 12.0f -> {
                if (!jammed) {
                    jammed = true
                    screen.demoJam()
                }
                // steer out sideways: the car must not stay wedged
                c.forceMove(1f, 0.25f)
            }
            time < 16f -> {
                val leg = (time / 3.5f).toInt() % 4
                val dir = when (leg) {
                    0 -> floatArrayOf(1f, 0f)
                    1 -> floatArrayOf(0f, 1f)
                    2 -> floatArrayOf(-1f, 0f)
                    else -> floatArrayOf(0f, -1f)
                }
                c.forceMove(dir[0], dir[1])
            }
            time < 16.4f -> c.forceMove(0f, 0f)
            time < 16.6f -> {
                c.forceMove(0f, 0f)
                if (screen.driving) c.pressButton()
            }
            time < 19f -> c.forceMove(0f, -0.8f)
            else -> c.forceMove(0f, 0f)
        }
    }
}
