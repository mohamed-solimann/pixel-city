package com.msse.pixelcity.world

import com.msse.pixelcity.entities.Pedestrian
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/**
 * People walking the pavements.
 *
 * Every pedestrian has a destination: a pavement tile somewhere in the city.
 * They walk the pavement ring toward it, crossing a road only when the cars on
 * that road have a red light, and when they arrive they stand there for a few
 * seconds before choosing somewhere else to go. So each person is travelling
 * from one place to another, not wandering.
 */
class PedestrianSystem(private val map: CityMap, private val signals: Signals, seed: Long) {

    private val rnd = Random(seed)
    val people = ArrayList<Pedestrian>()

    private val pavement = ArrayList<IntArray>()

    fun spawn(count: Int) {
        collectPavement()
        if (pavement.isEmpty()) return
        var guard = 0
        while (people.size < count && guard++ < count * 40) {
            val tile = pavement[rnd.nextInt(pavement.size)]
            val p = Pedestrian()
            p.x = centerX(tile[0])
            p.y = centerY(tile[1])
            p.speed = 26f + rnd.nextFloat() * 16f
            p.archetype = rnd.nextInt(6)
            people.add(p)
            chooseDestination(p)
        }
    }

    private fun collectPavement() {
        if (pavement.isNotEmpty()) return
        for (ty in 0 until map.tiles) {
            for (tx in 0 until map.tiles) {
                val name = map.spriteAt(tx, ty) ?: continue
                if (name.startsWith("walk")) pavement.add(intArrayOf(tx, ty))
            }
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

    private fun chooseDestination(p: Pedestrian) {
        var best = 0
        repeat(30) {
            val t = pavement[rnd.nextInt(pavement.size)]
            val wx = centerX(t[0])
            val wy = centerY(t[1])
            val d = hypot(wx - p.x, wy - p.y)
            if (d > 220f && d < 1400f) {
                p.destX = wx
                p.destY = wy
                p.hasTarget = false
                return
            }
            best++
        }
        val t = pavement[rnd.nextInt(pavement.size)]
        p.destX = centerX(t[0])
        p.destY = centerY(t[1])
        p.hasTarget = false
    }

    /** Picks the next tile to walk to, heading toward the destination. */
    private fun stepTowardDestination(p: Pedestrian): Boolean {
        val tx = tileOfX(p.x)
        val ty = tileOfY(p.y)
        val dirs = arrayOf(
            intArrayOf(0, -1), intArrayOf(0, 1), intArrayOf(-1, 0), intArrayOf(1, 0)
        )
        var bestScore = Float.MAX_VALUE
        var bestDx = 0
        var bestDy = 0
        var found = false
        for (d in dirs) {
            val nx = tx + d[0]
            val ny = ty + d[1]
            val walkable = isPavement(nx, ny) || (isCrossing(nx, ny) && canCross(tx, ty, d[0], d[1]))
            if (!walkable) continue
            val score = hypot(centerX(nx) - p.destX, centerY(ny) - p.destY) + rnd.nextFloat() * 30f
            if (score < bestScore) {
                bestScore = score
                bestDx = d[0]
                bestDy = d[1]
                found = true
            }
        }
        if (!found) return false
        p.targetX = centerX(tx + bestDx)
        p.targetY = centerY(ty + bestDy)
        p.hasTarget = true
        return true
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

    /**
     * A car just hit this person. At speed the hit is fatal: the body is thrown
     * further, spins, and then stays where it lands.
     */
    fun hit(p: Pedestrian, dirX: Float, dirY: Float, power: Float) {
        if (p.knock > 0f || p.dead) return
        p.dead = power > 120f
        p.knock = if (p.dead) 1.15f else 0.8f
        p.down = 0f
        val throwSpeed = if (p.dead) max(120f, power * 1.25f) else max(60f, power * 0.9f)
        p.vx = dirX * throwSpeed
        p.vy = dirY * throwSpeed
        p.spin = if (p.dead) 520f else 300f
        p.hasTarget = false
        p.dwell = 0f
    }

    /** Everyone near a crash scatters away from it. */
    fun fleeFrom(x: Float, y: Float, radius: Float) {
        for (p in people) {
            if (p.dead || p.knock > 0f || p.down > 0f) continue
            val d = hypot(p.x - x, p.y - y)
            if (d > radius) continue
            val nx = if (d > 0.01f) (p.x - x) / d else 1f
            val ny = if (d > 0.01f) (p.y - y) / d else 0f
            p.destX = (p.x + nx * 200f).coerceIn(16f, map.world - 16f)
            p.destY = (p.y + ny * 200f).coerceIn(16f, map.world - 16f)
            p.hasTarget = false
            p.dwell = 0f
            p.speed = 48f
        }
    }

    fun update(dt: Float) {
        for (p in people) {
            if (p.knock > 0f) {
                p.knock -= dt
                p.x = (p.x + p.vx * dt).coerceIn(16f, map.world - 16f)
                p.y = (p.y + p.vy * dt).coerceIn(16f, map.world - 16f)
                p.vx *= (1f - min(1f, 4f * dt))
                p.vy *= (1f - min(1f, 4f * dt))
                p.dir = if (abs(p.vx) > abs(p.vy)) (if (p.vx > 0) "right" else "left")
                else (if (p.vy > 0) "up" else "down")
                if (p.knock <= 0f) {
                    p.knock = 0f
                    p.down = if (p.dead) 0f else 1.8f
                    p.vx = 0f
                    p.vy = 0f
                }
                continue
            }
            if (p.down > 0f) {
                p.down -= dt
                if (p.down <= 0f) {
                    p.down = 0f
                    p.speed = 26f + rnd.nextFloat() * 16f
                    chooseDestination(p)
                }
                continue
            }
            if (p.dead) continue
            if (p.dwell > 0f) {
                p.dwell -= dt
                p.frame = 0
                continue
            }
            if (!p.hasTarget) {
                // arrived? stand for a while, then head somewhere else
                if (hypot(p.x - p.destX, p.y - p.destY) < 40f) {
                    p.dwell = 3f + rnd.nextFloat() * 6f
                    p.dir = if (rnd.nextBoolean()) "down" else "up"
                    chooseDestination(p)
                    continue
                }
                if (!stepTowardDestination(p)) {
                    p.dwell = 1.5f
                    chooseDestination(p)
                }
                continue
            }
            val dx = p.targetX - p.x
            val dy = p.targetY - p.y
            val distance = hypot(dx, dy)
            if (distance < 2f) {
                p.x = p.targetX
                p.y = p.targetY
                p.hasTarget = false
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
