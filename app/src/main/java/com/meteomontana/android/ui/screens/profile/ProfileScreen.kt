package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.PrivateProfile
import com.meteomontana.android.ui.components.HelpButton
import com.meteomontana.android.ui.components.LocalFeatureFlags
import com.meteomontana.android.ui.components.LocalSheetInsets
import com.meteomontana.android.ui.components.RewardsViewModel
import com.meteomontana.android.ui.components.SkeletonProfile
import com.meteomontana.android.ui.components.floating.FloatingAction
import com.meteomontana.android.ui.components.floating.FloatingHeader
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.screens.gyms.WorkoutPage
import com.meteomontana.android.ui.screens.community.rememberPostCount
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/** Cómo se abre: en su pestaña, o encima de otra pantalla (con «volver» y, quizá, ya en Estadísticas). */
internal data class ProfileOpening(val onBack: (() -> Unit)? = null, val stats: Boolean = false, val gym: Boolean = false)

/** Mi perfil. [visible] = es lo que se está viendo; al volver a él se refresca. [onBubble]: cuánto sube la burbuja (null = se aparta). */
@Composable
internal fun ProfileScreen(
    visible: Boolean, go: (Destination) -> Unit, onBubble: (Dp?) -> Unit, opening: ProfileOpening = ProfileOpening(), vm: ProfileViewModel = hiltViewModel()
) {
    val state by vm.uiState.collectAsStateWithLifecycle()
    when (val s = state) {
        ProfileUiState.Loading -> SkeletonProfile()
        is ProfileUiState.Error -> LoadError(s.message) { vm.load() }
        is ProfileUiState.Success -> MyProfile(s, vm, visible, go, onBubble, opening)
    }
}

@Composable
private fun MyProfile(s: ProfileUiState.Success, vm: ProfileViewModel, visible: Boolean, go: (Destination) -> Unit, onBubble: (Dp?) -> Unit, opening: ProfileOpening) {
    val journalVm: ProfileJournalViewModel = hiltViewModel()
    val gymVm: ProfileClimbViewModel = hiltViewModel()
    val journal by journalVm.state.collectAsStateWithLifecycle()
    val gym by gymVm.state.collectAsStateWithLifecycle()
    val rewardsVm: RewardsViewModel = hiltViewModel()
    val rewards by rewardsVm.rewards.collectAsStateWithLifecycle()
    val gymsOn = LocalFeatureFlags.current.isGymsEnabled
    val uid = s.profile.uid
    val scope = rememberCoroutineScope()
    var training by remember { mutableStateOf(false) }
    val refresh: suspend () -> Unit = { listOfNotNull(vm.load(), journalVm.load(null), rewardsVm.load(null), if (gymsOn) gymVm.load(null, uid) else null).joinAll() }

    // La pestaña se queda viva: se refresca al volver a ella, al cerrar lo de encima y al volver a la app.
    LaunchedEffect(visible) { if (visible) refresh() }
    LifecycleResumeEffect(visible) {
        val job = if (visible && journal.entries.isNotEmpty()) scope.launch { refresh() } else null
        onPauseOrDispose { job?.cancel() }
    }

    val insets = LocalSheetInsets.current
    ProfilePage(
        ProfilePageModel(s.person(), s.stats, journal, gym, rememberPostCount(null, visible)?.toInt(), rewards, gymsOn),
        ProfilePageHost(
            top = insets.top, bottom = insets.bottom, go = go, refresh = refresh, onPhotoChanged = { vm.load() }, onBubble = onBubble,
            bar = { MyProfileBar(s.profile, gymsOn, opening.onBack, go) { training = true } }
        ), startInStats = opening.stats, startInGym = opening.gym
    )
    if (training) WorkoutPage(null, { training = false; gymVm.load(null, uid) })
}

@Composable
private fun MyProfileBar(p: PrivateProfile, gymsOn: Boolean, onBack: (() -> Unit)?, go: (Destination) -> Unit, onWorkout: () -> Unit) = FloatingHeader {
    if (onBack != null) FloatingHeaderIcon(CumbreIcons.ChevronLeft, stringResource(com.meteomontana.android.feature.chat.R.string.common_back), onBack)
    else HelpButton(topicKey = "profile", compact = true, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    FloatingHeaderIcon(CumbreIcons.Backpack, stringResource(R.string.pf_gear), { go(Destination.ProfileGear) })
    FloatingHeaderIcon(CumbreIcons.Share, stringResource(R.string.pf_share), { go(Destination.ShareProfile(p.uid)) })
    FloatingHeaderIcon(CumbreIcons.Gear, stringResource(R.string.pf_settings), { go(Destination.ProfileSettings) })
    Spacer(Modifier.weight(1f))
    if (gymsOn) FloatingAction(stringResource(R.string.pf_workout), CumbreIcons.Plus, onWorkout, Modifier.padding(start = 4.dp))
}

private fun ProfileUiState.Success.person() = ProfilePerson(
    uid = profile.uid, own = true, name = profile.displayName ?: profile.username.orEmpty(), handle = profile.username ?: profile.uid.take(HANDLE_LENGTH),
    photoUrl = profile.photoUrl, following = following, followers = followers, premium = profile.isPremium, offline = offline
)

internal const val HANDLE_LENGTH = 8

/** No se pudo cargar: qué ha pasado y volver a intentarlo. */
@Composable
internal fun LoadError(message: String, onRetry: () -> Unit) = Box(Modifier.fillMaxSize().padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        WideButton(stringResource(R.string.pf_retry), onRetry)
    }
}
