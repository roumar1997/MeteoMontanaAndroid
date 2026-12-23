package com.meteomontana.android.domain.util

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StoneFilterTest {

    private fun line(id: String, grade: String?) = BlockLine(id, id, grade, null, null, 0)

    private fun block(id: String, type: String = "BLOCK", discipline: String = "BOULDER", vararg lines: BlockLine, sector: List<String>? = null) =
        Block(id, "s", type, id, 0.0, 0.0, null, null, "", "", lines.toList(), discipline = discipline, sectorDisciplines = sector)

    private val stone = block("1", lines = arrayOf(line("a", "6A"), line("b", "7a/7a+"), line("c", null)))
    private val wall = block("2", discipline = "ROUTE", lines = arrayOf(line("d", "5+")))
    private val parking = block("P", type = "PARKING")

    @Test fun without_filter_everything_shows() {
        val f = StoneFilter()
        assertFalse(f.isActive)
        assertTrue(listOf(stone, wall, parking).all(f::shows))
        assertEquals(listOf("a", "b", "c", "d"), f.hits(listOf(stone, wall, parking)).map { it.second.id })
    }

    @Test fun a_double_grade_matches_either_of_its_two() {
        assertEquals(listOf("b"), StoneFilter(grades = setOf("7A+")).hits(listOf(stone, wall)).map { it.second.id })
        assertEquals(listOf("b"), StoneFilter(grades = setOf("7A")).hits(listOf(stone, wall)).map { it.second.id })
    }

    @Test fun stones_without_a_matching_line_are_hidden_but_parkings_never() {
        val f = StoneFilter(grades = setOf("7A"))
        assertTrue(f.shows(stone)); assertFalse(f.shows(wall)); assertTrue(f.shows(parking))
    }

    @Test fun discipline_hides_the_other_kind_and_its_sectors() {
        val f = StoneFilter(discipline = StoneFilter.ROUTE)
        assertFalse(f.shows(stone)); assertTrue(f.shows(wall))
        assertFalse(f.shows(block("z", type = "ZONE", sector = listOf("BOULDER"))))
        assertTrue(f.shows(block("z", type = "ZONE", sector = emptyList())))
    }

    @Test fun beta_keeps_only_lines_with_video() {
        val f = StoneFilter(betaLineIds = setOf("a"))
        assertTrue(f.isActive)
        assertEquals(listOf("a"), f.hits(listOf(stone, wall)).map { it.second.id })
        assertFalse(StoneFilter(betaLineIds = emptySet()).shows(stone))
    }

    @Test fun counts_put_a_double_grade_in_both() {
        assertEquals(mapOf("6A" to 1, "7A" to 1, "7A+" to 1, "5+" to 1), StoneFilter.gradeCounts(listOf(stone, wall)))
        assertEquals(mapOf("5+" to 1), StoneFilter.gradeCounts(listOf(stone, wall), StoneFilter.ROUTE))
    }

    @Test fun rows_cover_the_scale_and_add_rare_grades() {
        val rows = StoneFilter.gradeRows(setOf("5C", "9A"))
        assertEquals(listOf("3", "4", "5", "5+", "5C"), rows.first())
        assertEquals(listOf("6A", "7A", "8A", "9A"), rows.drop(1).map { it.first() })
        assertEquals(4, StoneFilter.gradeRows(emptySet()).size)
    }
}
