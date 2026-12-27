package com.meteomontana.android.domain.usecase.notes

import com.meteomontana.android.domain.model.Note

/** Orden de las notas de una escuela por «me gusta». Pura: igual en iOS y Android. */
object NoteOrdering {

    /**
     * Con más «me gusta» primero (o con menos primero). El desempate es la fecha — la más reciente primero en
     * los dos sentidos — para que el orden no baile entre recargas.
     */
    fun byLikes(notes: List<Note>, mostLikedFirst: Boolean): List<Note> =
        notes.sortedWith(Comparator { a, b ->
            val sa = a.upvotesCount
            val sb = b.upvotesCount
            when {
                sa != sb -> if (mostLikedFirst) sb.compareTo(sa) else sa.compareTo(sb)
                else -> b.createdAt.compareTo(a.createdAt)
            }
        })
}
