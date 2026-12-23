package com.meteomontana.android.ui.screens.chat

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.domain.chat.ChatLink
import com.meteomontana.android.domain.model.presence.PresencePlace
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.ui.components.AerialPhoto
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.presence.HereButton
import com.meteomontana.android.ui.presence.PlacePresenceViewModel
import com.meteomontana.android.ui.presence.PresencePeopleSheet
import com.meteomontana.android.ui.presence.PresenceUiState
import com.meteomontana.android.ui.presence.rememberPresenceToggle
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.core.ui.R as UiR

/** Adónde se va desde un chat. */
class ChatExits(
    val onBack: () -> Unit,
    val onOpenProfile: (String) -> Unit,
    val onOpenChat: (String) -> Unit,
    val onOpenLink: (ChatLink) -> Unit,
    val onOpenPlace: (PresencePlace) -> Unit
)

/** Chat de una escuela o de un rocódromo: arriba, quién está ahora y el botón «Aquí». */
@Composable
fun PlaceChatScreen(exits: ChatExits, bottomInset: Dp, viewModel: PlaceChatViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val presenceModel: PlacePresenceViewModel = hiltViewModel()
    val presence by presenceModel.state.collectAsStateWithLifecycle()
    val toggleHere = rememberPresenceToggle(presence, presenceModel)
    var showPeople by remember { mutableStateOf(false) }
    LaunchedEffect(state.place, state.name) { presenceModel.load(state.place, state.name) }
    ConversationPage(
        state.name, state.chat,
        ConversationActions(
            exits.onBack, viewModel::send, viewModel::reply, viewModel::cancelReply, viewModel::loadOlder, exits.onOpenProfile, exits.onOpenLink, viewModel::sendFailedShown
        ),
        hiltViewModel(), bottomInset, onTitleClick = { exits.onOpenPlace(state.place) },
        headerActions = { MuteIcon(state.muted, viewModel::toggleMute) },
        banner = { PlaceBanner(state, presence, onPeople = { showPeople = true }, onHere = toggleHere) }
    )
    if (showPeople) PresencePeopleSheet(presence.people, presence.myUid, { showPeople = false }) { uid -> showPeople = false; exits.onOpenChat(uid) }
}

/** Campana de un chat: silenciado no avisa ni cuenta como «sin leer». */
@Composable
internal fun MuteIcon(muted: Boolean, onToggle: () -> Unit) {
    val context = LocalContext.current
    val off = stringResource(R.string.chat_muted)
    val on = stringResource(R.string.chat_unmuted)
    FloatingHeaderIcon(
        if (muted) CumbreIcons.BellOff else CumbreIcons.Bell, stringResource(if (muted) R.string.w_unmute else R.string.w_mute),
        { onToggle(); Toast.makeText(context, if (muted) on else off, Toast.LENGTH_SHORT).show() }
    )
}

@Composable
private fun PlaceBanner(state: PlaceChatUiState, presence: PresenceUiState, onPeople: () -> Unit, onHere: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(Modifier.fillMaxWidth().heightIn(min = 92.dp).shadow(4.dp, shape, clip = false).clip(shape), contentAlignment = Alignment.BottomStart) {
        val school = state.school
        Box(Modifier.matchParentSize().background(if (state.place is PresencePlace.Gym) GymTerra else Brush.verticalGradient(listOf(Color(0xFF5B5140), Color(0xFF3B352A))))) {
            if (school != null) AerialPhoto(school.lat, school.lon, Modifier.matchParentSize(), zoom = 15)
        }
        Box(Modifier.matchParentSize().background(Shade))
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.weight(1f).clickable(onClick = onPeople), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                if (presence.people.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy((-9).dp)) {
                    presence.people.take(MAX_FACES).forEach { p ->
                        Box(Modifier.clip(CircleShape).border(2.dp, Color.White, CircleShape)) { PersonAvatar(p.photoUrl, p.username ?: p.displayName, p.uid, 30.dp) }
                    }
                }
                Column {
                    val count = presence.people.size
                    Text(
                        when { count > 0 -> stringResource(UiR.string.here_count, count); presence.loaded -> stringResource(UiR.string.here_nobody); else -> "" },
                        color = Color.White, fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                    Text(placeLine(state), color = Color.White, fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            HereButton(presence.here, presence.busy, onHere)
        }
    }
}

private const val MAX_FACES = 3
internal val Shade = Brush.verticalGradient(listOf(Color(0x2612110E), Color(0xBF12110E)))

@Composable
private fun placeLine(state: PlaceChatUiState): String {
    if (state.place is PresencePlace.Gym) return stringResource(R.string.chat_place_gym)
    val today = state.today ?: return state.school?.location.orEmpty()
    return stringResource(R.string.chat_place_today, today.todayScore, stringResource(if (today.dryRock) R.string.chat_rock_dry else R.string.chat_rock_wet))
}
