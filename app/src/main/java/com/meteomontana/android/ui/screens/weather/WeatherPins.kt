package com.meteomontana.android.ui.screens.weather

import com.meteomontana.android.domain.model.ScoredSchools
import android.content.Context
import android.graphics.Bitmap
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.ui.components.PinKey
import com.meteomontana.android.ui.components.SchoolsPinPainter
import com.meteomontana.android.ui.components.blockBitmap
import com.meteomontana.android.ui.components.blockKindBitmap
import com.meteomontana.android.ui.components.pinmap.MapPin
import com.meteomontana.android.ui.components.pinmap.PinPainter
import com.meteomontana.android.ui.screens.schools.explore.SchoolsPins
import com.meteomontana.android.ui.screens.schools.map.pinBitmap

private const val STONE = "stone"
private const val SEP = "\u0002"
private const val OVER_STONES = 2_000

/** De los datos de Tiempo y Radar a los puntos de su mapa. */
internal object WeatherPins {
    /** Las escuelas con su nota y, si hay una elegida, lo que tiene: de cerca sus piedras ocupan el sitio de su nota. */
    fun weather(state: WeatherUiState): List<MapPin> {
        val stones = state.stones
        val onMap = state.onMap.withScoreOf(state.place?.id, state.forecast)
        val schools = SchoolsPins.schools(onMap.schools, onMap::score, onMap::isWet, state.place?.id)
            .map { if (it.id == state.place?.id && stones.isNotEmpty()) it.copy(closeImage = "") else it }
        return schools + stones.map(::stone)
    }

    /** En el radar, de lejos basta un punto de color: 190 notas taparían la lluvia. */
    fun radar(onMap: ScoredSchools): List<MapPin> =
        SchoolsPins.schools(onMap.schools, onMap::score, onMap::isWet, selected = null).map { it.copy(image = PinKey.dot(onMap.score(it.id), onMap.isWet(it.id))) }

    private fun stone(b: Block): MapPin {
        val type = b.type.uppercase()
        val key = if (type == "PARKING" || type == "ZONE") type else listOf(STONE, b.discipline, b.name).joinToString(SEP)
        return MapPin(stoneId(b.id), b.lat, b.lon, image = "", closeImage = key, order = if (type == "ZONE" || type == "PARKING") OVER_STONES else 0)
    }

    private fun stoneId(id: String) = "$STONE$SEP$id"

    /** El id de la piedra si el punto tocado es de una; null si es una escuela. */
    fun stoneIdOf(pin: String): String? = pin.takeIf { it.startsWith("$STONE$SEP") }?.substringAfter(SEP)
}

/** Los puntos de las escuelas y, además, los dibujos del mapa de una escuela (piedras, parkings y sectores). */
internal class WeatherPinPainter(private val context: Context) : PinPainter {
    private val schools = SchoolsPinPainter(context)

    override fun paint(key: String): Bitmap? = when {
        key.isEmpty() -> null
        key == "PARKING" -> pinBitmap(context, R.drawable.ic_map_parking, 38)
        key == "ZONE" -> pinBitmap(context, R.drawable.ic_map_sector, 40)
        key.startsWith(STONE + SEP) -> key.split(SEP).let { (_, discipline, name) -> blockKindBitmap(context, name, discipline) ?: blockBitmap(name) }
        else -> schools.paint(key)
    }
}
