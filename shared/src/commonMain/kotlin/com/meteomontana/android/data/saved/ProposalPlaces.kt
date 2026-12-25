package com.meteomontana.android.data.saved

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.Contribution
import com.meteomontana.android.domain.repository.BlockRepository
import com.meteomontana.android.domain.usecase.contributions.ProposalCard
import com.meteomontana.db.MeteoMontanaDb
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** De qué escuela y de qué piedra es algo guardado, con lo que ya hay en este móvil: también sin conexión. */
data class ProposalPlace(val schoolId: String?, val schoolName: String?, val blockName: String?, val photo: String?)

class ProposalPlaces(
    private val db: MeteoMontanaDb?,
    private val blocks: BlockRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Default,
) {
    /** Los borradores de versiones anteriores no decían de qué escuela eran: se busca la que tiene esa piedra. */
    @Throws(Exception::class)
    suspend fun find(schoolId: String?, blockId: String?): ProposalPlace = withContext(dispatcher) {
        val school = schoolId ?: blockId?.let(::schoolOf)
        val block = if (school != null && blockId != null) blocks.getCachedBlocks(school)?.firstOrNull { it.id == blockId } else null
        ProposalPlace(school, school?.let(::nameOf), block?.name, block?.facesOrDerived()?.firstNotNullOfOrNull { it.photoPath })
    }

    /** Las tarjetas de mis propuestas, en el mismo orden. */
    @Throws(Exception::class)
    suspend fun cards(proposals: List<Contribution>): List<ProposalCard> = withContext(dispatcher) {
        val stones: Map<String, Map<String, Block>> = proposals.filter { it.targetBlockId != null || it.createdBlockId != null }.map { it.schoolId }.distinct()
            .associateWith { id -> blocks.getCachedBlocks(id).orEmpty().associateBy { it.id } }
        proposals.map { c -> ProposalCard.of(c, (c.targetBlockId ?: c.createdBlockId)?.let { stones[c.schoolId]?.get(it) }) }
    }

    private fun nameOf(schoolId: String): String? = runCatching {
        db?.schemaQueries?.cachedSchoolById(schoolId)?.executeAsOneOrNull()?.name ?: db?.schemaQueries?.selectSavedSchoolName(schoolId)?.executeAsOneOrNull()
    }.getOrNull()

    private fun schoolOf(blockId: String): String? = runCatching {
        db?.schemaQueries?.schoolOfCachedBlock("%\"id\":\"$blockId\"%")?.executeAsOneOrNull() ?: db?.schemaQueries?.schoolOfSavedBlock(blockId)?.executeAsOneOrNull()
    }.getOrNull()
}
