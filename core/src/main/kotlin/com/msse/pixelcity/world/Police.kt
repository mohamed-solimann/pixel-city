package com.msse.pixelcity.world

import com.msse.pixelcity.assets.Atlas
import com.msse.pixelcity.entities.Car
import com.msse.pixelcity.entities.Dir
import kotlin.math.hypot
import kotlin.math.min
import kotlin.random.Random

/**
 * The police, in the spirit of GTA 2: cause trouble and they come for you.
 *
 * Heat rises when the player knocks someone over, breaks street furniture or
 * rams a car. Above a threshold a police car is spawned on a lane a couple of
 * blocks away, and it drives the road grid toward the player, choosing the
 * direction that closes the gap at every intersection. When the player stops
 * causing trouble the heat cools off and the police go away.
 */
class Police(private val map: CityMap, private val grid: GridDrive, seed: Long = 99L) {

    private val rnd = Random(seed)
    val cars = ArrayList<Car>()

    /** 0 = nobody cares, 1..5 = wanted level. */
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
    private var spawned = 0

    fun addHeat(amount: Float) {
        heat = (heat + amount).coerceAtMost(2.2f)
        quiet = 0f
    }

    fun clear() {
        cars.clear()
        heat = 0f
    }

    fun update(dt: Float, px: Float, py: Float, atlas: Atlas?) {
        // heat cools off while nothing is happening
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
        if (cars.size > 0) spawned = cars.size

        for (c in cars) step(c, dt, px, py)
    }

    private fun spawn(atlas: Atlas, px: Float, py: Float): Car? {
        val sprite = "car_white"
        val car = Car(sprite, atlas.width(sprite), atlas.height(sprite))
        car.police = true
        // a node two blocks away, on the same road where possible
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
        car.ti = (car.i + d.di).coerceIn(0, map.blocks - 1)
        car.tj = (car.j + d.dj).coerceIn(0, map.blocks - 1)
        car.x = map.nodeCenterX(car.i)
        car.y = map.nodeCenterY(car.j)
        if (d.perpendicularX) car.x += d.off else car.y += d.off
        car.speed = 60f
        return car
    }

    private fun step(c: Car, dt: Float, px: Float, py: Float) {
        val d = c.dir
        val tx = map.nodeCenterX(c.ti)
        val ty = map.nodeCenterY(c.tj)
        c.angle = d.angle

        // stay in lane
        val pull = min(1f, 8f * dt)
        if (d.perpendicularX) c.x += ((tx + d.off) - c.x) * pull
        else c.y += ((ty + d.off) - c.y) * pull

        val target = if (level > 0) 232f else 150f
        c.speed += (target - c.speed) * min(1f, 3f * dt)

        val nx = c.x + d.dx * c.speed * dt
        val ny = c.y + d.dy * c.speed * dt
        if (map.blocked(nx, ny, c.w * 0.45f, c.h * 0.45f)) {
            c.speed = 0f
        } else {
            c.x = nx
            c.y = ny
        }

        val done = if (d.perpendicularX) (c.y - ty) * d.dy >= 0 else (c.x - tx) * d.dx >= 0
        if (done) {
            c.i = c.ti
            c.j = c.tj
            val nd = chaseDir(c, px, py)
            c.dir = nd
            val ni = c.i + nd.di
            val nj = c.j + nd.dj
            if (ni < 0 || nj < 0 || ni >= map.blocks || nj >= map.blocks) {
                c.ti = c.i
                c.tj = c.j
            } else {
                c.ti = ni
                c.tj = nj
            }
        }
    }

    /** Pick the road out of this intersection that gets closest to the player. */
    private fun chaseDir(c: Car, px: Float, py: Float): Dir {
        var best = c.dir
        var bestScore = Float.MAX_VALUE
        for (d in Dir.values()) {
            if (d == c.dir.opposite) continue
            val ti = c.i + d.di
            val tj = c.j + d.dj
            if (ti < 0 || tj < 0 || ti >= map.blocks || tj >= map.blocks) continue
            val score = hypot(map.nodeCenterX(ti) - px, map.nodeCenterY(tj) - py) +
                if (d == c.dir) -30f else 0f
            if (score < bestScore) {
                bestScore = score
                best = d
            }
        }
        return best
    }
}
