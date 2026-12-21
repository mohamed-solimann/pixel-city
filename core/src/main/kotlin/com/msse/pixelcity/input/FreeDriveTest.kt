package com.msse.pixelcity.input

import com.badlogic.gdx.Gdx
import com.msse.pixelcity.screens.GameScreen
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Checks the thing he complained about: that the car turns freely, reverses,
 * drives off the road onto the pavement, and never stays stuck.
 *
 * It starts in the old wedge pose (diagonal, with a pole inside the body), then
 * reverses out, spins round, drives forward, takes a hard turn and climbs the
 * kerb. Every phase is measured, and the run ends with a summary line.
 */
class FreeDriveTest(private val screen: GameScreen) {

    private var time = 0f
    private var logAt = 0f
    private var startX = 0f
    private var startY = 0f
    private var minSpeed = 0f
    private var maxSpeed = 0f
    private var minAngle = 0f
    private var maxAngle = 0f
    private var started = false

    fun update(dt: Float) {
        time += dt
        val c = screen.controls
        val car = screen.testCar()
        if (car == null) {
            c.forceMove(0f, 0f)
            return
        }
        if (!started) {
            started = true
            startX = car.x
            startY = car.y
            minAngle = car.angle
            maxAngle = car.angle
        }
        // stick direction relative to the car's heading
        val a = car.angle
        val phase = when {
            time < 0.8f -> 0
            time < 2.4f -> 1        // reverse
            time < 3.4f -> 2        // spin round
            time < 5.0f -> 3        // forward
            time < 6.6f -> 4        // hard left while moving
            time < 9.0f -> 5        // forward, off the road
            else -> 6
        }
        when (phase) {
            0 -> c.forceMove(0f, 0f)
            1 -> c.forceMove(-cos(a), -sin(a))          // stick behind: reverse
            2 -> c.forceMove(-sin(a), cos(a))           // stick to the side: turn
            3 -> c.forceMove(cos(a), sin(a))            // stick ahead: drive
            4 -> c.forceMove(cos(a) - sin(a), sin(a) + cos(a))
            5 -> c.forceMove(cos(a), sin(a))
            else -> {
                c.forceMove(0f, 0f)
                val moved = hypot(car.x - startX, car.y - startY)
                val turned = maxAngle - minAngle
                println("FREEDRIVE DONE moved=" + moved + " reversed=" + (minSpeed < -5f) +
                    " turnedRadians=" + turned + " end=(" + car.x + "," + car.y + ")")
                Gdx.app.exit()
                return
            }
        }
        minSpeed = minOf(minSpeed, car.speed)
        maxSpeed = maxOf(maxSpeed, car.speed)
        minAngle = minOf(minAngle, car.angle)
        maxAngle = maxOf(maxAngle, car.angle)

        logAt += dt
        if (logAt >= 0.6f) {
            logAt = 0f
            println("FREEDRIVE t=" + time + " phase=" + phase + " pos=(" + car.x + "," + car.y +
                ") angle=" + car.angle + " speed=" + car.speed +
                " moved=" + hypot(car.x - startX, car.y - startY))
        }
    }
}
