package com.meteomontana.android.ui.screens.propose

import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.ui.screens.detail.BoulderDraft
import com.meteomontana.android.ui.screens.detail.BoulderDraftStore
import com.meteomontana.android.ui.screens.detail.BoulderFaceForm

/** Lo que se añade tocando el mapa. */
internal enum class PlaceKind(val type: String) { STONE("BLOCK"), PARKING("PARKING"), SECTOR("ZONE") }

/** Foto con la que se propone una piedra: dónde se hizo (si lo dice) y, si la cámara lo apuntó, hacia dónde mira la pared. */
internal data class PhotoSeed(val photoUri: Uri, val lat: Double?, val lon: Double?, val aspect: String?)

/** Lo que se está moviendo: el original se ve apagado y el nuevo sitio, con un marcador. [originalId] null = la escuela. */
internal data class CorrectionGhost(val originalId: String?, val newLat: Double?, val newLon: Double?, val type: String = "BLOCK")

/** El elemento cuya posición se corrige. [id] null = la escuela entera. */
internal data class MoveTarget(val id: String?, val name: String, val lat: Double, val lon: Double, val type: String = "BLOCK")

/** Por dónde va una propuesta. */
internal sealed interface ProposeStep {
    data object Choose : ProposeStep
    /** Señalar el sitio en el mapa. Cada toque lo cambia; solo «Seguir» avanza. */
    data class Place(val kind: PlaceKind, val lat: Double? = null, val lon: Double? = null, val fromPhoto: Boolean = false) : ProposeStep
    /** Nombre y notas de un parking o de un sector. */
    data class PlaceDetails(val kind: PlaceKind, val lat: Double, val lon: Double) : ProposeStep
    data class Stone(val lat: Double, val lon: Double) : ProposeStep
    data class TraceWall(val lat: Double, val lon: Double) : ProposeStep
    data object SchoolName : ProposeStep
    data object SchoolStyle : ProposeStep
    /** Elegir en el mapa qué está mal colocado. */
    data object PickTarget : ProposeStep
    data class Move(val target: MoveTarget, val lat: Double? = null, val lon: Double? = null) : ProposeStep
    data class Sent(val queued: Boolean) : ProposeStep
}

/**
 * Una propuesta en curso: el paso, la piedra a medio rellenar y lo que el mapa tiene que pintar. El mapa solo avisa de los
 * toques ([tapMap], [tapMarker]) y lee [ghost] y [wall]; no sabe nada de los pasos.
 */
@Stable
internal class ProposalState {
    var step by mutableStateOf<ProposeStep?>(null)
        private set
    var stone by mutableStateOf(BoulderDraft())
        private set
    var placeName by mutableStateOf("")
    var placeNotes by mutableStateOf("")

    val open: Boolean get() = step != null

    /** Se está señalando algo: los toques son para la propuesta y se aparta todo lo que tape el mapa. */
    val onMap: Boolean
        get() = when (step) {
            is ProposeStep.Place, ProposeStep.PickTarget, is ProposeStep.Move, is ProposeStep.TraceWall -> true
            else -> false
        }

    val ghost: CorrectionGhost?
        get() = when (val s = step) {
            is ProposeStep.Place -> s.lat?.let { CorrectionGhost(NEW_PLACE, it, s.lon, s.kind.type) }
            is ProposeStep.Move -> CorrectionGhost(s.target.id, s.lat, s.lon, s.target.type)
            else -> null
        }

    /** El muro que se está trazando. */
    val wall: List<Pair<Double, Double>> get() = if (step is ProposeStep.TraceWall) stone.path else emptyList()

    /** El sitio donde se hizo la foto, para ir a él en cuanto se elige. */
    val photoPlace: Pair<Double, Double>?
        get() = (step as? ProposeStep.Place)?.takeIf { it.fromPhoto }?.let { s -> s.lat?.let { lat -> s.lon?.let { lat to it } } }

    fun start() { step = ProposeStep.Choose }

