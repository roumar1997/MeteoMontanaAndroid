package com.meteomontana.android.domain.usecase.schools

import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.util.Geo
import com.meteomontana.android.domain.util.GeoFrame
import com.meteomontana.android.domain.util.SearchText
import com.meteomontana.android.domain.util.shortDistance
import kotlin.math.PI
import kotlin.math.cos

/** Una escuela que ya está cerca de un sitio. [repeated] = puede ser la misma. */
data class SchoolNeighbour(val school: School, val km: Double, val repeated: Boolean) {
    fun distance(lang: String): String = shortDistance(km, lang)
}

/** Lo que ya hay alrededor de una escuela propuesta, para no dar de alta dos veces la misma. */
object SchoolNeighbours {
    /** A menos de esto es casi seguro el mismo sitio, se llame como se llame. */
    private const val SAME_PLACE_KM = 2.0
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

    /** Con las dos más cercanas a la vista: ni tan cerca que no salga ningún pueblo ni tan lejos que no se reconozca la zona. */
    fun frame(lat: Double, lon: Double, near: List<SchoolNeighbour>): GeoFrame {
        val km = ((near.map { it.km }.sorted().take(2).lastOrNull() ?: MAX_FRAME_KM) * FRAME_AIR).coerceIn(MIN_FRAME_KM, MAX_FRAME_KM)
        val tall = km / KM_PER_DEGREE
        val wide = tall / cos(lat * PI / 180).coerceAtLeast(0.2)
        return GeoFrame(lat - tall, lon - wide, lat + tall, lon + wide)
    }
    private const val MIN_FRAME_KM = 6.0
    private const val MAX_FRAME_KM = 30.0
    private const val FRAME_AIR = 1.25
    private const val KM_PER_DEGREE = 111.32

    private fun sameName(a: String, b: String): Boolean {
        val x = SearchText.normalize(a.trim())
        val y = SearchText.normalize(b.trim())
        if (minOf(x.length, y.length) < SHORTEST_NAME) return x == y && x.isNotEmpty()
        return x in y || y in x
    }
}
