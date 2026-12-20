package com.msse.pixelcity.world

import com.badlogic.gdx.math.Rectangle
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import com.msse.pixelcity.GameConfig

/** A static sprite placed in the world (building, tree, bench, traffic light...). */
class Prop(
    val sprite: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val noShadow: Boolean = false,
    val signalI: Int = -1,
    val signalJ: Int = -1,
    val signalNs: Boolean = true
)

/**
 * The city grid: tile kinds, static props and collision boxes.
 *
 * Coordinates are y-up world units. Tile rows are indexed from the top of the
 * map (ty = 0 is the northern edge), which keeps the layout code readable.
 *
 * Collision boxes are also bucketed into a coarse grid so walking and driving
 * checks stay cheap with thousands of objects in the city.
 */
class CityMap {

    val tile = GameConfig.TILE
    val block = GameConfig.BLOCK
    val blocks = GameConfig.BLOCKS
    val tiles = block * blocks
    val world = (tiles * tile).toFloat()

    private val tileSprites = Array(tiles) { arrayOfNulls<String>(tiles) }

    val props = ArrayList<Prop>()
    val buildings = ArrayList<Rectangle>()

    /** Solid small objects: trees, poles, benches, bins, hydrants. */
    val solids = ArrayList<Rectangle>()

    private val cellSize = 64f
    private val gridCols = (world / cellSize).toInt() + 1
    private val buckets = Array(gridCols * gridCols) { ArrayList<Rectangle>(4) }

    fun isRoadCol(tx: Int) = tx % block == 4 || tx % block == 5

    fun isRoadRow(ty: Int) = ty % block == 4 || ty % block == 5

    fun roadAt(tx: Int, ty: Int) = isRoadCol(tx) || isRoadRow(ty)

    fun buildTiles() {
        for (ty in 0 until tiles) {
            for (tx in 0 until tiles) {
                tileSprites[ty][tx] = tileName(tx, ty)
            }
        }
    }

    fun spriteAt(tx: Int, ty: Int): String? =
        if (tx < 0 || ty < 0 || tx >= tiles || ty >= tiles) null else tileSprites[ty][tx]

    private fun tileName(tx: Int, ty: Int): String {
        val rx = tx % block
        val ry = ty % block
        val col = isRoadCol(tx)
        val row = isRoadRow(ty)
        if (col && row) return "road_cross"
        if (col) return if (ry == 3 || ry == 6) "cross_v" else if (rx == 4) "road_v_a" else "road_v_b"
        if (row) return if (rx == 3 || rx == 6) "cross_h" else if (ry == 4) "road_h_a" else "road_h_b"
        if (rx == 3 || rx == 6 || ry == 3 || ry == 6) {
            if (roadAt(tx, ty + 1)) return "walk_s"
            if (roadAt(tx, ty - 1)) return "walk_n"
            if (roadAt(tx + 1, ty)) return "walk_e"
            if (roadAt(tx - 1, ty)) return "walk_w"
            return "walk"
        }
        return "grass"
    }

    // ---------------------------------------------------------------- geometry

    fun tileLeft(tx: Int): Float = (tx * tile).toFloat()

    fun tileBottom(ty: Int): Float = world - ((ty + 1) * tile).toFloat()

    fun nodeCenterX(i: Int): Float = (i * block * tile + tile * (block / 2)).toFloat()

    fun nodeCenterY(j: Int): Float = world - (j * block * tile + tile * (block / 2)).toFloat()

    // ---------------------------------------------------------------- collision

    private fun bucket(x: Float, y: Float): ArrayList<Rectangle> {
        val cx = (x / cellSize).toInt().coerceIn(0, gridCols - 1)
        val cy = (y / cellSize).toInt().coerceIn(0, gridCols - 1)
        return buckets[cy * gridCols + cx]
    }

    private fun insert(r: Rectangle) {
        val x0 = (r.x / cellSize).toInt().coerceIn(0, gridCols - 1)
        val x1 = ((r.x + r.width) / cellSize).toInt().coerceIn(0, gridCols - 1)
        val y0 = (r.y / cellSize).toInt().coerceIn(0, gridCols - 1)
        val y1 = ((r.y + r.height) / cellSize).toInt().coerceIn(0, gridCols - 1)
        for (cy in y0..y1) {
            for (cx in x0..x1) {
                buckets[cy * gridCols + cx].add(r)
            }
        }
    }

    /** True when a walking player can stand on this point. */
    fun walkable(x: Float, y: Float): Boolean {
        val bucket = bucket(x, y)
        for (i in bucket.indices) {
            val b = bucket[i]
            if (x > b.x - 4 && x < b.x + b.width + 4 && y > b.y - 2 && y < b.y + b.height + 4) return false
        }
        return true
    }