    fun add(kind: PlaceKind) {
        stone = BoulderDraft()
        placeName = ""; placeNotes = ""
        filling = null
        step = ProposeStep.Place(kind)
    }

    /** La foto entra como primera foto de la piedra, con el punto ya puesto donde se hizo si ella lo dice. */
    fun startFromPhoto(photo: PhotoSeed) {
        stone = BoulderDraft().apply {
            faces = listOf(BoulderFaceForm(photoUri = photo.photoUri, orientation = photo.aspect))
            orientation = photo.aspect
        }
        step = ProposeStep.Place(PlaceKind.STONE, photo.lat, photo.lon, fromPhoto = true)
    }

    fun resume(draft: BoulderDraftStore.Draft) {
        stone = BoulderDraft().apply { restore(draft) }
        step = ProposeStep.Stone(draft.lat, draft.lon)
    }

    fun correctPosition() { step = ProposeStep.PickTarget }
    fun correctName() { step = ProposeStep.SchoolName }
    fun correctStyle() { step = ProposeStep.SchoolStyle }

    fun tapMap(lat: Double, lon: Double) {
        when (val s = step) {
            is ProposeStep.Place -> step = s.copy(lat = lat, lon = lon, fromPhoto = false)
            is ProposeStep.Move -> step = s.copy(lat = lat, lon = lon)
            is ProposeStep.TraceWall -> stone.path = stone.path + (lat to lon)
            else -> Unit
        }
    }

    /** Tocar algo que ya está en el mapa: se elige para moverlo o, colocando, cuenta como señalar ahí mismo. */
    fun tapMarker(block: Block, schoolMarker: String) {
        if (step is ProposeStep.PickTarget) {
            step = ProposeStep.Move(MoveTarget(block.id.takeIf { it != schoolMarker }, block.name, block.lat, block.lon, block.type.uppercase()))
        } else tapMap(block.lat, block.lon)
    }

    /** Lo que se estaba rellenando al ir a cambiar el sitio. */
    private var filling: ProposeStep? = null

    /** Cancelar un cambio de sitio vuelve a lo que se estaba rellenando; si no se rellenaba nada, se deja de proponer. */
    fun cancelPlacing() {
        val back = filling ?: return close()
        filling = null
        step = back
    }

    /** «Seguir»: solo hay a dónde ir si el sitio está puesto. */
    fun confirmPlace() {
        val s = step as? ProposeStep.Place ?: return
        val lat = s.lat ?: return
        val lon = s.lon ?: return
        filling = null
        step = if (s.kind == PlaceKind.STONE) ProposeStep.Stone(lat, lon) else ProposeStep.PlaceDetails(s.kind, lat, lon)
    }

    /** Volver al mapa a cambiar el sitio, sin perder nada de lo escrito. */
    fun changePlace() {
        val before = step
        step = when (val s = step) {
            is ProposeStep.PlaceDetails -> ProposeStep.Place(s.kind, s.lat, s.lon)
            is ProposeStep.Stone -> ProposeStep.Place(PlaceKind.STONE, s.lat, s.lon)
            else -> return
        }
        filling = before
    }

    private var wallBefore: List<Pair<Double, Double>> = emptyList()

    /** Se traza desde cero; si se cancela, vuelve el que había. */
    fun traceWall() {
        val s = step as? ProposeStep.Stone ?: return
        wallBefore = stone.path
        stone.path = emptyList()
        step = ProposeStep.TraceWall(s.lat, s.lon)
    }

    fun cancelWall() { stone.path = wallBefore; finishWall() }
    fun undoWallPoint() { stone.path = stone.path.dropLast(1) }
    fun finishWall() { (step as? ProposeStep.TraceWall)?.let { step = ProposeStep.Stone(it.lat, it.lon) } }

    fun sent(queued: Boolean) { step = ProposeStep.Sent(queued) }

    fun close() {
        step = null
        filling = null
        stone = BoulderDraft()
        placeName = ""; placeNotes = ""
    }

    companion object {
        /** Id que no es de ningún marcador: el sitio es nuevo. */
        const val NEW_PLACE = "__NEW__"
    }
}
