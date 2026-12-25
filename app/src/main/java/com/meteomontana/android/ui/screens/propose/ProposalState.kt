package com.meteomontana.android.ui.screens.propose

import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.util.Geo
import com.meteomontana.android.domain.util.PlacePin
import com.meteomontana.android.domain.util.PlacePins
import com.meteomontana.android.domain.util.StonePlace
import com.meteomontana.android.domain.util.StoneTour
import com.meteomontana.android.ui.screens.detail.BoulderDraft
import com.meteomontana.android.ui.screens.detail.BoulderDraftStore
import com.meteomontana.android.ui.screens.detail.BoulderFaceForm

/** Lo que se añade tocando el mapa. */
internal enum class PlaceKind(val type: String) { STONE("BLOCK"), PARKING("PARKING"), SECTOR("ZONE") }

/** Foto con la que se propone una piedra: dónde se hizo (si lo dice) y, si la cámara lo apuntó, hacia dónde mira la pared. */
internal data class PhotoSeed(val photoUri: Uri, val lat: Double?, val lon: Double?, val aspect: String?)

/** Lo que se está moviendo: el original se ve apagado. [originalId] null = la escuela. */
internal data class CorrectionGhost(val originalId: String?)

/** A dónde tiene que ir el mapa: su centro es el sitio que se está señalando. [zoom] null = el que haya. */
internal data class Aim(val lat: Double, val lon: Double, val zoom: Double?, val turn: Int)

/** El elemento cuya posición se corrige. [id] null = la escuela entera. */
internal data class MoveTarget(val id: String?, val name: String, val lat: Double, val lon: Double, val type: String = "BLOCK")

/** Por dónde va una propuesta. */
internal sealed interface ProposeStep {
    data object Choose : ProposeStep
    /** La foto de la piedra, lo primero: si dice dónde se hizo, la coloca sola. */
    data object Photo : ProposeStep
    /** Las fotos elegidas hasta ahora: empezar con las líneas o añadir otra. */
    data object Photos : ProposeStep
    /** Señalar el sitio: se mueve el mapa bajo una punta fija. [close] = se ve lo bastante cerca como para afinar. */
    data class Place(
        val kind: PlaceKind, val lat: Double? = null, val lon: Double? = null, val fromPhoto: Boolean = false, val close: Boolean = true
    ) : ProposeStep
    /** Ya hay piedras ahí mismo: ¿es una de estas? */
    data class Same(val lat: Double, val lon: Double, val stones: List<Block>) : ProposeStep
    /** Nombre y notas de un parking o de un sector. */
    data class PlaceDetails(val kind: PlaceKind, val lat: Double, val lon: Double) : ProposeStep
    data class Stone(val lat: Double, val lon: Double) : ProposeStep
    data class TraceWall(val lat: Double, val lon: Double) : ProposeStep
    data object SchoolFix : ProposeStep
    data object SchoolName : ProposeStep
    data object SchoolStyle : ProposeStep
    /** Elegir en el mapa qué está mal. */
    data object PickTarget : ProposeStep
    /** Qué le pasa a lo que se ha tocado. */
    data class Fix(val block: Block) : ProposeStep
    /** El nombre de un sector o de un parking. */
    data class PlaceName(val block: Block) : ProposeStep
    /** [lat] null = sigue donde estaba. */
    data class Move(val target: MoveTarget, val lat: Double? = null, val lon: Double? = null) : ProposeStep
    /** [stone] = era una piedra nueva: se ofrece poner otra al lado. */
    data class Sent(val queued: Boolean, val stone: Boolean = false) : ProposeStep
}

/**
 * Una propuesta en curso: el paso, la piedra a medio rellenar y lo que el mapa tiene que pintar. El mapa solo avisa de dónde
 * está su centro ([pointAt]) y de los toques ([tapMap], [tapMarker]), va a donde diga [aim] y lee [ghost] y [wall]; no sabe
 * nada de los pasos.
 */
@Stable
internal class ProposalState {
    var step by mutableStateOf<ProposeStep?>(null)
        private set
    var stone by mutableStateOf(BoulderDraft())
        private set
    /** Las fotos de la piedra nueva, antes de colocarla. */
    var photos by mutableStateOf<List<PhotoSeed>>(emptyList())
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

    /** El sitio es el centro del mapa, bajo la punta. */
    val pinned: Boolean get() = step is ProposeStep.Place || step is ProposeStep.Move

    /** Qué enseña la punta: lo que se propone o lo que se mueve. */
    val pin: PlacePin
        get() = when (val s = step) {
            is ProposeStep.Place -> PlacePins.of(s.kind.type)
            is ProposeStep.Move -> PlacePins.of(s.target.type)
            else -> PlacePin.STONE
        }

    var aim by mutableStateOf<Aim?>(null)
        private set
    /** El mapa va de camino: su centro todavía no es el sitio elegido. */
    private var travelling = false

