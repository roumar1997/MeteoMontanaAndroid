package com.meteomontana.android.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import coil.request.ImageRequest
import coil.size.Precision
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.Alignment
import coil.compose.AsyncImage
import com.meteomontana.android.domain.util.renderTopo
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.core.ui.R

/**
 * Foto de topo para MIRAR una piedra: llena el hueco, se amplía con dos dedos (o doble toque) y la línea elegida va gruesa
 * mientras las demás se quedan finas (un muro puede tener 13 sobre la misma foto).
 *
 * Solo se usa donde se mira UNA piedra. En listas se usa [TopoFill], que no lleva gestos: el pellizco pelearía con el
 * desplazamiento.
 */
@Composable
fun TopoPhotoViewer(
    photoUrl: String,
    lines: List<TopoLine>,
    modifier: Modifier = Modifier,
    /** Posición de la línea elegida; null = todas iguales. */
    focusedIndex: Int? = null,
    /** Número de la primera línea (piedras con varias fotos). */
    firstNumber: Int = 1,
    numberStep: Int = 1,
    onRatio: (Float) -> Unit = {}
) {
    TopoZoomBox(modifier, editable = false) { camera ->
        TopoFill(photoUrl, lines, Modifier.fillMaxSize(), focusedIndex, firstNumber, numberStep, zoom = { camera.strokeFactor() }, whole = true, onRatio = onRatio)
    }
}

/**
 * La foto llena el hueco, corrida para que se vean sus líneas. Si llenarlo cortara alguna, sale entera sobre ella misma
 * desenfocada: nunca con franjas negras a los lados.
 */
@Composable
fun TopoFill(
    photoUrl: String,
    lines: List<TopoLine>,
    modifier: Modifier = Modifier,
    focusedIndex: Int? = null,
    firstNumber: Int = 1,
    numberStep: Int = 1,
    /** Cuánto se encoge el trazo por la ampliación (1 = sin ampliar). */
    zoom: () -> Float = { 1f },
    /** Entera aunque el hueco no tenga su forma: mirando una piedra no se recorta nada. */
    whole: Boolean = false,
    /** Ancho entre alto de la foto, en cuanto se sabe. */
    onRatio: (Float) -> Unit = {}
) {
    var ratio by remember(photoUrl) { mutableStateOf<Float?>(null) }
    val points = remember(lines) { lines.flatMap { it.points } }
    BoxWithConstraints(modifier.clipToBounds().background(MaterialTheme.colorScheme.surface)) {
        val density = LocalDensity.current
        val place = ratio?.let {
            val box = with(density) { Size(maxWidth.toPx(), maxHeight.toPx()) }
            val sameShape = kotlin.math.abs(box.width / box.height - it) < 0.01f * it
            placePhoto(Size(it, 1f), box, 0f, points, whole = whole && !sameShape)
        }
        if (place?.whole == true) BlurredBackdrop(photoUrl)
        val at = place?.rect
        Box(
            if (at == null) Modifier.fillMaxSize()
            else with(density) {
                Modifier.offset(at.left.toDp(), at.top.toDp()).wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(at.width.toDp(), at.height.toDp())
            }
        ) {
            AsyncImage(
                model = photoUrl, contentDescription = stringResource(R.string.topo_photo_viewer_v2_foto_de_la_piedra),
                modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                onSuccess = { state -> topoAspectRatio(state.result.drawable.intrinsicWidth, state.result.drawable.intrinsicHeight).let { ratio = it; onRatio(it) } }
            )
            if (at != null && points.isNotEmpty()) Canvas(Modifier.fillMaxSize()) { drawTopo(lines, focusedIndex, firstNumber, numberStep, zoom()) }
        }
    }
}

/** La misma foto en pequeñito y estirada: queda desenfocada en cualquier Android, sin efectos especiales. */
@Composable
private fun BlurredBackdrop(url: String) {
    AsyncImage(
        // Clave propia: si no, Coil devuelve la copia grande que ya tiene y no hay desenfoque.
        ImageRequest.Builder(LocalContext.current).data(url).size(BLUR_SIDE).precision(Precision.EXACT).memoryCacheKey("$url#$BLUR_SIDE").build(),
        contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium
    )
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.25f)))
}

private const val BLUR_SIDE = 14

/** Las líneas sobre la foto. Los tamaños se dividen por la ampliación: el trazo mide siempre lo mismo en pantalla. */
fun DrawScope.drawTopo(lines: List<TopoLine>, focused: Int?, firstNumber: Int, numberStep: Int, zoom: Float) {
    val d = density
    val u = d * zoom
    val data = lines.mapIndexed { i, l ->
        l.toLineData().copy(strokeWidthPx = u * if (focused == null) 3.5f else if (focused == i) FOCUSED_STROKE else OTHER_STROKE)
    }
    val ops = renderTopo(
        data, size.width, size.height,
        badgeR = 9f * u to 7f * u, badgeTextPx = 10f * u to 3.5f * u,
        startR = 10.5f * u to 8.5f * u, startTextPx = 7f * u to 2.5f * u,
        dashPx = 12f * u to 9f * u, stripePx = 22f * u,
        // SIN la ampliación: si el abanico encoge al ampliar, los números se juntan y parece que la línea se desliza.
        fanSpacingPx = (9f * d * 2f + 4f) to (10.5f * d * 2f + 4f),
        english = java.util.Locale.getDefault().language == "en", firstNumber = firstNumber, numberStep = numberStep
    )
    ops.forEach { drawOp(it, drawContext.canvas.nativeCanvas) }
}

private const val FOCUSED_STROKE = 6f
private const val OTHER_STROKE = 2.2f
