package com.msse.pixelcity.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.utils.Disposable
import kotlin.math.sqrt

/**
 * Small runtime-generated textures for the HUD and shadows, so the game does
 * not need extra image files for simple shapes.
 */
class UiTextures : Disposable {

    val pixel: Texture = Texture(1, 1, Pixmap.Format.RGBA8888).apply {
        val pm = Pixmap(1, 1, Pixmap.Format.RGBA8888)
        pm.setColor(Color.WHITE)
        pm.fill()
        draw(pm, 0, 0)
        pm.dispose()
    }

    /** Soft round shadow used under cars and the player. */
    val shadow: Texture = ellipse(64, 32, 0.30f)

    /** Filled circle, white, for joystick parts. */
    val disc: Texture = circle(256, 1.0f, 1.0f)

    /** Ring (annulus), white. */
    val ring: Texture = circle(256, 0.86f, 1.0f)

    /** Rounded square, white, stretched to the button size. */
    val roundRect: Texture = roundRect(256, 256, 62)

    private fun ellipse(w: Int, h: Int, alpha: Float): Texture {
        val pm = Pixmap(w, h, Pixmap.Format.RGBA8888)
        pm.setColor(0f, 0f, 0f, 0f)
        pm.fill()
        val cx = w / 2f
        val cy = h / 2f
        for (y in 0 until h) {
            for (x in 0 until w) {
                val dx = (x + 0.5f - cx) / cx
                val dy = (y + 0.5f - cy) / cy
                val d = sqrt(dx * dx + dy * dy)
                if (d <= 1f) {
                    val a = alpha * (1f - d * d).coerceIn(0f, 1f)
                    pm.setColor(0f, 0f, 0f, a)
                    pm.drawPixel(x, y)
                }
            }
        }
        val tex = Texture(pm)
        pm.dispose()
        tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        return tex
    }

    private fun circle(size: Int, inner: Float, outer: Float): Texture {
        val pm = Pixmap(size, size, Pixmap.Format.RGBA8888)
        pm.setColor(0f, 0f, 0f, 0f)
        pm.fill()
        val c = size / 2f
        val rOuter = c
        for (y in 0 until size) {
            for (x in 0 until size) {
                val dx = x + 0.5f - c
                val dy = y + 0.5f - c
                val d = sqrt(dx * dx + dy * dy) / rOuter
                if (d <= outer) {
                    val a = if (d < inner) 0f else ((outer - d) * rOuter).coerceIn(0f, 1f)
                    pm.setColor(1f, 1f, 1f, a)
                    pm.drawPixel(x, y)
                }
            }
        }
        val tex = Texture(pm)
        pm.dispose()
        tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        return tex
    }

    private fun roundRect(w: Int, h: Int, radius: Int): Texture {
        val pm = Pixmap(w, h, Pixmap.Format.RGBA8888)
        pm.setColor(0f, 0f, 0f, 0f)
        pm.fill()
        val r = radius.toFloat()
        for (y in 0 until h) {
            for (x in 0 until w) {
                val fx = x + 0.5f
                val fy = y + 0.5f
                val dx = when {
                    fx < r -> r - fx
                    fx > w - r -> fx - (w - r)
                    else -> 0f
                }
                val dy = when {
                    fy < r -> r - fy
                    fy > h - r -> fy - (h - r)
                    else -> 0f
                }
                val d = sqrt(dx * dx + dy * dy)
                if (d <= r) {
                    val a = (r - d).coerceIn(0f, 1f)
                    pm.setColor(1f, 1f, 1f, a)
                    pm.drawPixel(x, y)
                }
            }
        }
        val tex = Texture(pm)
        pm.dispose()
        tex.setFilter(Texture.TextureFilter.Linear, Texture.TextureFilter.Linear)
        return tex
    }

    override fun dispose() {
        pixel.dispose()
        shadow.dispose()
        disc.dispose()
        ring.dispose()
        roundRect.dispose()
    }
}
