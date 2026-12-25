package com.meteomontana.android.ui.screens.propose

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.material3.Icon
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.DialogSystemBars
import com.meteomontana.android.ui.components.TopoZoomBox
import com.meteomontana.android.ui.components.drawTopo
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.topoAspectRatio
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.detail.BoulderBloqueForm
import com.meteomontana.android.ui.screens.detail.guide.LineNumber
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.Terra

/** Sobre negro en los dos temas: lo que se mira es la foto. */
private val Ink = Color(0xFFF5F3EE)
private val Soft = Color(0xFFB8B3A5)
private val Pill = Color(0xFF2B2921)

/**
 * Las líneas sobre su foto: arriba las fotos de la piedra, abajo las líneas. Cada trazo se guarda al soltar, así que volver no
 * pierde nada; para arrepentirse está «deshacer».
 */
@Composable
internal fun LinesPage(editor: StoneFacesEditor, focus: EditorFocus, title: String) {
    val face = focus.face.coerceIn(0, editor.faces.lastIndex)
    val current = editor.faces[face]
    val lines = current.lines
    // Al añadir o quitar una línea se empieza otra hoja: el deshacer de antes ya no cuadraría con las que hay.
    val drawing = remember(face, lines.map { it.id }) { TopoDrawing(lines.map { it.linePath }, lines.toDraw(focus.target)) }
    LaunchedEffect(focus.target) { focus.target?.let { drawing.selected = lines.toDraw(it) } }
    val keep = { editor.setLines(face, editor.faces[face].lines.zip(drawing.result()) { line, points -> line.copy(linePath = points) }) }
    var adding by remember { mutableStateOf(false) }
    Dialog(focus::review, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        DialogSystemBars(onDark = true)
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                FloatingHeaderIcon(CumbreIcons.ChevronLeft, stringResource(R.string.pr_back), focus::review, tint = Ink)
                Box(Modifier.weight(1f).padding(start = 4.dp)) { FitText(title, Ink, TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp)) }
                FloatingHeaderIcon(CumbreIcons.Undo, stringResource(R.string.pr_undo), { drawing.undo(); keep() }, Modifier.alpha(if (drawing.canUndo) 1f else 0.35f), tint = Ink)
                FloatingTextButton(stringResource(R.string.pr_review), onClick = focus::review)
            }
            FaceStrip(editor, face, onPick = { focus.open(it); focus.askFirst(editor) }, onAdd = { adding = true })
            if (current.photo == null) Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { EmptyPhoto { adding = true } }
            else key(drawing) { DrawingPhoto(current.photo, lines, drawing, { editor.number(face, it) }, keep, Modifier.weight(1f).fillMaxWidth()) }
            LinePicker(lines, drawing, { editor.number(face, it) }, onAdd = { focus.addLine(editor) }, onData = { focus.line = it })
            if (lines.isNotEmpty() && current.photo != null) DrawingTools(drawing, lines.size, { editor.number(face, it) }, keep)
        }
    }
    FacePhotoSource(adding, { adding = false }) { uri, aspect ->
        if (current.photo == null) { editor.setPhoto(face, uri, aspect); focus.askFirst(editor) } else focus.addPhoto(editor, uri, aspect)
    }
}

/** La pedida o, si no, la primera que falta por dibujar. */
private fun List<BoulderBloqueForm>.toDraw(id: String?): Int =
    indexOfFirst { it.id == id }.takeIf { it >= 0 } ?: indexOfFirst { it.linePath.size < 2 }.coerceAtLeast(0)

/** Las fotos de la piedra, cada una con cuántas líneas tiene. */
@Composable
private fun FaceStrip(editor: StoneFacesEditor, selected: Int, onPick: (Int) -> Unit, onAdd: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        editor.faces.forEachIndexed { i, face ->
            val label = stringResource(R.string.fl_photo_number, i + 1)
            Box(
                Modifier.size(50.dp, 56.dp).clip(shape).background(Pill).border(2.dp, if (i == selected) Ink else Color.Transparent, shape)
                    .selectable(i == selected, role = Role.Tab) { onPick(i) }, contentAlignment = Alignment.Center
            ) {
                if (face.photo != null) AsyncImage(face.photo, label, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
                else Icon(CumbreIcons.Photo, label, Modifier.size(20.dp), tint = Soft)
                Text(
                    "${face.lines.count { !it.isBlank }}", Modifier.align(Alignment.BottomEnd).padding(3.dp).clip(RoundedCornerShape(7.dp)).background(Color.Black.copy(alpha = 0.66f))
                        .padding(horizontal = 6.dp), color = Color.White, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                )
            }
        }
        Box(Modifier.size(50.dp, 56.dp).clip(shape).background(Pill).clickable(role = Role.Button, onClick = onAdd), contentAlignment = Alignment.Center) {
            Icon(CumbreIcons.Camera, stringResource(R.string.pr_add_photo), Modifier.size(21.dp), tint = Ink)
        }
    }
}

