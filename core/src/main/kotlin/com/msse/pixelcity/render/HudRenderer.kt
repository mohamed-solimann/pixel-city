package com.msse.pixelcity.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.GlyphLayout
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.msse.pixelcity.assets.Atlas
import kotlin.math.abs

/**
 * On-screen controls and hints.
 *
 * The joystick floats: it appears where the thumb lands. The action button is
 * a pixel-art plate with the car or person sprite on it, and it glows when a
 * car is close enough to get into.
 */
class HudRenderer(private val atlas: Atlas, private val ui: UiTextures, font: BitmapFont) {

    private val text = font
    private val layoutGlyph = GlyphLayout()
    private val white = Color(1f, 1f, 1f, 1f)
    private val ink = Color(0.11f, 0.11f, 0.15f, 1f)
    private val accent = Color(0.22f, 0.85f, 0.85f, 1f)
    private val dim = Color(0.75f, 0.75f, 0.85f, 0.45f)

    fun render(
        batch: SpriteBatch,
        cam: OrthographicCamera,
        layout: HudLayout,
        joyActive: Boolean,
        joyOriginX: Float,
        joyOriginY: Float,
        joyKnobX: Float,
        joyKnobY: Float,
        driving: Boolean,
        carNear: Boolean,
        hint: String,
        hintAlpha: Float
    ) {
        batch.projectionMatrix = cam.combined
        batch.begin()

        // ---- joystick
        val ox = if (joyActive) joyOriginX else layout.joyRestX
        val oy = if (joyActive) joyOriginY else layout.joyRestY
        val r = layout.joyRadius
        batch.setColor(1f, 1f, 1f, if (joyActive) 0.55f else 0.30f)
        batch.draw(ui.ring, ox - r, oy - r, r * 2f, r * 2f)

        val kx = if (joyActive) joyKnobX else ox
        val ky = if (joyActive) joyKnobY else oy
        val kr = r * 0.42f
        batch.setColor(0f, 0f, 0f, 0.35f)
        batch.draw(ui.disc, kx - kr, ky - kr - 3f, kr * 2f, kr * 2f)
        batch.setColor(accent.r, accent.g, accent.b, if (joyActive) 0.95f else 0.55f)
        batch.draw(ui.disc, kx - kr, ky - kr, kr * 2f, kr * 2f)

        // ---- action button
        val bx = layout.buttonX
        val by = layout.buttonY
        val br = layout.buttonRadius

        batch.setColor(0f, 0f, 0f, 0.35f)
        batch.draw(ui.roundRect, bx - br, by - br - br * 0.12f, br * 2f, br * 2f)

        val plate = if (driving) Color(0.86f, 0.36f, 0.30f, 1f) else Color(0.18f, 0.19f, 0.26f, 1f)
        batch.setColor(if (carNear || driving) accent else Color(0.35f, 0.37f, 0.45f, 1f))
        batch.draw(ui.roundRect, bx - br, by - br, br * 2f, br * 2f)
        batch.setColor(plate)
        batch.draw(ui.roundRect, bx - br * 0.9f, by - br * 0.9f, br * 1.8f, br * 1.8f)

        val icon = if (driving) "p_down_0" else "car_red"
        val iw = atlas.width(icon)
        val ih = atlas.height(icon)
        val targetH = br * 1.05f
        val scale = targetH / ih
        val dw = iw * scale
        val dh = ih * scale
        batch.setColor(white)
        batch.draw(atlas.region(icon), bx - dw / 2f, by - dh / 2f, dw, dh)

        // ---- hint bar
        if (hint.isNotEmpty() && hintAlpha > 0.01f) {
            text.data.setScale(0.9f * (layout.unit / 420f))
            layoutGlyph.setText(text, hint)
            val pad = layout.unit * 0.035f
            val w = layoutGlyph.width + pad * 2f
            val h = layoutGlyph.height + pad * 1.2f
            val x = (cam.viewportWidth - w) / 2f
            val y = cam.viewportHeight - h - layout.unit * 0.05f
            batch.setColor(0.09f, 0.09f, 0.13f, 0.82f * hintAlpha)
            batch.draw(ui.roundRect, x, y, w, h)
            text.color = Color(0.96f, 0.95f, 1f, hintAlpha)
            text.draw(batch, layoutGlyph, x + pad, y + h - pad * 0.6f)
        }

        batch.setColor(white)
        batch.end()
    }

    fun scaleFor(unit: Float): Float = unit / 420f
}
