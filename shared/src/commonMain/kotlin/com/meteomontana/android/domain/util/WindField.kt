package com.meteomontana.android.domain.util

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * El viento sobre el mapa como estelas que serpentean HACIA donde sopla. Aquí solo se mueven las partículas; cada
 * plataforma las pinta. Trabaja en puntos (dp / pt), así que en todos los móviles se ve igual de denso.
 */
class WindField(private val width: Float, private val height: Float, speedKmh: Double, seed: Int = 7) {

    private val random = Random(seed)
    private val speed = speedKmh.coerceIn(4.0, 60.0).toFloat()
    private val pace = (34f + speed * 3.1f) / 1000f

    val count: Int = (54 + speed * 1.1f).roundToInt()

    private val x = FloatArray(count)
    private val y = FloatArray(count)
    private val life = FloatArray(count)
    private val span = FloatArray(count)
    private val vigor = FloatArray(count)
    private val points = IntArray(count)
    private val trail = FloatArray(count * TRAIL * 2)

    init { for (i in 0 until count) spawn(i, anywhereInLife = true) }

    /** Avanza [dtMs]. [fromDegrees] = de dónde viene (0 = norte), ya descontado el giro del mapa. */
    fun step(dtMs: Float, fromDegrees: Double, timeMs: Double) {
        val heading = (fromDegrees + 90) * PI / 180
        for (i in 0 until count) {
            life[i] += dtMs
            val out = x[i] < -MARGIN || y[i] < -MARGIN || x[i] > width + MARGIN || y[i] > height + MARGIN
            if (life[i] > span[i] || out) { spawn(i, anywhereInLife = false); continue }
            val a = heading + 0.42 * sin(x[i] * 0.0125 + y[i] * 0.007 + timeMs * 0.0002) +
                0.3 * sin(y[i] * 0.021 - x[i] * 0.005 - timeMs * 0.0003)
            x[i] += (cos(a) * pace * vigor[i] * dtMs).toFloat()
            y[i] += (sin(a) * pace * vigor[i] * dtMs).toFloat()
            remember(i)
        }
    }

    /** Cuánto se ve la partícula: aparece y se apaga en medio segundo. */
    fun strength(i: Int): Float = max(0f, min(1f, min(life[i] / FADE, (span[i] - life[i]) / FADE)))

    fun headX(i: Int): Float = x[i]
    fun headY(i: Int): Float = y[i]
    fun size(i: Int): Int = points[i]

    /** Punto [k] de la estela, del más viejo al más nuevo. */
    fun trailX(i: Int, k: Int): Float = trail[(i * TRAIL + k) * 2]
    fun trailY(i: Int, k: Int): Float = trail[(i * TRAIL + k) * 2 + 1]

    private fun remember(i: Int) {
        val base = i * TRAIL * 2
        val n = points[i]
        if (n > 0 && hypot(x[i] - trail[base + (n - 1) * 2], y[i] - trail[base + (n - 1) * 2 + 1]) <= SPACING) return
        if (n == TRAIL) trail.copyInto(trail, base, base + 2, base + TRAIL * 2) else points[i] = n + 1
        val at = base + (points[i] - 1) * 2
        trail[at] = x[i]
        trail[at + 1] = y[i]
    }

    private fun spawn(i: Int, anywhereInLife: Boolean) {
        x[i] = random.nextFloat() * (width + 160) - 80
        y[i] = random.nextFloat() * (height + 160) - 80
        span[i] = 2600 + random.nextFloat() * 3400
        life[i] = if (anywhereInLife) random.nextFloat() * span[i] else 0f
        vigor[i] = 0.65f + random.nextFloat() * 0.7f
        points[i] = 0
    }

    companion object {
        /** Puntos que recuerda cada estela. */
        const val TRAIL = 26
        private const val SPACING = 4.5f
        private const val MARGIN = 120f
        private const val FADE = 500f
    }
}
