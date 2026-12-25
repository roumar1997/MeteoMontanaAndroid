package com.meteomontana.android.ui.screens.propose

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.meteomontana.android.domain.util.LineSketch

/** [LineSketch] para Compose: cada gesto repinta. */
@Stable
internal class TopoDrawing(initial: List<List<Offset>>, first: Int = 0) {
    private val sketch = LineSketch(initial.map { line -> line.map { it.x to it.y } }, first)
    private var version by mutableIntStateOf(0)

    /** Enseñar solo la elegida. Las demás siguen contando para unirse a ellas. */
    var onlySelected by mutableStateOf(false)
    var selected: Int
        get() = read { it.selected }
        set(value) = change { it.selected = value }
    var joins: Boolean
        get() = read { it.joins }
        set(value) = change { it.joins = value }

    val drawing: Boolean get() = read { it.drawing }
    val canUndo: Boolean get() = read { it.canUndo }
    val hasOthers: Boolean get() = read { it.hasOthers }
    val joints: Set<Int> get() = read { it.joints }
    /** La elegida ya tiene línea. */
    val drawn: Boolean get() = read { it.isDrawn(it.selected) }
    val next: Int? get() = read { it.nextUndrawn() }
    fun points(line: Int): List<Offset> = read { it.lines.getOrNull(line).orEmpty().map { (x, y) -> Offset(x, y) } }
    fun result(): List<List<Offset>> = sketch.lines.map { line -> line.map { (x, y) -> Offset(x, y) } }

    /** Ampliación (1 = foto entera; 0,25 = x4) y tamaño de la foto en dp: de ellos sale la puntería del dedo. */
    fun zoomed(factor: Float) { sketch.zoom = factor }
    fun sized(width: Float, height: Float) = sketch.sized(width, height)

    fun strokeStart(x: Float, y: Float) = change { it.strokeStart(x, y) }
    fun strokePoint(x: Float, y: Float) = change { it.strokePoint(x, y) }
    fun strokeCancel() = change { it.strokeCancel() }
    fun strokeEnd() = change { it.strokeEnd() }
    fun tap(x: Float, y: Float) = change { it.tap(x, y) }
    fun clear() = change { it.clear() }
    fun undo() = change { it.undo() }

    private inline fun <T> read(what: (LineSketch) -> T): T { version; return what(sketch) }
    private inline fun change(what: (LineSketch) -> Unit) { what(sketch); version++ }
}
