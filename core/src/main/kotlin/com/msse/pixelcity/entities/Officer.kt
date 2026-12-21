package com.msse.pixelcity.entities

/** A police officer on foot: chases the player and, if he is on foot, shoots. */
class Officer(var x: Float = 0f, var y: Float = 0f) {
    var speed = 96f
    var frame = 0
    var anim = 0f
    var dir = "down"
    var fireTimer = 0.6f
    var hits = 0
}