    /** True when a body of the given half size would hit a building or a solid. */
    fun blocked(x: Float, y: Float, halfW: Float, halfH: Float): Boolean {
        val x0 = ((x - halfW) / cellSize).toInt().coerceIn(0, gridCols - 1)
        val x1 = ((x + halfW) / cellSize).toInt().coerceIn(0, gridCols - 1)
        val y0 = ((y - halfH) / cellSize).toInt().coerceIn(0, gridCols - 1)
        val y1 = ((y + halfH) / cellSize).toInt().coerceIn(0, gridCols - 1)
        for (cy in y0..y1) {
            for (cx in x0..x1) {
                val bucket = buckets[cy * gridCols + cx]
                for (i in bucket.indices) {
                    val b = bucket[i]
                    if (x + halfW > b.x && x - halfW < b.x + b.width &&
                        y + halfH > b.y && y - halfH < b.y + b.height
                    ) return true
                }
            }
        }
        return false
    }

    // ------------------------------------------------- oriented body collision

    /** Reused while gathering the boxes near a body, so driving allocates nothing. */
    private val near = ArrayList<Rectangle>(24)

    private fun gatherNear(cx: Float, cy: Float, ex: Float, ey: Float) {
        near.clear()
        val x0 = ((cx - ex) / cellSize).toInt().coerceIn(0, gridCols - 1)
        val x1 = ((cx + ex) / cellSize).toInt().coerceIn(0, gridCols - 1)
        val y0 = ((cy - ey) / cellSize).toInt().coerceIn(0, gridCols - 1)
        val y1 = ((cy + ey) / cellSize).toInt().coerceIn(0, gridCols - 1)
        for (cyy in y0..y1) {
            for (cxx in x0..x1) {
                val bucket = buckets[cyy * gridCols + cxx]
                for (i in bucket.indices) {
                    val r = bucket[i]
                    var seen = false
                    for (j in near.indices) {
                        if (near[j] === r) {
                            seen = true
                            break
                        }
                    }
                    if (!seen) near.add(r)
                }
            }
        }
    }

    /**
     * True when an oriented body (a turned car) would overlap a building, a tree
     * or a pole. Testing the real rotated shape is what stops a diagonal car from
     * being treated as a fat square that touches everything around it.
     */
    fun blockedObb(cx: Float, cy: Float, halfW: Float, halfH: Float, angle: Float): Boolean {
        val c = abs(cos(angle))
        val s = abs(sin(angle))
        gatherNear(cx, cy, halfW * c + halfH * s, halfW * s + halfH * c)
        for (i in near.indices) {
            val r = near[i]
            if (overlapRect(cx, cy, halfW, halfH, angle, r.x, r.y, r.width, r.height) != null) return true
        }
        return false
    }

    /**
     * The push that frees an oriented body from everything it already overlaps,
     * or null when it is clear. Applied every frame, so a car can never stay
     * inside a pole or a wall no matter how it got there.
     */
    fun pushOutObb(cx: Float, cy: Float, halfW: Float, halfH: Float, angle: Float): FloatArray? {
        var x = cx
        var y = cy
        var totalX = 0f
        var totalY = 0f
        var any = false
        val c = abs(cos(angle))
        val s = abs(sin(angle))
        val ex = halfW * c + halfH * s + 2f
        val ey = halfW * s + halfH * c + 2f
        for (pass in 0 until 4) {
            gatherNear(x, y, ex, ey)
            var best: FloatArray? = null
            var bestLength = 0f
            for (i in near.indices) {
                val r = near[i]
                val push = overlapRect(x, y, halfW, halfH, angle, r.x, r.y, r.width, r.height) ?: continue
                val length = abs(push[0]) + abs(push[1])
                if (length > bestLength) {
                    bestLength = length
                    best = push
                }
            }
            if (best == null) break
            x += best[0]
            y += best[1]
            totalX += best[0]
            totalY += best[1]
            any = true
        }
        return if (any) floatArrayOf(totalX, totalY) else null
    }

    fun addBuilding(x: Float, y: Float, w: Float, h: Float) {
        val r = Rectangle(x, y, w, h)
        buildings.add(r)
        insert(r)
    }

    /** Takes a solid out of the world (a pole a car knocked down). */
    fun removeSolid(r: Rectangle) {
        solids.remove(r)
        for (i in buckets.indices) buckets[i].remove(r)
    }

    fun addSolid(x: Float, y: Float, w: Float, h: Float) {
        val r = Rectangle(x, y, w, h)
        solids.add(r)
        insert(r)
    }

    /** True when any part of the given rectangle lies on a road tile. */
    fun coversRoad(x: Float, y: Float, w: Float, h: Float): Boolean {
        val t = tile.toFloat()
        val tx0 = (x / t).toInt()
        val tx1 = ((x + w - 1f) / t).toInt()
        val ty0 = ((world - (y + h)) / t).toInt()
        val ty1 = ((world - y - 1f) / t).toInt()
        for (ty in ty0..ty1) {
            for (tx in tx0..tx1) {
                if (tx < 0 || ty < 0 || tx >= tiles || ty >= tiles) continue
                if (roadAt(tx, ty)) return true
            }
        }
        return false
    }
}
