package com.meteomontana.android.ui.screens.share

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Shadow
import com.meteomontana.android.ui.components.drawOp
import com.meteomontana.android.ui.components.placePhoto
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.meteomontana.android.R
import com.meteomontana.android.data.map.MapStyles
import com.meteomontana.android.domain.util.MapTiles
import com.meteomontana.android.domain.util.gradeArgb
import com.meteomontana.android.domain.util.renderTopo
import com.meteomontana.android.ui.components.parseLineStroke
import com.meteomontana.android.ui.components.toLineData
import com.meteomontana.android.ui.components.toTopoLines
import com.meteomontana.android.ui.components.EasyGrade
import com.meteomontana.android.ui.screens.detail.stone.StoneLine
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.scoreColor

/** Foto aérea con el punto ([lat], [lon]) en [center]. Teselas sueltas: no hace falta montar un mapa. */
@Composable
internal fun ShareMap(lat: Double, lon: Double, width: Dp, height: Dp, center: DpOffset, modifier: Modifier = Modifier, zoom: Int = 17, side: Dp = 128.dp) {
    val tiles = remember(lat, lon, zoom, width, height, center, side) {
        val reach = maxOf(center.x, width - center.x, maxOf(center.y, height - center.y))
        MapTiles.around(lat, lon, zoom, (reach * 2 / side).toDouble()).map { it to DpOffset(center.x + side * it.dx.toFloat(), center.y + side * it.dy.toFloat()) }
            .filter { (_, at) -> at.x < width && at.y < height && at.x + side > 0.dp && at.y + side > 0.dp }
    }
    Box(modifier.size(width, height).clipToBounds().background(Color(0xFF3B3A2C))) {
        tiles.forEach { (t, at) ->
            ShareImage(
                MapStyles.SATELLITE.first().replace("{z}", "$zoom").replace("{x}", "${t.x}").replace("{y}", "${t.y}"),
                Modifier.align(Alignment.TopStart).offset(at.x, at.y).wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(side), maxSide = 256
            )
        }
    }
}

/** Punto naranja con halo: aquí está. */
@Composable
internal fun SharePin(modifier: Modifier = Modifier, small: Boolean = false) {
    val dot = if (small) 14.dp else 22.dp
    Box(modifier.size(if (small) dot else 40.dp).then(if (small) Modifier else Modifier.background(Color(0x59F0531C), CircleShape)), contentAlignment = Alignment.Center) {
        Box(Modifier.size(dot).background(Color.White, CircleShape).padding(3.dp).background(Color(0xFFF0531C), CircleShape))
    }
}

/**
 * Foto con sus líneas llenando el hueco, corrida para que se vean. Si aun así alguna se saldría, la foto va entera sobre
 * ella misma desenfocada. Con [focus], esa línea va gruesa y el resto fino. [clear] = lo que tapa el texto por abajo.
 */
@Composable
internal fun ShareTopo(
    url: String, lines: List<StoneLine>, focus: String?, modifier: Modifier = Modifier, clear: Dp = 0.dp, whole: Boolean = false,
    onRatio: (Float) -> Unit = {}
) {
    var natural by remember(url) { mutableStateOf<androidx.compose.ui.geometry.Size?>(null) }
    val strokes = remember(lines) { lines.associateWith { parseLineStroke(it.line.linePath) } }
    val wanted = remember(strokes, focus) { strokes.filterKeys { focus == null || it.line.id == focus }.values.flatMap { it.points } }
    BoxWithConstraints(modifier.clipToBounds()) {
        val density = LocalDensity.current
        val box = with(density) { androidx.compose.ui.geometry.Size(maxWidth.toPx(), maxHeight.toPx()) }
        val place = natural?.let { placePhoto(it, box, with(density) { clear.toPx() }, wanted, whole) }
        if (place?.whole != false && !whole) BlurredPhoto(url)
        val at = place?.rect
        Box(
            if (at == null) Modifier.fillMaxSize()
            else with(density) { Modifier.offset(at.left.toDp(), at.top.toDp()).wrapContentSize(Alignment.TopStart, unbounded = true).requiredSize(at.width.toDp(), at.height.toDp()) }
        ) {
            ShareImage(url, Modifier.fillMaxSize(), onSize = { w, h -> natural = androidx.compose.ui.geometry.Size(w, h); onRatio(w / h) })
            if (at != null) Canvas(Modifier.fillMaxSize()) { drawShareTopo(lines, focus) }
        }
    }
}

/** La misma foto en pequeñito y estirada: queda desenfocada en cualquier Android. */
@Composable
internal fun BlurredPhoto(url: String) {
    ShareImage(url, Modifier.fillMaxSize(), maxSide = 14)
    Box(Modifier.fillMaxSize().background(Color(0x66141412)))
}

