package com.meteomontana.android.domain.usecase.feed

import com.meteomontana.android.domain.model.FeedComment
import com.meteomontana.android.domain.model.FeedPost

/** «Mostrar»: solo esconde lo que ya se ha cargado; las páginas siguen viniendo enteras. */
enum class FeedFilter {
    ALL, SENDS, NEW_BLOCKS;

    fun accepts(post: FeedPost): Boolean = when (this) {
        ALL -> true
        SENDS -> post.isAscent
        NEW_BLOCKS -> !post.isAscent
    }
}

/** Unas publicaciones cargadas y si ya no hay más. */
data class FeedPosts(val posts: List<FeedPost>, val endReached: Boolean)

/** Cómo se juntan las páginas del Feed, igual en las dos apps. */
object FeedPages {
    /**
     * Llega la primera página: lo más nuevo delante y lo que ya se había cargado detrás, para no perder por dónde ibas.
     * Si entre medias ha entrado más de una página, lo de antes no enlaza con esto y se vuelve a pedir al bajar.
     */
    fun refreshed(old: FeedPosts, page: List<FeedPost>, pageSize: Int): FeedPosts {
        val last = page.lastOrNull()?.id
        val short = page.size < pageSize
        val joins = page.any { new -> old.posts.any { it.id == new.id } }
        val older = if (short || last == null || !joins) emptyList() else old.posts.filter { it.id < last }
        return FeedPosts(page + older, short || (older.isNotEmpty() && old.endReached))
    }

    /** Llega la página que sigue a [cursor]; null si la lista ya no acaba ahí (se ha puesto al día mientras tanto). */
    fun appended(old: FeedPosts, cursor: Long, page: List<FeedPost>, pageSize: Int): FeedPosts? {
        if (old.posts.lastOrNull()?.id != cursor) return null
        val known = old.posts.map { it.id }.toSet()
        return FeedPosts(old.posts + page.filter { it.id !in known }, page.size < pageSize)
    }

    /** Las que pasan el filtro y no se han denunciado: lo denunciado desaparece para quien lo denuncia. */
    fun shown(posts: List<FeedPost>, filter: FeedFilter, hidden: Set<String>): List<FeedPost> =
        posts.filter { filter.accepts(it) && "FEED_POST:${it.id}" !in hidden }
}

/** Los comentarios de una publicación, en hilos. */
object FeedThreads {
    /** A quién se contesta: «@ana » o, si no tiene nombre de usuario, su nombre. Así, «Responder» siempre se nota en el campo. */
    fun mention(comment: FeedComment): String =
        comment.author?.username?.let { "@$it " } ?: comment.author?.displayName?.let { "$it " }.orEmpty()

    /** Los que quedan al borrar [id]: con él se van sus respuestas y las respuestas a estas, como hace el servidor. */
    fun without(list: List<FeedComment>, id: String): List<FeedComment> {
        val gone = mutableSetOf(id)
        while (gone.addAll(list.filter { it.parentId in gone }.map { it.id })) { /* un nivel más de respuestas */ }
        return list.filter { it.id !in gone }
    }

    /** Cada comentario y, debajo, todas sus respuestas en orden. Las de uno que ya no se ve van al final. */
    fun order(list: List<FeedComment>): List<FeedComment> {
        val byId = list.associateBy { it.id }
        fun rootOf(c: FeedComment): String {
            var current = c
            val seen = mutableSetOf(c.id)
            while (true) {
                val parent = current.parentId ?: return current.id
                current = byId[parent]?.takeIf { seen.add(parent) } ?: return parent
            }
        }
        val (roots, replies) = list.partition { it.parentId == null }
        val byRoot = replies.groupBy(::rootOf)
        val rootIds = roots.map { it.id }.toSet()
        return roots.flatMap { listOf(it) + byRoot[it.id].orEmpty() } + byRoot.filterKeys { it !in rootIds }.values.flatten()
    }
}
