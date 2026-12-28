package com.meteomontana.android.domain.model

/**
 * Comentario de la comunidad en una piedra/muro (lineId=null) o en una vía
 * concreta, con votos de utilidad. Modelo de dominio: lo que ven la UI y los
 * use cases (el DTO del backend se queda en la capa de datos).
 */
data class LineComment(
    val id: String,
    val blockId: String,
    val lineId: String?,
    val author: String,
    val uid: String,
    val createdAt: String?,
    val text: String,
    val upvotesCount: Int,
    val downvotesCount: Int,
    /** Mi voto: 1, -1 o 0. */
    val myVote: Int
) {
    private val votes: HelpfulVote get() = HelpfulVote(upvotesCount, downvotesCount, myVote)

    /** Como queda nada más tocar el corazón. */
    fun tapped(value: Int): LineComment = with(votes.tapped(value))

    /** Con el voto que dice el servidor. */
    fun voted(vote: Int): LineComment = with(votes.to(vote))

    private fun with(v: HelpfulVote): LineComment = copy(upvotesCount = v.up, downvotesCount = v.down, myVote = v.mine)
}
