package com.meteomontana.android.ui.screens.gyms

import com.meteomontana.android.domain.model.gym.GymFilters

/** Radio por defecto, el mismo que Escuelas (`SchoolFilters.maxDistanceKm`). */
internal const val DEFAULT_GYM_DISTANCE_KM = 50.0

/** Cuántos filtros se han movido respecto a lo de base (el número de «FILTROS (n)»). */
internal fun gymActiveFilterCount(f: GymFilters): Int = listOf(
    f.maxDistanceKm != DEFAULT_GYM_DISTANCE_KM, f.boulder, f.rope, f.openNow, f.onlyFree, f.onlyStreet,
    f.showClosed, f.onlyFavorites
).count { it }
