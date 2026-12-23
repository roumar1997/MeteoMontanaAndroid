package com.meteomontana.android.ui.screens.propose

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
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.FloatingTextButton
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

/** Dibujar las líneas sobre su foto, entera y sin nada encima. [number] = número de la línea en la ficha. */
@Composable
internal fun TopoDrawingPage(
    photo: String, lines: List<BoulderBloqueForm>, first: Int, number: (Int) -> Int, onSave: (List<BoulderBloqueForm>) -> Unit, onDismiss: () -> Unit
) {
    val drawing = remember { TopoDrawing(lines.map { it.linePath }, first) }
    var leaving by remember { mutableStateOf(false) }
    val leave = { if (drawing.result() != lines.map { it.linePath }) leaving = true else onDismiss() }
    Dialog(leave, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        DialogSystemBars(onDark = true)
        Column(Modifier.fillMaxSize().background(Color.Black).systemBarsPadding()) {
            Row(Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                FloatingHeaderIcon(CumbreIcons.Close, stringResource(R.string.common_cancel), leave, tint = Ink)
                Box(Modifier.weight(1f).padding(start = 4.dp)) {
                    FitText(stringResource(R.string.pr_draw), Ink, TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp))
                }
                FloatingHeaderIcon(CumbreIcons.Undo, stringResource(R.string.pr_undo), drawing::undo, Modifier.alpha(if (drawing.canUndo) 1f else 0.35f), tint = Ink)
                FloatingTextButton(stringResource(R.string.pr_done)) { onSave(lines.zip(drawing.result()) { line, points -> line.copy(linePath = points) }) }
            }
            LinePicker(lines, drawing, number)
            DrawingPhoto(photo, lines, drawing, number, Modifier.weight(1f).fillMaxWidth())
            DrawingTools(drawing)
        }
    }
    if (leaving) ConfirmSheet(
        stringResource(R.string.pr_leave_drawing), stringResource(R.string.pr_leave_drawing_note), stringResource(R.string.pr_leave_drawing_yes),
        onConfirm = onDismiss, onDismiss = { leaving = false }
    )
}

/** Qué línea se dibuja. */
@Composable
private fun LinePicker(lines: List<BoulderBloqueForm>, drawing: TopoDrawing, number: (Int) -> Int) {
    if (lines.size < 2) return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        lines.forEachIndexed { i, line ->
            val on = i == drawing.selected
            Row(
                Modifier.clip(CircleShape).background(if (on) Ink else Pill).selectable(on, role = Role.Tab) { drawing.selected = i }
                    .defaultMinSize(minHeight = 40.dp).padding(start = 8.dp, end = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LineNumber(number(i), line.grade)
                Text(
                    line.name.trim().ifEmpty { line.grade ?: stringResource(R.string.fl_unnamed) }, color = if (on) Color.Black else Ink,
                    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                )
            }
        }
    }
}

@Composable
private fun DrawingPhoto(photo: String, lines: List<BoulderBloqueForm>, drawing: TopoDrawing, number: (Int) -> Int, modifier: Modifier) {
    var ratio by remember(photo) { mutableFloatStateOf(3f / 4f) }
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        // La foto entera, con su forma: los puntos se guardan de 0 a 1 sobre ella.
        val tall = maxWidth / maxHeight > ratio
        TopoZoomBox(
            Modifier.aspectRatio(ratio, matchHeightConstraintsFirst = tall), editable = true,
            onStrokeStart = drawing::strokeStart, onStrokePoint = drawing::strokePoint, onStrokeEnd = drawing::strokeEnd,
            onStrokeCancel = drawing::strokeCancel, onTap = drawing::tap, onCameraChange = { drawing.zoom = it.strokeFactor() }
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
    val joined = drawing.joined()
    var last: Offset? = null
    drawing.points(drawing.selected).forEachIndexed { i, p ->
        val at = Offset(p.x * size.width, p.y * size.height)
        // Las líneas antiguas traen cientos de puntos: pintados todos, tapan la línea.
        if (i !in joined && last?.let { (it - at).getDistance() < 18f * u } == true) return@forEachIndexed
        last = at
        drawCircle(Color.White, 3.5f * u, at)
        drawCircle(Color.Black, 3.5f * u, at, style = Stroke(u))
        if (i in joined) drawCircle(Color.White, 7f * u, at, style = Stroke(1.8f * u))
    }
}

@Composable
private fun DrawingTools(drawing: TopoDrawing) {
    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Toggle(stringResource(R.string.pr_join), drawing.magnet) { drawing.magnet = it }
            Toggle(stringResource(R.string.pr_only_this), drawing.onlySelected) { drawing.onlySelected = it }
            val empty = drawing.points(drawing.selected).isEmpty()
            ToolPill(stringResource(R.string.pr_clear_line), Pill, Ink, Modifier.alpha(if (empty) 0.4f else 1f).clip(CircleShape).clickable(enabled = !empty, onClick = drawing::clear))
        }
        Text(
            stringResource(if (drawing.magnet) R.string.pr_draw_help_join else R.string.pr_draw_help), color = Soft,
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
