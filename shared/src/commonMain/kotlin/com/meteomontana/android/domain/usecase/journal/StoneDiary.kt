package com.meteomontana.android.domain.usecase.journal

import com.meteomontana.android.domain.journal.journalViaKey
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.JournalSession

/** Qué dice el diario de las líneas de una piedra. */
object StoneDiary {
    /**
     * Las líneas de [block] que están en [keys]: por su id («escuela|#id», aguanta dos con el mismo nombre) o por su nombre
     * en las entradas antiguas, que no lo llevan.
     */
    fun matchedLineIds(block: Block, keys: Set<String>): Set<String> = block.lines.mapIndexedNotNull { i, line ->
        val name = line.name.ifBlank { "Vía ${i + 1}" }
        val byId = journalViaKey(block.schoolId, line.id.takeIf { it.isNotBlank() }, name)
        val byName = "${block.schoolId}|${name.trim().lowercase()}"
        if (byId in keys || byName in keys) line.id else null
    }.toSet()

    /** El último ascenso apuntado de cada línea. Las entradas antiguas no llevan línea: se buscan por nombre. */
    fun lastAscents(block: Block, journal: List<JournalSession>): Map<String, JournalSession> {
        val done = journal.filter { it.status != "PROJECT" && it.schoolId == block.schoolId }.sortedByDescending { it.date }
        return block.lines.mapNotNull { line ->
            val entry = done.firstOrNull { it.lineId == line.id }
                ?: done.firstOrNull { it.lineId == null && line.name.isNotBlank() && it.blockName.trim().equals(line.name.trim(), ignoreCase = true) }
            entry?.let { line.id to it }
        }.toMap()
    }
}
