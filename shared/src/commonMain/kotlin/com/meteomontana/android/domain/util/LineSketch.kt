package com.meteomontana.android.domain.util

import kotlin.math.hypot

/**
 * Las líneas de una foto mientras se dibujan: qué significa cada gesto, cuándo se unen entre ellas y el deshacer. Los puntos van
 * de 0 a 1 sobre la foto. Lo usan las dos apps; no sabe nada de pantallas.
 */
class LineSketch(initial: List<List<Pair<Float, Float>>>, first: Int = 0) {
    var lines: List<List<Pair<Float, Float>>> = initial
        private set
    var selected: Int = first.coerceIn(0, (initial.size - 1).coerceAtLeast(0))
    /** Seguir a las otras líneas al pasar por encima. Se puede apagar a mitad: dos líneas pueden ir pegadas sin compartir nada. */
    var joins: Boolean = true
    /** 1 = foto entera; 0,25 = ampliada x4: al acercarse, la puntería es más fina. */
    var zoom: Float = 1f
    /** Con el dedo encima. */
    var drawing: Boolean = false
        private set

    private var width = 360f
    private var height = 480f
    private val history = mutableListOf<Pair<Int, List<Pair<Float, Float>>>>()
    /** Lo que ya había de la línea y no se toca en este trazo. */
    private var kept: List<Pair<Float, Float>> = emptyList()
    private var drawn: List<Pair<Float, Float>> = emptyList()
    private var grabbed: Int? = null
    /** El trazo sale del final de la línea: falta saber si la alarga o si echa ese final hacia atrás. */
    private var undecided = false

    /** Mientras a la elegida le quede algo que quitar o que recuperar. */
    val canUndo: Boolean get() = current.isNotEmpty() || history.any { it.first == selected }
    val current: List<Pair<Float, Float>> get() = lines.getOrNull(selected).orEmpty()
    /** Los puntos en los que la elegida se une a otra línea o la deja. */
    val joints: Set<Int> get() = if (drawing) emptySet() else jointIndices(current, others())
    /** Hay otra línea dibujada a la que unirse. */
    val hasOthers: Boolean get() = others().isNotEmpty()

    /** Lo que mide la foto en pantalla, en puntos. */
    fun sized(width: Float, height: Float) { if (width > 0 && height > 0) { this.width = width; this.height = height } }

    /** A mitad de un trazo cuenta lo que había antes: si los botones cambiaran entonces, la foto se movería bajo el dedo. */
    fun isDrawn(line: Int): Boolean =
        (if (drawing && line == selected) history.lastOrNull()?.second else lines.getOrNull(line)).orEmpty().size >= 2

    /** La siguiente sin dibujar, empezando por la de después de la elegida; null = están todas. */
    fun nextUndrawn(): Int? = (1..lines.size).map { (selected + it) % lines.size }.firstOrNull { !isDrawn(it) }

    /** Solo las ya trazadas: a un punto suelto no hay nada que seguir. */
    private fun others() = lines.filterIndexed { i, l -> i != selected && l.size >= 2 }

    private val reach get() = FINGER / width * zoom
    private fun join() = TopoJoin(if (joins) others() else emptyList(), height / width, reach)

    private fun remember() {
        history.add(selected to current)
        if (history.size > MAX_UNDO) history.removeAt(0)
    }

    private fun put(points: List<Pair<Float, Float>>, line: Int = selected) { lines = lines.mapIndexed { i, l -> if (i == line) points else l } }

    fun strokeStart(x: Float, y: Float) {
        if (selected !in lines.indices) return
        remember()
        drawing = true
        // Con cientos de puntos (líneas antiguas), mover uno solo haría un pico en vez de mover la línea.
        if (current.size > DENSE) put(simplifyStroke(current))
        val at = join().grab(current, x to y)
        undecided = at != null && at == current.lastIndex
        // Con dos puntos aún se está dibujando: agarrar el primero estorbaría.
        grabbed = at?.takeIf { !undecided && current.size >= 3 } ?: if (at == null) bend(x to y) else null
        kept = if (undecided) current else emptyList()
        drawn = if (undecided) emptyList() else listOf(x to y)
        if (grabbed == null && !undecided) put(drawn)
    }

