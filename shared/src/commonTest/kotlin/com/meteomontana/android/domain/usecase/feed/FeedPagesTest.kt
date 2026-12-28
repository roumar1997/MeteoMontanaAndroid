package com.meteomontana.android.domain.usecase.feed

import com.meteomontana.android.domain.model.FeedAuthor
import com.meteomontana.android.domain.model.FeedComment
import com.meteomontana.android.domain.model.FeedPost
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Cómo se juntan las páginas del Feed y los hilos de comentarios. */
class FeedPagesTest {
    private val ana = FeedAuthor("u", "ana", "Ana", null)
    private fun post(id: Long, kind: String = FeedKind.TICK) = FeedPost(
        id, kind, "2026-12-24T10:00:00", ana, null, null, null, null, null, null, null, null, null, null, null, 0, false, 0, false
    )
    private fun posts(vararg ids: Long) = ids.map { post(it) }
    private val FeedPosts.ids get() = posts.map { it.id }

    @Test fun lo_nuevo_delante_y_lo_de_antes_detras() {
        val all = FeedPages.refreshed(FeedPosts(posts(5, 4, 3, 2), true), posts(6, 5), fresh = false)
        assertEquals(listOf(6L, 5L, 4L, 3L, 2L), all.ids)
        assertTrue(all.endReached)
    }

    @Test fun si_no_enlaza_se_vuelve_a_pedir_al_bajar() {
        val all = FeedPages.refreshed(FeedPosts(posts(3, 2), true), posts(9, 8), fresh = false)
        assertEquals(listOf(9L, 8L), all.ids)
        assertFalse(all.endReached)
    }

    @Test fun tirar_para_recargar_no_guarda_lo_de_antes() {
        val all = FeedPages.refreshed(FeedPosts(posts(5, 4, 3, 2), true), posts(6, 5), fresh = true)
        assertEquals(listOf(6L, 5L), all.ids)
        assertFalse(all.endReached)
    }

    @Test fun una_pagina_corta_no_se_lleva_el_resto_ni_acaba_la_lista() {
        val all = FeedPages.refreshed(FeedPosts(posts(5, 4, 3, 2), false), posts(5), fresh = false)
        assertEquals(listOf(5L, 4L, 3L, 2L), all.ids)
        assertFalse(all.endReached)
        assertTrue(FeedPages.refreshed(FeedPosts(posts(5), false), emptyList(), fresh = true).endReached)
    }

    @Test fun lo_de_alguien_bloqueado_desaparece_al_momento() {
        assertEquals(emptyList(), FeedPages.shown(posts(3, 2), FeedFilter.ALL, emptySet(), setOf("u")))
    }

    @Test fun un_me_gusta_que_falla_vuelve_a_lo_que_dice_el_servidor() {
        val likes = LikeTaps()
        assertTrue(likes.tap("1", LikeState(false, 3), true))
        assertFalse(likes.tap("1", LikeState(true, 4), false))
        assertEquals(null, likes.next("1"))
        assertFalse(likes.tap("1", LikeState(false, 3), true))
        likes.answered("1", true, null)
        assertEquals(null, likes.next("1"))
        assertEquals(LikeState(false, 3), likes.finish("1"))
    }

    @Test fun una_pagina_que_llega_tarde_no_se_mezcla() {
        assertNull(FeedPages.appended(FeedPosts(posts(9, 8), false), 3, posts(2, 1)))
        val all = FeedPages.appended(FeedPosts(posts(4, 3), false), 3, posts(3, 2))
        assertEquals(listOf(4L, 3L, 2L), all?.ids)
    }

    @Test fun lo_denunciado_no_sale() {
        val list = listOf(post(3), post(2, FeedKind.NEW_BLOCK), post(1))
        assertEquals(listOf(1L), FeedPages.shown(list, FeedFilter.SENDS, setOf("FEED_POST:3"), emptySet()).map { it.id })
    }

    @Test fun las_respuestas_en_circulo_no_cuelgan_la_app() {
        fun c(id: String, parent: String?) = FeedComment(id, 1, "u", ana, "x", "", false, parentId = parent)
        assertEquals(setOf("a", "b"), FeedThreads.order(listOf(c("a", "b"), c("b", "a"))).map { it.id }.toSet())
    }

    /** El servidor borra las respuestas en cascada: quedaban sueltas y el contador solo bajaba uno. */
    @Test fun con_un_comentario_se_van_todas_sus_respuestas() {
        fun c(id: String, parent: String? = null) = FeedComment(id, 1, "u", ana, "x", "", false, parentId = parent)
        val list = listOf(c("a2", "a1"), c("a"), c("a1", "a"), c("b"), c("b1", "b"))
        assertEquals(listOf("b", "b1"), FeedThreads.without(list, "a").map { it.id })
        assertEquals(listOf("a2", "a", "a1", "b"), FeedThreads.without(list, "b1").map { it.id })
    }

    @Test fun poner_y_quitar_el_me_gusta_no_baja_de_cero() {
        assertEquals(1, post(1).withLike(true).likeCount)
        assertEquals(0, post(1).withLike(true).withLike(false).likeCount)
        assertEquals(3, post(1).withCommentCount(3).commentCount)
    }
}
