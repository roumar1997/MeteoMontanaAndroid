package com.meteomontana.android.domain.usecase.community

import com.meteomontana.android.domain.model.Note
import com.meteomontana.android.domain.usecase.notes.NoteOrdering
import kotlin.test.Test
import kotlin.test.assertEquals

class VoteAndNoteOrderingTest {

    @Test fun `las barras salen por votos y los empates por grado, siempre igual`() {
        val votes = mapOf("7a+" to 2, "6c" to 2, "7a" to 5, "6b" to 1)
        val expected = listOf("7a", "6c", "7a+", "6b")
        assertEquals(expected, VoteOrdering.ordered(votes).map { it.option })
        // Mismo resultado con el mapa en otro orden: no puede depender del orden de inserción.
        assertEquals(expected, VoteOrdering.ordered(votes.entries.reversed().associate { it.key to it.value }).map { it.option })
    }

    @Test fun `las orientaciones empatadas van por nombre`() {
        assertEquals(listOf("N", "NE", "S"), VoteOrdering.ordered(mapOf("S" to 1, "N" to 1, "NE" to 1)).map { it.option })
    }

    private fun note(id: String, up: Int, down: Int, at: String) = Note(
        id = id, schoolId = "s", text = id, author = null, uid = "u",
        createdAt = at, upvotesCount = up, downvotesCount = down
    )

    private val notes = listOf(
        note("a", 5, 1, "2026-10-01"),   
        note("b", 2, 0, "2026-10-03"),   
        note("c", 2, 0, "2026-10-05"),   // empata con b y es más reciente
        note("d", 0, 3, "2026-10-02")    // los votos en contra de antes ya no cuentan
    )

    @Test fun `notas - con mas me gusta primero y el empate por fecha reciente`() {
        assertEquals(listOf("a", "c", "b", "d"), NoteOrdering.byLikes(notes, mostLikedFirst = true).map { it.id })
    }

    @Test fun `notas - la recien escrita va la primera en los dos ordenes`() {
        assertEquals(listOf("d", "a", "c", "b"), NoteOrdering.byLikes(notes, mostLikedFirst = true, justWritten = "d").map { it.id })
        assertEquals(listOf("a", "d", "c", "b"), NoteOrdering.byLikes(notes, mostLikedFirst = false, justWritten = "a").map { it.id })
    }

    @Test fun `notas - con menos me gusta primero y el empate sigue siendo la mas reciente`() {
        assertEquals(listOf("d", "c", "b", "a"), NoteOrdering.byLikes(notes, mostLikedFirst = false).map { it.id })
    }
}
