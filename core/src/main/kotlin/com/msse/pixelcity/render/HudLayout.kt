package com.msse.pixelcity.render

import kotlin.math.hypot
import kotlin.math.min

/** Screen-space placement of the touch controls, recalculated on resize. */
class HudLayout(width: Float, height: Float) {

    val unit = min(width, height)

    val joyRadius = unit * 0.13f
    val joyRestX = unit * 0.24f
    val joyRestY = unit * 0.26f

    val buttonRadius = unit * 0.115f
    val buttonX = width - unit * 0.20f
    val buttonY = unit * 0.24f

    val muteX = width - unit * 0.075f
    val muteY = height - unit * 0.075f
    val muteRadius = unit * 0.045f

    fun inButton(x: Float, y: Float): Boolean =
        hypot(x - buttonX, y - buttonY) < buttonRadius * 1.25f

    fun inMute(x: Float, y: Float): Boolean =
        hypot(x - muteX, y - muteY) < muteRadius * 1.6f
}
