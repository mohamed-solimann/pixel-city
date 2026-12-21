package com.msse.pixelcity.world

import com.msse.pixelcity.GameConfig
import com.msse.pixelcity.assets.Atlas
import kotlin.random.Random

/**
 * Builds the city once at start-up.
 *
 * Every block interior gets one of four layouts (row houses, a single tall
 * building with a yard, two street-facing buildings, or a small park) and the
 * pavement ring gets street furniture. The seed is fixed, so the same city is
 * generated on every device and every launch.
 */
class CityGenerator(
    private val map: CityMap,
    private val atlas: Atlas,
    seed: Long = GameConfig.SEED
) {
    private val rnd = Random(seed)
    private val t = map.tile.toFloat()

    fun generate() {
        map.buildTiles()
        placeTrafficLights()
        placeBlocks()
        cleanStreetFurniture()
    }

    private fun placeTrafficLights() {
        val signs = arrayOf(intArrayOf(-1, -1), intArrayOf(1, -1), intArrayOf(-1, 1), intArrayOf(1, 1))
        for (k in 0 until map.blocks) {
            for (m in 0 until map.blocks) {
                if ((k + m) % 2 != 0) continue
                val cx = map.nodeCenterX(k)
                val cy = map.nodeCenterY(m)
                for (s in signs) {
                    val x = cx + s[0] * 42f - 13f
                    val yBottom = cy - s[1] * 46f
                    val lw = atlas.width("traffic_light")
                    val lh = atlas.height("traffic_light")
                    // a light that would stand on the tarmac is left out
                    // completely: it used to leave an invisible collision box on
                    // the pavement corner that trapped the player
                    if (map.coversRoad(x, yBottom, lw, lh)) continue
                    lightSolid(x, yBottom, lw, s)
                    map.props.add(
                        Prop(
                            sprite = "traffic_light",
                            x = x,
                            y = yBottom,
                            w = atlas.width("traffic_light"),
                            h = atlas.height("traffic_light"),
                            noShadow = true,
                            signalI = k,
                            signalJ = m,
                            signalNs = s[0] * s[1] > 0
                        )
                    )
                }
            }
        }
    }

    private fun placeBlocks() {
        val interior = 6 * t

        for (k in 0 until map.blocks - 1) {
            for (m in 0 until map.blocks - 1) {
                val bx = (k * map.block + 7) * t
                val byTop = map.world - (m * map.block + 7) * t

                val pattern = rnd.nextFloat() * 1.18f
                when {
                    pattern < 0.34f -> rowHouses(bx, byTop, interior)
                    pattern < 0.56f -> tallBuilding(bx, byTop, interior)
                    pattern < 0.78f -> streetPair(bx, byTop, interior)
                    else -> smallPark(bx, byTop, interior)
                }

                streetFurniture(k, m)
            }
        }
    }

    private fun rowHouses(bx: Float, byTop: Float, interior: Float) {
        val row = arrayOf("house_b", "house_d", "house_e", "shop_c", "house_b")
        for (i in 0..1) {
            val name = row[rnd.nextInt(row.size)]
            place(name, bx + i * 96f, byTop - 96f)
        }
        for (i in 0..2) {
            val name = when {
                rnd.nextFloat() < 0.4f -> "tree"
                rnd.nextFloat() < 0.5f -> "tree_small"
                else -> "bush"
            }
            place(
                name,
                bx + rnd.nextFloat() * (interior - atlas.width(name)),
                byTop - rnd.nextFloat() * (96f - atlas.height(name))
            )
        }
    }

    private fun tallBuilding(bx: Float, byTop: Float, interior: Float) {
        val name = when {
            rnd.nextFloat() < 0.3f -> "tower"
            rnd.nextFloat() < 0.5f -> "apartment"
            rnd.nextFloat() < 0.5f -> "office"
            else -> "apartment2"
        }
        val w = atlas.width(name)
        val h = atlas.height(name)
        place(name, bx + (interior - w) / 2f, byTop - (interior - h) / 2f)

        for (i in 0..2) {
            val tree = if (rnd.nextFloat() < 0.5f) "tree" else "tree_small"
            val tw = atlas.width(tree)
            val th = atlas.height(tree)
            val gx = when (i) {
                0 -> bx - 8f
                1 -> bx + interior - tw + 8f
                else -> bx + rnd.nextFloat() * 40f
            }
            val gy = if (i == 2) byTop + 6f else byTop - interior + th - rnd.nextFloat() * 10f
            place(tree, gx, gy)
        }
    }

    private fun streetPair(bx: Float, byTop: Float, interior: Float) {
        place("house_a", bx, byTop)
        place("house_c", bx, byTop - 96f)
        for (i in 0..1) {
            val tree = if (rnd.nextFloat() < 0.5f) "tree" else "tree_small"
            place(
                tree,
                bx + 128f + rnd.nextFloat() * 10f,
                byTop - rnd.nextFloat() * (interior - atlas.height(tree))
            )
        }
    }

    private fun smallPark(bx: Float, byTop: Float, interior: Float) {
        for (i in 0..9) {
            val tree = when {
                rnd.nextFloat() < 0.45f -> "tree"
                rnd.nextFloat() < 0.5f -> "tree_small"
                else -> "bush"
            }
            place(
                tree,
                bx + rnd.nextFloat() * (interior - atlas.width(tree)),
                byTop - rnd.nextFloat() * (interior - atlas.height(tree))
            )
        }
        decorTop("bench", bx + 70f, byTop - 96f)
        decorTop("bin", bx + 40f, byTop - 110f)
        decorTop("planter", bx + 110f, byTop - 60f)
    }

    private fun streetFurniture(k: Int, m: Int) {
        val spots = ArrayList<IntArray>()
        var i = 1
        while (i < 9) {
            spots.add(intArrayOf(k * map.block + 3, m * map.block + i))
            spots.add(intArrayOf(k * map.block + 6, m * map.block + i))
            i += 2
        }
        i = 1
        while (i < 9) {
            spots.add(intArrayOf(k * map.block + i, m * map.block + 3))
            spots.add(intArrayOf(k * map.block + i, m * map.block + 6))
            i += 2
        }

        for (spot in spots) {
            if (rnd.nextFloat() < 0.80f) continue
            val pick = when {
                rnd.nextFloat() < 0.34f -> "tree"
                rnd.nextFloat() < 0.45f -> "tree_small"
                rnd.nextFloat() < 0.5f -> "bench"
                rnd.nextFloat() < 0.5f -> "bin"
                else -> "hydrant"
            }
            val w = atlas.width(pick)
            val h = atlas.height(pick)
            val x = spot[0] * t + 16f - w / 2f
            val yTopUp = map.world - (spot[1] * t + 30f - h)
            decorTop(pick, x, yTopUp)
        }

        if ((k + m) % 2 == 0) {
            val lh = atlas.height("streetlight")
            decorTop("streetlight", (k * map.block + 3) * t + 8f, map.world - (m * map.block + 3) * t + 14f)
            decorTop("streetlight", (k * map.block + 6) * t + 6f, map.world - (m * map.block + 6) * t + 14f)
        }
    }

    /** Chooses a random variant of a prop kind (three tree shapes, two benches...). */
    /**
     * The collision box for a traffic light pole, kept clear of the road.
     *
     * It used to sit a couple of pixels inside the lane, so a car driving in that
     * lane started every frame already overlapping it and the player could not
     * move at all. Now the box is nudged outwards until it is off the tarmac.
     */
    private fun lightSolid(x: Float, yBottom: Float, lw: Float, s: IntArray) {
        var sx = x + lw / 2f - 5f
        var sy = yBottom
        var guard = 0
        while (guard++ < 8 && map.coversRoad(sx - 1f, sy - 1f, 12f, 12f)) {
            sx += s[0] * 2f
            sy -= s[1] * 2f
        }
        map.addSolid(sx, sy, 10f, 10f)
    }

    /**
     * Benches, bins, hydrants and planters used to end up on the kerb edge and
     * partly on the tarmac at crossings. Anything that touches a road tile with
     * a margin is removed, together with its collision box.
     */
    private fun cleanStreetFurniture() {
        val furniture = setOf("bench_a", "bench_b", "bin_a", "hydrant_a", "planter_a", "streetlight_a")
        val gone = ArrayList<Prop>()
        for (p in map.props) {
            if (p.signalI >= 0) continue
            if (!furniture.contains(p.sprite)) continue
            if (map.coversRoad(p.x - 10f, p.y - 10f, p.w + 20f, p.h + 20f)) gone.add(p)
        }
        for (p in gone) {
            val baseX = p.x + p.w / 2f
            val baseY = p.y + p.h * 0.25f
            var best: com.badlogic.gdx.math.Rectangle? = null
            var bestD = 26f
            for (r in map.solids) {
                val d = kotlin.math.hypot(r.x + r.width / 2f - baseX, r.y + r.height / 2f - baseY)
                if (d < bestD) {
                    bestD = d
                    best = r
                }
            }
            map.props.remove(p)
            if (best != null) map.removeSolid(best)
        }
        println("STREET cleaned " + gone.size + " props off the road")
    }

    private fun pick(kind: String): String = when (kind) {
        "tree" -> arrayOf("tree_a", "tree_b", "tree_c")[rnd.nextInt(3)]
        "tree_small" -> arrayOf("tree_small_a", "tree_small_b")[rnd.nextInt(2)]
        "bush" -> arrayOf("bush_a", "bush_b")[rnd.nextInt(2)]
        "bench" -> arrayOf("bench_a", "bench_b")[rnd.nextInt(2)]
        "bin" -> "bin_a"
        "hydrant" -> "hydrant_a"
        "planter" -> "planter_a"
        "streetlight" -> "streetlight_a"
        else -> kind
    }

    private fun place(kind: String, x: Float, yTop: Float): Boolean {
        val sprite = pick(kind)
        val w = atlas.width(sprite)
        val h = atlas.height(sprite)
        val y = yTop - h
        if (map.coversRoad(x, y, w, h)) return false
        for (b in map.buildings) {
            if (x < b.x + b.width - 4 && x + w > b.x + 4 && y < b.y + b.height - 4 && y + h > b.y + 4) return false
        }
        map.props.add(Prop(sprite, x, y, w, h))
        map.addBuilding(x, y, w, h)
        return true
    }

    /** Places decoration whose top edge is known; no collision box. */
    private fun decorTop(kind: String, x: Float, yTopUp: Float) {
        val sprite = pick(kind)
        val w = atlas.width(sprite)
        val h = atlas.height(sprite)
        val y = yTopUp - h
        if (map.coversRoad(x, y, w, h)) return
        map.props.add(Prop(sprite, x, y, w, h, noShadow = true))
        val sw = minOf(w, 18f)
        val sh = minOf(h, 12f)
        map.addSolid(x + (w - sw) / 2f, y, sw, sh)
    }
}
