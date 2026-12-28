package net.civhorizons.horizons.world.spawn

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class SpawnCircle(val radius: Int) {

    init {
        require(radius >= 0) { "Radius $radius is below 0" }
    }

    fun randomColumn(random: Random): BlockColumn {
        val distance = radius * sqrt(random.nextDouble())
        val angle = random.nextDouble(2 * PI)
        return BlockColumn(floor(distance * cos(angle)).toInt(), floor(distance * sin(angle)).toInt())
    }

    fun distanceTo(x: Double, z: Double): Double = (hypot(x, z) - radius).coerceAtLeast(0.0)
}

data class BlockColumn(val x: Int, val z: Int)
