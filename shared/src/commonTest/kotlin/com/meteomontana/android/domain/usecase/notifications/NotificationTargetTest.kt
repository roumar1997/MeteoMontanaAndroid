package com.meteomontana.android.domain.usecase.notifications

import com.meteomontana.android.domain.model.Notification
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NotificationTargetTest {
    private fun target(type: String?, id: String? = "7") = NotificationTarget.of(Notification("n", "T", "t", null, type, id, null, "2026-12-24T10:00:00"))

    @Test fun `una quedada nueva abre la quedada`() = assertEquals(NotificationTarget(NotificationPlace.MEETUP, "7"), target("meetup"))

    @Test fun `una publicacion y una persona llevan su id`() {
        assertEquals(NotificationTarget(NotificationPlace.FEED_POST, "7"), target("feed_post"))
        assertEquals(NotificationTarget(NotificationPlace.USER, "7"), target("user"))
    }

    @Test fun `las solicitudes y las propuestas no necesitan id`() {
        assertEquals(NotificationPlace.FOLLOW_REQUESTS, target("follow_request", null)?.place)
        assertEquals(NotificationPlace.SUBMISSIONS, target("contribution", null)?.place)
    }

    @Test fun `lo que no tiene a donde ir no lleva a ningun sitio`() {
        assertNull(target("team", null))
        assertNull(target("user", " "))
        assertNull(target(null))
    }
}
