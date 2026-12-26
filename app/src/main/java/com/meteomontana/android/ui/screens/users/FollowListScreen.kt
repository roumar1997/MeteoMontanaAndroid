package com.meteomontana.android.ui.screens.users

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.usecase.schools.SchoolLinesExplorer
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.SheetField
import com.meteomontana.android.ui.components.rememberKeyboardDismisser
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.FloatingListPage
import com.meteomontana.android.ui.screens.profile.DiaryNotice
import com.meteomontana.android.ui.screens.profile.EmptyNotice
import com.meteomontana.android.ui.screens.profile.cardOf

/** Seguidores o seguidos de alguien, con buscador y el botón de seguir en cada fila. */
@Composable
fun FollowListScreen(onBack: () -> Unit, onUserClick: (String) -> Unit, viewModel: FollowListViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val marks by viewModel.follow.marks.collectAsStateWithLifecycle(viewModel.follow.current)
    val followFailure by viewModel.follow.failure.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val closeKeyboard = rememberKeyboardDismisser()
    val people = remember(state.people, query) { state.people.filter { it.matches(query) } }
    FloatingListPage(stringResource(if (viewModel.followers) R.string.w_followers else R.string.w_following), onBack) {
        if (state.people.isNotEmpty()) item(key = "search") {
            SheetField(query, { query = it }, stringResource(R.string.search_users_hint), Modifier.fillMaxWidth().padding(bottom = 10.dp), leading = { SearchIcon() })
        }
        when {
            state.loading || state.error != null -> item(key = "wait") { DiaryNotice(state.loading, state.error, viewModel::load) }
            people.isEmpty() -> item(key = "none") {
                EmptyNotice(stringResource(if (query.isNotBlank()) R.string.follow_search_empty else if (viewModel.followers) R.string.ac_no_followers else R.string.ac_no_following))
            }
            else -> cardOf("people", people, { it.uid }) { p ->
                PersonRow(p, { closeKeyboard(); onUserClick(p.uid) }, trailing = {
                    FollowButton(p, marks, viewModel.follow.me, { viewModel.follow.store.check(p.uid) }) { viewModel.toggle(p.uid) }
                    if (viewModel.canRemove) RemoveFollower(p) { viewModel.remove(p.uid) }
                })
            }
        }
    }
    FailureSheet(state.failure ?: followFailure, viewModel::dismissFailure)
}

@Composable
internal fun SearchIcon() = Icon(CumbreIcons.Search, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)

/** Por nombre o usuario, sin mirar tildes ni mayúsculas. */
private fun PublicProfile.matches(query: String): Boolean {
    val q = SchoolLinesExplorer.fold(query).removePrefix("@")
    return q.isEmpty() || listOfNotNull(displayName, username).any { q in SchoolLinesExplorer.fold(it) }
}

@Composable
private fun RemoveFollower(p: PublicProfile, onRemove: () -> Unit) {
    var asking by remember { mutableStateOf(false) }
    val label = stringResource(R.string.ac_remove_follower, p.shownName())
    Box(Modifier.size(40.dp).clickable(role = Role.Button) { asking = true }, contentAlignment = Alignment.Center) {
        Icon(CumbreIcons.Close, label, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (asking) ConfirmSheet(stringResource(R.string.ac_remove_follower_title, p.shownName()), stringResource(R.string.ac_remove_follower_note), stringResource(R.string.ac_remove), onRemove) { asking = false }
}
