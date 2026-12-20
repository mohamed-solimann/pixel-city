package com.msse.pixelcity.world

enum class Light { RED, YELLOW, GREEN }

/**
 * Traffic-light timing for every intersection. Each intersection runs the same
 * 12 second cycle with a fixed offset, so neighbouring crossings fall out of
 * phase and the city does not stop and go all at once.
 */
class Signals(private val blocks: Int) {

    private val offset = Array(blocks) { i -> IntArray(blocks) { j -> (i * 7 + j * 11) % 12 } }

    var time = 0f
        private set

    /** Intersections whose light a car has knocked down: they stop controlling traffic. */
    private val broken = HashSet<Long>()

    fun breakLight(i: Int, j: Int) {
        if (i < 0 || j < 0 || i >= blocks || j >= blocks) return
        broken.add(i.toLong() * 1000L + j)
    }

    fun isBroken(i: Int, j: Int): Boolean =
        i >= 0 && j >= 0 && i < blocks && j < blocks && broken.contains(i.toLong() * 1000L + j)

    fun update(dt: Float) {
        time += dt
    }

    private fun phase(i: Int, j: Int): Float = (time + offset[i][j]) % 12f

    fun northSouth(i: Int, j: Int): Light {
        val t = phase(i, j)
        return when {
            t < 5f -> Light.GREEN
            t < 6.2f -> Light.YELLOW
            else -> Light.RED
        }
    }

    fun eastWest(i: Int, j: Int): Light {
        val t = phase(i, j)
        return when {
            t < 5f -> Light.RED
            t < 6.2f -> Light.RED
            t < 11f -> Light.GREEN
            else -> Light.YELLOW
        }
    }

    fun isGreen(i: Int, j: Int, nsAxis: Boolean): Boolean {
        // a knocked-down light no longer holds anyone back
        if (isBroken(i, j)) return true
        return (if (nsAxis) northSouth(i, j) else eastWest(i, j)) == Light.GREEN
    }
}
