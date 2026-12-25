package com.meteomontana.android.offline

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.meteomontana.android.data.api.KtorFavoritesApi
import com.meteomontana.android.data.api.dto.FavoriteSchoolDto
import com.meteomontana.android.data.cache.ServerPageCache
import com.meteomontana.android.data.local.LocalCacheCleaner
import com.meteomontana.android.data.saved.SavedHereForecast
import com.meteomontana.android.data.saved.SavedSchoolRepository
import com.meteomontana.android.domain.model.Current
import com.meteomontana.android.domain.model.DayForecast
import com.meteomontana.android.domain.model.Forecast
import com.meteomontana.android.data.repository.KtorFavoritesRepository
import com.meteomontana.db.MeteoMontanaDb
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Test fun `la prevision de donde estas se guarda y se va al cerrar sesion, y la de las escuelas se queda`() = runTest {
        val here = SavedHereForecast(db)
        val current = Current("2026-12-25T10:00", 11.0, 50.0, 5.0, 0.0, 0, 10, 2.0, 0.0, 0.0, true, 88, "", emptyList(), null)
        val forecast = Forecast("", "", 40.42, -3.7, current, emptyList(), listOf(DayForecast("2026-12-25", 20.0, 10.0, 0.0, 60, "")), null, null)
        val schools = SavedSchoolRepository(db)
        here.save(forecast)
        schools.cacheForecast("esc", forecast)
        assertEquals(forecast, here.load())

        LocalCacheCleaner(db).clearServerCaches()

        assertNull(here.load())
        assertEquals(forecast, schools.cachedForecast("esc")?.forecast)
    }

    @Test fun `al cerrar sesion se borra y sin red vuelve a ser un fallo`() = runTest {
        coEvery { api.getMyFavorites() } returns listOf(school("a"))
        repo.getMyFavorites()
        LocalCacheCleaner(db).clearServerCaches()
        coEvery { api.getMyFavorites() } throws RuntimeException("sin red")

        assertTrue(runCatching { repo.getMyFavorites() }.isFailure)
    }
}
