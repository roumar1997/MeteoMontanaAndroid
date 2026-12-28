package com.meteomontana.android.ui.screens.schools.map

import com.meteomontana.android.ui.screens.propose.ProposalSnapshot
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.Serializable
import androidx.compose.runtime.saveable.Saver
import com.meteomontana.android.ui.screens.detail.EditBlockDraftStore
import android.net.Uri
import com.meteomontana.android.ui.screens.propose.Aim
import com.meteomontana.android.ui.screens.propose.ProposalState
import androidx.compose.foundation.ScrollState
import androidx.compose.runtime.DisposableEffect
import com.meteomontana.android.ui.screens.detail.SchoolTab
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.usecase.map.GeoPoint
import com.meteomontana.android.domain.usecase.map.MapGeometry
import com.meteomontana.android.domain.usecase.map.SectorArea
import com.meteomontana.android.domain.usecase.map.SectorAreas
import com.meteomontana.android.domain.usecase.map.WholeFrame
import com.meteomontana.android.domain.usecase.map.WholeView
import com.meteomontana.android.domain.util.PlacingCamera
import com.meteomontana.android.domain.util.CameraSpot
import com.meteomontana.android.ui.screens.propose.ProposeStep
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdate
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView

/**
 * El mapa de una escuela: qué se ve, dónde mira y qué hay elegido. Lo que flota encima (chips, sectores, botones) le
 * pide cosas a este objeto y no sabe nada de MapLibre.
 */
@Stable
internal class SchoolMapState {
    private val viewRef = mutableStateOf<MapView?>(null)
    var view by viewRef
    var map by mutableStateOf<MapLibreMap?>(null)
    /** Alguien ha movido el mapa, ido a un sitio o plegado la tarjeta: el encuadre ya es suyo. */
    var handled by mutableStateOf(false)
    var frame by mutableStateOf(MapFrame())
    var style by mutableStateOf(MapStyleOption.SATELLITE)
    /** Capas apagadas: PARKING, BLOCK o ZONE. */
    var hiddenTypes by mutableStateOf(setOf<String>())
    /** Sectores con sus piedras recogidas. */
    var collapsedSectors by mutableStateOf(setOf<String>())

    /** Ficha corta abierta (sector o parking). */
    var place by mutableStateOf<Block?>(null)
    /** Chip encendido: a dónde se ha ido. */
    var litPlace by mutableStateOf<String?>(null)
    /** Piedra señalada desde la guía («Ver en el mapa»). */
    var pointed by mutableStateOf<Block?>(null)

    /** Ficha completa de una piedra, y el id de la línea por la que se abre. */
    var stone by mutableStateOf<Block?>(null)
    var stoneLine by mutableStateOf<String?>(null)

    val proposal = ProposalState()
    val edit = WallEditState()
    private val before = PlacingCamera()

    /** Al dejar de proponer sin enviar, el mapa vuelve a donde estaba antes de acercarse a colocar. */
    fun followPlacing() {
        val at = map?.cameraPosition ?: return
        val now = at.target?.let { CameraSpot(it.latitude, it.longitude, at.zoom, at.bearing) }
        val back = before.update(proposal.onMap, proposal.open, proposal.step is ProposeStep.Sent, now) ?: return
        runCatching { map?.animateCamera(flatCamera(back.lat, back.lon, back.zoom, back.bearing), FLIGHT_MS) }
    }

    /** Por dónde iba leyendo cada pestaña. */
    val pageScroll = mutableMapOf<SchoolTab, Int>()

    @Composable
    fun RememberPage(tab: SchoolTab, scroll: ScrollState) = DisposableEffect(tab) { onDispose { pageScroll[tab] = scroll.value } }

    /** Se está colocando o trazando algo: fuera todo lo que tape el mapa. */
    val placing: Boolean
        get() = proposal.onMap || edit.tracing

    /** El editor de una piedra ocupa la pantalla: su botón de enviar va abajo, donde la burbuja. */
    val editing: Boolean
        get() = !placing && (proposal.step is ProposeStep.Stone || edit.target != null)

    fun viewHolder(): androidx.compose.runtime.MutableState<MapView?> = viewRef

    fun toggleLayer(type: String) { hiddenTypes = if (type in hiddenTypes) hiddenTypes - type else hiddenTypes + type }

    fun toggleSectorStones(id: String) { collapsedSectors = if (id in collapsedSectors) collapsedSectors - id else collapsedSectors + id }

