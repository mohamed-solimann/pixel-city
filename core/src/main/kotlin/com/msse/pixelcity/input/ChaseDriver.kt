package com.msse.pixelcity.input

import com.msse.pixelcity.screens.GameScreen

/**
 * Scripted GTA-2 style demo: drive east through the people standing in the
 * lane, then keep driving and turning so the police chase has somewhere to go.
 */
class ChaseDriver(private val screen: GameScreen) {

    private var time = 0f

    fun update(dt: Float) {
        time += dt
        val c = screen.controls
        when {
            time < 0.4f -> c.forceMove(0f, 0f)
            time < 6.5f -> c.forceMove(1f, 0f)
            time < 9.5f -> c.forceMove(0f, 1f)
            time < 13.0f -> c.forceMove(1f, 0f)
            time < 16.0f -> c.forceMove(0f, -1f)
            else -> c.forceMove(1f, 0f)
        }
    }
}
