package com.meteomontana.android.ui.screens.schools

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Path
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first

// Filas del modo «Vías/Bloques» de Escuelas (cabecera de grupo, fila de vía y mini-topo), fuera de SchoolListScreen.kt.

/** Miniatura de resultado: foto + trazo fino SIN badge de número/tipo de
 *  inicio (ese badge de TopoPhotoCanvas está pensado para el visor grande;
 *  a 44dp tapaba la foto entera — Álvaro, 2026-10-01: "se ve fatal"). Solo
 *  se intuye la línea. */
@Composable
internal fun MiniTopoThumbnail(photoUrl: String, linePath: String?, grade: String?, modifier: Modifier = Modifier) {
    val points = remember(linePath) {
        val raw = com.meteomontana.android.ui.components.parseLineStroke(linePath).points
        val out = mutableListOf<androidx.compose.ui.geometry.Offset>()
        raw.forEach { pt ->
            val last = out.lastOrNull()
            if (last == null || kotlin.math.abs(pt.x - last.x) + kotlin.math.abs(pt.y - last.y) > 0.004f) out.add(pt)
        }
        out
    }
    val argb = com.meteomontana.android.domain.util.gradeArgb(grade).first
    Box(
        modifier
            .clip(RoundedCornerShape(4.dp))
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
    ) {
        coil.compose.AsyncImage(
            model = photoUrl, contentDescription = null,
            modifier = Modifier.fillMaxSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop
        )
        if (points.size >= 2) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val path = Path()
                val pts = points.map { androidx.compose.ui.geometry.Offset(it.x * size.width, it.y * size.height) }
                path.moveTo(pts[0].x, pts[0].y)
                pts.drop(1).forEach { path.lineTo(it.x, it.y) }
                drawPath(path, color = androidx.compose.ui.graphics.Color(argb.toInt()),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx(),
                        cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            }
        }
    }
}
