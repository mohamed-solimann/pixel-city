package com.msse.pixelcity.entities

/** A city pedestrian walking from one place to another. */
class Pedestrian {
    var x = 0f
    var y = 0f
    var dir = "down"
    var frame = 0
    var anim = 0f
    var speed = 30f

    /** Index into the archetype list: decides which sprite set this person uses. */
    var archetype = 0

    var targetX = 0f
    var targetY = 0f
    var hasTarget = false

    /** Where this person is heading right now, in world units. */
    var destX = 0f
    var destY = 0f

    /** Seconds left standing still after arriving. */
    var dwell = 0f

    /** Seconds left being thrown by a car. */
    var knock = 0f

    /** Seconds left lying on the ground after being hit. */
    var down = 0f

    var vx = 0f
    var vy = 0f

    /** Killed by a car: the body stays on the ground for good. */
    var dead = false

    /** How far the body spins while it is thrown. */
    var spin = 0f
}
