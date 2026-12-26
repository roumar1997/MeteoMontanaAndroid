package com.meteomontana.android.ui.screens.schools

import org.junit.Assert.assertEquals
import org.junit.Test

class SchoolsFilterSummaryTest {

    private val letters = listOf("LUN", "MAR", "MIÉ", "JUE", "VIE", "SÁB", "DOM")
    private fun label(vararg days: String) = dayRangeLabel(days.toSet(), letters, "HOY") { "$it DÍAS" }

    @Test fun `sin dias elegidos es HOY`() = assertEquals("HOY", label())

    @Test fun `un dia es su letra`() = assertEquals("VIE", label("2026-12-25"))

    @Test fun `dias seguidos es un tramo`() = assertEquals("VIE–DOM", label("2026-12-27", "2026-12-25", "2026-12-26"))

    @Test fun `un tramo que cruza el domingo sigue siendo seguido`() =
        assertEquals("SÁB–LUN", label("2026-12-26", "2026-12-27", "2026-12-28"))

    @Test fun `y uno que cruza el año tambien`() = assertEquals("JUE–VIE", label("2026-12-31", "2027-01-01"))

    @Test fun `con huecos es N DIAS`() = assertEquals("2 DÍAS", label("2026-12-25", "2026-12-27"))

    @Test fun `sin filtros tocados no hay ninguno activo`() {
        assertEquals(0, activeFilterCount(SchoolFilters(), ExploreTab.Schools))
    }

    @Test fun `cada filtro movido cuenta uno`() {
        val moved = SchoolFilters(maxDistanceKm = 100.0, style = StyleFilter.Boulder, rockTypes = listOf("Granito"), onlyFavorites = true)
        assertEquals(4, activeFilterCount(moved, ExploreTab.Schools))
    }

    @Test fun `en Vias-Bloques cuentan grado, orientacion, orden, altura y video`() {
        assertEquals(5, activeFilterCount(SchoolFilters(), ExploreTab.Blocks, true, setOf("N"), ExploreSortBy.MostRepeated, "TALL", true))
    }

    @Test fun `en Escuelas no cuentan los filtros de Vias-Bloques`() {
        assertEquals(0, activeFilterCount(SchoolFilters(), ExploreTab.Schools, true, setOf("N"), ExploreSortBy.MostRepeated, "TALL", true))
    }
}
