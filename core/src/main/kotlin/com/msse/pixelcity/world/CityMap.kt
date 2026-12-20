package com.msse.pixelcity.world

import com.badlogic.gdx.math.Rectangle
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
 * The city grid: tile kinds, static props and building collision boxes.
 *
 * Coordinates are y-up world units. Tile rows are indexed from the top of the
 * map (ty = 0 is the northern edge), which keeps the layout code readable.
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

    /** True when a walking player can stand on this point. */
    fun walkable(x: Float, y: Float): Boolean {
        for (b in buildings) {
            if (x > b.x - 4 && x < b.x + b.width + 4 && y > b.y - 2 && y < b.y + b.height + 4) return false
        }
        for (s in solids) {
            if (x > s.x - 3 && x < s.x + s.width + 3 && y > s.y - 2 && y < s.y + s.height + 3) return false
        }
        return true
    }

    fun addSolid(x: Float, y: Float, w: Float, h: Float) {
        solids.add(Rectangle(x, y, w, h))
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

    /** True when a car body of the given half size would hit a building. */
    fun blocked(x: Float, y: Float, halfW: Float, halfH: Float): Boolean {
        for (b in buildings) {
            if (x + halfW > b.x && x - halfW < b.x + b.width &&
                y + halfH > b.y && y - halfH < b.y + b.height
            ) return true
        }
        return false
    }

    fun addBuilding(x: Float, y: Float, w: Float, h: Float) {
        buildings.add(Rectangle(x, y, w, h))
    }
}
