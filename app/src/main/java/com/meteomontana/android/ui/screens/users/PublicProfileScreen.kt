package com.meteomontana.android.ui.screens.users

import com.meteomontana.android.domain.usecase.journal.ProfileJournalState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.LocalFeatureFlags
import com.meteomontana.android.ui.components.LocalSheetInsets
import com.meteomontana.android.ui.components.ModerationViewModel
import com.meteomontana.android.ui.components.ReportDialog
import com.meteomontana.android.ui.components.RewardsViewModel
import com.meteomontana.android.ui.components.SkeletonProfile
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.FloatingAction
import com.meteomontana.android.ui.components.floating.FloatingHeader
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.screens.community.rememberPostCount
import com.meteomontana.android.ui.screens.profile.HANDLE_LENGTH
import com.meteomontana.android.ui.screens.profile.LoadError
import com.meteomontana.android.ui.screens.profile.ProfileClimbViewModel
import com.meteomontana.android.ui.screens.profile.ProfileClimbState
import com.meteomontana.android.ui.screens.profile.ProfileJournalViewModel
import com.meteomontana.android.ui.screens.profile.ProfileOpening
import com.meteomontana.android.ui.screens.profile.ProfilePage
import com.meteomontana.android.ui.screens.profile.ProfilePageHost
import com.meteomontana.android.ui.screens.profile.ProfilePageModel
import com.meteomontana.android.ui.screens.profile.ProfilePerson
import kotlinx.coroutines.joinAll

/** El perfil de otra persona: el mismo que el mío, con seguirle, escribirle y denunciarle. */
@Composable
internal fun PublicProfileScreen(go: (Destination) -> Unit, onBubble: (Dp?) -> Unit, opening: ProfileOpening, vm: PublicProfileViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    when (val s = state) {
        PublicProfileUiState.Loading -> SkeletonProfile()
        is PublicProfileUiState.Error -> LoadError(s.message) { vm.load() }
        is PublicProfileUiState.Success -> TheirProfile(s, vm, go, onBubble, opening)
    }
}

@Composable
private fun TheirProfile(s: PublicProfileUiState.Success, vm: PublicProfileViewModel, go: (Destination) -> Unit, onBubble: (Dp?) -> Unit, opening: ProfileOpening) {
    val uid = s.profile.uid
    val locked = s.profile.locked
    val journalVm: ProfileJournalViewModel = hiltViewModel()
    val gymVm: ProfileClimbViewModel = hiltViewModel()
    val journal by journalVm.state.collectAsStateWithLifecycle()
    val gym by gymVm.state.collectAsStateWithLifecycle()
    val rewardsVm: RewardsViewModel = hiltViewModel()
    val rewards by rewardsVm.rewards.collectAsStateWithLifecycle()
    val gymsOn = LocalFeatureFlags.current.isGymsEnabled
    val loadRest = { listOf(rewardsVm.load(uid)) + if (locked) emptyList() else listOfNotNull(journalVm.load(uid), if (gymsOn) gymVm.load(uid, null) else null) }
    LaunchedEffect(uid, locked) { loadRest() }

    val moderation: ModerationViewModel = hiltViewModel()
    val blockedUids by moderation.blocked.collectAsStateWithLifecycle()
    val blocked = uid in blockedUids
    val insets = LocalSheetInsets.current
    ProfilePage(
        // Privado (también si lo acabo de dejar de seguir): nada de lo que ya estaba cargado se queda en el mapa.
        ProfilePageModel(s.person(blocked), s.stats, if (locked) ProfileJournalState() else journal, if (locked) ProfileClimbState() else gym, if (locked) null else rememberPostCount(uid, uid)?.toInt(), rewards, gymsOn),
        ProfilePageHost(
            top = insets.top, bottom = insets.bottom, go = go, refresh = { (loadRest() + vm.load()).joinAll() }, onPhotoChanged = {}, onBubble = onBubble,
            bar = { TheirBar(s, vm, moderation, blocked, opening.onBack ?: {}, go) }
        ), startInStats = opening.stats, startInGym = opening.gym
    )
    val failed by vm.actionFailed.collectAsStateWithLifecycle()
    if (failed) FloatingSheet(s.label(), vm::dismissFailure) { SheetNote(stringResource(R.string.pf_action_failed)) }
}

