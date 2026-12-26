package com.meteomontana.android.domain.usecase.feed

import com.meteomontana.android.domain.model.FeedPost

/** Si me gusta y a cuántos les gusta. */
data class LikeState(val mine: Boolean, val count: Long) {
    fun with(on: Boolean): LikeState = if (on == mine) this else LikeState(on, (count + if (on) 1 else -1).coerceAtLeast(0))
}

/**
 * Los «me gusta» que se han tocado y aún no ha confirmado el servidor. Se envían de uno en uno por publicación (o comentario):
 * dos toques seguidos no pueden llegar cruzados y manda el último. Y una recarga pedida antes de tocar no los pisa al llegar.
 * Se usa desde el hilo de la pantalla.
 */
class LikeTaps {
    private class Tap(var server: LikeState, var wanted: Boolean)

    private val taps = mutableMapOf<String, Tap>()
    private val settled = mutableMapOf<String, Pair<Long, LikeState>>()
    private var moment = 0L

    /** Se ha tocado. Con true hay que empezar a enviar; con false ya se está enviando, y esto saldrá detrás. [before]: como estaba. */
    fun tap(id: String, before: LikeState, on: Boolean): Boolean {
        taps[id]?.let { it.wanted = on; return false }
        taps[id] = Tap(before, on)
        return true
    }

    /** Lo siguiente que hay que mandar; null si el servidor ya tiene lo que se quiere. */
    fun next(id: String): Boolean? = taps[id]?.let { t -> t.wanted.takeIf { it != t.server.mine } }

    /** El servidor ha contestado a [sent] con cuántos hay; null = no ha llegado, y se vuelve a como estaba. */
    fun answered(id: String, sent: Boolean, count: Long?) {
        val t = taps[id] ?: return
        if (count == null) t.wanted = t.server.mine else t.server = LikeState(sent, count)
    }

    /** Ya no queda nada que mandar: esto es lo que hay. */
    fun finish(id: String): LikeState? {
        val done = taps.remove(id)?.server ?: return null
        settled[id] = ++moment to done
        return done
    }

    /** Se apunta antes de pedir una lista, y se da a [kept] cuando llega. */
    fun moment(): Long = moment

    /** Lo que se enseña de lo que acaba de llegar, sin pisar lo tocado después de pedirlo. */
    fun kept(id: String, arrived: LikeState, since: Long): LikeState {
        taps[id]?.let { return arrived.with(it.wanted) }
        return settled[id]?.takeIf { it.first > since }?.second ?: arrived
    }

    fun kept(posts: List<FeedPost>, since: Long): List<FeedPost> = posts.map { p ->
        val like = kept(p.id.toString(), LikeState(p.likedByMe, p.likeCount), since)
        p.withLikes(like.mine, like.count)
    }
}

/** Manda lo tocado hasta que el servidor tiene lo último; [show] recibe cómo queda. */
suspend fun LikeTaps.sendAll(id: String, send: suspend (Boolean) -> Long, show: (LikeState) -> Unit) {
    while (true) {
        val on = next(id) ?: break
        answered(id, on, runCatching { send(on) }.getOrNull())
    }
    finish(id)?.let(show)
}
