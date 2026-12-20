package com.msse.pixelcity.world

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * An oriented box: a car body that can be rotated.
 */
class Obb(val cx: Float, val cy: Float, val halfW: Float, val halfH: Float, val angle: Float) {
    val ux = cos(angle)
    val uy = sin(angle)
    val vx = -sin(angle)
    val vy = cos(angle)
}

/**
 * Separating-axis test for two oriented boxes.
 *
 * A plain axis-aligned test inflates a rotated car's footprint, which is what
 * used to wedge the player's car in an intersection: a car turned 45 degrees
 * looked 1.4x bigger and touched everything around it. Testing the real shape
 * keeps a diagonal car narrow enough to slide out.
 */
object Sat {

    /**
     * Returns the minimum push that separates [a] from [b] as [dx, dy], or null
     * when they do not overlap. The push moves [a] away from [b].
     */
    fun overlap(a: Obb, b: Obb, pad: Float = 0f): FloatArray? {
        val axes = arrayOf(
            floatArrayOf(a.ux, a.uy),
            floatArrayOf(a.vx, a.vy),
            floatArrayOf(b.ux, b.uy),
            floatArrayOf(b.vx, b.vy)
        )
        var bestOverlap = Float.MAX_VALUE
        var bestX = 0f
        var bestY = 0f
        val dx = a.cx - b.cx
        val dy = a.cy - b.cy

        for (axis in axes) {
            val ax = axis[0]
            val ay = axis[1]
            val ra = a.halfW * abs(ax * a.ux + ay * a.uy) + a.halfH * abs(ax * a.vx + ay * a.vy)
            val rb = b.halfW * abs(ax * b.ux + ay * b.uy) + b.halfH * abs(ax * b.vx + ay * b.vy)
            val distance = dx * ax + dy * ay
            val overlap = ra + rb + pad - abs(distance)
            if (overlap <= 0f) return null
            if (overlap < bestOverlap) {
                bestOverlap = overlap
                val sign = if (distance < 0f) -1f else 1f
                bestX = ax * overlap * sign
                bestY = ay * overlap * sign
            }
        }
        return floatArrayOf(bestX, bestY)
    }
}

/**
 * Separating-axis test between an oriented box and an axis-aligned rectangle.
 *
 * Returns the smallest push that separates the box from the rectangle (moving
 * the box), or null when they do not overlap. Used for map collision so a
 * turned car is tested with its real shape instead of a fat bounding box.
 */
fun overlapRect(
    cx: Float, cy: Float, halfW: Float, halfH: Float, angle: Float,
    rx: Float, ry: Float, rw: Float, rh: Float
): FloatArray? {
    val ux = cos(angle)
    val uy = sin(angle)
    val vx = -uy
    val vy = ux
    val bcx = rx + rw * 0.5f
    val bcy = ry + rh * 0.5f
    val hx = rw * 0.5f
    val hy = rh * 0.5f
    val dx = cx - bcx
    val dy = cy - bcy

    var bestOverlap = Float.MAX_VALUE
    var bestX = 0f
    var bestY = 0f

    // the box's two axes and the rectangle's two axes
    for (k in 0 until 4) {
        val ax: Float
        val ay: Float
        when (k) {
            0 -> { ax = ux; ay = uy }
            1 -> { ax = vx; ay = vy }
            2 -> { ax = 1f; ay = 0f }
            else -> { ax = 0f; ay = 1f }
        }
        val ra = halfW * abs(ax * ux + ay * uy) + halfH * abs(ax * vx + ay * vy)
        val rb = hx * abs(ax) + hy * abs(ay)
        val distance = dx * ax + dy * ay
        val overlap = ra + rb - abs(distance)
        if (overlap <= 0f) return null
        if (overlap < bestOverlap) {
            bestOverlap = overlap
            val sign = if (distance < 0f) -1f else 1f
            bestX = ax * overlap * sign
            bestY = ay * overlap * sign
        }
    }
    return floatArrayOf(bestX, bestY)
}
