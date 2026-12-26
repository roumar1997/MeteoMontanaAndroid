package com.meteomontana.android.ui.screens.propose

import com.meteomontana.android.domain.util.StoneStage
import android.net.Uri
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.util.Geo
import com.meteomontana.android.domain.util.PlacePin
import com.meteomontana.android.domain.util.PlacePins
import com.meteomontana.android.domain.util.StonePlace
import com.meteomontana.android.domain.util.StoneTour
import com.meteomontana.android.ui.screens.detail.BoulderDraft
import com.meteomontana.android.ui.screens.detail.BoulderFaceForm
import com.meteomontana.android.ui.screens.detail.StoneDraftStore

/** Lo que se añade tocando el mapa. */
internal enum class PlaceKind(val type: String) { STONE("BLOCK"), PARKING("PARKING"), SECTOR("ZONE") }

/** Foto con la que se propone una piedra: dónde se hizo (si lo dice) y, si la cámara lo apuntó, hacia dónde mira la pared. */
internal data class PhotoSeed(val photoUri: Uri, val lat: Double?, val lon: Double?, val aspect: String?, val farKm: Int? = null) {
    /** Hecha lejos de [school]: vale la foto, pero no su sitio. */
    fun seenFrom(school: School): PhotoSeed {
        val far = if (lat != null && lon != null) StonePlace.farKm(lat, lon, school) else null
        return if (far == null) this else copy(lat = null, lon = null, farKm = far)
    }
}

/** Qué dicen las fotos elegidas de dónde está la piedra. */
internal sealed interface PhotoPlace {
    data object Unknown : PhotoPlace
    data object Here : PhotoPlace
    data class Far(val km: Int) : PhotoPlace
}

/** Lo que se está moviendo: el original se ve apagado. [originalId] null = la escuela. */
internal data class CorrectionGhost(val originalId: String?)

/** A dónde tiene que ir el mapa: su centro es el sitio que se está señalando. [zoom] null = el que haya. */
internal data class Aim(val lat: Double, val lon: Double, val zoom: Double?, val turn: Int)

/** El elemento cuya posición se corrige. [id] null = la escuela entera. */
internal data class MoveTarget(val id: String?, val name: String, val lat: Double, val lon: Double, val type: String = "BLOCK")

