package com.meteomontana.android.ui.components

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.meteomontana.android.ui.components.floating.TypedText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TypedTextTest {
    private fun at(text: String) = TextFieldValue(text, TextRange(text.length))

    @Test
    fun `un texto de hace dos letras no pisa lo que se esta escribiendo`() {
        val typed = TypedText("")
        listOf("s", "sp", "spu").forEach { typed.type(at(it)) }
        assertTrue(typed.isBehind("sp"))
        assertEquals("spu", typed.field.text)
        assertFalse(typed.isBehind("spu"))
    }

    @Test
    fun `lo que cambia la pantalla manda y deja el cursor al final`() {
        val typed = TypedText("")
        typed.type(at("Ana"))
        assertFalse(typed.isBehind("ana"))
        typed.follow("ana")
        assertEquals(at("ana"), typed.field)
        // Ya al día, vaciar el campo (al enviar) se ve al momento.
        assertFalse(typed.isBehind(""))
    }

    @Test
    fun `mover el cursor no cuenta como escribir`() {
        val typed = TypedText("hola")
        assertFalse(typed.type(TextFieldValue("hola", TextRange(1))))
        assertEquals(TextRange(1), typed.field.selection)
    }
}
