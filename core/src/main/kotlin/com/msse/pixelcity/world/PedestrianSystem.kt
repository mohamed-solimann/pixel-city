package com.msse.pixelcity.world

import com.badlogic.gdx.graphics.Color
import com.msse.pixelcity.entities.Pedestrian
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random

/**
 * Pedestrians walking the pavement ring of each block. They keep to the
 * pavement, turn at corners, and only step onto a crossing when the cars on
 * that road have a red light.
 */
class PedestrianSystem(private val map: CityMap, private val signals: Signals, seed: Long) {

    private val rnd = Random(seed)
    val people = ArrayList<Pedestrian>()

    private val tints = arrayOf(
        Color(0.92f, 0.42f, 0.38f, 1f),
        Color(0.35f, 0.72f, 0.45f, 1f),
        Color(0.95f, 0.78f, 0.35f, 1f),
        Color(0.62f, 0.45f, 0.85f, 1f),
        Color(0.40f, 0.80f, 0.85f, 1f),
        Color(1f, 1f, 1f, 1f)
    )

    fun spawn(count: Int) {
        var guard = 0
        while (people.size < count && guard++ < count * 40) {
            val tx = rnd.nextInt(map.tiles)
            val ty = rnd.nextInt(map.tiles)
            if (!isPavement(tx, ty)) continue
            val p = Pedestrian()
            p.x = centerX(tx)
            p.y = centerY(ty)
            p.speed = 24f + rnd.nextFloat() * 16f
            p.tint = tints[rnd.nextInt(tints.size)]
            people.add(p)
            pickTarget(p)
        }
    }

    private fun tileOfX(x: Float) = (x / map.tile).toInt()
    private fun tileOfY(y: Float) = ((map.world - y) / map.tile).toInt()

    private fun isPavement(tx: Int, ty: Int): Boolean {
        val name = map.spriteAt(tx, ty) ?: return false
        return name.startsWith("walk")
    }

    private fun isCrossing(tx: Int, ty: Int): Boolean {
        val name = map.spriteAt(tx, ty) ?: return false
        return name == "cross_v" || name == "cross_h"
    }

    private fun centerX(tx: Int) = tx * map.tile + map.tile / 2f
    private fun centerY(ty: Int) = map.world - (ty * map.tile + map.tile / 2f)

    private fun pickTarget(p: Pedestrian) {
        val tx = tileOfX(p.x)
        val ty = tileOfY(p.y)
        val options = ArrayList<IntArray>()
        val dirs = arrayOf(
            intArrayOf(0, -1), intArrayOf(0, 1), intArrayOf(-1, 0), intArrayOf(1, 0)
        )
        for (d in dirs) {
            val nx = tx + d[0]
            val ny = ty + d[1]
            if (isPavement(nx, ny)) options.add(d)
            else if (isCrossing(nx, ny) && canCross(tx, ty, d[0], d[1])) options.add(d)
        }
        if (options.isEmpty()) {
            p.wait = 0.6f
            p.hasTarget = false
            return
        }
        val pick = options[rnd.nextInt(options.size)]
        p.targetX = centerX(tx + pick[0])
        p.targetY = centerY(ty + pick[1])
        p.hasTarget = true
    }

    /** Crossing is allowed when the cars on that road have a red light. */
    private fun canCross(tx: Int, ty: Int, dx: Int, dy: Int): Boolean {
        val i = (tx / map.block).coerceIn(0, map.blocks - 1)
        val j = (ty / map.block).coerceIn(0, map.blocks - 1)
        return if (dy == 0) {
            signals.northSouth(i, j) == Light.RED
        } else {
            signals.eastWest(i, j) == Light.RED
        }
    }

    fun update(dt: Float) {
        for (p in people) {
            if (p.wait > 0f) {
                p.wait -= dt
                p.frame = 0
                continue
            }
            if (!p.hasTarget) {
                pickTarget(p)
                continue
            }
            val dx = p.targetX - p.x
            val dy = p.targetY - p.y
            val distance = hypot(dx, dy)
            if (distance < 2f) {
                p.x = p.targetX
                p.y = p.targetY
                pickTarget(p)
                continue
            }
            val step = p.speed * dt
            p.x += dx / distance * step
            p.y += dy / distance * step
            p.dir = if (abs(dx) > abs(dy)) (if (dx > 0) "right" else "left")
            else (if (dy > 0) "up" else "down")
            p.anim += dt * 7f
            p.frame = (p.anim.toInt()) % 3
        }
    }
}
