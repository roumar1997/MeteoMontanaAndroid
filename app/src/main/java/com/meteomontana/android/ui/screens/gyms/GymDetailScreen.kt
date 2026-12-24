package com.meteomontana.android.ui.screens.gyms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.Gym
import com.meteomontana.android.domain.model.presence.PresencePlace
import com.meteomontana.android.domain.util.Geo
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.components.rememberUserLocation
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.presence.PlacePresenceViewModel
import com.meteomontana.android.ui.presence.PresencePeopleSheet
import com.meteomontana.android.ui.presence.rememberPresenceToggle
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.profile.DiaryNotice
import com.meteomontana.android.ui.screens.profile.MenuCard
import com.meteomontana.android.ui.screens.profile.MenuLine
import com.meteomontana.android.ui.screens.profile.MenuRow
import com.meteomontana.android.ui.screens.users.FailureSheet

/** A dónde se va desde la ficha de un rocódromo. */
data class GymExits(
    val onBack: () -> Unit, val onMeetup: (Gym) -> Unit, val onChat: (Gym) -> Unit, val onPerson: (uid: String) -> Unit, val onHistory: () -> Unit
)

/** La ficha de un rocódromo. Lo que no se sabe sale como «Sin confirmar», nunca como «No». */
@Composable
internal fun GymDetailScreen(exits: GymExits, viewModel: GymDetailViewModel = hiltViewModel(), people: PlacePresenceViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val presence by people.state.collectAsStateWithLifecycle()
    val gym = state.gym
    val context = LocalContext.current
    val toggleHere = rememberPresenceToggle(presence, people)
    var sheet by remember { mutableStateOf<GymSheet?>(null) }
    val close = { sheet = null }
    LaunchedEffect(gym?.name) { people.load(PresencePlace.Gym(viewModel.gymId), gym?.name.orEmpty()) }
    LaunchedEffect(presence.here) { if (presence.here) viewModel.hereMarked() }

    FloatingPage(
        gym?.name ?: stringResource(R.string.pf_gym_unknown), exits.onBack,
        actions = {
            if (gym != null) {
                GymFavoriteStar(state.favorite, viewModel::toggleFavorite)
                FloatingHeaderIcon(CumbreIcons.Share, stringResource(R.string.gym_share), { shareGym(context, gym) })
            }
        },
        footer = if (gym == null || gym.closed) null else ({ GymActions({ sheet = GymSheet.TRAIN }) { exits.onMeetup(gym) } })
    ) {
        if (gym == null) {
            DiaryNotice(!state.loadFailed, stringResource(R.string.gp_load_failed), viewModel::load)
            return@FloatingPage
        }
        val here = rememberUserLocation()
        GymPlaceCard(gym, here?.let { Geo.haversineKm(it.lat, it.lon, gym.lat, gym.lon) })
        GymPeopleCard(presence.people, presence.here, presence.busy, toggleHere, { sheet = GymSheet.PEOPLE }) { exits.onChat(gym) }
        MenuCard {
            MenuRow(CumbreIcons.Book, stringResource(R.string.gp_history), exits.onHistory, detail = if (state.trainedToday) stringResource(R.string.gym_train_done) else null)
            if (state.trainedToday) {
                MenuLine()
                MenuRow(CumbreIcons.Trash, stringResource(R.string.gp_undo_row), { sheet = GymSheet.UNDO }, trailing = {})
            }
        }
        GymInfoSections(gym)
        GymImproveCard(gym) { sheet = GymSheet.REPORT }
        GymFooterNotes(gym)
    }
    FailureSheet(state.failure, viewModel::failureSeen)
    if (gym != null) when (sheet) {
        GymSheet.REPORT -> GymReportSheet(gym, close)
        GymSheet.TRAIN -> WorkoutPage(gym, { close(); viewModel.refreshTrained() })
        GymSheet.PEOPLE -> PresencePeopleSheet(presence.people, presence.myUid, close) { uid -> close(); exits.onPerson(uid) }
        GymSheet.UNDO -> ConfirmSheet(
            stringResource(R.string.gp_undo_title), stringResource(R.string.gp_undo_text), stringResource(R.string.gp_undo), viewModel::removeTodaysSession, close
        )
        null -> Unit
    }
}

private enum class GymSheet { REPORT, TRAIN, PEOPLE, UNDO }

@Composable
private fun GymActions(onTrain: () -> Unit, onMeetup: () -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        WideButton(stringResource(R.string.gv_log), onTrain, Modifier.weight(1f), icon = CumbreIcons.Plus)
        WideButton(stringResource(R.string.gym_meetup_short), onMeetup, Modifier.weight(1f), look = WideButtonLook.Soft, icon = CumbreIcons.Groups)
    }