/** Qué línea se dibuja. Tocar la que ya está elegida abre sus datos. */
@Composable
private fun LinePicker(lines: List<BoulderBloqueForm>, drawing: TopoDrawing, number: (Int) -> Int, onAdd: () -> Unit, onData: (String) -> Unit) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ToolPill(stringResource(R.string.pr_add_line_short), Terra, Color.White, Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onAdd))
        lines.forEachIndexed { i, line ->
            val on = i == drawing.selected
            Row(
                Modifier.clip(CircleShape).background(if (on) Ink else Pill).selectable(on, role = Role.Tab) { if (on) onData(line.id) else drawing.selected = i }
                    .defaultMinSize(minHeight = 40.dp).padding(start = 8.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LineNumber(number(i), line.grade)
                Text(
                    line.name.trim().ifEmpty { line.grade?.uppercase() ?: stringResource(R.string.fl_unnamed) }, color = if (on) Color.Black else Ink,
                    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                )
                if (on) Icon(CumbreIcons.Pencil, stringResource(R.string.pr_edit_line), Modifier.size(16.dp), tint = Color.Black)
            }
        }
    }
}

@Composable
private fun DrawingPhoto(photo: String, lines: List<BoulderBloqueForm>, drawing: TopoDrawing, number: (Int) -> Int, onChanged: () -> Unit, modifier: Modifier) {
    var ratio by remember(photo) { mutableFloatStateOf(3f / 4f) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // La foto entera, con su forma: los puntos se guardan de 0 a 1 sobre ella.
        val tall = maxWidth / maxHeight > ratio
        val width = if (tall) maxHeight * ratio else maxWidth
        SideEffect { drawing.sized(width.value, width.value / ratio) }
        TopoZoomBox(
            Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = tall), editable = true,
            onStrokeStart = drawing::strokeStart, onStrokePoint = drawing::strokePoint, onStrokeEnd = { drawing.strokeEnd(); onChanged() },
            onStrokeCancel = drawing::strokeCancel, onTap = { x, y -> drawing.tap(x, y); onChanged() }, onCameraChange = { drawing.zoomed(it.strokeFactor()) }
        ) { camera ->
            AsyncImage(
                photo, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
                onSuccess = { ratio = topoAspectRatio(it.result.drawable.intrinsicWidth, it.result.drawable.intrinsicHeight) }
            )
            Canvas(Modifier.fillMaxSize()) {
                val shown = lines.indices.filter { !drawing.onlySelected || it == drawing.selected }
                if (shown.isEmpty()) return@Canvas
                val step = if (shown.size > 1) number(shown[1]) - number(shown[0]) else 1
                drawTopo(
                    shown.map { lines[it].copy(linePath = drawing.points(it)).toTopoLine() }, shown.indexOf(drawing.selected), number(shown.first()), step, camera.strokeFactor()
                )
                if (!drawing.drawing) drawPoints(drawing, camera.strokeFactor())
            }
        }
    }
}

/** Los puntos de la línea elegida: si no se ven, nadie adivina que se pueden arrastrar. Los unidos a otra llevan un aro. */
private fun DrawScope.drawPoints(drawing: TopoDrawing, zoom: Float) {
    val u = density * zoom
    val joined = drawing.joined
    var last: Offset? = null
    val points = drawing.points(drawing.selected)
    points.forEachIndexed { i, p ->
        val at = Offset(p.x * size.width, p.y * size.height)
        // El principio y el final ya llevan su marca, que se arrastra igual.
        if (points.size > 1 && (i == 0 || i == points.lastIndex)) { last = at; return@forEachIndexed }
        // Las líneas antiguas traen cientos de puntos: pintados todos, tapan la línea.
        if (i !in joined && last?.let { (it - at).getDistance() < 18f * u } == true) return@forEachIndexed
        last = at
        drawCircle(Color.White, 3.5f * u, at)
        drawCircle(Color.Black, 3.5f * u, at, style = Stroke(u))
        if (i in joined) drawCircle(Color.White, 7f * u, at, style = Stroke(1.8f * u))
    }
}

@Composable
private fun DrawingTools(drawing: TopoDrawing, lines: Int, number: (Int) -> Int, onChanged: () -> Unit) {
    val drawn = drawing.drawn
    val next = drawing.next?.takeIf { it != drawing.selected }
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Con los datos de todas ya puestos, se dibujan seguidas. Está desde el principio: si saliera al dibujar, encogería la foto.
        if (next != null) WideButton(
            stringResource(R.string.pr_draw_next, number(next)), { drawing.selected = next }, Modifier.fillMaxWidth(), enabled = drawn, icon = CumbreIcons.Pencil
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (drawing.hasOthers) Toggle(stringResource(R.string.pr_join), drawing.joins) { drawing.joins = it }
            if (lines > 1) Toggle(stringResource(R.string.pr_only_this), drawing.onlySelected) { drawing.onlySelected = it }
            val empty = drawing.points(drawing.selected).isEmpty()
            ToolPill(stringResource(R.string.pr_clear_line), Pill, Ink, Modifier.alpha(if (empty) 0.4f else 1f).clip(CircleShape).clickable(enabled = !empty, onClick = { drawing.clear(); onChanged() }))
        }
        Text(
            if (drawing.hasOthers && drawing.joins) stringResource(R.string.pr_draw_help_join)
            else if (drawn) stringResource(R.string.pr_draw_help) else stringResource(R.string.pr_draw_now, number(drawing.selected)), color = Soft,
            style = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 17.sp)
        )
    }
}

@Composable
private fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) =
    ToolPill(label, if (on) Terra else Pill, if (on) Color.White else Ink, Modifier.clip(CircleShape).toggleable(on, role = Role.Switch, onValueChange = onChange))

@Composable
private fun ToolPill(label: String, fill: Color, ink: Color, modifier: Modifier) = Box(
    modifier.background(fill, CircleShape).defaultMinSize(minHeight = 40.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.Center
) { Text(label, color = ink, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)) }