@Composable
private fun TheirBar(s: PublicProfileUiState.Success, vm: PublicProfileViewModel, moderation: ModerationViewModel, blocked: Boolean, onBack: () -> Unit, go: (Destination) -> Unit) {
    var moderating by remember { mutableStateOf(false) }
    val uid = s.profile.uid
    LaunchedEffect(uid) { moderation.loadBlocked() }
    // Bloquear quita el seguirse de los dos lados: se vuelve a leer cómo queda.
    var seenBlocked by remember(uid) { mutableStateOf(blocked) }
    LaunchedEffect(blocked) { if (seenBlocked != blocked) { seenBlocked = blocked; vm.load() } }
    FloatingHeader {
        FloatingHeaderIcon(CumbreIcons.ChevronLeft, stringResource(com.meteomontana.android.feature.chat.R.string.common_back), onBack)
        Spacer(Modifier.weight(1f))
        if (!s.profile.locked && !s.me && !blocked) FloatingHeaderIcon(CumbreIcons.Bubble, stringResource(R.string.pf_message), { go(Destination.Chat(s.profile.uid)) })
        FloatingHeaderIcon(CumbreIcons.Share, stringResource(R.string.pf_share), { go(Destination.ShareProfile(s.profile.uid)) })
        if (!s.me) {
            FloatingHeaderIcon(CumbreIcons.Flag, stringResource(R.string.pf_report), { moderating = true })
            if (blocked) FloatingPill(stringResource(R.string.w_unblock), { moderation.unblock(uid) }, Modifier.padding(start = 4.dp), leading = CumbreIcons.PersonAdd)
            else FollowButton(s, vm::toggleFollow)
        }
    }
    if (moderating) ModerationSheets(s, moderation, blocked) { moderating = false }
    val failed by moderation.failed.collectAsStateWithLifecycle()
    if (failed) FloatingSheet(s.label(), moderation::dismissFailure) { SheetNote(stringResource(R.string.pf_action_failed)) }
}

@Composable
private fun FollowButton(s: PublicProfileUiState.Success, onToggle: () -> Unit) {
    var confirming by remember { mutableStateOf(false) }
    val spaced = Modifier.padding(start = 4.dp)
    val status = s.status
    when {
        // Mientras no se sepa si ya le sigo no se ofrece: tocarlo podría hacer lo contrario.
        status == null -> Unit
        status.iFollowThem -> FloatingPill(stringResource(R.string.pf_unfollow), { confirming = true }, spaced, leading = CumbreIcons.Check)
        status.requestPending -> FloatingPill(stringResource(R.string.pf_requested), { confirming = true }, spaced, leading = CumbreIcons.Clock)
        else -> FloatingAction(stringResource(if (status.theyFollowMe) R.string.pf_follow_back else R.string.pf_follow), CumbreIcons.PersonAdd, onToggle, spaced)
    }
    if (confirming && status != null) ConfirmSheet(
        stringResource(if (status.requestPending) R.string.pf_cancel_request_title else R.string.public_profile_unfollow_title, s.label()),
        stringResource(if (status.requestPending) R.string.pf_cancel_request_note else R.string.pf_unfollow_note),
        stringResource(if (status.requestPending) R.string.pf_cancel_request else R.string.pf_unfollow_confirm), onToggle
    ) { confirming = false }
}

/** Denunciar o bloquear (o dejar de bloquear). */
@Composable
private fun ModerationSheets(s: PublicProfileUiState.Success, vm: ModerationViewModel, blocked: Boolean, onClose: () -> Unit) {
    var reporting by remember { mutableStateOf(false) }
    val uid = s.profile.uid
    if (reporting) {
        ReportDialog(
            title = stringResource(R.string.public_profile_screen_v2_denunciar_usuario), authorLabel = s.label(),
            onReport = { reason, alsoBlock, details -> vm.report("USER", uid, reason, details = details, alsoBlockUid = if (alsoBlock) uid else null) },
            onDismiss = onClose
        )
        return
    }
    FloatingSheet(s.label(), onClose) {
        SheetAction(CumbreIcons.Flag, stringResource(R.string.pf_report_user), { reporting = true })
        if (blocked) SheetAction(CumbreIcons.PersonAdd, stringResource(R.string.w_unblock), { vm.unblock(uid); onClose() })
        else SheetAction(CumbreIcons.PersonRemove, stringResource(R.string.pf_block), { vm.block(uid); onClose() }, detail = stringResource(R.string.pf_block_note), tint = MaterialTheme.colorScheme.error)
    }
}

private fun PublicProfileUiState.Success.label(): String = profile.username?.let { "@$it" } ?: profile.displayName.orEmpty()

private fun PublicProfileUiState.Success.person(blocked: Boolean) = ProfilePerson(
    uid = profile.uid, own = false, name = profile.displayName ?: profile.username.orEmpty(), handle = profile.username ?: profile.uid.take(HANDLE_LENGTH),
    photoUrl = profile.photoUrl, following = status?.following, followers = status?.followers, followsMe = status?.theyFollowMe == true, locked = profile.locked, blocked = blocked
)