    private fun aimAt(lat: Double, lon: Double, zoom: Double? = CLOSE_LOOK) {
        aim = Aim(lat, lon, zoom, (aim?.turn ?: 0) + 1)
        travelling = true
    }

    fun arrived() { travelling = false }

    /** Sin foto que lo diga, se empieza por donde está la persona. */
    fun startAt(lat: Double, lon: Double) { if (step is ProposeStep.Place) aimAt(lat, lon) }

    /** Lo que se está moviendo. */
    val ghost: CorrectionGhost? get() = (step as? ProposeStep.Move)?.let { CorrectionGhost(it.target.id) }

    /** El muro que se está trazando. */
    val wall: List<Pair<Double, Double>> get() = if (step is ProposeStep.TraceWall) stone.path else emptyList()

    fun start() { step = ProposeStep.Choose }

    /** La última piedra enviada: la siguiente estará al lado. */
    private var lastStone: Pair<Double, Double>? = null

    fun add(kind: PlaceKind) {
        stone = BoulderDraft()
        photos = emptyList()
        placeName = ""; placeNotes = ""
        sectorByHand = false
        filling = null; aim = null; lastStone = null; travelling = false
        step = if (kind == PlaceKind.STONE) ProposeStep.Photo else ProposeStep.Place(kind)
        if (kind == PlaceKind.STONE && kept.isNotEmpty()) { photos = kept; kept = emptyList(); step = ProposeStep.Photos }
    }

    /** Fotos elegidas en una hoja que se cerró: todavía no hay sitio, así que no caben en un borrador. */
    private var kept: List<PhotoSeed> = emptyList()

    /** Cerrar la hoja de las fotos no las pierde: al volver a «Piedra» siguen ahí. */
    fun closePhotos() { val chosen = photos; close(); kept = chosen }

    /** «Otra piedra aquí al lado». */
    fun another() {
        val at = lastStone
        add(PlaceKind.STONE)
        lastStone = at
    }

    /** Se llega con la foto ya hecha. */
    fun startFromPhoto(photo: PhotoSeed) { kept = emptyList(); add(PlaceKind.STONE); addPhoto(photo) }

    /** Una foto más; tras cada una se pregunta si empezar ya o añadir otra. */
    fun addPhoto(photo: PhotoSeed) { photos = photos + photo; step = ProposeStep.Photos }

    fun removePhoto(index: Int) {
        photos = photos.filterIndexed { i, _ -> i != index }
        if (photos.isEmpty()) step = ProposeStep.Photo
    }

    fun anotherPhoto() { step = ProposeStep.Photo }

    /** Cerrar la hoja de elegir foto: si ya había alguna, se vuelve a ellas. */
    fun cancelPhoto() { if (photos.isEmpty()) close() else step = ProposeStep.Photos }

    /** Con las fotos puestas, el sitio: el de la primera que diga dónde se hizo. */
    fun withPhotos() {
        stone = BoulderDraft().apply {
            faces = photos.map { BoulderFaceForm(photoUri = it.photoUri, orientation = it.aspect) }
            orientation = photos.firstNotNullOfOrNull { it.aspect }
            tour = StoneTour.start(faces.size)
        }
        placeStone(photos.firstNotNullOfOrNull { p -> p.lat?.let { lat -> p.lon?.let { lat to it } } })
    }

    fun withoutPhoto() = placeStone(null)

    private fun placeStone(taken: Pair<Double, Double>?) {
        aim = null; travelling = false
        (taken ?: lastStone)?.let { (lat, lon) -> aimAt(lat, lon) }
        step = ProposeStep.Place(PlaceKind.STONE, taken?.first, taken?.second, fromPhoto = taken != null)
    }

    fun resume(draft: BoulderDraftStore.Draft) {
        stone = BoulderDraft().apply { restore(draft) }
        sectorByHand = true
        step = ProposeStep.Stone(draft.lat, draft.lon)
    }

    fun correct() { step = ProposeStep.PickTarget }
    fun correctSchool() { step = ProposeStep.SchoolFix }
    fun correctPlaceName(block: Block) { step = ProposeStep.PlaceName(block) }
    fun correctName() { step = ProposeStep.SchoolName }
    fun correctStyle() { step = ProposeStep.SchoolStyle }

    /** Dónde está el centro del mapa. Lo llama el mapa cada vez que se mueve. */
    fun pointAt(lat: Double, lon: Double, zoom: Double) {
        if (travelling) return
        when (val s = step) {
            is ProposeStep.Place -> step = s.copy(lat = lat, lon = lon, close = zoom >= PRECISE_ZOOM)
            is ProposeStep.Move -> {
                val moved = Geo.haversineKm(s.target.lat, s.target.lon, lat, lon) * 1000 >= StonePlace.MOVED_M
                step = s.copy(lat = lat.takeIf { moved }, lon = lon.takeIf { moved })
            }
            else -> Unit
        }
    }

