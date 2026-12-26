package com.meteomontana.android.ui.screens.notifications

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.usecase.notifications.NotificationSection
import com.meteomontana.android.domain.usecase.notifications.NotificationTarget
import com.meteomontana.android.ui.components.EmptyState
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.FloatingListPage
import com.meteomontana.android.ui.screens.PageLabel
import com.meteomontana.android.ui.screens.profile.DiaryNotice
import com.meteomontana.android.ui.screens.profile.cardOf
import com.meteomontana.android.ui.screens.users.FailureSheet
import com.meteomontana.android.ui.screens.users.FollowButton

/** La bandeja: avisos de hoy, de esta semana y de antes. Al salir quedan todos leídos. */
@Composable
internal fun NotificationsScreen(onBack: () -> Unit, onOpen: (NotificationTarget) -> Unit, vm: NotificationsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val follow by vm.follow.marks.collectAsStateWithLifecycle(vm.follow.current)
    val followFailure by vm.follow.failure.collectAsStateWithLifecycle()
    var deletingAll by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { vm.readAll() } }
    FloatingListPage(
        stringResource(R.string.notifications_title), onBack,
        actions = {
            if (state.anyUnread) FloatingHeaderIcon(CumbreIcons.DoubleCheck, stringResource(R.string.notifications_mark_read), vm::readAll)
            if (state.items.isNotEmpty()) FloatingHeaderIcon(CumbreIcons.Trash, stringResource(R.string.notifications_delete_all), { deletingAll = true })
        }
    ) {
        if (state.items.isEmpty()) {
            item(key = "none") {
                if (state.loading || state.error != null) DiaryNotice(state.loading, state.error.orEmpty(), vm::load)
                else EmptyState(CumbreIcons.Bell, stringResource(R.string.notifications_empty), stringResource(R.string.notifications_screen_v3_aqui_te_avisaremos_de_nuevos))
            }
            return@FloatingListPage
        }
        NotificationSection.entries.forEach { section ->
            cardOf(
                section.name, state.groups.filter { it.section == section }, { it.id },
                header = { PageLabel(stringResource(labelOf(section)), Modifier.padding(top = 4.dp, bottom = 2.dp)) }
            ) { group ->
                SwipeToDelete({ vm.delete(group) }) {
                    NotificationRow(group, { vm.open(group); NotificationTarget.of(group.lead)?.let(onOpen) }) {
                        val uid = group.lead.actorUid
                        if (group.lead.type == "NEW_FOLLOWER" && uid != null) FollowButton(uid, group.lead.actorName.orEmpty(), follow, vm.follow.me, {}) { vm.toggleFollow(uid) }
                    }
                }
            }
        }
    }
    if (deletingAll) ConfirmSheet(
        stringResource(R.string.notifications_screen_borrar_todas), stringResource(R.string.notifications_screen_se_eliminaran_todas_tus),
        stringResource(R.string.notifications_delete_all), vm::deleteAll
    ) { deletingAll = false }
    FailureSheet(state.failure ?: followFailure, vm::failureSeen)
}

private fun labelOf(section: NotificationSection): Int = when (section) {
    NotificationSection.TODAY -> R.string.notif_section_today
    NotificationSection.THIS_WEEK -> R.string.notif_section_week
    NotificationSection.EARLIER -> R.string.notif_section_earlier
}

/** Deslizar una fila la borra. La fila vuelve a su sitio y es la lista quien la quita: si no se puede borrar, sigue ahí entera. */
@Composable
private fun SwipeToDelete(onDelete: () -> Unit, content: @Composable () -> Unit) {
    val delete by rememberUpdatedState(onDelete)
    val swipe = rememberSwipeToDismissBoxState(confirmValueChange = { to ->
        if (to != SwipeToDismissBoxValue.Settled) delete()
        false
    })
    SwipeToDismissBox(
        swipe,
        backgroundContent = {
            if (swipe.dismissDirection == SwipeToDismissBoxValue.Settled) return@SwipeToDismissBox
            val end = swipe.dismissDirection == SwipeToDismissBoxValue.EndToStart
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 18.dp),
                contentAlignment = if (end) Alignment.CenterEnd else Alignment.CenterStart
            ) { Icon(CumbreIcons.Trash, stringResource(R.string.notifications_screen_v2_borrar), Modifier.size(22.dp), tint = MaterialTheme.colorScheme.error) }
        }
    ) { content() }
}
