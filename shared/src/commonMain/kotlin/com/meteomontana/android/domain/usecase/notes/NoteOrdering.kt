package com.meteomontana.android.domain.usecase.notes

import com.meteomontana.android.domain.model.Note

/** Orden de las notas de una escuela por «me gusta». Pura: igual en iOS y Android. */
object NoteOrdering {

    /**
     * Con más «me gusta» primero (o con menos primero). El desempate es la fecha — la más reciente primero en
     * los dos sentidos — para que el orden no baile entre recargas. La que se acaba de escribir ([justWritten]) va delante
     * de todas: sin «me gusta» todavía, se iría al final y parecería que no se ha guardado.
     */
    fun byLikes(notes: List<Note>, mostLikedFirst: Boolean, justWritten: String? = null): List<Note> =
        notes.sortedWith(Comparator { a, b ->
            val sa = a.upvotesCount
            val sb = b.upvotesCount
            when {
                (a.id == justWritten) != (b.id == justWritten) -> if (a.id == justWritten) -1 else 1
                sa != sb -> if (mostLikedFirst) sb.compareTo(sa) else sa.compareTo(sb)
                else -> b.createdAt.compareTo(a.createdAt)
            }
        })
}
