package com.msse.pixelcity.input

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.Input
import com.badlogic.gdx.InputAdapter
import com.msse.pixelcity.render.HudLayout
import kotlin.math.hypot
import kotlin.math.min

/**
 * Touch and keyboard input.
 *
 * Touch: the joystick appears wherever the thumb lands (left of the action
 * button); the action button sits bottom-right and reports a single tap per
 * press. A short tap that does not drag counts as "tap here", used to get into
 * a nearby car.
 */
class Controls : InputAdapter() {

    var layout: HudLayout? = null

    var moveX = 0f
        private set
    var moveY = 0f
        private set
    var magnitude = 0f
        private set

    var joyActive = false
        private set
    var originX = 0f
        private set
    var originY = 0f
        private set
    var knobX = 0f
        private set
    var knobY = 0f
        private set

    var buttonTapped = false
    var muteTapped = false

    var tapX = 0f
        private set
    var tapY = 0f
        private set
    var tapPending = false

    private var joyPointer = -1
    private var buttonPointer = -1
    private var downAt = 0f
    private var travelled = 0f
    private val keys = BooleanArray(4)

    fun poll() {
        if (joyActive) return
        var kx = 0f
        var ky = 0f
        if (keys[0]) ky += 1f
        if (keys[1]) ky -= 1f
        if (keys[2]) kx -= 1f
        if (keys[3]) kx += 1f
        if (kx != 0f || ky != 0f) {
            val len = hypot(kx, ky)
            moveX = kx / len
            moveY = ky / len
            magnitude = 1f
        } else {
            moveX = 0f
            moveY = 0f
            magnitude = 0f
        }
    }

    fun forceMove(x: Float, y: Float) {
        moveX = x
        moveY = y
        magnitude = min(1f, hypot(x, y))
    }

    fun pressButton() {
        buttonTapped = true
    }

    override fun touchDown(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        val y = Gdx.graphics.height.toFloat() - screenY
        val l = layout ?: return false
        if (l.inMute(screenX.toFloat(), y)) {
            muteTapped = true
            return true
        }
        if (l.inButton(screenX.toFloat(), y)) {
            buttonPointer = pointer
            buttonTapped = true
            return true
        }
        if (joyPointer != -1) return false
        joyPointer = pointer
        joyActive = true
        originX = screenX.toFloat()
        originY = y
        knobX = originX
        knobY = originY
        downAt = 0f
        travelled = 0f
        updateJoy()
        return true
    }

    override fun touchDragged(screenX: Int, screenY: Int, pointer: Int): Boolean {
        if (pointer != joyPointer) return false
        val y = Gdx.graphics.height.toFloat() - screenY
        val l = layout ?: return false
        var dx = screenX - originX
        var dy = y - originY
        val len = hypot(dx, dy)
        val max = l.joyRadius
        if (len > max) {
            dx = dx / len * max
            dy = dy / len * max
        }
        knobX = originX + dx
        knobY = originY + dy
        travelled = maxOf(travelled, len)
        updateJoy()
        return true
    }

    override fun touchUp(screenX: Int, screenY: Int, pointer: Int, button: Int): Boolean {
        if (pointer == buttonPointer) {
            buttonPointer = -1
            return true
        }
        if (pointer != joyPointer) return false
        val y = Gdx.graphics.height.toFloat() - screenY
        if (downAt < 0.32f && travelled < 18f) {
            tapX = screenX.toFloat()
            tapY = y
            tapPending = true
        }
        releaseJoy()
        return true
    }

    private fun releaseJoy() {
        joyPointer = -1
        joyActive = false
        moveX = 0f
        moveY = 0f
        magnitude = 0f
    }

    private fun updateJoy() {
        val l = layout ?: return
        val dx = knobX - originX
        val dy = knobY - originY
        val len = hypot(dx, dy)
        magnitude = min(1f, len / l.joyRadius)
        if (len > 0.0001f) {
            moveX = dx / len * magnitude
            moveY = dy / len * magnitude
        } else {
            moveX = 0f
            moveY = 0f
        }
    }

    override fun keyDown(keycode: Int): Boolean {
        when (keycode) {
            Input.Keys.W, Input.Keys.UP -> keys[0] = true
            Input.Keys.S, Input.Keys.DOWN -> keys[1] = true
            Input.Keys.A, Input.Keys.LEFT -> keys[2] = true
            Input.Keys.D, Input.Keys.RIGHT -> keys[3] = true
            Input.Keys.E, Input.Keys.SPACE, Input.Keys.ENTER -> buttonTapped = true
            else -> return false
        }
        return true
    }

    override fun keyUp(keycode: Int): Boolean {
        when (keycode) {
            Input.Keys.W, Input.Keys.UP -> keys[0] = false
            Input.Keys.S, Input.Keys.DOWN -> keys[1] = false
            Input.Keys.A, Input.Keys.LEFT -> keys[2] = false
            Input.Keys.D, Input.Keys.RIGHT -> keys[3] = false
            else -> return false
        }
        return true
    }

    fun tickTime(dt: Float) {
        downAt += dt
    }
}
