package com.meteomontana.android.ui.screens.schools.map

import com.meteomontana.android.ui.screens.detail.BoulderBloqueForm
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.usecase.map.MapGeometry
import com.meteomontana.android.ui.screens.detail.EditBlockDraftStore
import com.meteomontana.android.ui.screens.detail.EditFace
import com.meteomontana.android.ui.screens.detail.initialEditFaces
import com.meteomontana.android.ui.screens.detail.mergeEdit
import com.meteomontana.android.ui.screens.detail.toPathJson
import com.meteomontana.android.ui.screens.propose.isBlank
import java.util.UUID

/** Una piedra que se está editando. Vive con el mapa, no con la página, para no perder nada mientras se traza el muro. */
@Stable
internal class WallEditState {
    var target by mutableStateOf<Block?>(null)
    var faces by mutableStateOf<List<EditFace>>(emptyList())
    var geometry by mutableStateOf("POINT")
    var direction by mutableStateOf("LTR")
    var discipline by mutableStateOf("BOULDER")
    /** Línea por la que se abre el editor. */
    var openLineId: String? = null
        private set
    /** La foto que se está mirando; null = la de [openLineId]. */
    var photo: Int? = null
    /** El muro vuelto a trazar, o null si sigue el que tenía. */
    var tracedPath by mutableStateOf<List<Pair<Double, Double>>?>(null)
    /** Se está trazando en el mapa: la página se aparta. */
    var tracing by mutableStateOf(false)
        private set
    var preview by mutableStateOf<List<Pair<Double, Double>>>(emptyList())
        private set
    private var original: List<EditFace> = emptyList()

    /** Las líneas que tenía la piedra al empezar: solo ellas se pueden borrar al enviar. */
    val base: List<BoulderBloqueForm> get() = original.flatMap { it.bloques }.filter { it.existingLineId != null }

    /** Con qué se identifica este cambio al enviarlo: dos envíos de lo mismo son una sola propuesta. */
    var clientKey: String = newKey()
        private set

    /** Se abre ya relleno: hacerlo en un efecto enseñaría un instante la página vacía. */
    fun openFor(block: Block, lineId: String? = null) {
        original = initialEditFaces(block)
        faces = original
        geometry = block.shape()
        direction = block.side()
        discipline = block.kind()
        openLineId = lineId; photo = null
        clientKey = newKey()
        newPhoto = null
        tracedPath = null; tracing = false; preview = emptyList()
        target = block
    }

    private var newPhoto: Int? = null

    /** La primera de las fotos que se acaban de añadir: por ella se empieza. Solo la primera vez que se pregunta. */
    fun takeNewPhoto(): Int? = newPhoto.also { newPhoto = null }

    /** Una foto más de esta piedra; si no tenía ninguna, la primera. */
    fun addPhoto(photo: Uri) {
        val empty = faces.indexOfFirst { it.photoModel == null }
        faces = if (empty >= 0) faces.mapIndexed { i, f -> if (i == empty) f.copy(newPhotoUri = photo) else f }
        else faces + EditFace(null, photo, listOf(BoulderBloqueForm()))
        if (newPhoto == null) newPhoto = if (empty >= 0) empty else faces.lastIndex
    }

    fun before(lineId: String?): BoulderBloqueForm? = lineId?.let { id -> original.firstNotNullOfOrNull { f -> f.bloques.firstOrNull { it.existingLineId == id } } }

    /** Recupera lo que se dejó a medias, mezclado con lo que otros hayan cambiado mientras en la piedra. */
    fun resume(draft: EditBlockDraftStore.Draft) {
        faces = mergeEdit(draft.faces, draft.base, original)
        draft.clientKey?.let { clientKey = it }
        draft.geometry?.let { geometry = it }
        draft.direction?.let { direction = it }
        draft.discipline?.let { discipline = it }
        tracedPath = draft.path?.takeIf { it.size >= 2 }
    }

    /** Hay algo distinto de lo que tiene la piedra: solo entonces se puede enviar y se pregunta al salir. Las líneas en blanco no cuentan. */
    val changed: Boolean
        get() = target?.let {
            faces.map { f -> f.copy(bloques = f.bloques.filterNot { l -> l.isBlank }) } != original || geometry != it.shape() || direction != it.side() ||
                discipline != it.kind() || tracedPath != null
        } ?: false

    /** El trazado que se manda; null si no es un muro. */
    val pathJson: String? get() = if (geometry != "LINE") null else tracedPath?.toPathJson() ?: target?.path

    val wallPoints: Int get() = tracedPath?.size ?: MapGeometry.parseWallPath(target?.path).size

    fun startTracing() { preview = emptyList(); tracing = true }
    fun addPoint(lat: Double, lon: Double) { preview = preview + (lat to lon) }
    fun undoPoint() { preview = preview.dropLast(1) }
    fun finishTracing() { tracedPath = preview; tracing = false }
    fun cancelTracing() { tracing = false }
    fun close() { target = null; tracing = false }

    private fun newKey() = UUID.randomUUID().toString()

    private fun Block.shape() = geometry.uppercase().ifBlank { "POINT" }
    private fun Block.kind() = discipline.uppercase().ifBlank { "BOULDER" }
    private fun Block.side() = direction.uppercase().ifBlank { "LTR" }
}
