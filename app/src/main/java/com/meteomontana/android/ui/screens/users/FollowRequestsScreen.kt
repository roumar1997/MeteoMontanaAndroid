package com.meteomontana.android.ui.screens.users

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.screens.FloatingListPage
import com.meteomontana.android.ui.screens.profile.DiaryNotice
import com.meteomontana.android.ui.screens.profile.EmptyNotice
import com.meteomontana.android.ui.screens.profile.cardOf

/** Solicitudes para seguirme: aceptar (y seguir también), aceptar o rechazar. */
@Composable
fun FollowRequestsScreen(onBack: () -> Unit, onUserClick: (String) -> Unit = {}, viewModel: FollowRequestsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    FloatingListPage(stringResource(R.string.profile_follow_requests), onBack) {
        when {
            state.loading || state.error != null -> item(key = "wait") { DiaryNotice(state.loading, state.error, viewModel::load) }
            state.people.isEmpty() -> item(key = "none") { EmptyNotice(stringResource(R.string.follow_requests_screen_v2_no_tienes_solicitudes_pendientes)) }
            else -> cardOf("requests", state.people, { it.uid }) { p -> RequestRow(p, p.uid in state.busy, p.uid in state.following, { onUserClick(p.uid) }) { viewModel.answer(p.uid, it) } }
        }
    }
    FailureSheet(state.failure, viewModel::dismissFailure)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RequestRow(p: PublicProfile, busy: Boolean, followed: Boolean, onClick: () -> Unit, onAnswer: (RequestAnswer) -> Unit) = Column(Modifier.padding(bottom = 10.dp)) {
    PersonRow(p, onClick, stringResource(if (busy) R.string.ac_sending else R.string.ac_wants_to_follow))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!followed) ChoicePill(stringResource(R.string.ac_accept_and_follow), true, { if (!busy) onAnswer(RequestAnswer.AcceptAndFollow) })
        ChoicePill(stringResource(R.string.ac_accept), followed, { if (!busy) onAnswer(RequestAnswer.Accept) })
        ChoicePill(stringResource(R.string.ac_reject), false, { if (!busy) onAnswer(RequestAnswer.Reject) })
    }
}
