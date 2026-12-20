package com.meteomontana.android.ui.screens.schools.map

import com.meteomontana.android.ui.theme.terraFillColor
import com.meteomontana.android.ui.theme.EyebrowTextStyle
import com.meteomontana.android.domain.model.Current
import androidx.compose.material3.Text
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.util.WindGuide
import com.meteomontana.android.ui.screens.detail.SchoolDetailUiState
import com.meteomontana.android.ui.screens.detail.SchoolDetailViewModel
import org.maplibre.android.maps.MapLibreMap
import kotlin.math.hypot

/**
 * El viento sobre el mapa de la escuela, encendido de serie: estelas con punta que corren HACIA donde sopla, girando
 * con el mapa, y el botón «VIENTO» de arriba para quitarlas. Las estelas no capturan toques. Sin dirección no sale nada.
 */
@Composable
internal fun MapWindStreaks(map: MapLibreMap?, viewModel: SchoolDetailViewModel, on: Boolean) {
    val current = currentWind(viewModel) ?: return
    val from = current.windDirection ?: return
    // Con una ficha abierta no se ven: se paran y no le quitan tiempo a la hoja.
    val sheetOpen by viewModel.blockSheetOpen.collectAsStateWithLifecycle()
    if (on && !sheetOpen) WindStreaks(map, from, current.windSpeed.toFloat())
}

@Composable
internal fun MapWindButton(viewModel: SchoolDetailViewModel, windOn: MutableState<Boolean>) {
    if (currentWind(viewModel)?.windDirection == null) return
    var on by windOn
    val shape = RoundedCornerShape(50)
    Box(
        Modifier.clip(shape)
            .background(if (on) terraFillColor() else MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.primary, shape)
            .toggleable(value = on, role = Role.Switch) { on = it }
            .padding(horizontal = 6.dp, vertical = 8.dp)
    ) {
        Text(
            stringResource(R.string.wind_map_toggle).uppercase(),
            style = EyebrowTextStyle.copy(letterSpacing = 0.sp), maxLines = 1, softWrap = false,
            color = if (on) Color.White else MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun currentWind(viewModel: SchoolDetailViewModel): Current? {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    return (state as? SchoolDetailUiState.Success)?.forecast?.current
}

@Composable
private fun WindStreaks(map: MapLibreMap?, fromDegrees: Int, speedKmh: Float) {
    var bearing by remember(map) { mutableStateOf(map?.cameraPosition?.bearing?.toFloat() ?: 0f) }
    DisposableEffect(map) {
        val listener = MapLibreMap.OnCameraMoveListener { bearing = map?.cameraPosition?.bearing?.toFloat() ?: 0f }
        map?.addOnCameraMoveListener(listener)
        onDispose { map?.removeOnCameraMoveListener(listener) }
    }
    // Más viento, estelas más rápidas: de 6 s por pasada (flojo) a 1,5 s (vendaval).
    val millis = (90_000 / speedKmh.coerceIn(15f, 60f)).toInt()
    val progress by rememberInfiniteTransition(label = "wind").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(millis, easing = LinearEasing), RepeatMode.Restart),
        label = "windProgress"
    )
    Canvas(Modifier.fillMaxSize().clipToBounds()) {
        drawRect(Color(0xFF06223D), alpha = 0.22f)
        // Cuadrado que cubre la pantalla en cualquier giro.
        val span = hypot(size.width, size.height)
        val left = center.x - span / 2
        val top = center.y - span / 2
        val lane = 58.dp.toPx()
        val length = 46.dp.toPx()
        val head = 6.dp.toPx()
        // El dibujo «mira al este» (90°); se gira a su rumbo, descontando el giro del mapa.
        rotate(WindGuide.headingDegrees(fromDegrees) - 90f - bearing) {
            var row = 0
            while (row * lane < span) {
                repeat(4) { k ->
                    // Desfase fijo por fila y estela, para que no desfilen en bloque.
                    val phase = (progress + k / 4f + (row * 0.37f) % 1f) % 1f
                    val x = left - length + phase * (span + length)
                    val y = top + row * lane + (k * 17 % 3) * 6.dp.toPx()
                    val tip = Offset(x + length, y)
                    drawLine(
                        Brush.horizontalGradient(listOf(Color.Transparent, Color.White), startX = x, endX = x + length),
                        Offset(x, y), tip, 2.5.dp.toPx(), StrokeCap.Round
                    )
                    drawLine(Color.White, Offset(tip.x - head, y - head), tip, 2.5.dp.toPx(), StrokeCap.Round)
                    drawLine(Color.White, Offset(tip.x - head, y + head), tip, 2.5.dp.toPx(), StrokeCap.Round)
                }
                row++
            }
        }
    }
}
