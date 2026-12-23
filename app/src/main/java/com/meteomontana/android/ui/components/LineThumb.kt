package com.meteomontana.android.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Landscape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import coil.compose.rememberAsyncImagePainter
import com.meteomontana.android.domain.util.LineThumbCrop
import com.meteomontana.android.domain.util.gradeArgb

/** Miniatura de una vía: la foto recortada sobre SU línea, con el trazo del color del grado y borde blanco. */
@Composable
fun LineThumb(photoUrl: String?, linePath: String?, grade: String?, modifier: Modifier = Modifier, side: Dp = 54.dp) {
    val shape = RoundedCornerShape(12.dp)
    if (photoUrl.isNullOrBlank()) {
        Box(modifier.size(side).clip(shape).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Landscape, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val points = remember(linePath) { parseLineStroke(linePath).points.map { it.x.toDouble() to it.y.toDouble() } }
    val px = with(LocalDensity.current) { side.roundToPx() }
    val painter = rememberAsyncImagePainter(
        coil.request.ImageRequest.Builder(LocalContext.current).data(photoUrl).size(px * 3).scale(coil.size.Scale.FIT).build()
    )
    val ready = painter.state is AsyncImagePainter.State.Success
    val stroke = Color(gradeArgb(grade).first.toInt())
    // El tamaño de carga se fija a mano: la foto se dibuja en un lienzo y no hay componente que lo diga.
    Box(modifier.size(side).clip(shape).background(MaterialTheme.colorScheme.surface)) {
        if (ready) Canvas(Modifier.size(side)) {
            val s = painter.intrinsicSize
            val place = LineThumbCrop.place((s.width / s.height).toDouble(), points)
            val w = (place.width * size.width).toFloat()
            val h = (place.height * size.height).toFloat()
            translate((place.left * size.width).toFloat(), (place.top * size.height).toFloat()) {
                with(painter) { draw(Size(w, h)) }
                if (points.size < 2) return@translate
                val path = Path().apply {
                    points.forEachIndexed { i, (x, y) ->
                        val p = Offset(x.toFloat() * w, y.toFloat() * h)
                        if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                    }
                }
                drawPath(path, Color.White, style = Stroke(4.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(path, stroke, style = Stroke(2.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
