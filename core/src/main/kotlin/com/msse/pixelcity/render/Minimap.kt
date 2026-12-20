package com.msse.pixelcity.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Pixmap
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.utils.Disposable
import com.msse.pixelcity.world.CityMap

/**
 * A minimap of the whole city, rendered once into a texture and then drawn
 * small with a live marker for the player.
 */
class Minimap(private val map: CityMap) : Disposable {

    private val size = map.tiles
    private val texture: Texture
    private val frame = Color(0.09f, 0.09f, 0.13f, 0.82f)

    init {
        val pm = Pixmap(size, size, Pixmap.Format.RGBA8888)
        for (ty in 0 until size) {
            for (tx in 0 until size) {
                val name = map.spriteAt(tx, ty) ?: "grass"
                val color = when {
                    name.startsWith("road") -> Color(0.20f, 0.21f, 0.25f, 1f)
                    name.startsWith("cross") -> Color(0.34f, 0.35f, 0.38f, 1f)
                    name.startsWith("walk") -> Color(0.62f, 0.60f, 0.56f, 1f)
                    else -> Color(0.24f, 0.42f, 0.24f, 1f)
                }
                pm.setColor(color)
                // pixmap y is top-down, same as our tile rows
                pm.drawPixel(tx, ty)
            }
        }
        // buildings on top
        for (b in map.buildings) {
            val x0 = (b.x / map.tile).toInt()
            val x1 = ((b.x + b.width) / map.tile).toInt()
            val y0 = ((map.world - (b.y + b.height)) / map.tile).toInt()
            val y1 = ((map.world - b.y) / map.tile).toInt()
            pm.setColor(0.42f, 0.40f, 0.46f, 1f)
            pm.fillRectangle(x0, y0, (x1 - x0).coerceAtLeast(1), (y1 - y0).coerceAtLeast(1))
        }
        texture = Texture(pm)
        texture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
        pm.dispose()
    }

    /** Draws the map at (x, y) with the given edge length, plus the player marker. */
    fun draw(batch: SpriteBatch, ui: UiTextures, x: Float, y: Float, edge: Float, playerX: Float, playerY: Float, playerAngle: Float, driving: Boolean) {
        batch.setColor(frame)
        val pad = edge * 0.05f
        batch.draw(ui.roundRect, x - pad, y - pad, edge + pad * 2f, edge + pad * 2f)
        batch.setColor(1f, 1f, 1f, 0.95f)
        batch.draw(texture, x, y, edge, edge)

        val px = x + (playerX / map.world) * edge
        val py = y + (playerY / map.world) * edge
        batch.setColor(if (driving) Color(1f, 0.82f, 0.3f, 1f) else Color(0.35f, 0.9f, 0.9f, 1f))
        val dot = edge * 0.035f
        batch.draw(ui.pixel, px - dot, py - dot, dot * 2f, dot * 2f)
        batch.setColor(1f, 1f, 1f, 1f)
    }

    override fun dispose() {
        texture.dispose()
    }
}
