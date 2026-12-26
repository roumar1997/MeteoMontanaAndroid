package com.meteomontana.android.ui.screens.propose

import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.meteomontana.android.domain.util.StoneStage
import com.meteomontana.android.domain.util.StoneTour
import com.meteomontana.android.domain.util.TourNext
import com.meteomontana.android.ui.screens.detail.BoulderBloqueForm

/**
 * Por dónde va el editor: qué foto (lo decide [StoneTour], común con iOS), qué línea está desplegada y cuál se dibuja.
 * [onMove] avisa de cada paso, para que el borrador sepa por dónde se iba.
 */
@Stable
internal class EditorFocus(start: StoneTour, target: String? = null, private val onMove: (StoneTour) -> Unit = {}) {
    private var tour by mutableStateOf(start)
    /** La línea desplegada en la lista de la foto; null = todas plegadas. */
    var line by mutableStateOf<String?>(null)
        private set
    /** La que se dibuja; null = la primera sin dibujar. */
    var target by mutableStateOf(target)
        private set
    /** Recién añadida: si se deja sin poner nada, no se queda. */
    private var fresh: String? = null

    val face: Int get() = tour.photo
    val stage: StoneStage get() = tour.stage

    private fun go(next: StoneTour) { tour = next; onMove(next) }

    /** Elegir una foto en el repaso. */
    fun open(index: Int) { target = null; go(tour.select(index)) }

    /** Pasar a otra foto sin salir de las líneas. */
    fun visit(editor: StoneFacesEditor, index: Int) {
        if (index == face) return
        tidy(editor)
        open(index)
        askFirst(editor)
    }

    /** A las líneas de la foto elegida, con esta desplegada. */
    fun show(lineId: String) { line = lineId; go(tour.lines()) }
    fun toggle(lineId: String) { line = lineId.takeIf { it != line } }
    fun draw(lineId: String?) { target = lineId; go(tour.draw()) }

    fun addLine(editor: StoneFacesEditor) {
        val added = BoulderBloqueForm()
        editor.setLines(face, editor.faces[face].lines + added)
        fresh = added.id
        show(added.id)
    }

    /** «Otra línea» en la lista: pliega la que había. Si ya queda una sin rellenar, se abre esa en vez de amontonar vacías. */
    fun another(editor: StoneFacesEditor) {
        editor.faces[face].lines.firstOrNull { it.isBlank }?.let { show(it.id) } ?: addLine(editor)
    }

    fun delete(editor: StoneFacesEditor, lineId: String) {
        editor.setLines(face, editor.faces[face].lines.filter { it.id != lineId })
        if (line == lineId) line = null
    }

    /** Qué toca al acabar con esta foto. */
    fun next(editor: StoneFacesEditor): TourNext = tour.next(editor.faces.size, editor.faces[face].lines.all { it.isBlank })

    fun advance(editor: StoneFacesEditor) { tidy(editor); go(tour.advance(editor.faces.size)); askFirst(editor) }

    /** La flecha de volver, también la del móvil. Falso = no queda nada detrás: se sale del editor. */
    fun back(editor: StoneFacesEditor): Boolean {
        val before = tour.back() ?: return false
        if (stage == StoneStage.PHOTO) tidy(editor)
        go(before)
        return true
    }

    /** Otra foto: se añade ya con ella puesta y se pasa a sus líneas. */
    fun addPhoto(editor: StoneFacesEditor, photo: Uri, aspect: String?) {
        // Si alguna estaba sin foto, es la suya.
        val empty = editor.faces.indexOfFirst { it.photo == null }
        if (empty < 0) editor.addFace()
        val at = if (empty < 0) editor.faces.lastIndex else empty
        editor.setPhoto(at, photo, aspect)
        open(at)
        showFirst(editor)
    }

    /** A las líneas de la foto elegida. */
    fun showFirst(editor: StoneFacesEditor) { go(tour.lines()); askFirst(editor) }

    /** Con una sola línea en blanco, se despliega ella sola. */
    fun askFirst(editor: StoneFacesEditor) {
        if (stage != StoneStage.PHOTO) return
        editor.faces.getOrNull(face)?.lines?.singleOrNull()?.takeIf { it.isBlank }?.let { line = it.id }
    }

    /** Al dejar una foto: la recién añadida que se haya quedado vacía no se guarda. */
    private fun tidy(editor: StoneFacesEditor) {
        val lines = editor.faces.getOrNull(face)?.lines.orEmpty()
        if (lines.size > 1 && lines.any { it.id == fresh && it.isBlank }) editor.setLines(face, lines.filter { it.id != fresh })
        // En una piedra nueva una foto sin líneas vale («aquí hay algo»), pero sin ninguna, ni en blanco, se perdería al enviar.
        else if (lines.isEmpty() && editor.keepsBlankLines) editor.setLines(face, listOf(BoulderBloqueForm()))
        fresh = null; line = null; target = null
    }
}
