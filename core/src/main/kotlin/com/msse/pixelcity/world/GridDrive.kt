package com.msse.pixelcity.world

import com.msse.pixelcity.entities.Dir
import kotlin.math.roundToInt

/**
 * Lane geometry for grid driving.
 *
 * Every car travels on a lane centre line: a road row for east/west traffic, a
 * road column for north/south traffic, offset to the right of the centre line.
 * `Dir.off` is that offset, so the player and the traffic AI use the same lanes.
 */
class GridDrive(private val map: CityMap) {

    private val blockLen = (map.block * map.tile).toFloat()
    private val half = blockLen / 2f

    /** Index of the intersection nearest to this world coordinate. */
    fun nodeX(x: Float): Int = ((x - half) / blockLen).roundToInt().coerceIn(0, map.blocks - 1)

    fun nodeY(y: Float): Int = ((map.world - y - half) / blockLen).roundToInt().coerceIn(0, map.blocks - 1)

    /** The lane centre line for a car travelling along [dir] at this position. */
    fun laneY(y: Float, dir: Dir): Float = map.nodeCenterY(nodeY(y)) + dir.off

    fun laneX(x: Float, dir: Dir): Float = map.nodeCenterX(nodeX(x)) + dir.off
}
