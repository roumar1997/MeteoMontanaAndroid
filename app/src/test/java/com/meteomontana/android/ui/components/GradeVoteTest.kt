package com.meteomontana.android.ui.components

import com.meteomontana.android.domain.util.GradeVotes
import org.junit.Assert.assertEquals
import org.junit.Test

/** Voto doble (espejo de `nextVote` y `gradeParts` de iOS). */
class GradeVoteTest {

    @Test fun losGradosSueltosDeUnGradoDoble() {
        assertEquals(listOf("6b+", "6c"), GradeVotes.parts("6B+/6C"))
        assertEquals(listOf("6b"), GradeVotes.parts(" 6b "))
        assertEquals(emptyList<String>(), GradeVotes.parts(null))
        assertEquals(emptyList<String>(), GradeVotes.parts(""))
    }

    @Test fun pulsarUnGradoSinVotoLoElige() {
        assertEquals("6b", GradeVotes.next("6b", null))
    }

    @Test fun pulsarElContiguoHaceElPar_deMenorAMayor() {
        assertEquals("6b/6b+", GradeVotes.next("6b+", "6b"))
        assertEquals("6b/6b+", GradeVotes.next("6b", "6b+"))
        assertEquals("6c+/7a", GradeVotes.next("7a", "6c+"))   // el salto de número también es contiguo
    }

    @Test fun pulsarUnoDeLosDosQuitaEseYDejaElOtro() {
        assertEquals("6b+", GradeVotes.next("6b", "6b/6b+"))
        assertEquals("6b", GradeVotes.next("6b+", "6b/6b+"))
    }

    @Test fun pulsarUnGradoNoContiguoSustituyeAlElegido() {
        assertEquals("6c", GradeVotes.next("6c", "6b"))
        assertEquals("7a", GradeVotes.next("7a", "6b/6b+"))
    }

    @Test fun pulsarElMismoGradoSueltoLoDejaIgual() {
        assertEquals("6b", GradeVotes.next("6b", "6b"))
    }
}
