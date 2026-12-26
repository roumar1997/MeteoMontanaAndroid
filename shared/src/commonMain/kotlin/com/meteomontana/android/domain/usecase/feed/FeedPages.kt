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
     * Llega la primera página. Tirando para recargar ([fresh]) la lista empieza de cero: lo que se haya ido (alguien bloqueado, algo
     * borrado) no se queda por abajo. Al ponerse al día sola, lo más nuevo delante y lo que ya se había cargado detrás, para no
     * perder por dónde ibas; si entre medias ha entrado más de una página, lo de antes no enlaza y se vuelve a pedir al bajar.
     *
     * Una página corta no es la última: el servidor puede quitar de ella a gente bloqueada. Solo se acaba con una vacía.
     */
    fun refreshed(old: FeedPosts, page: List<FeedPost>, fresh: Boolean): FeedPosts {
        val last = page.lastOrNull()?.id ?: return FeedPosts(emptyList(), true)
        val joins = page.any { new -> old.posts.any { it.id == new.id } }
        if (fresh || !joins) return FeedPosts(page, false)
        return FeedPosts(page + old.posts.filter { it.id < last }, old.endReached)
    }

    /** Llega la página que sigue a [cursor]; null si la lista ya no acaba ahí (se ha puesto al día mientras tanto). */
    fun appended(old: FeedPosts, cursor: Long, page: List<FeedPost>): FeedPosts? {
        if (old.posts.lastOrNull()?.id != cursor) return null
        val known = old.posts.map { it.id }.toSet()
        val new = page.filter { it.id !in known }
        return FeedPosts(old.posts + new, new.isEmpty())
    }

    /** Las que pasan el filtro, sin lo denunciado ni lo de [gone] (gente bloqueada o a la que se ha dejado de seguir): desaparece al momento. */
    fun shown(posts: List<FeedPost>, filter: FeedFilter, hidden: Set<String>, gone: Set<String>): List<FeedPost> =
        posts.filter { filter.accepts(it) && "FEED_POST:${it.id}" !in hidden && it.author?.uid !in gone }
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
