package com.meteomontana.android.ui.screens.propose

import android.net.Uri
import com.meteomontana.android.domain.util.LineNumbering
import com.meteomontana.android.ui.screens.detail.BoulderBloqueForm
import com.meteomontana.android.ui.screens.detail.BoulderDraft
import com.meteomontana.android.ui.screens.detail.BoulderFaceForm
import com.meteomontana.android.ui.screens.detail.EditFace
import com.meteomontana.android.ui.screens.schools.map.WallEditState

/** Una foto del editor con sus líneas. [replaced] = es otra foto que la que tenía: puede que haya que redibujar. */
internal data class EditorFace(val photo: String?, val lines: List<BoulderBloqueForm>, val replaced: Boolean = false)

/** Lo que el editor puede cambiar de una piedra. Es el mismo para una nueva y para una que ya existe. */
internal interface StoneFacesEditor {
    val faces: List<EditorFace>
    var geometry: String
    var direction: String
    /** Puntos del trazado del muro: el nuevo o, si no se ha vuelto a trazar, el que ya tenía. */
    val wallPoints: Int
    /** Bloque o vía. */
    var discipline: String
    /** Al crear, una línea en blanco vale («aquí hay algo»); al editar, las que se dejan en blanco no se añaden. */
    val keepsBlankLines: Boolean

    /** [aspect] = hacia dónde mira la pared, si la cámara lo apuntó en la foto. */
    /** Cómo estaba una línea ya publicada, para enseñar qué ha cambiado. */
    fun before(line: BoulderBloqueForm): BoulderBloqueForm? = null
    fun setPhoto(face: Int, photo: Uri, aspect: String?)
    fun setLines(face: Int, lines: List<BoulderBloqueForm>)
    fun addFace()
    fun removeFace(face: Int)
    fun moveFace(from: Int, to: Int)
}

internal val StoneFacesEditor.isWall: Boolean get() = geometry == "LINE"
internal val StoneFacesEditor.descending: Boolean get() = LineNumbering.descends(geometry, direction)

/** El número de una línea, el mismo que tendrá en la ficha de la piedra. */
internal fun StoneFacesEditor.number(face: Int, line: Int): Int = LineNumbering.number(faces.map { it.lines.size }, face, line, descending)

/** Tiene foto y le falta dibujo: no tiene líneas o alguna está sin dibujar encima. */
internal val EditorFace.undrawn: Boolean get() = photo != null && (lines.isEmpty() || lines.any { it.linePath.size < 2 })

/** Las fotos a las que les falta dibujo, contando desde 1. */
internal fun StoneFacesEditor.undrawnPhotos(): List<Int> = faces.indices.filter { faces[it].undrawn }.map { it + 1 }

/** Por qué no se puede enviar todavía. */
internal enum class StoneProblem { NO_LINES, PHOTO_WITHOUT_LINES, WALL_NOT_TRACED }

/** Una foto solo se guarda con sus líneas: sin ninguna se perdería al enviar, y hay que decirlo antes. */
internal fun StoneFacesEditor.problem(): StoneProblem? {
    fun EditorFace.empty() = if (keepsBlankLines) lines.isEmpty() else lines.all { it.isBlank }
    return when {
        isWall && wallPoints < 2 -> StoneProblem.WALL_NOT_TRACED
        faces.all { it.empty() } -> StoneProblem.NO_LINES
        faces.any { it.photo != null && it.empty() } -> StoneProblem.PHOTO_WITHOUT_LINES
        else -> null
    }
}

/** Una línea en la que aún no se ha puesto nada. */
internal val BoulderBloqueForm.isBlank: Boolean
    get() = existingLineId == null && name.isBlank() && grade == null && startType == null && linePath.isEmpty() && description.isNullOrBlank() && variant.isNullOrBlank()

private fun <T> List<T>.replacing(index: Int, change: (T) -> T): List<T> = mapIndexed { i, item -> if (i == index) change(item) else item }

private fun <T> List<T>.moving(from: Int, to: Int): List<T> =
    if (from !in indices || to !in indices) this else toMutableList().apply { add(to, removeAt(from)) }

/** Una piedra nueva. */
internal class NewStoneFaces(private val stone: BoulderDraft) : StoneFacesEditor {
    override val faces get() = stone.faces.map { EditorFace(it.photoUri?.toString(), it.bloques) }
    override var geometry by stone::geometry
    override var direction by stone::direction
    override var discipline by stone::discipline
    override val wallPoints get() = stone.path.size
    override val keepsBlankLines = true

    override fun setPhoto(face: Int, photo: Uri, aspect: String?) {
        stone.faces = stone.faces.replacing(face) { it.copy(photoUri = photo, orientation = it.orientation ?: aspect) }
        if (stone.orientation == null) stone.orientation = aspect
    }
    override fun setLines(face: Int, lines: List<BoulderBloqueForm>) { stone.faces = stone.faces.replacing(face) { it.copy(bloques = lines) } }
    override fun addFace() { stone.faces += BoulderFaceForm() }
    override fun removeFace(face: Int) { if (stone.faces.size > 1) stone.faces = stone.faces.filterIndexed { i, _ -> i != face } }
    override fun moveFace(from: Int, to: Int) { stone.faces = stone.faces.moving(from, to) }
}

/** Una piedra que ya existe. */
internal class EditedStoneFaces(private val edit: WallEditState) : StoneFacesEditor {
    override val faces get() = edit.faces.map { EditorFace(it.photoModel?.toString(), it.bloques, it.newPhotoUri != null && it.existingPhotoPath != null) }
    override var geometry by edit::geometry
    override var direction by edit::direction
    override var discipline by edit::discipline
    override val wallPoints get() = edit.wallPoints
    override val keepsBlankLines = false

    override fun before(line: BoulderBloqueForm) = edit.before(line.existingLineId)

    override fun setPhoto(face: Int, photo: Uri, aspect: String?) { edit.faces = edit.faces.replacing(face) { it.copy(newPhotoUri = photo) } }
    override fun setLines(face: Int, lines: List<BoulderBloqueForm>) { edit.faces = edit.faces.replacing(face) { it.copy(bloques = lines) } }
    override fun addFace() { edit.faces += EditFace(null, null, listOf(BoulderBloqueForm())) }
    override fun removeFace(face: Int) { if (edit.faces.size > 1) edit.faces = edit.faces.filterIndexed { i, _ -> i != face } }
    override fun moveFace(from: Int, to: Int) { edit.faces = edit.faces.moving(from, to) }
}
