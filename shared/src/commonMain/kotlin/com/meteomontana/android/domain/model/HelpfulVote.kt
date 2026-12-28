package com.meteomontana.android.domain.model

/** El corazón de una nota o de un comentario de una vía: cuántos hay y el mío (1, -1 o 0). Se pinta al tocar, sin esperar al servidor. */
data class HelpfulVote(val up: Int, val down: Int, val mine: Int) {
    /** Tocar lo que ya estaba marcado lo quita. */
    fun tapped(value: Int): HelpfulVote = to(if (mine == value) 0 else value)

    fun to(vote: Int): HelpfulVote = HelpfulVote(up + one(vote == 1) - one(mine == 1), down + one(vote == -1) - one(mine == -1), vote)

    private fun one(yes: Boolean) = if (yes) 1 else 0
}
