package com.meteomontana.android.domain.usecase.profile

import com.meteomontana.android.domain.model.WeekendAlert
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WeekendAlertRulesTest {
    private val rules = WeekendAlertRules
    private val alert = WeekendAlert(enabled = true, notifyDay = 4, notifyHour = 20, schoolIds = listOf("a"))

    @Test fun `apagada no le falta nada`() = assertNull(rules.missing(alert.copy(enabled = false, schoolIds = emptyList())))

    @Test fun `encendida pide escuela y dia`() {
        assertEquals(WeekendAlertRules.Missing.SCHOOL, rules.missing(alert.copy(schoolIds = emptyList())))
        assertEquals(WeekendAlertRules.Missing.DAY, rules.missing(alert.copy(alertDays = emptyList())))
        assertNull(rules.missing(rules.setNearby(alert.copy(schoolIds = emptyList()), true)))
    }

    @Test fun `no caben mas de tres escuelas ni repetidas`() {
        val full = listOf("b", "c", "d").fold(alert, rules::add)
        assertEquals(listOf("a", "b", "c"), full.schoolIds)
        assertEquals(alert, rules.add(alert, "a"))
    }

    @Test fun `por cercania se mide desde aqui, si no desde el ultimo sitio, y sin ninguno no se puede`() {
        val near = rules.setNearby(alert, true)
        assertEquals(WeekendAlertRules.DEFAULT_RADIUS, near.radiusKm)
        assertEquals(40.0, rules.toSend(near, 40.0, -4.0)?.lat)
        assertEquals(41.0, rules.toSend(near.copy(lat = 41.0, lon = -3.0), null, null)?.lat)
        assertNull(rules.toSend(near, null, null))
        assertNull(rules.toSend(alert.copy(lat = 41.0, lon = -3.0), 40.0, -4.0)?.lat)
    }

    @Test fun `los dias salen en orden y una hora guardada que no se ofrece tambien se ve`() {
        assertEquals(listOf(1, 5, 6, 7), rules.toggleDay(alert, 1).alertDays)
        assertTrue(13 in rules.hours(alert.copy(notifyHour = 13)))
    }
}
