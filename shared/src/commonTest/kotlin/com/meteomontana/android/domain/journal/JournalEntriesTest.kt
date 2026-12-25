package com.meteomontana.android.domain.journal

import com.meteomontana.android.domain.model.JournalSession
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class JournalEntriesTest {
    private fun entry(id: String, line: String?, name: String = "La ola", date: String = "2026-12-01", status: String = "DONE") = JournalSession(
        id = id, schoolId = "s", schoolName = null, sector = null, blockName = name, grade = null, notes = null, date = date, createdAt = date,
        lineId = line, status = status, attempts = null
    )

    private val journal = listOf(
        entry("first", "a"), entry("again", "a", date = "2026-12-20"), entry("project", "a", status = "PROJECT"),
        entry("other", "b"), entry("old", null, name = "la ola "), entry("else", null, name = "Otra")
    )

    @Test fun removingALineTakesEveryTimeItWasDoneButNotItsNamesake() =
        assertEquals(listOf("first", "again", "old"), JournalEntries.ofLine(journal, "s", "a", "La ola").map { it.id })

    @Test fun projectsAreLookedUpApart() =
        assertEquals(listOf("project"), JournalEntries.ofLine(journal, "s", "a", "La ola", project = true).map { it.id })

    @Test fun anotherDayIsARepetitionAndTheSameDayIsNot() {
        assertTrue(JournalEntries.isRepeated(journal, "s|#a", "2026-12-20", "DONE"))
        assertFalse(JournalEntries.isRepeated(journal, "s|#a", "2026-12-25", "DONE"))
    }

    @Test fun aProjectDoesNotStopTheAscentFromBeingSaved() {
        val onlyProject = listOf(entry("p", "a", status = "PROJECT"))
        assertFalse(JournalEntries.isRepeated(onlyProject, "s|#a", "2026-12-01", "DONE"))
        assertTrue(JournalEntries.isRepeated(onlyProject, "s|#a", "2026-12-25", "PROJECT"))
        assertEquals(listOf("p"), JournalEntries.projectsLeftBehind(onlyProject, "s|#a", null).map { it.id })
        assertEquals(emptyList(), JournalEntries.projectsLeftBehind(onlyProject, "s|#a", "PROJECT"))
    }

    @Test fun aQueuedRemovalTakesAllTheAscentsAndOnlyThenTheProject() {
        assertEquals(listOf("first", "again"), JournalEntries.toDelete(journal, "s|#a").map { it.id })
        assertEquals(listOf("p"), JournalEntries.toDelete(listOf(entry("p", "a", status = "PROJECT")), "s|#a").map { it.id })
    }
}
