package com.meteomontana.android.domain.usecase.feed

import com.meteomontana.android.domain.model.FeedPost
import com.meteomontana.android.domain.repository.FeedRepository

/** Al quitar un ascenso del diario, su publicación del feed ya no cuenta nada verdadero: se borra también. */
class RemoveAscentPostsUseCase(private val repo: FeedRepository) {
    /** Cuántas ha borrado. Mira las [PAGES] páginas más recientes de lo mío. */
    @Throws(Exception::class)
    suspend operator fun invoke(lineId: String): Int {
        if (lineId.isBlank()) return 0
        val found = mutableListOf<FeedPost>()
        var before: Long? = null
        for (page in 0 until PAGES) {
            val posts = repo.getFeed(FeedScope.MINE, before, PAGE_SIZE)
            found += posts.filter { it.mine && it.isAscent && it.lineId == lineId }
            before = posts.lastOrNull()?.id
            if (posts.size < PAGE_SIZE) break
        }
        found.forEach { repo.deletePost(it.id) }
        return found.size
    }

    private companion object {
        const val PAGE_SIZE = 20
        const val PAGES = 10
    }
}
