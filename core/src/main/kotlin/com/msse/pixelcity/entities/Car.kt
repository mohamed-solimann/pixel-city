package com.msse.pixelcity.entities

import kotlin.math.PI

/**
 * A car in the world, either driven by the traffic AI or by the player.
 *
 * Position is the body centre in y-up world units. `i`/`j` is the intersection
 * the car last left, `ti`/`tj` the one it is driving toward.
 */
class Car(var sprite: String, var w: Float, var h: Float) {
    var i = 0
    var j = 0
    var dir = Dir.E
    var ti = 0
    var tj = 0
    var x = 0f
    var y = 0f
    var base = 0f
    var speed = 0f
    var driver = false
    var angle = 0f
    var still = 0f

    /** Seconds left of a crash pause: the car is stopped and shaking off the hit. */
    var bump = 0f

    /** A police car: drawn with a flashing light bar. */
    var police = false

    /** Heading change queued at the next intersection, in radians. */
    var turn = 0f
}

/**
 * Cardinal directions in grid space (di/dj, row index counted from the top of
 * the map) and world space (dx/dy, y-up).
 *
 * `off` is the lane offset from the road centre line: right-hand traffic, so
 * northbound cars keep to the east side of the road.
 */
enum class Dir(
    val di: Int,
    val dj: Int,
    val dx: Float,
    val dy: Float,
    val perpendicularX: Boolean,
    val off: Float,
    val angle: Float
) {
    N(0, -1, 0f, 1f, true, 16f, (PI / 2).toFloat()),
    S(0, 1, 0f, -1f, true, -16f, (-PI / 2).toFloat()),
    E(1, 0, 1f, 0f, false, -16f, 0f),
    W(-1, 0, -1f, 0f, false, 16f, PI.toFloat());

    val opposite: Dir
        get() = when (this) {
            N -> S
            S -> N
            E -> W
            W -> E
        }
}
