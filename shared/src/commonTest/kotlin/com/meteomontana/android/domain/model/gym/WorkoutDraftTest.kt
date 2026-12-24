package com.meteomontana.android.domain.model.gym

import kotlin.test.Test
import kotlin.test.assertEquals

class WorkoutDraftTest {
    private val kilter = GymAscentKeys.board(BoardKind.KILTER, "6c", 40)
    private fun log(vararg items: Pair<String, Int>, problems: List<BoardProblem> = emptyList()) = BoardLog(items.map { GymAscent(it.first, it.second) }, problems)

    @Test
    fun `only what was typed moves and adds to what was there`() {
        val moved = WorkoutDraft.carry(current = log("6a" to 3, "6b" to 1), loaded = log("6a" to 2), target = log("6b" to 4), keepBlocks = true)
        assertEquals(mapOf("6b" to 5, "6a" to 1), moved.ascents.associate { it.key to it.count })
    }

    @Test
    fun `colours stay behind when the gym changes`() {
        val moved = WorkoutDraft.carry(current = log("rojo" to 3, kilter to 1), loaded = log(), target = log(), keepBlocks = false)
        assertEquals(listOf(kilter), moved.ascents.map { it.key })
    }

    @Test
    fun `named blocks already saved are not copied`() {
        val old = BoardProblem(BoardKind.KILTER, "6c", "Viejo")
        val new = BoardProblem(BoardKind.KILTER, "6c", "Nuevo")
        val moved = WorkoutDraft.carry(log(kilter to 2, problems = listOf(old, new)), log(kilter to 1, problems = listOf(old)), log(), keepBlocks = true)
        assertEquals(listOf(new), moved.problems)
        assertEquals(1, moved.ascents.single().count)
    }

    @Test
    fun `nothing typed leaves the new place as it was`() {
        val target = log("7a" to 1)
        assertEquals(target, WorkoutDraft.carry(log("6a" to 2), log("6a" to 2), target, keepBlocks = true))
    }
}
