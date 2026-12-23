package com.meteomontana.android.screenshots

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.MeetupDraft
import com.meteomontana.android.domain.model.MeetupGear
import com.meteomontana.android.domain.model.MeetupGearCoverage
import com.meteomontana.android.domain.model.MeetupGearItem
import com.meteomontana.android.domain.model.MeetupMember
import com.meteomontana.android.domain.usecase.meetups.MeetupSpot
import com.meteomontana.android.ui.screens.meetups.MeetupCard
import com.meteomontana.android.ui.screens.meetups.MeetupDescriptionCard
import com.meteomontana.android.ui.screens.meetups.MeetupDetailsStep
import com.meteomontana.android.ui.screens.meetups.MeetupGearCard
import com.meteomontana.android.ui.screens.meetups.MeetupGearPicker
import com.meteomontana.android.ui.screens.meetups.MeetupPeopleCard
import com.meteomontana.android.ui.screens.meetups.MeetupPlaceCard
import com.meteomontana.android.ui.screens.meetups.MeetupWhenCard
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Quedadas: las tarjetas de la lista, la ficha por dentro y los pasos de crear. Todo con gente inventada. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = android.app.Application::class, qualifiers = "w411dp-h900dp-xxhdpi")
class MeetupScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private val rock = Meetup(
        id = "1", schoolId = "zarzalejo", schoolName = "Zarzalejo", schoolLat = 40.5, schoolLon = -4.1, name = "Vías en la sierra antes de comer",
        description = "Quedamos a las diez en el aparcamiento de arriba.", discipline = "ROUTE", privacy = "FOLLOWERS", memberLimit = 6, memberCount = 2,
        photoUrl = null, creatorUid = "a", creatorUsername = "ejemplo_marta", creatorPhotoUrl = null, conversationId = "c",
        days = listOf("2026-12-26", "2026-12-27"), lastDay = "2026-12-27", expiresAt = 0, createdAt = 0,
        members = listOf(MeetupMember("b", "ejemplo_luis", null, null), MeetupMember("a", "ejemplo_marta", "Marta de ejemplo", null, """{"cuerda":1,"cintas":6}""")),
        joined = true, gradeMin = "6a", gradeMax = "6c+", partnersWanted = 3,
        requiredGear = listOf(MeetupGear(MeetupGearItem.ROPE, 1), MeetupGear(MeetupGearItem.QUICKDRAWS, 12)),
        gearCoverage = listOf(MeetupGearCoverage(MeetupGearItem.ROPE, 1, 1, true), MeetupGearCoverage(MeetupGearItem.QUICKDRAWS, 12, 6, false))
    )
    private val gym = rock.copy(
        id = "2", schoolId = "", schoolName = null, gymId = 7, placeName = "Rocódromo de ejemplo", name = "Plafón después de currar", joined = false,
        privacy = "OPEN", discipline = "BOULDER", memberCount = 6, days = listOf("2026-12-24"), gradeMin = null, gradeMax = null, requiredGear = emptyList(),
        gearCoverage = emptyList()
    )
    private val scores = mapOf("2026-12-26" to 91, "2026-12-27" to 42)

    @Test fun cards() = rule.captureVariants("meetups", "cards") {
        Column {
            MeetupCard(rock, distanceKm = 33.0, highlighted = true, score = scores::get) {}
            MeetupCard(gym, distanceKm = 4.0, highlighted = false, score = { null }) {}
        }
    }

    @Test fun detail() = rule.captureVariants("meetups", "detail") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MeetupPlaceCard(rock, 33.0, 91, {}, { _, _ -> }, MeetupSpot(40.5, -4.1))
            MeetupWhenCard(rock, scores)
            MeetupDescriptionCard(rock.description, editable = true) {}
            MeetupGearCard(rock, canEdit = true) {}
            MeetupPeopleCard(rock, myUid = "a", onProfile = {}, onKick = {})
        }
    }

    @Test fun wizard() {
        val draft = MeetupDraft(schoolId = "zarzalejo", placeName = "Zarzalejo", discipline = "BOTH", gradeMin = "6a", gradeMax = "6c", gear = mapOf(MeetupGearItem.CRASHPAD to 2))
        rule.captureVariants("meetups", "wizard") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MeetupDetailsStep(draft) {}
                MeetupGearPicker(draft) {}
            }
        }
    }
}
