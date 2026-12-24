package com.meteomontana.android.ui.screens.detail.ascent

import com.meteomontana.android.domain.util.GradeVotes
import com.meteomontana.android.domain.usecase.journal.StoneDiary
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.gym.StyleAttempts
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AscentFormTest {
    private val today = LocalDate.of(2026, 12, 23)
    private fun line(id: String, name: String = id) = BlockLine(id = id, name = name, grade = "6b+", startType = null, linePath = null, sortOrder = 0)
    private fun entry(id: String, line: String?, name: String = "x", date: String = "2026-11-12", status: String = "DONE", attempts: Int? = null) = JournalSession(
        id = id, schoolId = "s", schoolName = null, sector = null, blockName = name, grade = null, notes = null, date = date, createdAt = date,
        lineId = line, status = status, attempts = attempts
    )
    private val block = Block(
        id = "b", schoolId = "s", type = "BLOCK", name = "1", lat = 0.0, lon = 0.0, photoPath = null, description = null,
        createdByUid = "", createdAt = "", lines = listOf(line("a", "La ola"), line("c", "La ola"))
    )

    @Test fun aNewAscentIsTodayAndRemembersTheFeed() {
        val form = AscentForm.of(PendingAscent(block, block.lines[0], 0, "Z", null, false), today, share = true)
        assertEquals(today, form.date)
        assertTrue(form.share)
        assertEquals(StyleAttempts(false, null), form.style)
    }

    @Test fun correctingStartsFromWhatWasSavedAndDoesNotPublish() {
        val form = AscentForm.of(PendingAscent(block, block.lines[0], 0, "Z", null, false, entry("e", "a", attempts = 3)), today, share = true)
        assertEquals(LocalDate.of(2026, 11, 12), form.date)
        assertEquals(3, form.style.attempts)
        assertFalse(form.share)
    }

    @Test fun aPhotoTurnsTheFeedOnOnlyIfPublishingIsAllowed() {
        val form = AscentForm(today)
        assertTrue(form.withPhoto(mockk(), canShare = true).share)
        assertFalse(form.withPhoto(mockk(), canShare = false).share)
        assertFalse(form.withPhoto(null, canShare = true).share)
    }

    @Test fun nearGradesAreTheOneItHasAndItsNeighbours() {
        assertEquals(listOf("6b", "6b+", "6c"), GradeVotes.near("6B+"))
        assertEquals(listOf("4a", "4a+"), GradeVotes.near("4a"))
        assertEquals(emptyList<String>(), GradeVotes.near("6b/6b+"))
        assertEquals(emptyList<String>(), GradeVotes.near(null))
    }

    @Test fun votingTwiceRemovesItAndTheNextOneMakesAPair() {
        assertNull(GradeVotes.nextOptional("6b", "6b"))
        assertEquals("6b/6b+", GradeVotes.nextOptional("6b+", "6b"))
        assertEquals("7a", GradeVotes.nextOptional("7a", "6b"))
    }

    @Test fun linesWithTheSameNameKeepTheirOwnAscent() =
        assertEquals(setOf("c"), StoneDiary.lastAscents(block, listOf(entry("e", "c", "La ola"))).keys)

    @Test fun oldEntriesWithoutLineAreFoundByNameAndProjectsDoNotCount() {
        assertEquals("old", StoneDiary.lastAscents(block, listOf(entry("old", null, "la ola "), entry("p", "a", status = "PROJECT")))["a"]?.id)
    }

    @Test fun theLatestAscentWins() {
        val found = StoneDiary.lastAscents(block, listOf(entry("first", "a", date = "2026-01-01"), entry("last", "a", date = "2026-12-01")))
        assertEquals("last", found["a"]?.id)
    }

    @Test fun theDayShowsItsYearOnlyWhenItIsNotThisOne() {
        assertEquals("12/11", shortDay(LocalDate.of(2026, 11, 12), today))
        assertEquals("12/11/25", shortDay(LocalDate.of(2025, 11, 12), today))
    }
}
