package com.meteomontana.android.offline

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.meteomontana.android.data.api.KtorFavoritesApi
import com.meteomontana.android.data.api.dto.FavoriteSchoolDto
import com.meteomontana.android.data.cache.ServerPageCache
import com.meteomontana.android.data.local.LocalCacheCleaner
import com.meteomontana.android.data.repository.KtorFavoritesRepository
import com.meteomontana.db.MeteoMontanaDb
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Sin conexión, las favoritas siguen puestas; al cerrar sesión no se quedan para la siguiente persona. */
class ServerPageCacheTest {
    private lateinit var db: MeteoMontanaDb
    private val api: KtorFavoritesApi = mockk(relaxed = true)
    private lateinit var repo: KtorFavoritesRepository

    @Before fun setUp() {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        MeteoMontanaDb.Schema.create(driver)
        db = MeteoMontanaDb(driver)
        repo = KtorFavoritesRepository(api, ServerPageCache(db))
    }

    private fun school(id: String) = FavoriteSchoolDto(id, id, isFavorite = true)

    @Test fun `sin red salen las ultimas favoritas sin la que se quito`() = runTest {
        coEvery { api.getMyFavorites() } returns listOf(school("a"), school("b"))
        repo.getMyFavorites()
        repo.removeFavorite("a")
        coEvery { api.getMyFavorites() } throws RuntimeException("sin red")

        assertEquals(listOf("b"), repo.getMyFavorites().map { it.id })
    }

    @Test fun `al cerrar sesion se borra y sin red vuelve a ser un fallo`() = runTest {
        coEvery { api.getMyFavorites() } returns listOf(school("a"))
        repo.getMyFavorites()
        LocalCacheCleaner(db).clearServerCaches()
        coEvery { api.getMyFavorites() } throws RuntimeException("sin red")

        assertTrue(runCatching { repo.getMyFavorites() }.isFailure)
    }
}
