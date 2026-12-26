package com.meteomontana.android.ui.screens.propose

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.util.StonePlace
import io.mockk.every
import io.mockk.mockk
import com.meteomontana.android.domain.util.PlacePin
import com.meteomontana.android.domain.util.StoneTour
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProposalStateTest {
    private val state = ProposalState()
    private fun marker(id: String) = Block(
        id = id, schoolId = "s", type = "BLOCK", name = "Piedra 1", lat = 40.0, lon = -4.0, photoPath = null, description = null,
        createdByUid = "", createdAt = "", lines = emptyList()
    )

    private fun point(lat: Double, lon: Double, zoom: Double = 18.0) { state.arrived(); state.pointAt(lat, lon, zoom) }
    private fun newStoneAt(lat: Double, lon: Double, blocks: List<Block> = emptyList()) {
        state.add(PlaceKind.STONE); state.withoutPhoto(); point(lat, lon); state.confirmPlace(blocks)
    }

    @Test fun `sin sitio puesto o desde lejos no se puede seguir`() {
        state.add(PlaceKind.PARKING)
        state.confirmPlace(emptyList())
        assertEquals(ProposeStep.Place(PlaceKind.PARKING), state.step)
        point(1.0, 2.0, zoom = 12.0); state.confirmPlace(emptyList())
        assertTrue(state.pinned)
        point(1.0, 2.0); state.confirmPlace(emptyList())
        assertEquals(ProposeStep.PlaceDetails(PlaceKind.PARKING, 1.0, 2.0), state.step)
        assertFalse(state.onMap)
    }

    @Test fun `el sitio es el centro del mapa y tocar lleva el mapa alli`() {
        state.add(PlaceKind.SECTOR)
        point(1.0, 2.0); state.tapMap(3.0, 4.0)
        assertEquals(3.0, state.aim?.lat)
        state.pointAt(2.0, 3.0, 18.0)
        assertEquals("de camino no cuenta por donde pasa", 3.0, (state.step as ProposeStep.Place).lat)
    }

    /** Ahí no se guardaba nada: si el móvil cerraba la app, se perdía la piedra entera. */
    @Test fun `la piedra a medias sigue ahi mientras se cambia el sitio se traza el muro o se miran las fotos`() {
        assertNull(state.unfinished)
        newStoneAt(1.0, 2.0)
        val stone = ProposeStep.Stone(1.0, 2.0)
        state.stone.path = listOf(1.0 to 1.0, 2.0 to 2.0)
        state.changePlace()
        assertEquals(stone, state.unfinished)
        state.cancelPlacing(); state.traceWall(); state.tapMap(5.0, 5.0)
        assertEquals(stone, state.unfinished)
        assertEquals("a mitad de trazar se guarda el muro que había", 2, state.keptPath.size)
        state.cancelWall(); state.backToPhotos()
        assertEquals(stone, state.unfinished)
        state.withoutPhoto(); state.sent(queued = false)
        assertNull("lo enviado no se guarda a medias", state.unfinished)
        state.close()
        assertNull(state.unfinished)
    }

    private fun photo(lat: Double? = null, lon: Double? = null, aspect: String? = null) = PhotoSeed(mockk(), lat, lon, aspect)

    /** Se acepta en el mapa el sitio que decía la foto. */
    private fun accept(blocks: List<Block> = emptyList()) { val at = state.aim!!; point(at.lat, at.lon); state.confirmPlace(blocks) }

    @Test fun `la foto que dice donde se hizo lleva el mapa alli y se confirma`() {
        state.add(PlaceKind.STONE)
        assertEquals(ProposeStep.Photo, state.step)
        state.addPhoto(photo(40.0, -4.0, "N"))
        assertEquals(ProposeStep.Place(PlaceKind.STONE), state.step)
        assertEquals(40.0, state.aim?.lat)
        assertEquals(PhotoPlace.Here, state.photoPlace)
        accept()
        assertEquals("con el sitio puesto, pregunta si hay más fotos", ProposeStep.Photos, state.step)
        state.withPhotos(emptyList())
        assertEquals(ProposeStep.Stone(40.0, -4.0), state.step)
        assertEquals("N", state.stone.orientation)
    }

    @Test fun `si la foto no lo dice lo primero es ponerla en el mapa`() {
        state.startFromPhoto(photo())
        assertEquals(ProposeStep.Place(PlaceKind.STONE), state.step)
        assertNull("por dónde empezar lo decide el mapa", state.aim)
        assertEquals(PhotoPlace.Unknown, state.photoPlace)
        point(41.0, -3.0); state.confirmPlace(emptyList())
        assertEquals("y después, las fotos", ProposeStep.Photos, state.step)
        state.withPhotos(emptyList())
        assertEquals(ProposeStep.Stone(41.0, -3.0), state.step)
        assertEquals(1, state.stone.faces.size)
    }

    @Test fun `una foto hecha lejos vale pero su sitio lo pone la persona`() {
        val here = mockk<School> { every { lat } returns 40.0; every { lon } returns -4.0 }
        assertEquals(photo(40.01, -4.0).lat, photo(40.01, -4.0).seenFrom(here).lat)
        state.startFromPhoto(photo(40.3, -4.0, "N").seenFrom(here))
        assertEquals(PhotoPlace.Far(33), state.photoPlace)
        assertNull("no se va donde la foto", state.aim)
        point(40.001, -4.0); state.confirmPlace(emptyList()); state.withPhotos(emptyList())
        assertEquals(ProposeStep.Stone(40.001, -4.0), state.step)
        assertEquals("N", state.stone.orientation)
    }

    @Test fun `mi ubicacion lleva alli la punta`() {
        state.add(PlaceKind.PARKING); state.goTo(3.0, 4.0)
        assertEquals(3.0, state.aim?.lat)
    }

    @Test fun `las demas fotos no vuelven a preguntar el sitio`() {
        state.add(PlaceKind.STONE)
        state.addPhoto(photo(40.0, -4.0)); accept(); state.anotherPhoto()
        assertEquals(ProposeStep.Photo, state.step)
        state.addPhoto(photo(41.0, -5.0, "S")); state.addPhoto(photo())
        assertEquals(ProposeStep.Photos, state.step)
        state.withPhotos(emptyList())
        assertEquals(ProposeStep.Stone(40.0, -4.0), state.step)
        assertEquals(3, state.stone.faces.size)
        assertEquals("S", state.stone.orientation)
        assertEquals(StoneTour.start(3), state.stone.tour)
    }

    @Test fun `con una piedra donde se hizo la foto pregunta si es la misma y conserva las fotos`() {
        state.startFromPhoto(photo(40.0, -4.0)); accept(listOf(marker("b1")))
        assertTrue(state.step is ProposeStep.Same)
        state.itIsAnother()
        assertEquals(ProposeStep.Photos, state.step)
        assertEquals(1, state.photos.size)
    }

    @Test fun `si las piedras aun no habian llegado se mira al empezar con las lineas`() {
        state.startFromPhoto(photo(40.0, -4.0)); accept()
        state.withPhotos(listOf(marker("b1")))
        assertTrue(state.step is ProposeStep.Same)
        state.itIsAnother(); state.withPhotos(listOf(marker("b1")))
        assertTrue("ya se ha contestado", state.step is ProposeStep.Stone)
    }

    @Test fun `dejar de colocar no tira las fotos`() {
        state.startFromPhoto(photo()); state.cancelPlacing()
        assertFalse(state.open)
        state.add(PlaceKind.STONE)
        assertEquals(1, state.photos.size)
    }

    @Test fun `cada piedra nueva es otra propuesta`() {
        state.add(PlaceKind.STONE)
        val first = state.draftId
        state.close(); state.add(PlaceKind.STONE)
        assertTrue(first != state.draftId)
    }

    @Test fun `quitar la ultima foto vuelve a pedirla y dejar de elegir otra conserva las que hay`() {
        state.startFromPhoto(photo(40.0, -4.0)); accept(); state.anotherPhoto(); state.cancelPhoto()
        assertEquals(ProposeStep.Photos, state.step)
        state.removePhoto(0)
        assertEquals(ProposeStep.Photo, state.step)
        state.cancelPhoto()
        assertFalse(state.open)
    }

    @Test fun `con una piedra al lado pregunta si es la misma y deja seguir`() {
        newStoneAt(40.00005, -4.0, listOf(marker("b1")))
        assertEquals(listOf("b1"), (state.step as ProposeStep.Same).stones.map { it.id })
        state.itIsAnother()
        assertEquals(ProposeStep.Stone(40.00005, -4.0), state.step)
        state.changePlace(); state.arrived(); state.confirmPlace(listOf(marker("b1")))
        assertTrue("ya se ha contestado que es otra", state.step is ProposeStep.Stone)
    }

    @Test fun `el sector sale de lo que hay cerca hasta que se elige a mano`() {
        val zone = marker("z").copy(type = "ZONE")
        newStoneAt(40.0005, -4.0, listOf(zone))
        assertEquals("z", state.stone.sectorBlockId)
        assertTrue(state.sectorGuessed)
        state.pickSector(null)
        state.changePlace(); point(40.0004, -4.0); state.confirmPlace(listOf(zone))
        assertNull(state.stone.sectorBlockId)
    }

    @Test fun `cambiar el sitio no pierde lo escrito y cancelarlo vuelve como estaba`() {
        newStoneAt(1.0, 2.0)
        state.stone.discipline = "ROUTE"
        state.changePlace(); point(5.0, 6.0); state.confirmPlace(emptyList())
        assertEquals(ProposeStep.Stone(5.0, 6.0), state.step)
        state.changePlace(); point(7.0, 8.0); state.cancelPlacing()
        assertEquals(ProposeStep.Stone(5.0, 6.0), state.step)
        assertEquals("ROUTE", state.stone.discipline)
        state.close(); state.add(PlaceKind.PARKING); state.cancelPlacing()
        assertNull(state.step)
    }

    @Test fun `el muro se traza a toques y vuelve a la misma piedra`() {
        newStoneAt(1.0, 2.0); state.traceWall()
        state.tapMap(1.0, 1.0); state.tapMap(2.0, 2.0); state.tapMap(3.0, 3.0); state.undoWallPoint()
        assertEquals(2, state.wall.size)
        state.finishWall()
        assertEquals(ProposeStep.Stone(1.0, 2.0), state.step)
        assertEquals(2, state.stone.path.size)
    }

    @Test fun `tocar lo que esta mal pregunta que le pasa`() {
        state.correct(); state.tapMarker(marker("SCHOOL"), "SCHOOL")
        assertEquals(ProposeStep.SchoolFix, state.step)
        state.correct(); state.tapMarker(marker("b1"), "SCHOOL")
        assertEquals("b1", (state.step as ProposeStep.Fix).block.id)
    }

    @Test fun `la punta ensena lo que se propone o lo que se mueve`() {
        state.add(PlaceKind.PARKING); assertEquals(PlacePin.PARKING, state.pin)
        state.add(PlaceKind.SECTOR); assertEquals(PlacePin.SECTOR, state.pin)
        state.add(PlaceKind.STONE); state.withoutPhoto(); assertEquals(PlacePin.STONE, state.pin)
        state.move(MoveTarget("p1", "Parking", 40.0, -4.0, "PARKING")); assertEquals(PlacePin.PARKING, state.pin)
        state.move(MoveTarget(null, "Zarzalejo", 40.0, -4.0, "SCHOOL")); assertEquals(PlacePin.SCHOOL, state.pin)
    }

    @Test fun `mover algo menos de un metro no es moverlo`() {
        state.move(MoveTarget("b1", "Piedra 1", 40.0, -4.0, "BLOCK"))
        assertEquals("b1", state.ghost?.originalId)
        point(40.000001, -4.0)
        assertNull((state.step as ProposeStep.Move).lat)
        point(40.001, -4.0)
        assertEquals(40.001, (state.step as ProposeStep.Move).lat)
    }

    @Test fun `otra piedra al lado empieza donde la anterior`() {
        newStoneAt(1.0, 2.0); state.sent(queued = false)
        assertTrue((state.step as ProposeStep.Sent).stone)
        state.another(); state.withoutPhoto()
        assertEquals(1.0, state.aim!!.lat, 1e-9)
        assertEquals("al lado, no encima", 8, StonePlace.meters(1.0, 2.0, state.aim!!.lat, state.aim!!.lon))
    }

    @Test fun `de las lineas se vuelve a las fotos y otra mas no pierde lo escrito`() {
        state.add(PlaceKind.STONE); state.addPhoto(photo()); accept0(); state.withPhotos(emptyList())
        val first = state.stone.faces[0].let { f -> f.copy(bloques = f.bloques.map { it.copy(name = "Escrita") }) }
        state.stone.faces = listOf(first)
        state.backToPhotos()
        assertEquals(ProposeStep.Photos, state.step)
        assertEquals("con líneas no se quita desde aquí", setOf(first.photoUri), state.photosInUse)
        state.anotherPhoto(); state.addPhoto(photo())
        assertEquals("el sitio ya se sabe", ProposeStep.Photos, state.step)
        state.withPhotos(emptyList())
        assertEquals(ProposeStep.Stone(1.0, 2.0), state.step)
        assertEquals(listOf("Escrita", ""), state.stone.faces.map { it.bloques[0].name })
        assertEquals("se va a la nueva", 1, state.stone.tour.photo)
    }

    @Test fun `cerrar la hoja de las fotos al volver no tira la piedra`() {
        state.add(PlaceKind.STONE); state.addPhoto(photo()); accept0(); state.withPhotos(emptyList())
        val before = state.stone.faces
        state.backToPhotos(); state.closePhotos()
        assertEquals(ProposeStep.Stone(1.0, 2.0), state.step)
        assertEquals(before, state.stone.faces)
        state.backToPhotos(); state.removePhoto(0)
        assertEquals(ProposeStep.Photo, state.step)
        state.cancelPhoto()
        assertEquals("sin ninguna, una cara vacía", listOf<Any?>(null), state.stone.faces.map { it.photoUri })
    }

    private fun accept0() { point(1.0, 2.0); state.confirmPlace(emptyList()) }

    @Test fun `cerrar lo deja todo limpio`() {
        state.add(PlaceKind.PARKING); state.placeName = "Área"; point(1.0, 1.0)
        state.close()
        assertFalse(state.open)
        assertTrue(state.placeName.isEmpty())
        assertNull(state.aim)
    }

    @Test
    fun `cerrar la hoja de las fotos no las pierde`() {
        val state = ProposalState()
        state.add(PlaceKind.STONE); state.addPhoto(photo(40.0, -4.0)); state.closePhotos()
        assertEquals(null, state.step)
        state.add(PlaceKind.STONE)
        assertEquals(ProposeStep.Place(PlaceKind.STONE), state.step)
        assertEquals(1, state.photos.size)
        state.close(); state.add(PlaceKind.STONE)
        assertEquals(ProposeStep.Photo, state.step)
    }
}
