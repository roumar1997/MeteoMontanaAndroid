package com.meteomontana.android.ui.screens.schools.explore

import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.gym.GymListItem
import com.meteomontana.android.ui.components.PinKey
import com.meteomontana.android.ui.components.pinmap.MapPin
import com.meteomontana.android.ui.screens.schools.ExploreGroup

private const val SELECTED_ORDER = 1_000

/** De datos a puntos del mapa, para las tres pestañas. La nota más alta se pinta encima; el elegido, sobre todos. */
object SchoolsPins {
    fun schools(schools: List<School>, score: (String) -> Int?, isWet: (String) -> Boolean, selected: String?): List<MapPin> = schools.map { s ->
        val value = score(s.id)
        val isSelected = s.id == selected
        MapPin(
            s.id, s.lat, s.lon, PinKey.school(value, isWet(s.id), isSelected), PinKey.school(value, isWet(s.id), isSelected, s.name),
            order = if (isSelected) SELECTED_ORDER else value ?: 0
        )
    }

    /** Un punto por escuela con cuántas líneas tiene; las que ya no están en el catálogo no tienen sitio. */
    fun lines(groups: List<ExploreGroup>, schools: Map<String, School>, score: (String) -> Int?, selected: String?): List<MapPin> =
        groups.mapNotNull { g ->
            val s = schools[g.schoolId] ?: return@mapNotNull null
            val isSelected = g.schoolId == selected
            MapPin(
                g.schoolId, s.lat, s.lon, PinKey.lines(g.hits.size, score(g.schoolId), isSelected),
                order = if (isSelected) SELECTED_ORDER else score(g.schoolId) ?: 0
            )
        }

    fun gyms(items: List<GymListItem>, selected: Long?): List<MapPin> = items.map { i ->
        val isSelected = i.gym.id == selected
        MapPin(
            i.gym.id.toString(), i.gym.lat, i.gym.lon, PinKey.gym(i.gym.kind, isSelected), PinKey.gym(i.gym.kind, isSelected, i.gym.name),
            order = if (isSelected) SELECTED_ORDER else 0
        )
    }
}
