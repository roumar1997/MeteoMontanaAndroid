package com.meteomontana.android.domain.chat

import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.SchoolScore
import com.meteomontana.android.domain.repository.BlockRepository
import com.meteomontana.android.domain.repository.ForecastRepository
import com.meteomontana.android.domain.repository.MeetupRepository
import com.meteomontana.android.domain.repository.SchoolRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** Lo que enseña la tarjeta de algo mandado a un chat. */
sealed interface ChatCard {
    /** [number] es el de su sitio en la piedra; [photo] la de su cara. */
    data class Line(val line: BlockLine, val photo: String?, val number: Int, val school: String, val sector: String?) : ChatCard
    data class School(val name: String, val lat: Double, val lon: Double, val score: Int?, val dryRock: Boolean?) : ChatCard
    data class Meetup(val meetup: com.meteomontana.android.domain.model.Meetup) : ChatCard
    data class Board(val board: String, val name: String, val grade: String?, val angle: Int?) : ChatCard
}

/** Busca lo que hace falta para pintar la tarjeta de un enlace. null si ya no existe o no se puede ver: queda el enlace. */
class ResolveChatCardUseCase(
    private val schools: SchoolRepository,
    private val blocks: BlockRepository,
    private val meetups: MeetupRepository,
    private val forecast: ForecastRepository
) {
    @Throws(Exception::class)
    suspend operator fun invoke(link: ChatLink): ChatCard? = when (link) {
        is ChatLink.Line -> orNull { blocks.getBlocks(link.schoolId) }?.let { all -> line(all, link.lineId, orNull { schools.getSchoolById(link.schoolId) }) }
        is ChatLink.School -> orNull { schools.getSchoolById(link.schoolId) }?.let { s ->
            val score: SchoolScore? = orNull { forecast.getTodayScores(listOf(s.id)) }?.firstOrNull()
            ChatCard.School(s.name, s.lat, s.lon, score?.todayScore, score?.dryRock)
        }
        is ChatLink.Meetup -> orNull { meetups.getMeetup(link.id) }?.let { ChatCard.Meetup(it) }
        is ChatLink.Board -> ChatCard.Board(link.board, link.name, link.grade, link.angle)
    }

    /** La tarjeta en cuanto se pueda: si falla (null), se vuelve a probar un par de veces, que con mala red es lo normal. */
    fun watch(link: ChatLink): Flow<ChatCard?> = flow {
        for (wait in TRIES_MS) {
            delay(wait)
            val card = invoke(link)
            emit(card)
            if (card != null) return@flow
        }
    }

    /** El enlace de una piedra sin líneas lleva el id de la piedra: entonces vale su primera línea. */
    private fun line(all: List<Block>, id: String, school: School?): ChatCard.Line? {
        val stone = all.firstOrNull { b -> b.lines.any { it.id == id } } ?: all.firstOrNull { it.id == id } ?: return null
        val faces = stone.facesOrDerived()
        val ordered = faces.flatMap { face -> face.lines.map { it to (face.photoPath ?: stone.photoPath) } }
        val at = ordered.indexOfFirst { it.first.id == id }.coerceAtLeast(0)
        val (line, photo) = ordered.getOrNull(at) ?: return null
        val sector = stone.sectorBlockId?.let { s -> all.firstOrNull { it.id == s }?.name?.takeIf(String::isNotBlank) }
        return ChatCard.Line(line, photo, at + 1, school?.name.orEmpty(), sector)
    }

    private suspend fun <T> orNull(load: suspend () -> T?): T? =
        try { load() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }

    private companion object { val TRIES_MS = listOf(0L, 3_000L, 10_000L, 30_000L) }
}
