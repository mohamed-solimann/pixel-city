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

    fun isGreen(i: Int, j: Int, nsAxis: Boolean): Boolean =
        (if (nsAxis) northSouth(i, j) else eastWest(i, j)) == Light.GREEN
}
