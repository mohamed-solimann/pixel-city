package com.msse.pixelcity.input

import com.badlogic.gdx.Gdx
import com.msse.pixelcity.screens.GameScreen
import kotlin.math.hypot

/**
 * Reproduces the reported freeze and drives out of it: the car is placed in his
 * exact pose (diagonal on a crossing, sitting over a traffic light pole) and the
 * test tries every direction in turn, printing what the car actually does.
 *
 * Enabled with PIXELCITY_STUCK=1, so the normal build never runs it.
 */
class StuckTest(private val screen: GameScreen) {

    // Grid driving turns only at an intersection, so each direction is held
    // long enough to reach one: 3.6s at ~190px/s covers a 320px block.
    private val dirs = arrayOf(
        floatArrayOf(1f, 0f), floatArrayOf(1f, 0f),
        floatArrayOf(0f, 1f), floatArrayOf(0f, 1f),
        floatArrayOf(-1f, 0f), floatArrayOf(-1f, 0f),
        floatArrayOf(0f, -1f), floatArrayOf(0f, -1f)
    )
    private var time = 0f
    private var seg = -1
    private var segStartX = 0f
    private var segStartY = 0f
    private var logAt = 0f
    private var escaped = false

    fun update(dt: Float) {
        time += dt
        val controls = screen.controls
        val car = screen.testCar()
        if (car == null) {
            controls.forceMove(0f, 0f)
            return
        }
        val index = ((time - 0.6f) / 1.8f).toInt()
        if (index < 0) {
            controls.forceMove(0f, 0f)
            return
        }
        if (index >= dirs.size) {
            println("STUCK DONE escaped=$escaped end=(" + car.x + "," + car.y + ")")
            controls.forceMove(0f, 0f)
            Gdx.app.exit()
            return
        }
        if (index != seg) {
            seg = index
            segStartX = car.x
            segStartY = car.y
            println("STUCK seg=$seg start=(" + car.x + "," + car.y + ") angle=" + car.angle)
        }
        controls.forceMove(dirs[index][0], dirs[index][1])

        if (hypot(car.x - segStartX, car.y - segStartY) > 40f) escaped = true
        logAt += dt
        if (logAt >= 0.6f) {
            logAt = 0f
            val moved = hypot(car.x - segStartX, car.y - segStartY)
            println("STUCK t=" + time + " seg=$seg pos=(" + car.x + "," + car.y + ") speed=" + car.speed + " moved=" + moved)
        }
    }
}