    /** Coger la línea por en medio la dobla por ahí, en vez de borrarla: devuelve el punto nuevo. */
    private fun bend(p: Pair<Float, Float>): Int? {
        val line = current
        val i = (0 until line.lastIndex).minByOrNull { toSegment(p, line[it], line[it + 1]) } ?: return null
        if (toSegment(p, line[i], line[i + 1]) > reach) return null
        put(line.take(i + 1) + p + line.drop(i + 1))
        return i + 1
    }

    private fun toSegment(p: Pair<Float, Float>, a: Pair<Float, Float>, b: Pair<Float, Float>): Float {
        val tall = height / width
        val dx = b.first - a.first; val dy = (b.second - a.second) * tall
        val length = dx * dx + dy * dy
        val t = if (length == 0f) 0f else (((p.first - a.first) * dx + (p.second - a.second) * tall * dy) / length).coerceIn(0f, 1f)
        return distance(p, a.first + t * (b.first - a.first) to a.second + t * (b.second - a.second))
    }

    fun strokePoint(x: Float, y: Float) {
        if (!drawing) return
        val p = x to y
        if (undecided) {
            val end = kept.last()
            if (distance(end, p) < reach) return
            undecided = false
            // Hacia atrás, por donde venía: se está corrigiendo dónde acaba. En cualquier otra dirección, se sigue dibujando.
            if (kept.size >= 2 && backwards(kept[kept.lastIndex - 1], end, p)) grabbed = kept.lastIndex
        }
        val at = grabbed
        if (at != null) { put(current.mapIndexed { i, old -> if (i == at) p else old }); return }
        // Con el dedo casi quieto llegan decenas de puntos iguales por segundo.
        val last = drawn.lastOrNull() ?: kept.lastOrNull()
        if (last != null && distance(last, p) < MIN_STEP * reach) return
        drawn = drawn + p
        put(kept + drawn)
    }

    /** Ha entrado un segundo dedo para ampliar, o era un toque: todo como estaba. */
    fun strokeCancel() {
        if (!drawing) return
        history.removeLastOrNull()?.let { (line, before) -> put(before, line) }
        finish()
    }

    fun strokeEnd() {
        if (!drawing) return
        val at = grabbed
        when {
            at != null -> put(join().moved(current, at))
            kept.isNotEmpty() && drawn.isNotEmpty() -> put(kept + join().stroke(listOf(kept.last()) + drawn).drop(1))
            drawn.size >= 2 -> put(join().stroke(drawn))
        }
        // Un gesto que lo deja todo igual no puede costar un «Deshacer» que no hace nada.
        if (history.lastOrNull()?.second == current) history.removeLastOrNull()
        finish()
    }

    private fun finish() { drawing = false; grabbed = null; undecided = false; kept = emptyList(); drawn = emptyList() }

    /** Punto a punto: más preciso que a mano alzada. */
    fun tap(x: Float, y: Float) {
        if (selected !in lines.indices) return
        remember()
        put(join().append(current, x to y))
    }

    fun clear() {
        if (current.isEmpty()) return
        remember()
        put(emptyList())
    }

    /**
     * Un paso atrás en la línea elegida, sin tocar las demás. Un toque es un paso (su punto); un trazo seguido o mover un punto,
     * otro; borrarla, otro, y así se recupera. En una que ya venía dibujada, de lo de antes se quita el último punto, uno a uno,
     * hasta vaciarla.
     */
    fun undo() {
        if (drawing) return
        val at = history.indexOfLast { it.first == selected }
        if (at >= 0) { put(history.removeAt(at).second); return }
        // Una antigua, trazada a mano, tiene cientos de puntos pegados: quitarlos de uno en uno no se notaría.
        put((if (current.size > DENSE) simplifyStroke(current) else current).dropLast(1))
    }

    private fun distance(a: Pair<Float, Float>, b: Pair<Float, Float>) = hypot(a.first - b.first, (a.second - b.second) * height / width)

    private fun backwards(before: Pair<Float, Float>, end: Pair<Float, Float>, to: Pair<Float, Float>): Boolean {
        val tall = height / width
        val ax = before.first - end.first; val ay = (before.second - end.second) * tall
        val bx = to.first - end.first; val by = (to.second - end.second) * tall
        return ax * bx + ay * by > 0.5f * hypot(ax, ay) * hypot(bx, by)
    }

    private companion object {
        const val MAX_UNDO = 40
        const val DENSE = 40
        /** Lo que se desvía un dedo de donde apunta, en puntos de pantalla. */
        const val FINGER = 16f
        /** Paso mínimo del trazo, en partes de [FINGER]. */
        const val MIN_STEP = 0.06f
    }
}
