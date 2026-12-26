package com.meteomontana.android.domain.usecase.meetups

import com.meteomontana.android.domain.model.Meetup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MeetupListingTest {
    private val madrid = MeetupSpot(40.42, -3.70)
    private val listing = MeetupListing(mapOf(7L to MeetupSpot(40.49, -3.87)))

    private fun meetup(
        id: String, school: String = "zarzalejo", lat: Double? = 40.55, lon: Double? = -4.17, gym: Long? = null,
        days: List<String> = listOf("2026-12-26"), discipline: String? = "BOULDER", privacy: String = "OPEN"
    ) = Meetup(
        id = id, schoolId = if (gym == null) school else "", schoolName = school.takeIf { gym == null }, schoolLat = lat.takeIf { gym == null },
        schoolLon = lon.takeIf { gym == null }, name = id, description = null, discipline = discipline, privacy = privacy, memberLimit = null,
        memberCount = 1, photoUrl = null, creatorUid = "u", creatorUsername = null, creatorPhotoUrl = null, conversationId = "c", days = days,
        lastDay = days.last(), expiresAt = 0, createdAt = 0, members = emptyList(), joined = false, gymId = gym, placeName = gym?.let { "Sputnik" }
    )

    private fun ids(filter: MeetupListFilter, vararg all: Meetup, from: MeetupSpot? = madrid) = listing.visible(all.toList(), filter, from).map { it.id }

    @Test fun rock_and_gym_are_split() {
        val all = arrayOf(meetup("roca"), meetup("plafon", gym = 7))
        assertEquals(listOf("roca", "plafon"), ids(MeetupListFilter(), *all))
        assertEquals(listOf("roca"), ids(MeetupListFilter(MeetupPlaceKind.ROCK), *all))
        assertEquals(listOf("plafon"), ids(MeetupListFilter(MeetupPlaceKind.GYM), *all))
    }

    @Test fun distance_counts_gyms_and_keeps_unknown_places() {
        val all = arrayOf(meetup("lejos", lat = 42.0, lon = 0.5), meetup("plafon", gym = 7), meetup("sin sitio", lat = null, lon = null))
        assertEquals(listOf("plafon", "sin sitio"), ids(MeetupListFilter(maxDistanceKm = 50), *all))
        assertEquals(3, ids(MeetupListFilter(maxDistanceKm = 50), *all, from = null).size)
    }

    @Test fun day_discipline_and_privacy_add_up() {
        val all = arrayOf(
            meetup("a"), meetup("b", days = listOf("2026-12-27")), meetup("c", discipline = "ROUTE"), meetup("d", discipline = "BOTH"),
            meetup("e", discipline = null), meetup("f", privacy = "FOLLOWERS")
        )
        assertEquals(listOf("a", "d", "e"), ids(MeetupListFilter(privacy = "OPEN", days = setOf("2026-12-26"), discipline = "BOULDER"), *all))
    }

    @Test fun past_days_leave_the_filter() {
        assertEquals(setOf("2026-12-27", "2027-01-02"), MeetupFilterDays.upcoming(setOf("2026-12-26", "2026-12-27", "2027-01-02"), "2026-12-27"))
    }

    @Test fun one_pin_per_place() {
        val places = listing.places(listOf(meetup("a"), meetup("p", gym = 7), meetup("b"), meetup("x", gym = 99), meetup("y", lat = null, lon = null)))
        assertEquals(listOf("zarzalejo", "gym-7"), places.map { it.id })
        assertEquals(listOf("a", "b"), places[0].meetups.map { it.id })
        assertEquals("Sputnik", places[1].name)
        assertNull(listing.distanceKm(meetup("a"), null))
    }
}
