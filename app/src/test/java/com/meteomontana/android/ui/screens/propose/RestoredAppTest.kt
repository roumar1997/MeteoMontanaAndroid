package com.meteomontana.android.ui.screens.propose

import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.saveable.SaverScope
import androidx.test.core.app.ApplicationProvider
import com.meteomontana.android.LaunchTarget
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.gym.StyleAttempts
import com.meteomontana.android.domain.util.StoneStage
import com.meteomontana.android.domain.util.StoneTour
import com.meteomontana.android.ui.screens.detail.BoulderBloqueForm
import com.meteomontana.android.ui.screens.detail.BoulderFaceForm
import com.meteomontana.android.ui.screens.detail.StoneDraftStore
import com.meteomontana.android.ui.screens.detail.ascent.AscentForm
import com.meteomontana.android.ui.screens.detail.ascent.AscentFormSaver
import com.meteomontana.android.ui.screens.detail.ascent.AscentSlot
import com.meteomontana.android.ui.screens.detail.ascent.PendingAscent
import com.meteomontana.android.ui.screens.schools.PhotoProposalSeed
import com.meteomontana.android.ui.screens.schools.map.SchoolMapState
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Android cierra la app por detrás (con la cámara abierta, casi siempre) y al volver tiene que seguir todo donde estaba. */
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [34])
class RestoredAppTest {
    private val scope = SaverScope { true }
    private val line = BlockLine(id = "l1", name = "Directa", grade = "6a", startType = null, linePath = null, sortOrder = 0)
    private val rock = Block(
        id = "b1", schoolId = "s", type = "BLOCK", name = "Piedra", lat = 40.0, lon = -4.0, photoPath = null, description = null,
        createdByUid = "", createdAt = "", lines = listOf(line)
    )
    private val entry = JournalSession("j1", "s", "Zarza", null, "Directa", "6a", null, "2026-12-01", "2026-12-01", lineId = "l1")
    private fun photo(n: Int) = PhotoSeed(Uri.parse("content://p/$n"), null, null, null)

    private fun reopened(state: ProposalState, draft: StoneDraftStore.Draft? = null) =
        ProposalState().apply { waiting = state.snapshot(); reopen { id -> draft.takeIf { id == state.draftId } } }