    /** Las piedras y sitios que tocan ahora, sin las capas apagadas ni los sectores recogidos. */
    fun visible(blocks: List<Block>): List<Block> = blocks.filter { b ->
        b.type.uppercase() !in hiddenTypes && !(b.type == "BLOCK" && b.sectorBlockId != null && b.sectorBlockId in collapsedSectors)
    }

    /** Corrige una piedra sin pasar por su ficha; [photos] se le añaden. Lo que se hubiera dejado a medias se recupera. */
    fun editStone(block: Block, photos: List<Uri>, draft: EditBlockDraftStore.Draft?) {
        edit.openFor(block)
        draft?.let(edit::resume)
        photos.forEach(edit::addPhoto)
    }

    /** Cierra el editor y vuelve a la ficha de la que se vino. */
    fun closeEdit() { stone = edit.target; stoneLine = edit.openLineId; edit.close() }

    private var waiting: OpenedStone? = null

    /** Lo que hay abierto encima del mapa, para volver a abrirlo si Android cierra la app. */
    private fun opened(): OpenedStone? = waiting ?: edit.target?.let { OpenedStone(it.id, null, OpenedEdit(edit.changed, edit.photo)) }
        ?: stone?.let { OpenedStone(it.id, stoneLine) }

    /** Vuelve a abrir la piedra o el editor de antes, si ya han llegado las piedras; lo escrito sale de su borrador. */
    fun reopen(blocks: List<Block>, draftOf: (String) -> EditBlockDraftStore.Draft?) {
        val saved = waiting ?: return
        val block = blocks.firstOrNull { it.id == saved.id } ?: return
        waiting = null
        if (saved.edit == null) { stoneLine = saved.line; stone = block; return }
        editStone(block, emptyList(), if (saved.edit.changed) draftOf(block.id) else null)
        edit.photo = saved.edit.photo
    }

    var whole by mutableStateOf<WholeFrame?>(null)
        private set
    /** El mapa se ha acercado o movido: se ofrece volver a la escuela entera. */
    var away by mutableStateOf(false)
        private set

    /** Encuadra la escuela y apunta dónde ha quedado. */
    fun showWhole(update: CameraUpdate, animated: Boolean) {
        val m = map ?: return
        runCatching {
            whole = update.getCameraPosition(m)?.let { p -> p.target?.let { WholeFrame(CameraSpot(it.latitude, it.longitude, p.zoom, p.bearing), frame.room()) } }
            if (animated) m.animateCamera(update) else { m.moveCamera(update); moved() }
        }
    }

    /** Dónde quedó el mapa al ir al último sitio, y si desde entonces lo ha movido alguien. */
    private var landed: CameraSpot? = null
    private var byHand = false

    fun movedByHand() { handled = true; byHand = true }

    /** Tocar otra vez el sitio marcado lo desmarca y vuelve a la escuela entera, como al entrar. false = no era el marcado. */
    fun letGo(place: Block, blocks: List<Block>): Boolean = (place.id == litPlace).also { if (it) frameSchool(blocks) }

    /** El mapa se ha parado en otro sitio. */
    fun moved() {
        val at = map?.cameraPosition ?: return
        val now = CameraSpot(at.target?.latitude ?: return, at.target?.longitude ?: return, at.zoom, at.bearing)
        away = WholeView.isAway(whole?.camera, now)
        if (byHand && WholeView.hasLeft(landed, now)) litPlace = null
    }

    /** Vuelve a la escuela entera. */
    fun frameSchool(blocks: List<Block>) {
        litPlace = null
        fitSchoolBoundsCameraUpdate(blocks, null, frame)?.let { showWhole(it, animated = true) }
    }

    fun flyTo(lat: Double, lon: Double, zoom: Double) {
        handled = true
        val m = map ?: return
        // El punto queda en medio de lo que se ve, no de la pantalla: abajo tapa la tarjeta y arriba los chips.
        val center = MapGeometry.centerForVisibleArea(GeoPoint(lat, lon), zoom, m.cameraPosition.bearing, (frame.bottom - frame.top) / 2.0 / (view?.resources?.displayMetrics?.density ?: 1f))
        landed = CameraSpot(center.lat, center.lon, zoom, m.cameraPosition.bearing)
        byHand = false
        runCatching { m.animateCamera(flatCamera(center.lat, center.lon, zoom, m.cameraPosition.bearing)) }
    }

