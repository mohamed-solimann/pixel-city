package com.msse.pixelcity.world

import com.msse.pixelcity.GameConfig
import com.msse.pixelcity.assets.Atlas
import com.msse.pixelcity.entities.Car
import com.msse.pixelcity.entities.Dir
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.random.Random

/**
 * City traffic.
 *
 * Cars travel from intersection to intersection along their lane. Before moving
 * they check four things, in this order:
 *   1. the light at the intersection they are approaching,
 *   2. whether another car is already inside that intersection,
 *   3. how close the car in front is (follow distance),
 *   4. whether the next step would overlap any other body (hard guarantee).
 *
 * Rule 4 is what makes cars physically unable to pass through each other: a
 * move that would cause an overlap is simply never applied.
 */
class TrafficSystem(
    private val map: CityMap,
    private val signals: Signals,
    seed: Long = GameConfig.SEED + 7
) {
    private val rnd = Random(seed)
    val cars = ArrayList<Car>()

    /** Pedestrians the cars must not drive through. */
    var pedestrians: List<com.msse.pixelcity.entities.Pedestrian> = emptyList()

    /** Short-lived impact markers, drawn by the renderer. */
    class Impact(var x: Float, var y: Float, var life: Float)
    val impacts = ArrayList<Impact>()

    private val carSprites = arrayOf(
        "car_red", "car_blue", "car_white", "car_green", "car_yellow", "car_grey",
        "van_white", "van_blue", "van_orange", "car_blue", "car_white", "car_red"
    )

    fun spawn(atlas: Atlas, count: Int) {
        var guard = 0
        while (cars.size < count && guard++ < 4000) {
            val i = 1 + rnd.nextInt(map.blocks - 2)
            val j = 1 + rnd.nextInt(map.blocks - 2)
            val dirs = Dir.values().filter { valid(i, j, it) }
            if (dirs.isEmpty()) continue
            val car = makeCar(atlas, i, j, dirs[rnd.nextInt(dirs.size)])
            var ok = true
            for (other in cars) {
                if (abs(other.x - car.x) < 70f && abs(other.y - car.y) < 70f) {
                    ok = false
                    break
                }
            }
            if (ok) cars.add(car)
        }
    }

    private fun makeCar(atlas: Atlas, i: Int, j: Int, dir: Dir): Car {
        val sprite = carSprites[rnd.nextInt(carSprites.size)]
        val car = Car(sprite, atlas.width(sprite), atlas.height(sprite))
        car.i = i
        car.j = j
        car.dir = dir
        car.ti = i + dir.di
        car.tj = j + dir.dj
        car.base = 34f + rnd.nextFloat() * 14f
        car.speed = 34f + rnd.nextFloat() * 14f
        car.angle = dir.angle
        car.x = map.nodeCenterX(i)
        car.y = map.nodeCenterY(j)
        if (dir.perpendicularX) car.x += dir.off else car.y += dir.off
        return car
    }

    private fun valid(i: Int, j: Int, dir: Dir): Boolean {
        val ni = i + dir.di
        val nj = j + dir.dj
        return ni >= 0 && ni < map.blocks && nj >= 0 && nj < map.blocks
    }

    private fun chooseDir(car: Car): Dir {
        val options = ArrayList<Dir>(4)
        val back = car.dir.opposite
        for (d in Dir.values()) {
            if (!valid(car.i, car.j, d)) continue
            if (d == back && rnd.nextFloat() < 0.97f) continue
            options.add(d)
        }
        if (options.isEmpty()) return back
        if (options.contains(car.dir) && rnd.nextFloat() < 0.6f) return car.dir
        return options[rnd.nextInt(options.size)]
    }

    /** True when a body centred at (x, y) would overlap another car. */
    /** True when the car would overlap another car if it sat at (x, y). */
    /** The car that would be overlapped at (x, y), or null. */
    fun carAt(x: Float, y: Float, self: Car?, pad: Float): Car? {
        if (self == null) return null
        return firstOverlap(x, y, self)
    }

    fun overlaps(x: Float, y: Float, self: Car?, pad: Float): Boolean {
        if (self == null) return false
        val a = Obb(x, y, self.w / 2f, self.h / 2f, self.angle)
        for (other in cars) {
            if (other === self) continue
            val b = Obb(other.x, other.y, other.w / 2f, other.h / 2f, other.angle)
            if (Sat.overlap(a, b, pad) != null) return true
        }
        return false
    }

    /**
     * The smallest push that would free this car from whatever it is overlapping,
     * or null when it is clear. Used to un-wedge the player instead of freezing.
     */
    fun penetration(self: Car): FloatArray? {
        val a = Obb(self.x, self.y, self.w / 2f, self.h / 2f, self.angle)
        var best: FloatArray? = null
        var bestLength = 0f
        for (other in cars) {
            if (other === self) continue
            val b = Obb(other.x, other.y, other.w / 2f, other.h / 2f, other.angle)
            val push = Sat.overlap(a, b, 0f) ?: continue
            val length = abs(push[0]) + abs(push[1])
            if (length > bestLength) {
                bestLength = length
                best = push
            }
        }
        return best
    }

    fun update(dt: Float) {
        for (car in cars) {
            if (!car.driver) step(car, dt)
        }
        var i = impacts.size - 1
        while (i >= 0) {
            impacts[i].life -= dt
            if (impacts[i].life <= 0f) impacts.removeAt(i)
            i--
        }
    }

    /** First car a body at (x, y) would overlap, if any. */
    private fun firstOverlap(x: Float, y: Float, self: Car): Car? {
        val a = Obb(x, y, self.w / 2f, self.h / 2f, self.angle)
        for (other in cars) {
            if (other === self) continue
            val b = Obb(other.x, other.y, other.w / 2f, other.h / 2f, other.angle)
            if (Sat.overlap(a, b, 2f) != null) return other
        }
        return null
    }

    /** Records a crash: both cars stop dead for a moment and a mark is left. */
    private fun crash(a: Car, b: Car?, x: Float, y: Float) {
        a.speed = 0f
        a.bump = 0.6f
        a.still = 0f
        if (b != null) {
            b.speed = 0f
            b.bump = 0.45f
            b.still = 0f
            // shove the struck car out of the way so nobody ends up wedged
            val sx = b.x - a.x
            val sy = b.y - a.y
            val len = kotlin.math.hypot(sx, sy)
            if (len > 0.01f) {
                b.x += sx / len * 5f
                b.y += sy / len * 5f
            }
        }
        impacts.add(Impact(x, y, 0.5f))
    }

    private fun step(c: Car, dt: Float) {
        val d = c.dir
        val tx = map.nodeCenterX(c.ti)
        val ty = map.nodeCenterY(c.tj)
        var target = c.base

        val along = if (d.perpendicularX) (ty - c.y) * d.dy else (tx - c.x) * d.dx

        if (c.bump > 0f) {
            c.bump -= dt
            c.speed = 0f
            return
        }

        c.still = if (c.speed < 1f) c.still + dt else 0f

        // slow down before turning
        if (along > 4f && along < 90f && abs(c.turn) > 0.2f) target = min(target, 24f)

        if (along > 4f && along < 74f) {
            if (!signals.isGreen(c.ti, c.tj, d.perpendicularX)) {
                target = 0f
            } else if (c.still < 5f) {
                // only one car inside an intersection at a time
                for (other in cars) {
                    if (other !== c && abs(other.x - tx) < 34f && abs(other.y - ty) < 34f) {
                        target = 0f
                        break
                    }
                }
            }
        }

        // never drive through a person: brake for anyone in the lane ahead
        for (person in pedestrians) {
            val ax = person.x - c.x
            val ay = person.y - c.y
            val ahead = ax * d.dx + ay * d.dy
            val side = abs(ax * d.dy - ay * d.dx)
            if (ahead > 0 && ahead < 52f && side < 22f) {
                target = min(target, max(0f, (ahead - 30f) * 2.2f))
            }
        }

        // follow distance
        for (other in cars) {
            if (other === c) continue
            val ax = other.x - c.x
            val ay = other.y - c.y
            val ahead = ax * d.dx + ay * d.dy
            val side = abs(ax * d.dy - ay * d.dx)
            if (ahead > 0 && ahead < 64f && side < 26f) {
                target = min(target, max(0f, (ahead - 52f) * 1.8f))
            }
        }

        c.speed += (target - c.speed) * min(1f, 6f * dt)
        if (c.speed < 0.5f) c.speed = max(0f, c.speed)

        var nx = c.x
        var ny = c.y
        if (d.perpendicularX) {
            ny = c.y + d.dy * c.speed * dt
            val diff = (tx + d.off) - c.x
            nx = c.x + diff * min(1f, 9f * dt)
        } else {
            nx = c.x + d.dx * c.speed * dt
            val diff = (ty + d.off) - c.y
            ny = c.y + diff * min(1f, 9f * dt)
        }

        // buildings, trees, poles and benches block cars too
        if (map.blocked(nx, ny, c.w * 0.45f, c.h * 0.45f)) {
            c.speed = 0f
            return
        }

        // a move that would overlap is a crash: stop both cars, leave an impact
        if (c.speed > 8f && !overlaps(c.x, c.y, c, 2f) && overlaps(nx, ny, c, 2f)) {
            crash(c, firstOverlap(nx, ny, c), (c.x + nx) / 2f, (c.y + ny) / 2f)
        } else {
            c.x = nx
            c.y = ny
        }

        var da = d.angle - c.angle
        while (da > Math.PI) da -= (Math.PI * 2).toFloat()
        while (da < -Math.PI) da += (Math.PI * 2).toFloat()
        c.angle += max(-6f * dt, min(6f * dt, da))

        val done = if (d.perpendicularX) (c.y - ty) * d.dy >= 0 else (c.x - tx) * d.dx >= 0
        if (done) {
            c.i = c.ti
            c.j = c.tj
            val nd = chooseDir(c)
            if (!valid(c.i, c.j, nd)) {
                c.ti = c.i
                c.tj = c.j
                return
            }
            var turn = nd.angle - d.angle
            while (turn > PI_F) turn -= PI2
            while (turn < -PI_F) turn += PI2
            c.turn = turn
            c.dir = nd
            c.ti = c.i + nd.di
            c.tj = c.j + nd.dj
        }
    }

    /**
     * Puts a car the player just left back into the traffic grid: snaps it to
     * the nearest intersection and lane, facing the closest valid direction.
     */
    fun rejoin(car: Car) {
        val blockLen = (map.block * map.tile).toFloat()
        val half = (map.tile * (map.block / 2)).toFloat()
        val i = ((car.x - half) / blockLen).roundToInt().coerceIn(0, map.blocks - 1)
        val j = ((map.world - car.y - half) / blockLen).roundToInt().coerceIn(0, map.blocks - 1)

        var best = Dir.E
        var bestDiff = Float.MAX_VALUE
        for (d in Dir.values()) {
            if (!valid(i, j, d)) continue
            var diff = d.angle - car.angle
            while (diff > PI_F) diff -= PI2
            while (diff < -PI_F) diff += PI2
            val distance = abs(diff)
            if (distance < bestDiff) {
                bestDiff = distance
                best = d
            }
        }
        if (!valid(i, j, best)) best = best.opposite

        car.i = i
        car.j = j
        car.dir = best
        car.angle = best.angle
        car.ti = i + best.di
        car.tj = j + best.dj
        car.x = map.nodeCenterX(i)
        car.y = map.nodeCenterY(j)
        if (best.perpendicularX) car.x += best.off else car.y += best.off
        car.speed = 0f
        car.still = 0f
    }

    private companion object {
        const val PI_F = 3.1415927f
        const val PI2 = 6.2831855f
    }
}
