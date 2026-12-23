package com.meteomontana.android.ui.screens.schools.map

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.nativeCanvas
import com.meteomontana.android.domain.util.WindField
import kotlinx.coroutines.isActive

private const val FRAME_MILLIS = 28f
private const val SHADES = 5

/**
 * El viento sobre el mapa: estelas blancas que serpentean hacia donde sopla y giran con el mapa. No capturan toques.
 * [bearing] se lee en cada fotograma, así que girar el mapa no recompone nada.
 */
@Composable
internal fun MapWindStreaks(fromDegrees: Int, speedKmh: Double, bearing: () -> Float) {
    val from by rememberUpdatedState(fromDegrees)
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val field = remember(maxWidth, maxHeight, speedKmh) { WindField(maxWidth.value, maxHeight.value, speedKmh) }
        val brush = remember(field) { StreakBrush(field) }
        var tick by remember { mutableLongStateOf(0L) }
        LaunchedEffect(field) {
            var last = withFrameMillis { it }
            while (isActive) withFrameMillis { now ->
                val dt = (now - last).toFloat()
                if (dt >= FRAME_MILLIS) {
                    last = now
                    field.step(dt.coerceAtMost(80f), (from - bearing()).toDouble(), now.toDouble())
                    tick = now
                }
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            tick   // cada paso repinta
            brush.draw(this)
        }
    }
}

/** Pinta todas las estelas en pocas llamadas: los tramos se reparten en [SHADES] intensidades y cada una va de golpe. */
private class StreakBrush(private val field: WindField) {
    private val segments = Array(SHADES) { FloatArray(field.count * WindField.TRAIL * 4) }
    private val used = IntArray(SHADES)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; strokeCap = Paint.Cap.ROUND }

    fun draw(scope: DrawScope) = with(scope) {
        used.fill(0)
        val d = density
        for (i in 0 until field.count) {
            val n = field.size(i)
            val strength = field.strength(i)
            if (strength <= 0f) continue
            for (k in 1 until n) {
                // La cola se desvanece: cuanto más viejo el punto, menos se ve.
                val shade = (strength * k / WindField.TRAIL * SHADES).toInt().coerceAtMost(SHADES - 1)
                add(shade, field.trailX(i, k - 1) * d, field.trailY(i, k - 1) * d, field.trailX(i, k) * d, field.trailY(i, k) * d)
            }
            if (n > 0) add((strength * SHADES).toInt().coerceAtMost(SHADES - 1), field.trailX(i, n - 1) * d, field.trailY(i, n - 1) * d, field.headX(i) * d, field.headY(i) * d)
        }
        val canvas = drawContext.canvas.nativeCanvas
        for (s in 0 until SHADES) {
            line.alpha = 40 + 200 * s / (SHADES - 1)
            line.strokeWidth = (1.1f + 1.1f * s / (SHADES - 1)) * d
            canvas.drawLines(segments[s], 0, used[s], line)
        }
    }

    private fun add(shade: Int, x0: Float, y0: Float, x1: Float, y1: Float) {
        val at = used[shade]
        val to = segments[shade]
        if (at + 4 > to.size) return
        to[at] = x0; to[at + 1] = y0; to[at + 2] = x1; to[at + 3] = y1
        used[shade] = at + 4
    }
}
