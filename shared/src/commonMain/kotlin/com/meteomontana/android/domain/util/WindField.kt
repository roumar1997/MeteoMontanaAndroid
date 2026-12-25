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

    /** Dos puntos fijos de la pantalla: por dónde acaban al mover el mapa se sabe cuánto se ha movido, acercado y girado. */
    val nearX: Float = width * 0.25f
    val nearY: Float = height * 0.25f
    val farX: Float = width * 0.75f
    val farY: Float = height * 0.75f

    /**
     * El mapa se ha movido: lo que estaba en ([nearX], [nearY]) y ([farX], [farY]) está ahora en [toNearX]… Las estelas van pegadas al
     * suelo, así que se mueven, se separan y giran con él. false = no se ha movido nada que se note.
     */
    fun follow(toNearX: Float, toNearY: Float, toFarX: Float, toFarY: Float): Boolean {
        val moved = max(hypot(toNearX - nearX, toNearY - nearY), hypot(toFarX - farX, toFarY - farY))
        if (!(moved >= STILL)) return false
        val w = farX - nearX; val h = farY - nearY
        val toW = toFarX - toNearX; val toH = toFarY - toNearY
        val size = w * w + h * h
        val re = (toW * w + toH * h) / size
        val im = (toH * w - toW * h) / size
        val scale = hypot(re, im)
        // Un salto a otro sitio: no hay nada que seguir.
        if (!(scale in 0.2f..5f) || moved > 3 * max(width, height)) { for (i in 0 until count) spawn(i, anywhereInLife = true); return true }
        for (i in 0 until count) {
            // Al alejar, las de antes se juntan en el centro: las que sobran nacen en otro sitio.
            if (scale < 1f && random.nextFloat() > scale * scale) { spawn(i, anywhereInLife = false); continue }
            val px = x[i] - nearX; val py = y[i] - nearY
            x[i] = toNearX + re * px - im * py
            y[i] = toNearY + im * px + re * py
            for (k in 0 until points[i]) {
                val at = (i * TRAIL + k) * 2
                val tx = trail[at] - nearX; val ty = trail[at + 1] - nearY
                trail[at] = toNearX + re * tx - im * ty
                trail[at + 1] = toNearY + im * tx + re * ty
            }
        }
        return true
    }

    /** Cuánto se ve la partícula: aparece y se apaga en medio segundo. */
    fun strength(i: Int): Float = max(0f, min(1f, min(life[i] / FADE, (span[i] - life[i]) / FADE)))

    fun size(i: Int): Int = points[i]

    /** Punto [k] de la estela, del más viejo al más nuevo. */
    fun trailX(i: Int, k: Int): Float = trail[(i * TRAIL + k) * 2]
    fun trailY(i: Int, k: Int): Float = trail[(i * TRAIL + k) * 2 + 1]

    private var drawn = FloatArray(0)
    private var filled = IntArray(0)

    /** Un paso y lo que hay que pintar después: ver [segments]. */
    fun frame(dtMs: Float, fromDegrees: Double, timeMs: Double, shades: Int): FloatArray {
        step(dtMs, fromDegrees, timeMs)
        return segments(shades)
    }

    /**
     * Los tramos de todas las estelas repartidos en [shades] intensidades, de la que menos se ve a la que más. Primero van
     * cuántos hay de cada una; detrás, los tramos en ese orden (x0, y0, x1, y1). El array se reutiliza en cada paso.
     */
    fun segments(shades: Int): FloatArray {
        if (filled.size != shades) { filled = IntArray(shades); drawn = FloatArray(shades + count * TRAIL * 4) }
        filled.fill(0)
        eachSegment(shades) { shade, _, _, _, _ -> filled[shade]++ }
        var at = shades
        for (s in 0 until shades) { drawn[s] = filled[s].toFloat(); val n = filled[s]; filled[s] = at; at += n * 4 }
        eachSegment(shades) { shade, x0, y0, x1, y1 ->
            val to = filled[shade]
            drawn[to] = x0; drawn[to + 1] = y0; drawn[to + 2] = x1; drawn[to + 3] = y1
            filled[shade] = to + 4
        }
        return drawn
    }

    private inline fun eachSegment(shades: Int, draw: (shade: Int, x0: Float, y0: Float, x1: Float, y1: Float) -> Unit) {
        for (i in 0 until count) {
            val n = points[i]
            val strength = strength(i)
            if (strength <= 0f || n == 0) continue
            // La cola se desvanece: cuanto más viejo el punto, menos se ve.
            for (k in 1 until n) draw((strength * k / TRAIL * shades).toInt().coerceAtMost(shades - 1), trailX(i, k - 1), trailY(i, k - 1), trailX(i, k), trailY(i, k))
            draw((strength * shades).toInt().coerceAtMost(shades - 1), trailX(i, n - 1), trailY(i, n - 1), x[i], y[i])
        }
    }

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
        private const val STILL = 0.4f
    }
}
