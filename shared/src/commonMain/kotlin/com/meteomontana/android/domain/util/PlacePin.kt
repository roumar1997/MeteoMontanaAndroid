package com.meteomontana.android.domain.util

/** El dibujo del pin con el que se señala un sitio en el mapa: enseña lo que se está proponiendo o moviendo. */
enum class PlacePin { STONE, PARKING, SECTOR, SCHOOL }

object PlacePins {
    /** [type] = el tipo del elemento, como lo escriben el servidor («BLOCK», «ZONE») o la propuesta («BOULDER», «SECTOR»). Null = la escuela. */
    fun of(type: String?): PlacePin = when (type?.uppercase()) {
        null, "SCHOOL" -> PlacePin.SCHOOL
        "PARKING" -> PlacePin.PARKING
        "ZONE", "SECTOR" -> PlacePin.SECTOR
        else -> PlacePin.STONE
    }
}
