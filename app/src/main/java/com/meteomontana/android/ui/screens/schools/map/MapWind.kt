package com.meteomontana.android.ui.screens.schools.map

import android.graphics.Paint
import android.graphics.PointF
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
import androidx.compose.ui.platform.LocalDensity
import com.meteomontana.android.domain.util.WindField
import kotlinx.coroutines.isActive
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap

private const val FRAME_MILLIS = 28f
private const val SHADES = 5

/**
 * El viento sobre el mapa: estelas blancas que serpentean hacia donde sopla, pegadas al suelo: se mueven, se acercan y giran con el
 * mapa. No capturan toques. [map] se lee en cada fotograma, así que mover el mapa no recompone nada.
 */
@Composable
internal fun MapWindStreaks(fromDegrees: Int, speedKmh: Double, map: () -> MapLibreMap?) {
    val from by rememberUpdatedState(fromDegrees)
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val field = remember(maxWidth, maxHeight, speedKmh) { WindField(maxWidth.value, maxHeight.value, speedKmh) }
        val brush = remember(field) { StreakBrush(field) }
        val density = LocalDensity.current.density
        val anchor = remember(field) { GroundAnchor(field, density) }
        var tick by remember { mutableLongStateOf(0L) }
        LaunchedEffect(field, anchor) {
            var last = withFrameMillis { it }
            while (isActive) withFrameMillis { now ->
                val view = map()
                // Mientras se mueve el mapa van a su ritmo; quietas, a la mitad de fotogramas basta.
                val moved = view != null && anchor.follow(view)
                val dt = (now - last).toFloat()
                if (dt >= FRAME_MILLIS) {
                    last = now
                    field.step(dt.coerceAtMost(80f), from - (view?.cameraPosition?.bearing ?: 0.0), now.toDouble())
                    tick = now
                } else if (moved) tick = now
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            tick   // cada paso repinta
            brush.draw(this)
        }
    }
}

/** Dos sitios del suelo bajo dos puntos fijos de la pantalla: por dónde los pinta ahora el mapa se sabe cómo se ha movido. */
private class GroundAnchor(private val field: WindField, private val density: Float) {
    private var near: LatLng? = null
    private var far: LatLng? = null

    fun follow(map: MapLibreMap): Boolean {
        val a = near; val b = far
        if (a == null || b == null) { hold(map); return false }
        val toA = map.projection.toScreenLocation(a)
        val toB = map.projection.toScreenLocation(b)
        val moved = field.follow(toA.x / density, toA.y / density, toB.x / density, toB.y / density)
        if (moved) hold(map)
        return moved
    }

    private fun hold(map: MapLibreMap) {
        near = map.projection.fromScreenLocation(PointF(field.nearX * density, field.nearY * density))
        far = map.projection.fromScreenLocation(PointF(field.farX * density, field.farY * density))
    }
}

/** Pinta todas las estelas en pocas llamadas: `WindField` da los tramos repartidos en [SHADES] intensidades y cada una va de golpe. */
private class StreakBrush(private val field: WindField) {
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.WHITE; strokeCap = Paint.Cap.ROUND }

    fun draw(scope: DrawScope) = with(scope) {
        val segments = field.segments(SHADES)
        val canvas = drawContext.canvas.nativeCanvas
        canvas.save()
        canvas.scale(density, density)
        var at = SHADES
        for (s in 0 until SHADES) {
            val size = segments[s].toInt() * 4
            line.alpha = 40 + 200 * s / (SHADES - 1)
            line.strokeWidth = 1.1f + 1.1f * s / (SHADES - 1)
            canvas.drawLines(segments, at, size, line)
            at += size
        }
        canvas.restore()
    }
}
