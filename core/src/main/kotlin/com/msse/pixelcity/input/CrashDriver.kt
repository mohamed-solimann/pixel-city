package com.msse.pixelcity.input

import com.msse.pixelcity.screens.GameScreen

/**
 * Scripted run for the crash clip: drive into a traffic light so it breaks,
 * then into a car, then off the road.
 */
class CrashDriver(private val screen: GameScreen) {

    private var time = 0f

    fun update(dt: Float) {
        time += dt
        val c = screen.controls
        when {
            time < 0.5f -> c.forceMove(0f, 0f)
            time < 2.6f -> c.forceMove(0f, 1f)      // north, into the pole
            time < 3.0f -> c.forceMove(0f, 0f)
            time < 5.2f -> c.forceMove(0f, 1f)      // on into the parked car
            time < 5.6f -> c.forceMove(0f, 0f)
            time < 7.4f -> c.forceMove(-1f, 0f)     // turn west across the road
            time < 9.0f -> c.forceMove(0f, -1f)     // then south, off the kerb
            else -> c.forceMove(0f, 0f)
        }
    }
}
