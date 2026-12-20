package com.msse.pixelcity.assets

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.utils.Disposable
import com.badlogic.gdx.utils.JsonReader
import com.badlogic.gdx.utils.ObjectMap

/**
 * Loads the pixel-art sprite sheet plus its named rectangle table.
 *
 * The atlas is plain data (atlas.png + atlas.json), so new art can be dropped in
 * without touching game code: add a rectangle to atlas.json and reference its
 * name anywhere a sprite is drawn.
 */
class Atlas : Disposable {

    private lateinit var texture: Texture
    private lateinit var playerTexture: Texture
    private lateinit var peopleTexture: Texture
    private lateinit var propsTexture: Texture
    private lateinit var buildingsTexture: Texture
    private val regions = ObjectMap<String, TextureRegion>()
    private val sizes = ObjectMap<String, FloatArray>()

    fun load() {
        texture = Texture(Gdx.files.internal("atlas.png"))
        texture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
        val root = JsonReader().parse(Gdx.files.internal("atlas.json"))
        root.get("rects").forEach { child ->
            val a = child.asIntArray()
            val region = TextureRegion(texture, a[0], a[1], a[2], a[3])
            regions.put(child.name, region)
            sizes.put(child.name, floatArrayOf(a[2].toFloat(), a[3].toFloat()))
        }
        playerTexture = Texture(Gdx.files.internal("player.png"))
        playerTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
        JsonReader().parse(Gdx.files.internal("player.json")).get("rects").forEach { child ->
            val a = child.asIntArray()
            regions.put(child.name, TextureRegion(playerTexture, a[0], a[1], a[2], a[3]))
            sizes.put(child.name, floatArrayOf(a[2].toFloat(), a[3].toFloat()))
        }
        peopleTexture = Texture(Gdx.files.internal("people.png"))
        peopleTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
        JsonReader().parse(Gdx.files.internal("people.json")).get("rects").forEach { child ->
            val a = child.asIntArray()
            regions.put(child.name, TextureRegion(peopleTexture, a[0], a[1], a[2], a[3]))
            sizes.put(child.name, floatArrayOf(a[2].toFloat(), a[3].toFloat()))
        }
        propsTexture = Texture(Gdx.files.internal("props.png"))
        propsTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
        JsonReader().parse(Gdx.files.internal("props.json")).get("rects").forEach { child ->
            val a = child.asIntArray()
            regions.put(child.name, TextureRegion(propsTexture, a[0], a[1], a[2], a[3]))
            sizes.put(child.name, floatArrayOf(a[2].toFloat(), a[3].toFloat()))
        }
        buildingsTexture = Texture(Gdx.files.internal("buildings.png"))
        buildingsTexture.setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest)
        JsonReader().parse(Gdx.files.internal("buildings.json")).get("rects").forEach { child ->
            val a = child.asIntArray()
            regions.put(child.name, TextureRegion(buildingsTexture, a[0], a[1], a[2], a[3]))
            sizes.put(child.name, floatArrayOf(a[2].toFloat(), a[3].toFloat()))
        }
        Gdx.app.log("Atlas", "loaded ${regions.size} sprites")
    }

    fun region(name: String): TextureRegion = regions.get(name)

    fun width(name: String): Float = sizes.get(name)[0]

    fun height(name: String): Float = sizes.get(name)[1]

    fun has(name: String): Boolean = regions.containsKey(name)

    override fun dispose() {
        if (this::texture.isInitialized) texture.dispose()
        if (this::playerTexture.isInitialized) playerTexture.dispose()
        if (this::peopleTexture.isInitialized) peopleTexture.dispose()
        if (this::propsTexture.isInitialized) propsTexture.dispose()
        if (this::buildingsTexture.isInitialized) buildingsTexture.dispose()
    }
}