    /** Colocando, el sitio es el centro exacto de la pantalla: ahí está la punta. */
    fun centerOn(aim: Aim, onDone: () -> Unit) {
        handled = true
        val m = map ?: return onDone()
        val done = object : MapLibreMap.CancelableCallback {
            override fun onCancel() = onDone()
            override fun onFinish() = onDone()
        }
        runCatching { m.animateCamera(flatCamera(aim.lat, aim.lon, aim.zoom ?: m.cameraPosition.zoom, m.cameraPosition.bearing), FLIGHT_MS, done) }.onFailure { onDone() }
    }

    /** Nunca aleja: si ya se está más cerca, solo centra. */
    private fun approach(lat: Double, lon: Double, minZoom: Double) = flyTo(lat, lon, maxOf(map?.cameraPosition?.zoom ?: 0.0, minZoom))

    /** Va a un sector, un parking o una piedra, enseñando las piedras de alrededor aunque estuvieran recogidas. */
    fun goTo(target: Block, blocks: List<Block>) {
        litPlace = target.id
        when (target.type) {
            "PARKING" -> {
                val near = MapGeometry.blocksWithinKm(blocks, target.lat, target.lon, km = NEAR_PARKING_KM, excludeId = target.id)
                collapsedSectors = collapsedSectors - near.filter { it.type == "ZONE" }.map { it.id }.toSet() - near.mapNotNull { it.sectorBlockId }.toSet()
                flyTo(target.lat, target.lon, if (near.isEmpty()) 14.3 else 14.6)
            }
            "ZONE" -> {
                collapsedSectors = collapsedSectors - target.id
                val stones = blocks.filter { it.sectorBlockId == target.id }
                val center = MapGeometry.centroid((listOf(target) + stones).map { GeoPoint(it.lat, it.lon) }) ?: return
                approach(center.lat, center.lon, ZOOM_SECTOR)
            }
            else -> {
                collapsedSectors = collapsedSectors - setOfNotNull(target.sectorBlockId)
                approach(target.lat, target.lon, ZOOM_PIEDRA)
            }
        }
    }

    /** Las zonas pintadas; null de cerca, cuando cada sector tiene su pin. */
    var areas: List<SectorArea>? = null

    /** Toque en el mapa de lejos: el nombre o la zona de un sector lo abren como su pin. */
    fun tapArea(lat: Double, lon: Double, blocks: List<Block>): Boolean {
        val zoom = map?.cameraPosition?.zoom ?: return false
        val id = SectorAreas.hit(areas ?: return false, visible(blocks), GeoPoint(lat, lon), zoom) ?: return false
        tap(blocks.firstOrNull { it.id == id } ?: return false, blocks)
        return true
    }

    /** Toque en un marcador: las piedras abren su ficha; sectores y parkings, la corta. */
    fun tap(target: Block, blocks: List<Block>) {
        if (target.id == SCHOOL_MARKER) return
        goTo(target, blocks)
        pointed = null
        if (target.type == "PARKING" || target.type == "ZONE") place = target else stone = target
    }

    companion object {
        const val SCHOOL_MARKER = "__SCHOOL__"
        private const val NEAR_PARKING_KM = 0.8
        private const val FLIGHT_MS = 450

        val Saver = Saver<SchoolMapState, String>(
            save = { s -> Json.encodeToString(SavedMap(s.style == MapStyleOption.TOPO, s.opened(), s.proposal.snapshot())) },
            restore = { raw ->
                SchoolMapState().apply {
                    val saved = runCatching { Json.decodeFromString<SavedMap>(raw) }.getOrNull() ?: return@apply
                    if (saved.topo) style = MapStyleOption.TOPO
                    waiting = saved.opened
                    proposal.waiting = saved.proposal
                }
            }
        )
    }
}

@Composable
internal fun rememberSchoolMapState(): SchoolMapState = rememberSaveable(saver = SchoolMapState.Saver) { SchoolMapState() }

/** Una piedra abierta: su ficha (con la línea por la que se abrió) o su editor. */
@Serializable
private data class OpenedStone(val id: String, val line: String?, val edit: OpenedEdit? = null)

/** [changed] = había cambios, que están en su borrador; [photo] = la que se estaba mirando. */
@Serializable
private data class OpenedEdit(val changed: Boolean, val photo: Int?)

@Serializable
private data class SavedMap(val topo: Boolean, val opened: OpenedStone?, val proposal: ProposalSnapshot?)
