package com.meteomontana.android.ui.screens.propose

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.meteomontana.android.domain.util.TopoMagnet
import com.meteomontana.android.domain.util.nearestVertexIndex
import com.meteomontana.android.domain.util.simplifyStroke
import kotlin.math.abs

/**
 * Las líneas de una foto mientras se dibujan: qué significa cada gesto, el imán que las une y el deshacer. Los puntos van de
 * 0 a 1 sobre la foto. No sabe nada de pantallas.
 */
@Stable
internal class TopoDrawing(initial: List<List<Offset>>, first: Int = 0) {
    private val lines = initial.map { points -> mutableStateListOf<Offset>().apply { addAll(points) } }
    private val history = mutableStateListOf<Pair<Int, List<Offset>>>()

    var selected by mutableIntStateOf(first.coerceIn(0, (initial.size - 1).coerceAtLeast(0)))
    /** Unir a las otras líneas al pasar cerca. Se puede apagar a mitad para compartir solo un tramo. */
    var magnet by mutableStateOf(true)
    /** Enseñar solo la elegida. El imán sigue viendo las demás. */
    var onlySelected by mutableStateOf(false)
    /** 1 = foto entera; 0,25 = ampliada x4. El imán y el paso del trazo miden siempre lo mismo en pantalla. */
    var zoom by mutableFloatStateOf(1f)
    /** Con el dedo encima no se pintan los puntos: son cientos y tapan la línea. */
    var drawing by mutableStateOf(false)
        private set

    private var grabbed: Int? = null

    val canUndo: Boolean get() = history.isNotEmpty()
    fun points(line: Int): List<Offset> = lines.getOrNull(line).orEmpty()
    fun result(): List<List<Offset>> = lines.map { it.toList() }

    /** Los puntos de la elegida que están unidos a otra línea. */
    fun joined(): Set<Int> = if (drawing) emptySet() else TopoMagnet.joinedIndices(points(selected).pairs(), others())

    private fun List<Offset>.pairs() = map { it.x to it.y }

    /** Solo las ya trazadas: un punto suelto haría de imán y se llevaría el trazo a donde no es. */
    private fun others() = lines.filterIndexed { i, l -> i != selected && l.size >= 2 }.map { it.pairs() }

    private fun remember() {
        history.add(selected to points(selected).toList())
        if (history.size > MAX_UNDO) history.removeAt(0)
    }

    private fun replace(line: Int, points: List<Offset>) {
        val target = lines.getOrNull(line) ?: return
        target.clear(); target.addAll(points)
    }

    fun strokeStart(x: Float, y: Float) {
        val line = lines.getOrNull(selected) ?: return
        remember()
        drawing = true
        // Con cientos de puntos (líneas antiguas), mover uno solo haría un pico en vez de mover la línea.
        if (line.size > DENSE) replace(selected, simplifyStroke(line.pairs()).map { (px, py) -> Offset(px, py) })
        // Sobre un punto de una línea ya trazada, se agarra ese punto. Con dos aún se está dibujando y estorbaría.
        grabbed = if (line.size >= 3) nearestVertexIndex(line.pairs(), x, y) else null
        val at = grabbed
        if (at == null) { line.clear(); line.add(Offset(x, y)) } else line[at] = Offset(x, y)
    }

    fun strokePoint(x: Float, y: Float) {
        val line = lines.getOrNull(selected) ?: return
        val at = grabbed
        if (at != null && at < line.size) { line[at] = Offset(x, y); return }
        // Con el dedo casi quieto llegan decenas de puntos iguales por segundo, y la limpieza borraría la línea.
        val last = line.lastOrNull()
        if (last == null || abs(x - last.x) + abs(y - last.y) > MIN_STEP * zoom) line.add(Offset(x, y))
    }

    /** Ha entrado un segundo dedo para ampliar: todo como estaba. */
    fun strokeCancel() {
        if (!drawing) return
        history.removeLastOrNull()?.let { (line, before) -> replace(line, before) }
        grabbed = null; drawing = false
    }

    fun strokeEnd() {
        val fixing = grabbed != null
        grabbed = null; drawing = false
        val line = points(selected).pairs()
        if (line.size < 2) return
        // Al corregir un punto no se suaviza: borraría justo el que se acaba de colocar.
        val clean = if (fixing) line else simplifyStroke(line)
        replace(selected, TopoMagnet.apply(clean, others(), enabled = magnet).map { (x, y) -> Offset(x, y) })
    }

    /** Punto a punto: más preciso que a mano alzada. */
    fun tap(x: Float, y: Float) {
        drawing = false
        if (selected !in lines.indices) return
        remember()
        val next = TopoMagnet.appendPoint(points(selected).pairs(), x to y, others(), TAP_REACH * zoom, enabled = magnet)
        replace(selected, next.map { (px, py) -> Offset(px, py) })
    }

    fun clear() {
        if (points(selected).isEmpty()) return
        remember()
        replace(selected, emptyList())
    }

    fun undo() {
        val (line, before) = history.removeLastOrNull() ?: return
        replace(line, before)
        selected = line
    }

    private companion object {
        const val MAX_UNDO = 40
        const val DENSE = 40
        const val MIN_STEP = 0.003f
        const val TAP_REACH = 0.04f
    }
}
