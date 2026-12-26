package com.meteomontana.android.offline

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import com.meteomontana.android.data.saved.CachedSchoolsRepository
import com.meteomontana.android.domain.model.School
import com.meteomontana.db.MeteoMontanaDb
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class CachedSchoolsMigrationTest {
    private val fontainebleau = School(
        "f", "Fontainebleau", null, "Île-de-France", "Bloque", "Arenisca", 48.4, 2.7, null,
        country = "FR", hasKnownProcessionary = true, processionaryAlertActive = true
    )

    @Test
    fun `una app ya instalada conserva sus escuelas y gana las columnas`() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        driver.execute(null, "CREATE TABLE CachedSchool (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, location TEXT, region TEXT, " +
            "style TEXT, rockType TEXT, lat REAL NOT NULL, lon REAL NOT NULL, source TEXT)", 0)
        driver.execute(null, "INSERT INTO CachedSchool VALUES ('z', 'Zarzalejo', NULL, 'Madrid', 'Bloque', 'Granito', 40.5, -4.1, NULL)", 0)

        driver.execute(null, "CREATE TABLE Outbox (id INTEGER NOT NULL PRIMARY KEY AUTOINCREMENT, type TEXT NOT NULL, schoolId TEXT NOT NULL, " +
            "payloadJson TEXT NOT NULL, createdAt INTEGER NOT NULL, retries INTEGER NOT NULL DEFAULT 0, lastError TEXT)", 0)

        MeteoMontanaDb.Schema.migrate(driver, 1, MeteoMontanaDb.Schema.version)
        val repo = CachedSchoolsRepository(MeteoMontanaDb(driver))

        assertEquals(listOf("Zarzalejo" to "ES"), repo.load().map { it.name to it.country })
        repo.replaceAll(listOf(fontainebleau))
        assertEquals(listOf(fontainebleau), repo.load())
    }

    @Test
    fun `una app nueva guarda la escuela entera`() = runTest {
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
        MeteoMontanaDb.Schema.create(driver)
        val repo = CachedSchoolsRepository(MeteoMontanaDb(driver))
        repo.replaceAll(listOf(fontainebleau))
        assertEquals(listOf(fontainebleau), repo.load())
    }
}
