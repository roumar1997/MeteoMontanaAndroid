package com.meteomontana.android.ui.screens.schools

import java.time.LocalDate

/**
 * Lo que la lista de Escuelas dice de sus filtros SIN desplegarlos (2026-10-14: los filtros van plegados por defecto,
 * "demasiadas cosas a la vista"). Funciones puras para poder probarlas: la pantalla solo las pinta.
 */

/** Cuántos filtros se han movido respecto a lo de siempre (50 km, todo, todo). */
fun activeFilterCount(
    filters: SchoolFilters,
    tab: ExploreTab,
    graded: Boolean = false,
    orientations: Set<String> = emptySet(),
    exploreSort: ExploreSortBy = ExploreSortBy.Distance,
    height: String? = null,
    withVideo: Boolean = false
): Int {
    var n = 0
    // Sin límite no se está filtrando nada: es lo que deja «Quitar filtros».
    if (filters.maxDistanceKm != null && filters.maxDistanceKm != SchoolFilters().maxDistanceKm) n += 1
    if (filters.style != StyleFilter.All) n += 1
    if (filters.rockTypes.isNotEmpty()) n += 1
    if (tab == ExploreTab.Schools) {
        if (filters.onlyFavorites || filters.onlySavedOffline) n += 1
    } else {
        if (graded) n += 1
        if (orientations.isNotEmpty()) n += 1
        if (exploreSort != ExploreSortBy.Distance) n += 1
        if (height != null) n += 1
        if (withVideo) n += 1
    }
    return n
}

/**
 * Etiqueta del chip de días: "HOY" sin días; "VIE" con uno; "VIE–DOM" si son seguidos; "3 DÍAS" si no.
 *
 * Los días elegidos son fechas («AAAA-MM-DD»); "seguidos" se mide entre ellas (jueves a lunes lo son aunque crucen
 * domingo, o el mes).
 */
fun dayRangeLabel(
    selected: Set<String>,
    dayLetters: List<String>,
    todayLabel: String,
    nDaysLabel: (Int) -> String
): String {
    if (selected.isEmpty()) return todayLabel
    val days = selected.map(LocalDate::parse).sorted()
    fun name(day: LocalDate) = dayLetters[day.dayOfWeek.value - 1]
    if (days.size == 1) return name(days.first())
    val consecutive = days.last().toEpochDay() - days.first().toEpochDay() == days.size - 1L
    return if (consecutive) "${name(days.first())}–${name(days.last())}" else nDaysLabel(days.size)
}
