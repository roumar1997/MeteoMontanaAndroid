package com.meteomontana.android.ui.screens.propose

import androidx.compose.ui.geometry.Offset
import com.meteomontana.android.domain.util.StoneStage
import com.meteomontana.android.domain.util.StoneTour
import com.meteomontana.android.domain.util.TourNext
import com.meteomontana.android.ui.screens.detail.BoulderDraft
import com.meteomontana.android.ui.screens.detail.StoneDraftStore
import com.meteomontana.android.ui.screens.detail.BoulderFaceForm
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorFocusTest {
    private val stone = BoulderDraft().apply { faces = listOf(BoulderFaceForm(photoUri = mockk()), BoulderFaceForm(photoUri = mockk())); tour = StoneTour.start(2) }
    private val editor = NewStoneFaces(stone)
    private val focus = EditorFocus(stone.tour) { stone.tour = it }.also { it.askFirst(editor) }
    private fun lines(face: Int = 0) = editor.faces[face].lines
    private fun grade(line: Int, grade: String) = editor.setLines(focus.face, lines(focus.face).mapIndexed { i, l -> if (i == line) l.copy(grade = grade) else l })

    @Test fun `empieza con la primera linea de la primera foto desplegada`() {
        assertEquals(StoneStage.PHOTO, focus.stage)
        assertEquals(lines()[0].id, focus.line)
    }

    @Test fun `otra linea anade una fila desplegada pliega la anterior y no amontona vacias`() {
        grade(0, "6a"); focus.another(editor)
        assertEquals(2, lines().size)
        assertEquals(lines()[1].id, focus.line)
        focus.toggle(lines()[0].id); focus.another(editor)
        assertEquals("ya había una sin rellenar", 2, lines().size)
        assertEquals(lines()[1].id, focus.line)
    }

    @Test fun `se dibuja y se pasa a la foto siguiente y de ella al repaso`() {
        grade(0, "6a"); focus.draw(null)
        assertEquals(TourNext.NEXT_PHOTO, focus.next(editor))
        focus.advance(editor)
        assertEquals(1, focus.face)
        assertEquals(StoneStage.PHOTO, focus.stage)
        assertEquals("también pide su primera línea", lines(1)[0].id, focus.line)
        assertEquals(1, stone.tour.resumeAt)
        focus.advance(editor)
        assertEquals(StoneStage.REVIEW, focus.stage)
        assertNull(stone.tour.resumeAt)
    }

    @Test fun `se cambia de foto sin salir de las lineas y se sabe cual falta`() {
        assertEquals(listOf(1, 2), editor.undrawnPhotos())
        focus.visit(editor, 1)
        assertEquals(1, focus.face)
        assertEquals(StoneStage.PHOTO, focus.stage)
        assertEquals(lines(1)[0].id, focus.line)
        editor.setLines(1, lines(1).map { it.copy(linePath = listOf(Offset(0f, 0f), Offset(1f, 1f))) })
        assertEquals(listOf(1), editor.undrawnPhotos())
        focus.visit(editor, 0)
        assertEquals(0, focus.face)
        assertEquals(TourNext.SKIP_PHOTO, focus.next(editor))
        focus.delete(editor, lines()[0].id)
        assertEquals("sin líneas tampoco está dibujada", listOf(1), editor.undrawnPhotos())
    }

    @Test fun `saltar una foto no la pierde aunque se hayan borrado sus lineas`() {
        focus.delete(editor, lines()[0].id)
        assertEquals(TourNext.SKIP_PHOTO, focus.next(editor))
        focus.advance(editor)
        assertEquals(1, lines(0).size)
        assertNull(editor.problem())
    }

    @Test fun `la recien anadida que se deja vacia no se queda`() {
        grade(0, "6a"); focus.another(editor); focus.advance(editor)
        assertEquals(1, lines(0).size)
    }

    @Test fun `atras deja de dibujar vuelve a la foto anterior y en la primera sale`() {
        focus.advance(editor); focus.draw(null)
        assertTrue(focus.back(editor)); assertEquals(1, focus.face)
        assertTrue(focus.back(editor)); assertEquals(0, focus.face)
        assertFalse(focus.back(editor))
    }

    @Test fun `una linea desde el repaso abre su foto y vuelve al repaso`() {
        focus.advance(editor); focus.advance(editor); focus.open(0); focus.show(lines()[0].id)
        assertEquals(StoneStage.PHOTO, focus.stage)
        assertEquals(TourNext.REVIEW, focus.next(editor))
        focus.advance(editor)
        assertEquals(StoneStage.REVIEW, focus.stage)
    }

    @Test fun `un borrador a medias vuelve a su foto y uno de antes al repaso`() {
        fun draft(photo: Int?) = StoneDraftStore.Draft("d", "s", "Pedriza", 1.0, 2.0, "", "BOULDER", "POINT", "LTR", null, null, emptyList(), stone.faces, 0, photo)
        assertEquals(1, BoulderDraft().apply { restore(draft(1)) }.tour.photo)
        assertEquals(StoneStage.PHOTO, BoulderDraft().apply { restore(draft(1)) }.tour.stage)
        assertEquals(StoneStage.REVIEW, BoulderDraft().apply { restore(draft(null)) }.tour.stage)
    }
}
