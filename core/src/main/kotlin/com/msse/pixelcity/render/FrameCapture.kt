package com.msse.pixelcity.render

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.files.FileHandle
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.PixmapIO
import com.badlogic.gdx.utils.ScreenUtils

/**
 * Writes PNG frames of what is on screen, then quits. Used to capture
 * screenshots and gameplay video from the desktop build without a recorder.
 */
class FrameCapture(
    private val dir: String,
    private val interval: Float,
    private val quitAfter: Float
) {
    private var timer = 0f
    private var elapsed = 0f
    private var index = 0

    fun update(dt: Float) {
        elapsed += dt
        timer += dt
        if (timer >= interval) {
            timer = 0f
            grab()
        }
        if (elapsed >= quitAfter) Gdx.app.exit()
    }

    private fun grab() {
        val w = Gdx.graphics.backBufferWidth
        val h = Gdx.graphics.backBufferHeight
        val pm: Pixmap = ScreenUtils.getFrameBufferPixmap(0, 0, w, h)
        val folder = FileHandle(dir)
        folder.mkdirs()
        PixmapIO.writePNG(folder.child("frame-" + index.toString().padStart(4, '0') + ".png"), pm)
        pm.dispose()
        index++
    }
}