private fun DrawScope.drawShareTopo(lines: List<StoneLine>, focus: String?) {
    val u = density
    val target = lines.firstOrNull { it.line.id == focus }
    // Siempre con su número arriba y su salida abajo (PIE, SIT…): sin ellos no se sabe por dónde empieza ni dónde acaba.
    fun paint(which: List<StoneLine>, stroke: Float, big: Float = 1f) {
        if (which.isEmpty()) return
        val data = which.map { it.line }.toTopoLines().map { it.toLineData().copy(strokeWidthPx = stroke * u) }
        renderTopo(
            data, size.width, size.height, badgeR = 9f * u * big to 7.4f * u * big, badgeTextPx = 10f * u * big to 3.5f * u * big,
            startR = 10.5f * u * big to 8.8f * u * big, startTextPx = 7f * u * big to 2.5f * u * big, dashPx = 12f * u to 9f * u, stripePx = 22f * u,
            fanSpacingPx = 22f * u to 25f * u, english = java.util.Locale.getDefault().language == "en", firstNumber = which.first().number,
            numberStep = if (which.size > 1 && which[1].number < which[0].number) -1 else 1
        ).forEach { drawOp(it, drawContext.canvas.nativeCanvas) }
    }
    if (target == null) { paint(lines, 3f); return }
    lines.filter { it != target }.forEach { paint(listOf(it), 2.2f) }
    // La que se comparte: continua, gruesa y con borde blanco, para que se vea en una miniatura.
    val points = parseLineStroke(target.line.linePath).points
    if (points.size > 1) {
        val path = Path().apply { points.forEachIndexed { i, p -> if (i == 0) moveTo(p.x * size.width, p.y * size.height) else lineTo(p.x * size.width, p.y * size.height) } }
        drawPath(path, Color.White, style = Stroke(8.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, lineColor(target.line.grade), style = Stroke(5.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
    paint(listOf(target), 0f, big = 1.25f)
}

/** Color del grado; los fáciles van en arena, que el blanco se pierde sobre blanco. */
internal fun lineColor(grade: String?): Color = gradeArgb(grade).let { (argb, _, easy) -> if (easy) EasyGrade else Color(argb.toInt()) }

/** El grado en grande, como título de la imagen. */
@Composable
internal fun ShareGrade(grade: String?, size: Int) {
    if (grade.isNullOrBlank()) return
    Text(
        grade.uppercase(), Modifier.clip(RoundedCornerShape((size * 0.42f).dp)).background(lineColor(grade)).padding(horizontal = (size * 0.62f).dp, vertical = (size * 0.32f).dp),
        color = if (gradeArgb(grade).third) Color(0xFF1C1C1A) else Color.White, maxLines = 1,
        style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = size.sp, lineHeight = size.sp, platformStyle = NoFontPadding)
    )
}

/** Pie: el logo, dónde es y la nota de hoy (si se sabe). */
@Composable
internal fun ShareFooter(title: String, detail: String, score: Int?, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val logo = remember { ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round)!!.toBitmap(132, 132).asImageBitmap() }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Image(logo, null, Modifier.size(40.dp).clip(CircleShape))
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 22.sp))
            Text(detail, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 16.sp))
        }
        if (score != null) Column(Modifier.clip(RoundedCornerShape(12.dp)).background(scoreColor(score)).padding(horizontal = 12.dp, vertical = 5.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$score", color = Color.White, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 21.sp, lineHeight = 22.sp, platformStyle = NoFontPadding))
            Text(stringResource(R.string.fl_share_today), color = Color.White, style = TextStyle(fontFamily = Sans, fontSize = 11.sp, lineHeight = 12.sp, platformStyle = NoFontPadding))
        }
    }
}

/** De quién es el satélite: hay que decirlo siempre que se use. */
@Composable
internal fun ShareMapCredit(modifier: Modifier = Modifier) = Text(
    "Esri", modifier.padding(6.dp), color = Color.White.copy(alpha = 0.7f), style = TextStyle(fontFamily = Sans, fontSize = 7.5.sp, platformStyle = NoFontPadding)
)

/** Texto blanco con sombra sobre la imagen; con [color], liso. */
@Composable
internal fun ShareWords(text: String, size: Int, modifier: Modifier = Modifier, serif: Boolean = false, bold: Boolean = serif, alpha: Float = 1f, color: Color? = null) = Text(
    text, modifier, color = color ?: Color.White.copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis,
    style = TextStyle(
        fontFamily = if (serif) Serif else Sans, fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium, fontSize = size.sp, lineHeight = (size * 1.15f).sp,
        shadow = if (color == null) Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 6f) else null, textAlign = TextAlign.Center, platformStyle = NoFontPadding
    )
)

/** Oscurece arriba, en medio y abajo para que el texto blanco se lea siempre. */
@Composable
internal fun ShareShade(top: Float, middle: Float, bottom: Float) {
    val dark = Color(0xFF141412)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to dark.copy(alpha = top), 0.4f to dark.copy(alpha = middle), 0.6f to dark.copy(alpha = middle), 1f to dark.copy(alpha = bottom))))
}
