package com.meteomontana.android.data.outbox

import kotlin.test.Test
import kotlin.test.assertEquals

/** Seguir un cambio a medias no puede deshacer lo que otros hicieron mientras en la misma piedra. */
class StoneEditMergeTest {
    private fun line(id: String, grade: String = "6a", name: String = id) = QueuedLine(name, grade, targetLineId = id)
    private fun face(photo: String?, vararg lines: QueuedLine, new: String? = null) = QueuedFace(new, photo, lines.toList())
    private val before = listOf(line("a"), line("b"))

    private fun ids(faces: List<QueuedFace>) = faces.map { f -> f.existingPhotoPath to f.vias.map { it.targetLineId ?: it.name } }

    @Test fun theLineAnotherPersonAddedAppearsAndTheOneErasedHereStaysErased() {
        val merged = StoneEditMerge.merge(listOf(face("A", line("a"), QueuedLine("mine"))), before, listOf(face("A", line("a"), line("b"), line("c")), face("C", line("d"))))
        assertEquals(listOf("A" to listOf("a", "mine", "c"), "C" to listOf("d")), ids(merged))
    }

    @Test fun whatWasNotTouchedHereIsKeptAsItIsToday() {
        val merged = StoneEditMerge.merge(listOf(face("A", line("a", grade = "7a"), line("b"))), before, listOf(face("A", line("a", name = "Nuevo"), line("b", grade = "6c"))))
        assertEquals(listOf("Nuevo" to "7a", "b" to "6c"), merged.single().vias.map { it.name to it.grade })
    }

    @Test fun aLineErasedByAnotherPersonIsNotCreatedAgain() {
        val merged = StoneEditMerge.merge(listOf(face("A", line("a")), face("B", line("b"))), before, listOf(face("A", line("a"))))
        assertEquals(listOf("A" to listOf("a")), ids(merged))
    }

    @Test fun aNewPhotoIsNeverLost() {
        val merged = StoneEditMerge.merge(listOf(face("B", line("b"), new = "0")), before, listOf(face("A", line("a"))))
        assertEquals("0", merged.first().localPhotoPath)
    }

    /** Sin saber cómo estaba la piedra, lo que falta puede ser de otro. */
    @Test fun aDraftFromAnOlderVersionShowsWhatItDoesNotHave() {
        assertEquals(listOf("A" to listOf("a", "b")), ids(StoneEditMerge.merge(listOf(face("A", line("a"))), null, listOf(face("A", line("a"), line("b"))))))
    }

    @Test fun eachPhotoIsItsOwnAndItsPlaceIsTheLastResort() {
        val today = listOf(face("A", line("a")), face("B", line("b")))
        assertEquals(listOf("B", "A"), StoneEditMerge.merge(listOf(face("B", QueuedLine("new")), face("A", line("a"))), before, today).map { it.existingPhotoPath })
        assertEquals("B", StoneEditMerge.merge(listOf(face("old", line("b"))), before, today).first().existingPhotoPath, "la de sus líneas")
        assertEquals(listOf("A", "B"), StoneEditMerge.merge(listOf(face("A", line("a")), face("old", QueuedLine("new"))), before, today).map { it.existingPhotoPath })
    }

    @Test fun theTextFormUsedByIosGivesTheSame() {
        val merged = StoneEditMerge.mergeJson(
            """[{"existingPhotoPath":"A","localPhotoPath":"0","vias":[{"name":"a","grade":null,"targetLineId":"a","points":[[0,1]],"description":"","variant":""}]}]""",
            """[{"name":"a","grade":"6a","targetLineId":"a"}]""", """[{"existingPhotoPath":"A","vias":[{"name":"a","grade":"6a","targetLineId":"a"},{"name":"c","targetLineId":"c"}]}]"""
        )
        assertEquals("""[{"localPhotoPath":"0","existingPhotoPath":"A","vias":[{"name":"a","points":[[0.0,1.0]],"targetLineId":"a"},{"name":"c","targetLineId":"c"}]}]""", merged)
        assertEquals("roto", StoneEditMerge.mergeJson("roto", null, "[]"))
    }
}
