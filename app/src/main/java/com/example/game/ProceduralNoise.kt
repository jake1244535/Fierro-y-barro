package com.example.game

import kotlin.math.floor

/**
 * Deterministic 2D value noise & fractal Brownian motion (fBM)
 * shared by terrain geometry generation and wheel/ground physics queries
 * so visual bumps, mud patches, and physics heights match 1:1.
 */
object ProceduralNoise {
    private fun hash2(ix: Int, iy: Int, seed: Int): Float {
        var h = ix * 374761393 + iy * 668265263 + seed * 1442695041
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0x7FFFFFFF).toFloat() / 2147483647f
    }

    private fun fade(t: Float): Float = t * t * (3f - 2f * t)

    fun noise2(x: Float, y: Float, seed: Int = 17): Float {
        val xi = floor(x).toInt()
        val yi = floor(y).toInt()
        val fx = x - xi
        val fy = y - yi
        val u = fade(fx)
        val v = fade(fy)

        val n00 = hash2(xi, yi, seed)
        val n10 = hash2(xi + 1, yi, seed)
        val n01 = hash2(xi, yi + 1, seed)
        val n11 = hash2(xi + 1, yi + 1, seed)

        val nx0 = n00 + (n10 - n00) * u
        val nx1 = n01 + (n11 - n01) * u
        return nx0 + (nx1 - nx0) * v
    }

    /** Normalized fBM returning roughly 0f..1f */
    fun fbm2(x: Float, y: Float, octaves: Int = 3, seed: Int = 17): Float {
        var sum = 0f
        var amp = 0.5f
        var freq = 1f
        var norm = 0f
        for (i in 0 until octaves) {
            sum += noise2(x * freq, y * freq, seed + i * 31) * amp
            norm += amp
            amp *= 0.5f
            freq *= 2.07f
        }
        return if (norm > 0f) (sum / norm).coerceIn(0f, 1f) else 0f
    }

    /** Signed fBM returning roughly -1f..1f */
    fun signedFbm2(x: Float, y: Float, octaves: Int = 3, seed: Int = 17): Float =
        fbm2(x, y, octaves, seed) * 2f - 1f
}
