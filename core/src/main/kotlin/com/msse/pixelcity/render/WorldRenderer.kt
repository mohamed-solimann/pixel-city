package com.msse.pixelcity.render

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.TextureRegion
import com.badlogic.gdx.graphics.OrthographicCamera
import com.badlogic.gdx.graphics.g2d.SpriteBatch
import com.badlogic.gdx.math.MathUtils
import com.msse.pixelcity.GameConfig
import com.msse.pixelcity.assets.Atlas
import com.msse.pixelcity.entities.Car
import com.msse.pixelcity.entities.Dir
import com.msse.pixelcity.entities.Officer
import com.msse.pixelcity.entities.Pedestrian
import com.msse.pixelcity.entities.Player
import com.msse.pixelcity.world.CityMap
import com.msse.pixelcity.world.Light
import com.msse.pixelcity.world.Prop
import com.msse.pixelcity.world.Signals
import com.msse.pixelcity.world.TrafficSystem
import kotlin.math.ceil
import kotlin.math.floor

/**
 * Draws the world: ground tiles, then everything standing on them sorted by
 * depth, then the player.
 */
class WorldRenderer(
    private val map: CityMap,
    private val atlas: Atlas,
    private val signals: Signals,
    private val ui: UiTextures
) {

    private class Item {
        var y = 0f
        var kind = 0
        var prop: Prop? = null
        var car: Car? = null
        var ped: Pedestrian? = null
    }

    private val items = ArrayList<Item>()
    private val pool = ArrayList<Item>()
    private var poolIndex = 0

    private val red = Color(0.88f, 0.29f, 0.29f, 1f)
    private val yellow = Color(0.94f, 0.75f, 0.25f, 1f)
    private val green = Color(0.35f, 0.82f, 0.42f, 1f)
    private val off = Color(0.25f, 0.25f, 0.28f, 0.85f)
    private val tint = Color(1f, 1f, 1f, 1f)
    private val pixelRegion: TextureRegion by lazy { TextureRegion(ui.pixel) }

    fun render(batch: SpriteBatch, cam: OrthographicCamera, player: Player, driving: Boolean) {
        val vw = cam.viewportWidth
        val vh = cam.viewportHeight
        val left = cam.position.x - vw / 2f
        val right = cam.position.x + vw / 2f
        val bottom = cam.position.y - vh / 2f
        val top = cam.position.y + vh / 2f

        drawGround(batch, left, right, bottom, top)
        drawDebris(batch, left, right, bottom, top)

        items.clear()
        poolIndex = 0

        for (prop in map.props) {
            if (prop.x + prop.w < left - 40 || prop.x > right + 40) continue
            if (prop.y + prop.h < bottom - 60 || prop.y > top + 60) continue
            val item = next()
            item.y = prop.y
            item.kind = 0
            item.prop = prop
            item.car = null
            items.add(item)
        }

        for (car in cars) {
            if (car.x < left - 80 || car.x > right + 80 || car.y < bottom - 80 || car.y > top + 80) continue
            val item = next()
            item.y = car.y - 12f
            item.kind = 1
            item.car = car
            item.prop = null
            items.add(item)
        }

        for (ped in pedestrians) {
            if (ped.x < left - 40 || ped.x > right + 40 || ped.y < bottom - 40 || ped.y > top + 40) continue
            val item = next()
            item.y = ped.y
            item.kind = 3
            item.prop = null
            item.car = null
            item.ped = ped
            items.add(item)
        }

        if (!driving) {
            val item = next()
            item.y = player.y
            item.kind = 2
            item.prop = null
            item.car = null
            items.add(item)
        }

        items.sortWith(comparator)

        batch.setColor(Color.WHITE)
        for (item in items) {
            when (item.kind) {
                0 -> drawProp(batch, item.prop!!)
                1 -> drawCar(batch, item.car!!)
                2 -> drawPlayer(batch, player)
                3 -> drawPedestrian(batch, item.ped!!)
            }
        }
        for (o in officers) {
            if (o.x < left - 40f || o.x > right + 40f || o.y < bottom - 40f || o.y > top + 40f) continue
            drawOfficer(batch, o)
        }
        for (shot in shots) {
            batch.setColor(1f, 0.92f, 0.45f, 0.95f)
            val dx = shot[2] - shot[0]
            val dy = shot[3] - shot[1]
            val len = kotlin.math.hypot(dx, dy).coerceAtLeast(1f)
            val steps = (len / 4f).toInt().coerceIn(1, 40)
            for (k in 0 until steps) {
                val t = k.toFloat() / steps
                batch.draw(ui.pixel, shot[0] + dx * t, shot[1] + dy * t, 3f, 3f)
            }
            batch.setColor(1f, 0.95f, 0.7f, 0.9f)
            batch.draw(ui.pixel, shot[0] - 2f, shot[1] - 2f, 6f, 6f)
        }
        batch.setColor(Color.WHITE)
    }

    /** A police officer: navy body, pale face, dark cap. */
    private fun drawOfficer(batch: SpriteBatch, o: Officer) {
        batch.setColor(0f, 0f, 0f, 0.22f)
        batch.draw(ui.shadow, o.x - 9f, o.y - 4f, 18f, 6f)
        batch.setColor(0.20f, 0.26f, 0.44f, 1f)
        batch.draw(ui.pixel, o.x - 6f, o.y, 12f, 12f)
        batch.setColor(0.12f, 0.16f, 0.30f, 1f)
        batch.draw(ui.pixel, o.x - 6f, o.y, 12f, 3f)
        batch.setColor(0.94f, 0.78f, 0.62f, 1f)
        batch.draw(ui.pixel, o.x - 4f, o.y + 12f, 8f, 7f)
        batch.setColor(0.10f, 0.12f, 0.22f, 1f)
        batch.draw(ui.pixel, o.x - 5f, o.y + 18f, 10f, 3f)
        // the walk cycle: legs swing
        val swing = if (o.frame == 1) 2f else 0f
        batch.setColor(0.16f, 0.18f, 0.26f, 1f)
        batch.draw(ui.pixel, o.x - 4f, o.y - 4f + swing, 3f, 5f)
        batch.draw(ui.pixel, o.x + 1f, o.y - 4f - swing, 3f, 5f)
        batch.setColor(Color.WHITE)
    }

    /** Cars and pedestrians are owned by their systems; the renderer only reads them. */
    var cars: List<Car> = emptyList()
    var pedestrians: List<Pedestrian> = emptyList()
    var impacts: List<TrafficSystem.Impact> = emptyList()

    /** Broken street furniture: x, y, colour index. */
    var debris: List<FloatArray> = emptyList()

    /** Police officers on foot. */
    var officers: List<Officer> = emptyList()

    /** Bullet tracers: x0, y0, x1, y1, life. */
    var shots: List<FloatArray> = emptyList()

    private val comparator = Comparator<Item> { a, b -> b.y.compareTo(a.y) }

    private fun next(): Item {
        if (poolIndex < pool.size) return pool[poolIndex++]
        val item = Item()
        pool.add(item)
        poolIndex++
        return item
    }

    private fun drawGround(batch: SpriteBatch, left: Float, right: Float, bottom: Float, top: Float) {
        val tile = GameConfig.TILE.toFloat()
        val tx0 = maxOf(0, floor(left / tile).toInt())
        val tx1 = minOf(map.tiles - 1, ceil(right / tile).toInt())
        val ty0 = maxOf(0, floor((map.world - top) / tile).toInt())
        val ty1 = minOf(map.tiles - 1, ceil((map.world - bottom) / tile).toInt())

        for (ty in ty0..ty1) {
            val y = map.tileBottom(ty)
            for (tx in tx0..tx1) {
                var name = map.spriteAt(tx, ty) ?: continue
                if (name == "grass") {
                    name = "grass" + ((tx * 7 + ty * 13) % 4)
                } else if (isRoadTile(name) && (tx * 5 + ty * 3) % 19 == 0) {
                    name = "road_manhole"
                }
                batch.draw(atlas.region(name), map.tileLeft(tx), y, tile, tile)
            }
        }
    }

    private fun isRoadTile(name: String) =
        name == "road_v_a" || name == "road_v_b" || name == "road_h_a" || name == "road_h_b"

    private fun drawProp(batch: SpriteBatch, prop: Prop) {
        if (!prop.noShadow && prop.h > 40) {
            batch.setColor(1f, 1f, 1f, 1f)
            val sw = prop.w * 0.9f
            val sh = sw * 0.34f
            batch.draw(ui.shadow, prop.x + prop.w / 2f - sw / 2f, prop.y - sh * 0.5f, sw, sh)
        }
        batch.draw(atlas.region(prop.sprite), prop.x, prop.y, prop.w, prop.h)
        if (prop.signalI >= 0) drawLenses(batch, prop)
    }

    private fun drawLenses(batch: SpriteBatch, prop: Prop) {
        val ns = signals.northSouth(prop.signalI, prop.signalJ)
        val ew = signals.eastWest(prop.signalI, prop.signalJ)
        val state = if (prop.signalNs) ns else ew
        val lens = floatArrayOf(12.5f, 8f, 12.5f, 17f, 12.5f, 26f)
        val colors = arrayOf(red, yellow, green)
        val active = when (state) {
            Light.RED -> 0
            Light.YELLOW -> 1
            Light.GREEN -> 2
        }
        for (i in 0..2) {
            val cx = prop.x + lens[i * 2] - 2.5f
            val cy = prop.y + prop.h - lens[i * 2 + 1] - 2.5f
            batch.setColor(if (i == active) colors[i] else off)
            batch.draw(ui.pixel, cx, cy, 5f, 5f)
        }
        batch.setColor(Color.WHITE)
    }

    private fun drawCar(batch: SpriteBatch, car: Car) {
        batch.setColor(1f, 1f, 1f, 1f)
        val sw = car.w * 1.15f
        val sh = sw * 0.42f
        batch.draw(ui.shadow, car.x - sw / 2f, car.y - car.h / 2f + 4f, sw, sh)

        val rotation = MathUtils.radiansToDegrees * car.angle - 90f
        if (car.police) {
            // a police car: blue body stripe, white doors, and a light bar on the roof
            batch.setColor(0.16f, 0.30f, 0.72f, 1f)
            batch.draw(
                pixelRegion,
                car.x - car.w / 2f, car.y - car.h * 0.16f,
                car.w / 2f, car.h * 0.16f,
                car.w, car.h * 0.32f,
                1f, 1f, rotation
            )
            val flash = ((System.currentTimeMillis() / 180L) % 2L) == 0L
            batch.setColor(if (flash) Color(0.98f, 0.24f, 0.22f, 1f) else Color(0.25f, 0.48f, 1f, 1f))
            batch.draw(
                pixelRegion,
                car.x - 7f, car.y + car.h * 0.22f,
                7f, 2f,
                14f, 4f,
                1f, 1f, rotation
            )
            batch.setColor(Color.WHITE)
        }
        batch.draw(
            atlas.region(car.sprite),
            car.x - car.w / 2f, car.y - car.h / 2f,
            car.w / 2f, car.h / 2f,
            car.w, car.h,
            1f, 1f,
            rotation
        )
    }

    private fun drawDebris(batch: SpriteBatch, left: Float, right: Float, bottom: Float, top: Float) {
        for (d in debris) {
            val x = d[0]
            val y = d[1]
            if (x < left - 24f || x > right + 24f || y < bottom - 24f || y > top + 24f) continue
            val kind = d[2].toInt()
            batch.setColor(
                when (kind) {
                    0 -> Color(0.34f, 0.34f, 0.37f, 1f)
                    1 -> Color(0.52f, 0.49f, 0.42f, 1f)
                    else -> Color(0.72f, 0.70f, 0.60f, 1f)
                }
            )
            for (k in 0 until 5) {
                val ox = ((k * 7) % 13) - 6f
                val oy = ((k * 5) % 11) - 5f
                batch.draw(ui.pixel, x + ox, y + oy, 4f, 4f)
            }
        }
        batch.setColor(Color.WHITE)
    }

    private fun drawImpacts(batch: SpriteBatch) {
        for (impact in impacts) {
            val t = 1f - impact.life / 0.5f
            val size = 10f + t * 34f
            batch.setColor(1f, 0.85f, 0.35f, (1f - t) * 0.9f)
            batch.draw(ui.ring, impact.x - size / 2f, impact.y - size / 2f, size, size)
        }
        batch.setColor(Color.WHITE)
    }

    private fun drawPedestrian(batch: SpriteBatch, ped: Pedestrian) {
        val archetype = ARCHETYPES[ped.archetype % ARCHETYPES.size]
        val name = when (ped.dir) {
            "up" -> "pp_${archetype}_up_${ped.frame}"
            "down" -> "pp_${archetype}_down_${ped.frame}"
            else -> "pp_${archetype}_side_${ped.frame}"
        }
        val w = atlas.width(name)
        val h = atlas.height(name)
        val region = atlas.region(name)
        if (ped.dead) {
            drawDeadBody(batch, ped)
            return
        }
        if (ped.down > 0f || ped.knock > 0f) {
            // knocked over: the body lies across the pavement
            batch.draw(ui.shadow, ped.x - 10f, ped.y - 4f, 20f, 7f)
            val angle = 90f + ped.spin * (if (ped.knock > 0f) 1f else 0f) * 0.1f
            batch.draw(region, ped.x - h / 2f, ped.y - w / 2f + 6f, h / 2f, w / 2f, h, w, 1f, 1f, angle)
            batch.setColor(Color.WHITE)
            return
        }
        batch.draw(ui.shadow, ped.x - 8f, ped.y - 3f, 16f, 6f)
        if (ped.dir == "left") {
            batch.draw(region, ped.x + w / 2f, ped.y, -w, h)
        } else {
            batch.draw(region, ped.x - w / 2f, ped.y, w, h)
        }
        batch.setColor(Color.WHITE)
    }

    /** A body on the ground: head, torso, legs and an arm, with a shadow. */
    private fun drawDeadBody(batch: SpriteBatch, ped: Pedestrian) {
        batch.setColor(0f, 0f, 0f, 0.26f)
        batch.draw(ui.shadow, ped.x - 13f, ped.y - 7f, 26f, 10f)
        val shirt = when (ped.archetype % 4) {
            0 -> Color(0.74f, 0.28f, 0.26f, 1f)
            1 -> Color(0.26f, 0.38f, 0.64f, 1f)
            2 -> Color(0.32f, 0.54f, 0.36f, 1f)
            else -> Color(0.80f, 0.64f, 0.32f, 1f)
        }
        batch.setColor(Color(0.24f, 0.26f, 0.34f, 1f))
        batch.draw(ui.pixel, ped.x + 6f, ped.y - 1f, 9f, 5f)
        batch.setColor(shirt)
        batch.draw(ui.pixel, ped.x - 8f, ped.y - 2f, 15f, 8f)
        batch.draw(ui.pixel, ped.x - 5f, ped.y + 5f, 7f, 3f)
        batch.setColor(Color(0.93f, 0.78f, 0.62f, 1f))
        batch.draw(ui.pixel, ped.x - 14f, ped.y, 6f, 6f)
        batch.setColor(Color(0.16f, 0.14f, 0.18f, 1f))
        batch.draw(ui.pixel, ped.x - 14f, ped.y + 5f, 6f, 2f)
        batch.setColor(Color.WHITE)
    }

    private fun drawPlayer(batch: SpriteBatch, player: Player) {
        val name = when (player.dir) {
            "up" -> "pc_up_${player.frame}"
            "down" -> "pc_down_${player.frame}"
            else -> "pc_side_${player.frame}"
        }
        val w = atlas.width(name)
        val h = atlas.height(name)

        batch.setColor(1f, 1f, 1f, 1f)
        batch.draw(ui.shadow, player.x - 9f, player.y - 3f, 18f, 7f)

        val region = atlas.region(name)
        if (player.dir == "left") {
            batch.draw(region, player.x + w / 2f, player.y, -w, h)
        } else {
            batch.draw(region, player.x - w / 2f, player.y, w, h)
        }
    }

    companion object {
        val ARCHETYPES = arrayOf(
            "man_navy", "woman_red", "man_green", "woman_hijab", "kid_purple", "old_beige"
        )
    }
}
