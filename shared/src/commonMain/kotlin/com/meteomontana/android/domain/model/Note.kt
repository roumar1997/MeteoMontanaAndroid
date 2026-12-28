package com.meteomontana.android.domain.model

data class Note(
    val id: String,
    val schoolId: String,
    val text: String,
    val author: String?,
    val uid: String,
    val createdAt: String,
    val upvotesCount: Int,
    val downvotesCount: Int,
    /** Mi voto en esta nota: 1, -1 o 0. */
    val myVote: Int = 0,
    /** URL pública de la foto adjunta. Null si la nota no tiene foto. */
    val photoUrl: String? = null,
    val authorUsername: String? = null,
    val authorPhotoUrl: String? = null
) {
    private val votes: HelpfulVote get() = HelpfulVote(upvotesCount, downvotesCount, myVote)

    /** Como queda nada más tocar el corazón. */
    fun tapped(value: Int): Note = with(votes.tapped(value))

    /** Con el voto que dice el servidor. */
    fun voted(vote: Int): Note = with(votes.to(vote))

    private fun with(v: HelpfulVote): Note = copy(upvotesCount = v.up, downvotesCount = v.down, myVote = v.mine)
}
