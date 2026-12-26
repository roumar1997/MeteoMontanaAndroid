package com.meteomontana.android.ui.screens.meetups

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.MeetupDraft
import com.meteomontana.android.domain.model.School
import com.meteomontana.android.domain.model.gym.GymListItem
import com.meteomontana.android.ui.components.FloatingSearchField
import com.meteomontana.android.ui.components.floating.FloatingSegment
import com.meteomontana.android.ui.components.floating.FloatingSegmented
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.rememberUserLocation
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.screens.gyms.GymPresentation

/** Paso 1 de 3: dónde y cuándo. Desde la ficha de un sitio ([placeLocked]) solo se pregunta cuándo. */
@Composable
internal fun MeetupPlaceStep(
    draft: MeetupDraft,
    onDraft: (MeetupDraft) -> Unit,
    schoolResults: List<School>,
    onSchoolQuery: (String) -> Unit,
    dayScores: Map<String, Int>,
    placeLocked: Boolean = false,
    gymPicker: MeetupGymPickerViewModel = hiltViewModel()
) {
    var query by rememberSaveable { mutableStateOf("") }
    val gyms by gymPicker.results.collectAsStateWithLifecycle()
    val here = rememberUserLocation()
    LaunchedEffect(here?.lat, here?.lon) { gymPicker.setOrigin(here?.lat, here?.lon) }
    val search = { text: String -> query = text; if (draft.placeIsGym) gymPicker.search(text) else onSchoolQuery(text) }
    // Al volver tras cerrarla el sistema se recupera el texto, pero no los resultados.
    LaunchedEffect(Unit) { if (query.isNotEmpty()) search(query) }
    val locked = placeLocked && draft.hasPlace

    WizardQuestion(stringResource(if (locked) R.string.mw_step1_when_only else R.string.mw_step1_q))
    PageCard(stringResource(R.string.mw_where)) {
        if (!locked) FloatingSegmented(
            listOf(
                FloatingSegment(false, stringResource(R.string.create_meetup_place_school)), FloatingSegment(true, stringResource(R.string.create_meetup_place_gym))
            ),
            draft.placeIsGym, { gym -> query = ""; onSchoolQuery(""); gymPicker.search(""); onDraft(draft.withPlaceKind(gym)) }, Modifier.fillMaxWidth()
        )
        if (draft.hasPlace) PlaceRow(
            draft.placeName, stringResource(if (locked) R.string.mw_fixed else R.string.fl_meetup_change_place), draft.placeIsGym,
            CumbreIcons.Close.takeIf { !locked }, { onDraft(draft.copy(schoolId = "", gymId = null, placeName = "")) }.takeIf { !locked }
        )
        else {
            FloatingSearchField(
                query, search, stringResource(if (draft.placeIsGym) R.string.gym_search_hint else R.string.mw_place_school_hint), Modifier.fillMaxWidth().testTag("meetup_place_search"),
                onPage = true
            )
            val none = if (draft.placeIsGym) gyms.isEmpty() && query.isNotBlank() else schoolResults.isEmpty() && query.length >= 2
            if (none) SheetNote(stringResource(R.string.mw_no_results))
            if (draft.placeIsGym) gyms.forEach { item ->
                PlaceRow(item.gym.name, item.placeLine(), gym = true, trailing = null) { search(""); onDraft(draft.withGym(item.gym.id, item.gym.name)) }
            }
            else schoolResults.distinctBy { it.id }.forEach { s ->
                PlaceRow(s.name, s.location, gym = false, trailing = null) { search(""); onDraft(draft.withSchool(s.id, s.name)) }
            }
        }
    }
    PageCard(stringResource(R.string.mw_when)) { MeetupDayPicker(draft.days, dayScores) { onDraft(draft.toggleDay(it)) } }
}

/** «Madrid · a 3 km». */
private fun GymListItem.placeLine(): String? = listOfNotNull(
    listOf(gym.city, gym.province).filter { it.isNotBlank() }.distinct().joinToString(", ").ifEmpty { null }, GymPresentation.distanceText(distanceKm)
).joinToString(" · ").ifEmpty { null }
