package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.domain.chat.ChatPerson
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.ui.components.PersonAvatar

/** Chat entre dos personas. */
@Composable
fun ChatScreen(exits: ChatExits, bottomInset: Dp, viewModel: ChatViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val other = state.otherProfile
    val name = other?.username?.let { "@$it" } ?: other?.displayName.orEmpty()
    val openOther = { exits.onOpenProfile(state.otherUid) }
    ConversationPage(
        name,
        ConversationUi(
            state.myUid.orEmpty(), state.messages, mapOf(state.otherUid to ChatPerson(name, other?.photoUrl)), group = false, loading = state.loading,
            canLoadMore = state.canLoadMore, canWrite = state.canWrite, closedReason = stringResource(R.string.chat_screen_v2_no_puedes_escribir_este_perfil),
            replyingTo = state.replyingTo, sendFailed = state.sendFailed
        ),
        ConversationActions(
            exits.onBack, viewModel::send, viewModel::startReply, viewModel::cancelReply, viewModel::loadOlder, exits.onOpenProfile, exits.onOpenLink, viewModel::sendFailedShown
        ),
        hiltViewModel(), bottomInset, onTitleClick = openOther,
        leading = { PersonAvatar(other?.photoUrl, name, state.otherUid, 34.dp) }
    )
}
