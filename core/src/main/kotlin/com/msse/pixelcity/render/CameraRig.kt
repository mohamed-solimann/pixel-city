package com.msse.pixelcity.render

import com.badlogic.gdx.graphics.OrthographicCamera
import com.msse.pixelcity.GameConfig
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.round

/**
 * Keeps the camera on the player (or the car being driven), zoomed so roughly
 * [GameConfig.TILES_VISIBLE] tiles fit across the screen, and never shows the
 * world edge.
 *
 * The zoom factor is an integer number of screen pixels per art pixel, which is
 * what keeps the pixel art crisp instead of blurry.
 */
class CameraRig(private val cam: OrthographicCamera) {

    var zoom = 1
        private set

    fun resize(width: Int, height: Int) {
        zoom = max(1, floor(width / GameConfig.VIEW_WIDTH).toInt())
        cam.viewportWidth = width.toFloat() / zoom
        cam.viewportHeight = height.toFloat() / zoom
        cam.update()
    }

    fun follow(targetX: Float, targetY: Float, lookX: Float, lookY: Float, dt: Float, world: Float) {
        val vw = cam.viewportWidth
        val vh = cam.viewportHeight

        var tx = targetX + lookX - vw / 2f
        var ty = targetY + lookY - vh / 2f

        tx = if (world < vw) (world - vw) / 2f else max(0f, min(world - vw, tx))
        ty = if (world < vh) (world - vh) / 2f else max(0f, min(world - vh, ty))

        val k = 1f - 0.0008f.toDouble().pow(dt.toDouble()).toFloat()
        cam.position.x += (tx + vw / 2f - cam.position.x) * k
        cam.position.y += (ty + vh / 2f - cam.position.y) * k

        // snap to whole art pixels so sprites never land on a half pixel
        cam.position.x = round(cam.position.x * zoom) / zoom
        cam.position.y = round(cam.position.y * zoom) / zoom
        cam.update()
    }

    fun snapTo(x: Float, y: Float) {
        cam.position.set(x, y, 0f)
        cam.update()
    }

    private fun min(a: Float, b: Float) = if (a < b) a else b
}
