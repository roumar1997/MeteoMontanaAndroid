package com.meteomontana.android.domain.usecase.blocks

import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.repository.BlockRepository
import com.meteomontana.android.domain.repository.LineRating

data class RatingResult(
    val avgStars: Float,
    val ratingCount: Long,
    val myStars: Int
)

/** Mis estrellas y la media en su línea, sin volver a pedir la escuela. Sin votos no hay media. */
fun Block.withRating(lineId: String, rating: RatingResult): Block {
    fun List<BlockLine>.rated() = map { line ->
        if (line.id != lineId) line
        else line.copy(avgStars = rating.avgStars.takeIf { rating.ratingCount > 0 }, myStars = rating.myStars.takeIf { it > 0 })
    }
    return copy(lines = lines.rated(), faces = faces.map { it.copy(lines = it.lines.rated()) })
}

/** Valoración de vías por estrellas. Habla con el PUERTO, no con la API. */
class RateLineUseCase(private val repo: BlockRepository) {
    @Throws(Exception::class)
    suspend fun rate(blockId: String, lineId: String, stars: Int): RatingResult =
        repo.rateLine(blockId, lineId, stars).toResult()

    @Throws(Exception::class)
    suspend fun unrate(blockId: String, lineId: String): RatingResult =
        repo.unrateLine(blockId, lineId).toResult()

    private fun LineRating.toResult() = RatingResult(avgStars, ratingCount, myStars)
}