    @Test fun `el aviso con el que se abrio la app no se repite al recrearla ni desde recientes`() {
        assertTrue(LaunchTarget.isNew(restored = false, flags = Intent.FLAG_ACTIVITY_NEW_TASK))
        assertFalse(LaunchTarget.isNew(restored = true, flags = 0))
        assertFalse(LaunchTarget.isNew(restored = false, flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
    }

    @Test fun `el ascenso abierto vuelve cuando llegan las piedras y sigue siendo una correccion`() {
        val slot = AscentSlot().apply { open(PendingAscent(rock, line, 0, "Zarza", "Sur", wasProject = false, entry = entry, done = true)) }
        val back = AscentSlot.Saver.restore(with(AscentSlot.Saver) { scope.save(slot) }!!)!!
        assertNull(back.current(emptyList()))
        assertEquals(entry, back.current(listOf(rock))?.entry)
        assertEquals("una recarga a medias no lo cierra", "b1", back.current(emptyList())?.block?.id)
        back.close()
        assertNull(back.current(listOf(rock)))
    }

    @Test fun `lo elegido en Hecho vuelve entero`() {
        val form = AscentForm(
            LocalDate.of(2026, 12, 3), StyleAttempts(flash = false, attempts = 4), AscentForm.Vote(null), share = true, caption = "Por fin", photo = Uri.parse("content://p/1")
        )
        assertEquals(form, AscentFormSaver.restore(with(AscentFormSaver) { scope.save(form) }!!))
    }

    @Test fun `la piedra abierta vuelve por su linea`() {
        val map = SchoolMapState().apply { stone = rock; stoneLine = "l1" }
        val back = SchoolMapState.Saver.restore(with(SchoolMapState.Saver) { scope.save(map) }!!)!!
        back.reopen(emptyList()) { null }
        assertNull(back.stone)
        // Si se vuelve a cerrar antes de que lleguen las piedras, no se olvida.
        val again = SchoolMapState.Saver.restore(with(SchoolMapState.Saver) { scope.save(back) }!!)!!
        again.reopen(listOf(rock)) { null }
        assertEquals("b1", again.stone?.id)
        assertEquals("l1", again.stoneLine)
    }

    @Test fun `el editor de una piedra vuelve a la foto que se miraba`() {
        val map = SchoolMapState().apply { edit.openFor(rock); edit.photo = 0 }
        val back = SchoolMapState.Saver.restore(with(SchoolMapState.Saver) { scope.save(map) }!!)!!
        back.reopen(listOf(rock)) { null }
        assertEquals("b1", back.edit.target?.id)
        assertEquals(0, back.edit.photo)
        assertNull(back.stone)
    }

    @Test fun `la segunda foto se suma a la primera`() {
        val state = ProposalState().apply {
            add(PlaceKind.STONE); addPhoto(photo(1)); arrived(); pointAt(1.0, 2.0, 18.0); confirmPlace(listOf(rock)); anotherPhoto()
        }
        val back = reopened(state)
        assertEquals(ProposeStep.Photo, back.step)
        back.addPhoto(photo(2))
        assertEquals(ProposeStep.Photos, back.step)
        assertEquals(listOf(photo(1), photo(2)), back.photos)
        assertEquals(state.draftId, back.draftId)
    }

    @Test fun `anadir una foto a una piedra empezada no pierde sus lineas`() {
        val state = ProposalState().apply { add(PlaceKind.STONE); withoutPhoto(); arrived(); pointAt(1.0, 2.0, 18.0); confirmPlace(emptyList()) }
        val drawn = BoulderFaceForm(photoUri = Uri.parse("file:///copia"), bloques = listOf(BoulderBloqueForm(name = "Techo")))
        val draft = StoneDraftStore.Draft(state.draftId, "s", null, 1.0, 2.0, "", "BOULDER", "POINT", "LTR", null, null, emptyList(), listOf(drawn), 0)
        state.resume(draft); state.backToPhotos(); state.anotherPhoto()
        val back = reopened(state, draft)
        assertEquals(ProposeStep.Photo, back.step)
        back.addPhoto(photo(2)); back.withPhotos(emptyList())
        assertEquals(ProposeStep.Stone(1.0, 2.0), back.step)
        assertEquals(listOf("Techo"), back.stone.faces.first().bloques.map { it.name })
        assertEquals(2, back.stone.faces.size)
    }

    @Test fun `repasando varias fotos se vuelve a la misma`() {
        val faces = (1..3).map { BoulderFaceForm(photoUri = Uri.parse("file:///$it")) }
        val draft = StoneDraftStore.Draft("d", "s", null, 1.0, 2.0, "", "BOULDER", "POINT", "LTR", null, null, emptyList(), faces, 0)
        val state = ProposalState().apply { resume(draft); stone.tour = StoneTour(photo = 2) }
        assertEquals(StoneTour(StoneStage.REVIEW, 2), reopened(state, draft).stone.tour)
    }

    @Test fun `sin nada empezado no hay nada que guardar`() {
        assertNull(ProposalState().snapshot())
        assertNull(ProposalState().apply { add(PlaceKind.PARKING) }.snapshot())
    }

    @Test fun `la foto que espera a su escuela sobrevive y se usa una vez`() {
        val seed = PhotoProposalSeed.Seed("s", "content://p/1", 1.0, 2.0, "N")
        PhotoProposalSeed(ApplicationProvider.getApplicationContext()).put(seed)
        val other = PhotoProposalSeed(ApplicationProvider.getApplicationContext())
        assertNull(other.take("otra"))
        assertEquals(seed, other.take("s"))
        assertNull(other.take("s"))
        other.put(seed.copy(at = 0))
        assertNull("la de otro dia ya no", other.take("s"))
    }
}
