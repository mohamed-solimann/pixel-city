package com.msse.pixelcity.world

import com.msse.pixelcity.assets.Atlas
import com.msse.pixelcity.entities.Car
import com.msse.pixelcity.entities.Dir
import com.msse.pixelcity.entities.Officer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * The police, in the spirit of GTA 2.
 *
 * Cause trouble and they come: a police car drives to you on the open road (it
 * steers freely like the player's car, it is not tied to the traffic grid), and
 * when it gets close it pulls across in front of you to block you rather than
 * ram you. Once it is alongside, an officer gets out and runs at you on foot.
 *
 * If you get out of your car the officers chase you on foot, and they shoot at
 * you whenever you are on foot and they have a clear line.
 */
class Police(private val map: CityMap, private val grid: GridDrive, seed: Long = 99L) {

    private val rnd = Random(seed)
    val cars = ArrayList<Car>()
    val officers = ArrayList<Officer>()

    /** Tracers for the renderer: x0, y0, x1, y1, life. */
    val shots = ArrayList<FloatArray>()

    var heat = 0f
        private set

    val level: Int
        get() = when {
            heat < 0.12f -> 0
            heat < 0.45f -> 1
            heat < 0.7f -> 2
            heat < 1.1f -> 3
            heat < 1.6f -> 4
            else -> 5
        }

    private var quiet = 0f
    private var deployTimer = 0f
    private var busted = false

    fun addHeat(amount: Float) {
        heat = (heat + amount).coerceAtMost(2.2f)
        quiet = 0f
    }

    fun clear() {
        busted = false
        cars.clear()
        officers.clear()
        shots.clear()
        heat = 0f
    }

    /**
     * @param px,py the player's position
     * @param pAngle the player's car heading, or the walking direction when on foot
     * @param driving true while the player is in a car
     * @param arrest called when an officer reaches the player
     */
    fun update(
        dt: Float,
        px: Float,
        py: Float,
        pAngle: Float,
        driving: Boolean,
        atlas: Atlas?,
        arrest: () -> Unit
    ) {
        quiet += dt
        if (quiet > 6f) heat = (heat - dt * 0.06f).coerceAtLeast(0f)

        val want = when {
            level >= 4 -> 3
            level >= 2 -> 2
            level >= 1 -> 1
            else -> 0
        }
        if (atlas != null && cars.size < want && quiet > 0.4f) {
            val car = spawn(atlas, px, py) ?: null
            if (car != null) {
                cars.add(car)
                println("POLICE spawn at (" + car.x + "," + car.y + ") heat=" + heat)
            }
        }
        if (cars.size > want) cars.removeAt(cars.size - 1)

        for (c in ArrayList(cars)) drive(c, dt, px, py, pAngle, driving)
        deploy(dt, px, py, driving)
        for (o in ArrayList(officers)) chase(o, dt, px, py, driving, arrest)

        var i = 0
        while (i < shots.size) {
            shots[i][4] -= dt
            if (shots[i][4] <= 0f) shots.removeAt(i) else i++
        }
        if (officers.isEmpty()) deployTimer = 0f
    }

    private fun spawn(atlas: Atlas, px: Float, py: Float): Car? {
        val sprite = "car_white"
        val car = Car(sprite, atlas.width(sprite), atlas.height(sprite))
        car.police = true
        val i = grid.nodeX(px)
        val j = grid.nodeY(py)
        val options = ArrayList<IntArray>()
        for (d in Dir.values()) {
            val ti = i + d.di
            val tj = j + d.dj
            if (ti < 0 || tj < 0 || ti >= map.blocks || tj >= map.blocks) continue
            options.add(intArrayOf(ti, tj, d.ordinal))
        }
        if (options.isEmpty()) return null
        val pick = options[rnd.nextInt(options.size)]
        val d = Dir.values()[pick[2]]
        car.i = pick[0]
        car.j = pick[1]
        car.dir = d
        car.angle = d.angle
        car.ti = car.i
        car.tj = car.j
        car.x = map.nodeCenterX(car.i)
        car.y = map.nodeCenterY(car.j)
        if (d.perpendicularX) car.x += d.off else car.y += d.off
        car.speed = 40f
        return car
    }

    /**
     * Free steering, the same way the player's car drives: point at the player,
     * then pull across his nose when close so he is blocked instead of rammed.
     */
    private fun drive(c: Car, dt: Float, px: Float, py: Float, pAngle: Float, driving: Boolean) {
        val dx = px - c.x
        val dy = py - c.y
        val distance = hypot(dx, dy)

        // where to aim: right in front of the player when close, otherwise at him
        val blockX = px + cos(pAngle) * 46f
        val blockY = py + sin(pAngle) * 46f
        val aimX = if (driving && distance < 150f) blockX else px
        val aimY = if (driving && distance < 150f) blockY else py

        val want = atan2(aimY - c.y, aimX - c.x)
        var diff = want - c.angle
        while (diff > Math.PI) diff -= (Math.PI * 2).toFloat()
        while (diff < -Math.PI) diff += (Math.PI * 2).toFloat()
        c.angle += max(-3.4f * dt, min(3.4f * dt, diff))

        val target = when {
            distance < 60f -> 0f
            distance < 120f -> 90f
            else -> 235f
        }
        c.speed += (target - c.speed) * min(1f, 2.6f * dt)

        val vx = cos(c.angle) * c.speed * dt
        val vy = sin(c.angle) * c.speed * dt
        val hw = c.w * 0.44f
        val hh = c.h * 0.44f
        var moved = false
        if (!map.blockedObb(c.x + vx, c.y, hw, hh, c.angle)) {
            c.x += vx
            moved = true
        }
        if (!map.blockedObb(c.x, c.y + vy, hw, hh, c.angle)) {
            c.y += vy
            moved = true
        }
        if (!moved) {
            c.speed *= 0.4f
            val push = map.pushOutObb(c.x, c.y, hw, hh, c.angle)
            if (push != null) {
                c.x += push[0]
                c.y += push[1]
            }
        }
    }

    /** A car that has pulled up next to the player puts an officer on the street. */
    private fun deploy(dt: Float, px: Float, py: Float, driving: Boolean) {
        deployTimer -= dt
        if (deployTimer > 0f) return
        if (officers.size >= 3) return
        for (c in cars) {
            val d = hypot(c.x - px, c.y - py)
            if (d > 130f || abs(c.speed) > 70f) continue
            val o = Officer(
                c.x + cos(c.angle + (Math.PI / 2).toFloat()) * 26f,
                c.y + sin(c.angle + (Math.PI / 2).toFloat()) * 26f
            )
            officers.add(o)
            deployTimer = 2.5f
            println("POLICE officer out at (" + o.x + "," + o.y + ")")
            return
        }
    }

    private fun chase(o: Officer, dt: Float, px: Float, py: Float, driving: Boolean, arrest: () -> Unit) {
        val dx = px - o.x
        val dy = py - o.y
        val distance = hypot(dx, dy)

        if (distance < 24f) {
            if (!busted) {
                busted = true
                arrest()
            }
            return
        }
        // shoot when the player is on foot and in range
        if (!driving && distance < 230f) {
            o.fireTimer -= dt
            if (o.fireTimer <= 0f) {
                o.fireTimer = 0.9f
                shots.add(floatArrayOf(o.x, o.y + 12f, px, py, 0.12f))
                o.hits++
            }
        }
        val speed = if (distance > 40f) o.speed else o.speed * 0.5f
        val nx = o.x + dx / max(0.01f, distance) * speed * dt
        val ny = o.y + dy / max(0.01f, distance) * speed * dt
        if (map.walkable(nx, ny)) {
            o.x = nx
            o.y = ny
        } else if (map.walkable(nx, o.y)) {
            o.x = nx
        } else if (map.walkable(o.x, ny)) {
            o.y = ny
        }
        o.dir = if (abs(dx) > abs(dy)) (if (dx > 0) "right" else "left") else (if (dy > 0) "up" else "down")
        o.anim += dt * 10f
        o.frame = (o.anim.toInt()) % 3
    }
}
