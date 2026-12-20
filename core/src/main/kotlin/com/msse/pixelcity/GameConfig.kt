package com.msse.pixelcity

/**
 * Central tuning values for the game. Kept in one place so new districts,
 * vehicles or missions can be added without hunting through the code.
 */
object GameConfig {
    /** Pixel size of one map tile. All art is authored at this resolution. */
    const val TILE = 32

    /** Tiles per city block, including the road ring. */
    const val BLOCK = 10

    /** Blocks per axis. 10 x 10 blocks = 100 x 100 tiles = 3200 x 3200 world units. */
    const val BLOCKS = 10

    /** World size in tiles. */
    const val TILES = BLOCK * BLOCKS

    /** World size in world units. */
    const val WORLD = (TILES * TILE).toFloat()

    /** How much of the city is visible across the screen, in tiles. */
    const val TILES_VISIBLE = 20f

    /** Reference view width in world units. */
    const val VIEW_WIDTH = TILES_VISIBLE * TILE

    /** Deterministic city layout seed. */
    const val SEED = 20261221L

    /** Number of AI cars roaming the city. */
    const val CAR_COUNT = 64

    const val PLAYER_SPEED = 96f
    const val PLAYER_ENTER_RANGE = 72f
    const val CAR_MAX_SPEED = 190f
}
