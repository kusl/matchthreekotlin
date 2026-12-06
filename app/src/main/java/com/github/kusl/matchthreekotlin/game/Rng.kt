package com.github.kusl.matchthreekotlin.game

/**
 * SplitMix64. The whole generator is one Long, so a game copy carries its exact future refills.
 * That is what lets autoplay rewind to any earlier position and replay a found line exactly.
 */
class Rng(var state: Long) {

    fun nextLong(): Long {
        state += -7046029254386353131L // 0x9E3779B97F4A7C15
        var z = state
        z = (z xor (z ushr 30)) * -4658895280553007687L // 0xBF58476D1CE4E5B9
        z = (z xor (z ushr 27)) * -7723592293110705685L // 0x94D049BB133111EB
        return z xor (z ushr 31)
    }

    /** Uniform in [0, bound). */
    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        return ((nextLong() ushr 1) % bound).toInt()
    }

    fun copy(): Rng = Rng(state)
}
