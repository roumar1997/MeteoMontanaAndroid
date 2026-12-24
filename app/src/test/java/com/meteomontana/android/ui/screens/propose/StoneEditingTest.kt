package com.meteomontana.android.ui.screens.propose

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.ui.screens.detail.BoulderBloqueForm
import com.meteomontana.android.ui.screens.detail.BoulderDraft
import com.meteomontana.android.ui.screens.detail.BoulderFaceForm
import com.meteomontana.android.ui.screens.detail.EditBlockDraftStore
import com.meteomontana.android.ui.screens.detail.buildOrientationsJson
import com.meteomontana.android.ui.screens.schools.map.WallEditState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StoneEditingTest {
    private fun line(id: String, photo: String) = BlockLine(id = id, name = id, grade = "6a", startType = null, linePath = null, sortOrder = 0, photoPath = photo)
    private val block = Block(
        id = "b", schoolId = "s", type = "BLOCK", name = "Piedra 1", lat = 40.0, lon = -4.0, photoPath = "A", description = null,
        createdByUid = "", createdAt = "", lines = listOf(line("l1", "A"), line("l2", "B"))
    )
    private val edit = WallEditState().apply { openFor(block) }
    private val editor = EditedStoneFaces(edit)

    @Test fun `abrir y cerrar sin tocar nada no es un cambio`() {
        assertFalse(edit.changed)
        editor.setLines(0, editor.faces[0].lines + BoulderBloqueForm())
        assertFalse(edit.changed)
        editor.direction = "RTL"
        assertTrue(edit.changed)
    }

    @Test fun `los numeros siguen de una foto a otra`() {
        assertEquals(1, editor.number(0, 0))
        assertEquals(2, editor.number(1, 0))
        editor.geometry = "LINE"; editor.direction = "RTL"
        assertEquals(2, editor.number(0, 0))
    }

    @Test fun `una foto sin lineas se avisa porque se perderia al enviar`() {
        editor.addFace()
        assertNull(editor.problem())
        editor.setLines(1, listOf(BoulderBloqueForm()))
        assertEquals(StoneProblem.PHOTO_WITHOUT_LINES, editor.problem())
        editor.setLines(0, emptyList())
        assertEquals(StoneProblem.NO_LINES, editor.problem())
    }

    @Test fun `un muro necesita su trazado`() {
        editor.geometry = "LINE"
        assertEquals(StoneProblem.WALL_NOT_TRACED, editor.problem())
        edit.startTracing(); edit.addPoint(1.0, 1.0); edit.addPoint(2.0, 2.0); edit.finishTracing()
        assertNull(editor.problem())
    }

    @Test fun `al recuperar un borrador con las fotos cambiadas de orden cada linea conserva la suya`() {
        val swapped = edit.faces.reversed().map { it.copy(existingPhotoPath = "caducada") }
        edit.resume(EditBlockDraftStore.Draft("b", swapped, 0))
        assertEquals(listOf("B", "A"), edit.faces.map { it.existingPhotoPath })
    }

    @Test fun `corregir bloque o via es un cambio y se recupera del borrador`() {
        editor.discipline = "ROUTE"
        assertTrue(edit.changed)
        edit.openFor(block)
        assertFalse(edit.changed)
        edit.resume(EditBlockDraftStore.Draft("b", edit.faces, 0, discipline = "ROUTE"))
        assertEquals("ROUTE", editor.discipline)
    }

    @Test fun `con una foto solo cuenta hacia donde mira la piedra`() {
        val one = listOf(BoulderFaceForm(orientation = "N"))
        assertEquals("""{"block":"S"}""", buildOrientationsJson("S", one))
        assertTrue(buildOrientationsJson("S", one + BoulderFaceForm(orientation = "E"))!!.contains("faces"))
    }

    @Test fun `una piedra nueva con la foto y la linea en blanco vale`() {
        assertNull(NewStoneFaces(BoulderDraft()).problem())
    }
}