    /** Acerca el mapa a lo que hay ahora bajo la punta. */
    fun comeCloser() {
        val s = step as? ProposeStep.Place ?: return
        val at = (s.lat ?: return) to (s.lon ?: return)
        pointAt(at.first, at.second, PRECISE_ZOOM)
        aimAt(at.first, at.second)
    }

    /** Tocar un sitio lo lleva bajo la punta. */
    fun tapMap(lat: Double, lon: Double) {
        if (pinned) { pointAt(lat, lon, PRECISE_ZOOM); aimAt(lat, lon, zoom = null) } else if (step is ProposeStep.TraceWall) stone.path = stone.path + (lat to lon)
    }

    /** Tocar algo que ya está en el mapa: se elige para corregirlo o, colocando, cuenta como señalar ahí mismo. */
    fun tapMarker(block: Block, schoolMarker: String) {
        if (step !is ProposeStep.PickTarget) tapMap(block.lat, block.lon)
        else step = if (block.id == schoolMarker) ProposeStep.SchoolFix else ProposeStep.Fix(block)
    }

    fun move(target: MoveTarget) {
        aimAt(target.lat, target.lon)
        step = ProposeStep.Move(target)
    }

    /** Lo que se estaba rellenando al ir a cambiar el sitio. */
    private var filling: ProposeStep? = null

    /** Cancelar un cambio de sitio vuelve a lo que se estaba rellenando; si no se rellenaba nada, se deja de proponer. */
    fun cancelPlacing() {
        val back = filling ?: return close()
        filling = null
        step = back
    }

    private var sectorByHand by mutableStateOf(false)
    /** El sector lo ha puesto la app por lo que hay cerca. */
    val sectorGuessed: Boolean get() = !sectorByHand && stone.sectorBlockId != null

    fun pickSector(id: String?) { stone.sectorBlockId = id; sectorByHand = true }

    /** «Seguir»: solo si el sitio está puesto y se ve de cerca. [blocks] = lo que ya hay en la escuela. */
    fun confirmPlace(blocks: List<Block>) {
        val s = step as? ProposeStep.Place ?: return
        val lat = s.lat ?: return
        val lon = s.lon ?: return
        if (!s.close) return
        val back = filling != null
        filling = null
        if (s.kind != PlaceKind.STONE) { step = ProposeStep.PlaceDetails(s.kind, lat, lon); return }
        if (!sectorByHand) stone.sectorBlockId = StonePlace.sectorAt(lat, lon, blocks)?.id
        // Con la piedra a medio escribir ya se ha contestado que es otra.
        val same = if (back) emptyList() else StonePlace.sameHere(lat, lon, blocks)
        step = if (same.isEmpty()) ProposeStep.Stone(lat, lon) else ProposeStep.Same(lat, lon, same)
    }

    fun itIsAnother() { (step as? ProposeStep.Same)?.let { step = ProposeStep.Stone(it.lat, it.lon) } }

    /** Volver al mapa a cambiar el sitio, sin perder nada de lo escrito. */
    fun changePlace() {
        val before = step
        step = when (val s = step) {
            is ProposeStep.PlaceDetails -> ProposeStep.Place(s.kind, s.lat, s.lon)
            is ProposeStep.Stone -> ProposeStep.Place(PlaceKind.STONE, s.lat, s.lon)
            is ProposeStep.Same -> ProposeStep.Place(PlaceKind.STONE, s.lat, s.lon)
            else -> return
        }
        (step as? ProposeStep.Place)?.let { p -> p.lat?.let { lat -> p.lon?.let { aimAt(lat, it) } } }
        filling = before.takeIf { it !is ProposeStep.Same }
    }

    private var wallBefore: List<Pair<Double, Double>> = emptyList()

    /** Se traza desde cero; si se cancela, vuelve el que había. */
    fun traceWall() {
        val s = step as? ProposeStep.Stone ?: return
        wallBefore = stone.path
        stone.path = emptyList()
        step = ProposeStep.TraceWall(s.lat, s.lon)
        aimAt(s.lat, s.lon)
    }

    fun cancelWall() { stone.path = wallBefore; finishWall() }
    fun undoWallPoint() { stone.path = stone.path.dropLast(1) }
    fun finishWall() { (step as? ProposeStep.TraceWall)?.let { step = ProposeStep.Stone(it.lat, it.lon) } }

    fun sent(queued: Boolean) {
        val at = step as? ProposeStep.Stone
        if (at != null) lastStone = at.lat to at.lon
        step = ProposeStep.Sent(queued, stone = at != null)
    }

    fun close() {
        step = null
        filling = null; aim = null; lastStone = null
        stone = BoulderDraft()
        photos = emptyList()
        placeName = ""; placeNotes = ""
    }

    private companion object {
        /** Se distinguen piedras de al lado. */
        const val CLOSE_LOOK = 18.0
        /** Desde más lejos, la punta tapa medio valle y el sitio no diría nada. */
        const val PRECISE_ZOOM = 15.5
    }
}
