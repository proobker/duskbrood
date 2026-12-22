package com.duskbrood.game

import com.duskbrood.sim.Spr

/** Death particles and damage numbers in ring buffers: new ones overwrite the oldest. */
class Fx {
    private companion object { const val P = 300; const val N = 48 }
    private val x = FloatArray(P); private val y = FloatArray(P); private val vx = FloatArray(P); private val vy = FloatArray(P)
    private val life = FloatArray(P); private val color = IntArray(P)
    private var p = 0
    private val nx = FloatArray(N); private val ny = FloatArray(N); private val nLife = FloatArray(N)
    private val text = Array(N) { "" }; private val crit = BooleanArray(N)
    private var n = 0
    private val rnd = java.util.Random()
    private val numbers = Array(1000) { it.toString() }

    fun clear() { life.fill(0f); nLife.fill(0f) }

    fun burst(cx: Float, cy: Float, count: Int, c: Int) {
        repeat(count) {
            val a = rnd.nextFloat() * 6.283f; val s = 20 + rnd.nextFloat() * 55
            x[p] = cx; y[p] = cy; vx[p] = kotlin.math.cos(a) * s; vy[p] = kotlin.math.sin(a) * s
            life[p] = .3f + rnd.nextFloat() * .3f; color[p] = c
            p = (p + 1) % P
        }
    }

    fun number(cx: Float, cy: Float, amount: Int, isCrit: Boolean) {
        nx[n] = cx + rnd.nextFloat() * 8 - 4; ny[n] = cy - 8; nLife[n] = .55f; crit[n] = isCrit
        text[n] = if (amount in 0..999) numbers[amount] else amount.toString()
        n = (n + 1) % N
    }

    fun update(dt: Float) {
        for (i in 0 until P) if (life[i] > 0) { life[i] -= dt; x[i] += vx[i] * dt; y[i] += vy[i] * dt; vx[i] *= .94f; vy[i] *= .94f }
        for (i in 0 until N) if (nLife[i] > 0) { nLife[i] -= dt; ny[i] -= 22 * dt }
    }

    fun draw(g: Gfx) {
        for (i in 0 until P) if (life[i] > 0) g.spr(Spr.PIXEL, x[i], y[i], 1f + life[i] * 4, color = color[i])
        for (i in 0 until N) if (nLife[i] > 0) {
            val a = (minOf(1f, nLife[i] * 4) * 255).toInt() shl 24
            g.text(text[i], nx[i], ny[i], a or (if (crit[i]) 0xFFC040 else 0xFFFFFF), if (crit[i]) 1.4f else .8f, .5f)
        }
    }
}