/** Por dónde va una propuesta. */
internal sealed interface ProposeStep {
    data object Choose : ProposeStep
    /** La foto de la piedra, lo primero: si dice dónde se hizo, el mapa empieza ahí. */
    data object Photo : ProposeStep
    /** Las fotos elegidas hasta ahora: empezar con las líneas o añadir otra. */
    data object Photos : ProposeStep
    /** Señalar el sitio: se mueve el mapa bajo una punta fija. [close] = se ve lo bastante cerca como para afinar. */
    data class Place(
        val kind: PlaceKind, val lat: Double? = null, val lon: Double? = null, val close: Boolean = true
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
    /** El borrador de esta piedra, que también la identifica al enviarla: dos envíos de lo mismo son una sola propuesta. */
    var draftId by mutableStateOf(newId())
        private set
    /** Las fotos de la piedra nueva, antes de ir a sus líneas. */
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

    private fun aimAt(lat: Double, lon: Double, zoom: Double? = StonePlace.CLOSE_LOOK) {
        aim = Aim(lat, lon, zoom, (aim?.turn ?: 0) + 1)
        travelling = true
    }

    fun arrived() { travelling = false }

    /** Sin foto que diga el sitio, el mapa elige por dónde empezar. */
    fun startAt(lat: Double, lon: Double) { if (step is ProposeStep.Place) aimAt(lat, lon) }

    /** Lo que se está moviendo. */
    val ghost: CorrectionGhost? get() = (step as? ProposeStep.Move)?.let { CorrectionGhost(it.target.id) }

    /** El muro que se está trazando. */
    val wall: List<Pair<Double, Double>> get() = if (step is ProposeStep.TraceWall) stone.path else emptyList()

    /** La piedra a medio rellenar y su sitio, también mientras se cambia el sitio, se traza su muro o se miran sus fotos; null = no hay ninguna. */
    val unfinished: ProposeStep.Stone?
        get() = when (val s = step) {
            is ProposeStep.Stone -> s
            is ProposeStep.TraceWall -> ProposeStep.Stone(s.lat, s.lon)
            null, is ProposeStep.Sent -> null
            else -> filling as? ProposeStep.Stone ?: place?.takeIf { addingPhotos }?.let { (lat, lon) -> ProposeStep.Stone(lat, lon) }
        }

    /** El muro que se guarda: a mitad de trazar otro, el que había. */
    val keptPath: List<Pair<Double, Double>> get() = if (step is ProposeStep.TraceWall) wallBefore else stone.path

    fun start() { step = ProposeStep.Choose }

    /** La última piedra enviada: la siguiente estará al lado. */
    private var lastStone: Pair<Double, Double>? = null

    fun add(kind: PlaceKind) {
        stone = BoulderDraft(); draftId = newId()
        photos = emptyList(); place = null; asked = false
        placeName = ""; placeNotes = ""
        sectorByHand = false
        filling = null; aim = null; lastStone = null; travelling = false; addingPhotos = false
        step = if (kind == PlaceKind.STONE) ProposeStep.Photo else ProposeStep.Place(kind)
        val chosen = kept
        kept = emptyList()
        if (kind == PlaceKind.STONE && chosen.isNotEmpty()) { photos = chosen; placeThenPhotos() }
    }

    /** Dónde va la piedra nueva: se confirma siempre en el mapa, aunque lo diga una foto, y antes que las líneas. */
    private var place: Pair<Double, Double>? = null
    /** Ya se ha mirado si hay otra piedra ahí mismo. */
    private var asked = false

    /** Fotos elegidas en una hoja que se cerró: todavía no caben en un borrador. */
    private var kept: List<PhotoSeed> = emptyList()

    /** Cerrar la hoja de las fotos no las pierde: al volver a «Piedra» siguen ahí. */
    fun closePhotos() {
        if (addingPhotos) return backToStone()
        val chosen = photos
        close()
        kept = chosen
    }

    /** Se ha vuelto a las fotos con la piedra ya a medio rellenar. */
    private var addingPhotos = false

    /** Las que ya tienen algo puesto: quitarlas aquí lo perdería sin avisar. */
    val photosInUse: Set<Uri> get() = if (addingPhotos) stone.faces.filter { f -> f.bloques.any { !it.isBlank } }.mapNotNull { it.photoUri }.toSet() else emptySet()

    /** Desde las líneas, atrás: a las fotos, para añadir otra, sin perder nada de lo escrito. */
    fun backToPhotos() {
        val s = step as? ProposeStep.Stone ?: return
        place = s.lat to s.lon; asked = true; addingPhotos = true
        photos = stone.faces.mapNotNull { f -> f.photoUri?.let { PhotoSeed(it, null, null, f.orientation) } }
        step = if (photos.isEmpty()) ProposeStep.Photo else ProposeStep.Photos
    }

    /** De las fotos a la piedra: entran las nuevas, salen las quitadas y las demás siguen como estaban. */
    private fun backToStone() {
        val (lat, lon) = place ?: return
        addingPhotos = false
        val chosen = photos.map { it.photoUri }
        val added = photos.filter { p -> stone.faces.none { it.photoUri == p.photoUri } }
        val left = stone.faces.filter { if (it.photoUri == null) it.bloques.any { l -> !l.isBlank } else it.photoUri in chosen }
        stone.faces = (left + added.map { BoulderFaceForm(photoUri = it.photoUri, orientation = it.aspect) }).ifEmpty { listOf(BoulderFaceForm()) }
        if (stone.orientation == null) stone.orientation = added.firstNotNullOfOrNull { it.aspect }
        stone.tour = if (added.isEmpty()) stone.tour.select(stone.tour.photo.coerceIn(stone.faces.indices)) else StoneTour.start(stone.faces.size, left.size)
        step = ProposeStep.Stone(lat, lon)
    }

    /** «Otra piedra aquí al lado». */
    fun another() {
        val at = lastStone
        add(PlaceKind.STONE)
        lastStone = at
    }

    /** Se llega con la foto ya hecha. */
    fun startFromPhoto(photo: PhotoSeed) { kept = emptyList(); add(PlaceKind.STONE); addPhoto(photo) }

    /** Una foto más. Con el sitio ya sabido, se pregunta si empezar con las líneas o añadir otra. */
    fun addPhoto(photo: PhotoSeed) { photos = photos + photo; placeThenPhotos() }

    private fun placeThenPhotos() { if (place != null) step = ProposeStep.Photos else placeByHand() }

    private val takenAt: Pair<Double, Double>? get() = photos.firstNotNullOfOrNull { p -> p.lat?.let { lat -> p.lon?.let { lat to it } } }

    /** Lo que se cuenta al colocarla; null = no hay fotos o solo se está cambiando el sitio. */
    val photoPlace: PhotoPlace?
        get() = when {
            photos.isEmpty() || filling != null -> null
            takenAt != null -> PhotoPlace.Here
            else -> photos.firstNotNullOfOrNull { it.farKm }?.let(PhotoPlace::Far) ?: PhotoPlace.Unknown
        }

    fun removePhoto(index: Int) {
        photos = photos.filterIndexed { i, _ -> i != index }
        if (photos.isEmpty()) step = ProposeStep.Photo
    }

    fun anotherPhoto() { step = ProposeStep.Photo }

    /** Cerrar la hoja de elegir foto: si ya había alguna, se vuelve a ellas. */
    fun cancelPhoto() { if (photos.isEmpty()) closePhotos() else step = ProposeStep.Photos }

    fun withoutPhoto() { if (place == null) placeByHand() else fillStone() }

    private fun placeByHand() {
        aim = null; travelling = false
        (takenAt ?: lastStone?.let { (lat, lon) -> StonePlace.beside(lat, lon, emptyList()).let { it.lat to it.lon } })?.let { (lat, lon) -> aimAt(lat, lon) }
        step = ProposeStep.Place(PlaceKind.STONE)
    }

    /** Ya se sabe dónde está: su sector, si es una de las que hay y, si no, a las fotos. */
    private fun settle(lat: Double, lon: Double, blocks: List<Block>) {
        place = lat to lon
        if (!sectorByHand) stone.sectorBlockId = StonePlace.sectorAt(lat, lon, blocks)?.id
        val same = StonePlace.sameHere(lat, lon, blocks)
        // Con la escuela aún cargando no hay con qué comparar: se vuelve a mirar al empezar con las líneas.
        asked = blocks.isNotEmpty()
        if (same.isEmpty()) afterPlace() else step = ProposeStep.Same(lat, lon, same)
    }

    private fun afterPlace() { if (photos.isEmpty()) fillStone() else step = ProposeStep.Photos }

    /** «Empezar con las líneas». */
    fun withPhotos(blocks: List<Block>) {
        val at = place ?: return placeByHand()
        if (!asked && blocks.isNotEmpty()) settle(at.first, at.second, blocks)
        if (step is ProposeStep.Photos) fillStone()
    }

    /** Con el sitio y las fotos puestos, a rellenarla. */
    private fun fillStone() {
        if (addingPhotos) return backToStone()
        val (lat, lon) = place ?: return
        if (photos.isNotEmpty()) stone.apply {
            faces = photos.map { BoulderFaceForm(photoUri = it.photoUri, orientation = it.aspect) }
            orientation = photos.firstNotNullOfOrNull { it.aspect }
            tour = StoneTour.start(faces.size)
        }
        step = ProposeStep.Stone(lat, lon)
    }

    fun resume(draft: StoneDraftStore.Draft) {
        val chosen = kept
        kept = emptyList()
        add(PlaceKind.STONE)
        kept = chosen
        stone = BoulderDraft().apply { restore(draft) }
        draftId = draft.id
        sectorByHand = true
        step = ProposeStep.Stone(draft.lat, draft.lon)
    }

    /** Lo que había a medias cuando Android cerró la app, hasta que se vuelve a abrir. */
    var waiting: ProposalSnapshot? = null

    /** Lo justo para seguir por donde se iba: lo escrito está en su borrador, y las fotos sueltas aún no caben en uno. */
    fun snapshot(): ProposalSnapshot? {
        waiting?.let { return it }
        val s = step
        unfinished?.let { at ->
            val extra = if (addingPhotos) photos.filter { p -> stone.faces.none { it.photoUri == p.photoUri } } else emptyList()
            return ProposalSnapshot(draftId, at.lat to at.lon, extra.map(SavedPhoto::of), asked = true, choosing = s is ProposeStep.Photo, started = true, adding = addingPhotos, face = stone.tour.photo)
        }
        val choosing = s is ProposeStep.Photo
        if (!choosing && s !is ProposeStep.Photos && s !is ProposeStep.Same && (s as? ProposeStep.Place)?.kind != PlaceKind.STONE) return null
        return ProposalSnapshot(draftId, place, photos.map(SavedPhoto::of), asked, choosing)
    }

    /** Sigue donde se quedó. Falso = no había nada. */
    fun reopen(draftOf: (String) -> StoneDraftStore.Draft?): Boolean {
        val s = waiting ?: return false
        waiting = null
        val chosen = s.photos.map(SavedPhoto::seed)
        val draft = if (s.started) draftOf(s.draftId) else null
        if (draft != null) resume(draft) else { add(PlaceKind.STONE); draftId = s.draftId; place = s.place; asked = s.asked }
        if (s.started) {
            if (draft == null) fillStone()
            if (stone.tour.stage == StoneStage.REVIEW) stone.tour = stone.tour.select(s.face.coerceIn(stone.faces.indices))
            if (!s.adding) return true
            backToPhotos()
        }
        photos = photos + chosen
        when {
            s.choosing || (place != null && photos.isEmpty()) -> step = ProposeStep.Photo
            else -> placeThenPhotos()
        }
        return true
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
            is ProposeStep.Place -> step = s.copy(lat = lat, lon = lon, close = zoom >= StonePlace.PRECISE_ZOOM)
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
        pointAt(at.first, at.second, StonePlace.PRECISE_ZOOM)
        aimAt(at.first, at.second)
    }

    /** Lleva la punta a un sitio, de cerca. */
    fun goTo(lat: Double, lon: Double) { if (pinned) aimAt(lat, lon) }

    /** Tocar un sitio lo lleva bajo la punta. */
    fun tapMap(lat: Double, lon: Double) {
        if (pinned) { pointAt(lat, lon, StonePlace.PRECISE_ZOOM); aimAt(lat, lon, zoom = null) } else if (step is ProposeStep.TraceWall) stone.path = stone.path + (lat to lon)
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

    /** Cancelar un cambio de sitio vuelve a lo que se estaba rellenando; si no se rellenaba nada, se deja de proponer, sin tirar las fotos. */
    fun cancelPlacing() {
        val back = filling ?: return closePhotos()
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
        if (!back) return settle(lat, lon, blocks)
        // Con la piedra a medio escribir ya se ha contestado que es otra.
        if (!sectorByHand) stone.sectorBlockId = StonePlace.sectorAt(lat, lon, blocks)?.id
        place = lat to lon
        step = ProposeStep.Stone(lat, lon)
    }

    fun itIsAnother() { if (step is ProposeStep.Same) afterPlace() }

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
        photos = emptyList(); place = null; asked = false; addingPhotos = false
        placeName = ""; placeNotes = ""
    }

    private fun newId() = java.util.UUID.randomUUID().toString()
}
