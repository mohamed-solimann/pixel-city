package com.msse.pixelcity.entities

import com.badlogic.gdx.graphics.Color

/** A city pedestrian walking the pavements. */
class Pedestrian {
    var x = 0f
    var y = 0f
    var dir = "down"
    var frame = 0
    var anim = 0f
    var speed = 30f
    var tint = Color.WHITE
    var targetX = 0f
    var targetY = 0f
    var hasTarget = false
    var wait = 0f
}
