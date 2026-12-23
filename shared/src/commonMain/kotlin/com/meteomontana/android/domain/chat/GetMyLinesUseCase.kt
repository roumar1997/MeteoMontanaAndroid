package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.domain.model.LineSearchHit
import com.meteomontana.android.domain.repository.BlockRepository
import com.meteomontana.android.domain.repository.JournalRepository
import kotlinx.coroutines.CancellationException

/** Una línea tuya: con lo que hace falta para pintar su fila. [done] es false si es un proyecto. */
data class MyLine(val hit: LineSearchHit, val done: Boolean)

/** «Tus proyectos y lo último»: primero los proyectos y luego lo hecho, lo más reciente antes y sin repetir. */
class GetMyLinesUseCase(private val journal: JournalRepository, private val blocks: BlockRepository) {
    @Throws(Exception::class)
    suspend operator fun invoke(limit: Int = 8): List<MyLine> {
        val entries = journal.getMyJournal().filter { !it.lineId.isNullOrBlank() && !it.schoolId.isNullOrBlank() }
            .sortedWith(compareByDescending<JournalSession> { it.status == PROJECT }.thenByDescending { it.date })
            .distinctBy { it.lineId }.take(limit)
        val catalog = entries.mapNotNull { it.schoolId }.distinct().associateWith { id ->
            try { blocks.getBlocks(id) } catch (e: CancellationException) { throw e } catch (_: Exception) { emptyList() }
        }
        return entries.mapNotNull { e -> hit(e, catalog[e.schoolId].orEmpty())?.let { MyLine(it, done = e.status != PROJECT) } }
    }

    /** null si la línea ya no está en el catálogo: no se puede mandar algo que no se puede abrir. */
    private fun hit(entry: JournalSession, all: List<Block>): LineSearchHit? {
        val stone = all.firstOrNull { b -> b.lines.any { it.id == entry.lineId } } ?: return null
        val line = stone.lines.first { it.id == entry.lineId }
        val face = stone.facesOrDerived().firstOrNull { f -> f.lines.any { it.id == line.id } }
        return LineSearchHit(
            schoolId = stone.schoolId, schoolName = entry.schoolName.orEmpty(), blockId = stone.id, blockName = stone.name,
            lineId = line.id, lineName = line.displayName, grade = line.grade,
            sectorName = all.firstOrNull { it.id == stone.sectorBlockId }?.name,
            photoPath = face?.photoPath ?: stone.photoPath, linePath = line.linePath, startType = line.startType
        )
    }

    private companion object {
        const val PROJECT = "PROJECT"
    }
}
