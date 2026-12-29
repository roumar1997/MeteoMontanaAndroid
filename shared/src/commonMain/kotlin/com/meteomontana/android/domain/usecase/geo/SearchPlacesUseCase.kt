package com.meteomontana.android.domain.usecase.geo

import com.meteomontana.android.domain.model.FoundPlace
import com.meteomontana.android.domain.repository.PlaceSearchRepository

/** Sitios por su nombre. El servidor conoce los parajes de España; lo de fuera lo busca cada móvil, y pasa por [tidy]. */
class SearchPlacesUseCase(private val repository: PlaceSearchRepository) {
    @Throws(Exception::class)
    suspend operator fun invoke(query: String): List<FoundPlace> {
        val asked = query.trim().take(MAX_LENGTH)
        if (asked.isEmpty()) return emptyList()
        return tidy(repository.search(asked))
    }

    /** El código postal no ayuda a reconocer un sitio, y dos iguales no se pueden distinguir. */
    fun tidy(places: List<FoundPlace>): List<FoundPlace> =
        places.map { p -> p.copy(name = p.name.split(",").map { it.trim() }.filter { it.isNotEmpty() && !POSTCODE.matches(it) }.distinct().joinToString(", ")) }
            .filter { it.name.isNotEmpty() }.distinctBy { it.name }.take(MAX_PLACES)

    private companion object {
        const val MAX_LENGTH = 100
        const val MAX_PLACES = 6
        val POSTCODE = Regex("[0-9]{4,5}")
    }
}
