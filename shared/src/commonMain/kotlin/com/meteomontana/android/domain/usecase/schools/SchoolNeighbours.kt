package com.meteomontana.android.domain.usecase.schools

import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.util.Geo
import com.meteomontana.android.domain.util.SearchText
import com.meteomontana.android.domain.util.shortDistance

/** Una escuela que ya está cerca de un sitio. [repeated] = puede ser la misma. */
data class SchoolNeighbour(val school: School, val km: Double, val repeated: Boolean) {
    fun distance(lang: String): String = shortDistance(km, lang)
}

/** Lo que ya hay alrededor de una escuela propuesta, para no dar de alta dos veces la misma. */
object SchoolNeighbours {
    /** A menos de esto es casi seguro el mismo sitio, se llame como se llame. */
    private const val SAME_PLACE_KM = 1.5
    /** Con un nombre igual o contenido en el otro («Pedriza» y «La Pedriza»), aunque el punto baile. */
    private const val SAME_NAME_KM = 30.0
    /** Un nombre más corto cabe dentro de cualquier otro. */
    private const val SHORTEST_NAME = 4

    /** Las [limit] más cercanas; las que pueden ser la misma van siempre, y las primeras. */
    fun around(name: String, lat: Double, lon: Double, schools: List<School>, limit: Int = 4): List<SchoolNeighbour> =
        schools.map { s ->
            val km = Geo.haversineKm(lat, lon, s.lat, s.lon)
            SchoolNeighbour(s, km, km <= SAME_PLACE_KM || (km <= SAME_NAME_KM && sameName(name, s.name)))
        }.sortedBy { it.km }.let { near ->
            val (repeated, others) = near.partition { it.repeated }
            repeated + others.take((limit - repeated.size).coerceAtLeast(0))
        }

    private fun sameName(a: String, b: String): Boolean {
        val x = SearchText.normalize(a.trim())
        val y = SearchText.normalize(b.trim())
        if (minOf(x.length, y.length) < SHORTEST_NAME) return x == y && x.isNotEmpty()
        return x in y || y in x
    }
}
