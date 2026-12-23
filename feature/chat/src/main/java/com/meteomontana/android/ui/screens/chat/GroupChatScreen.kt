package com.meteomontana.android.ui.screens.chat

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.ui.meetups.EditGearDialog

/** Chat de un grupo o de una quedada; en una quedada, arriba va su tarjeta. */
@Composable
fun GroupChatScreen(exits: ChatExits, bottomInset: Dp, onOpenMeetup: (String) -> Unit, viewModel: GroupChatViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var editingGear by remember { mutableStateOf(false) }
    val meetupId = state.meetupId
    ConversationPage(
        state.name,
        ConversationUi(
            state.myUid, state.messages, state.people, group = true, loading = state.loading, canLoadMore = state.canLoadMore, canWrite = state.canWrite,
            closedReason = stringResource(R.string.group_chat_screen_v2_ya_no_eres_miembro_de), replyingTo = state.replyingTo, sendFailed = state.sendFailed
        ),
        ConversationActions(
            exits.onBack, viewModel::send, viewModel::startReply, viewModel::cancelReply, viewModel::loadOlder, exits.onOpenProfile, exits.onOpenLink, viewModel::sendFailedShown
        ),
        hiltViewModel(), bottomInset, onTitleClick = meetupId?.let { { onOpenMeetup(it) } },
        headerActions = { MuteIcon(state.muted, viewModel::toggleMute) },
        banner = meetupId?.let { id ->
            {
                MeetupChatCard(
                    state, onOpen = { onOpenMeetup(id) }, onInvite = { viewModel.shareInvite(context, id, state.name) }, onGear = { editingGear = true },
                    onDirections = { lat, lon -> openDirections(context, lat, lon, state.schoolName) }
                )
            }
        }
    )
    if (editingGear) EditGearDialog(
        discipline = state.discipline, currentGearJson = state.myGearJson, gym = state.isGym, placeName = state.placeName, members = state.members,
        myUid = state.myUid, onDismiss = { editingGear = false }, onSave = { json -> editingGear = false; viewModel.updateMyGear(json) }
    )
}

/** Abre Google Maps con indicaciones hasta ese punto. */
fun openDirections(context: Context, lat: Double, lon: Double, @Suppress("UNUSED_PARAMETER") label: String?) {
    val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$lat,$lon")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
}
