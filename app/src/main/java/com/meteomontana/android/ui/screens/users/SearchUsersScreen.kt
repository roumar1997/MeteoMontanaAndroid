package com.meteomontana.android.ui.screens.users

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.floating.SheetField
import com.meteomontana.android.ui.components.rememberKeyboardDismisser
import com.meteomontana.android.ui.screens.FloatingListPage
import com.meteomontana.android.ui.screens.profile.DiaryNotice
import com.meteomontana.android.ui.screens.profile.EmptyNotice
import com.meteomontana.android.ui.screens.profile.GroupTitle
import com.meteomontana.android.ui.screens.profile.cardOf

/** Buscar gente. Antes de escribir: quienes te siguen y tú no, y las últimas personas que has abierto. */
@Composable
fun SearchUsersScreen(onBack: () -> Unit, onUserClick: (String) -> Unit, viewModel: SearchUsersViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val marks by viewModel.follow.marks.collectAsStateWithLifecycle(viewModel.follow.current)
    val followFailure by viewModel.follow.failure.collectAsStateWithLifecycle()
    val closeKeyboard = rememberKeyboardDismisser()
    val row: @Composable (PublicProfile) -> Unit = { p ->
        PersonRow(p, { closeKeyboard(); viewModel.remember(p); onUserClick(p.uid) }, trailing = {
            GradePill(p.topGrade?.takeIf { it.isNotBlank() })
            FollowButton(p, marks, viewModel.follow.me, { viewModel.follow.store.check(p.uid) }) { viewModel.toggle(p.uid) }
        })
    }
    FloatingListPage(stringResource(R.string.ac_search_people), onBack) {
        item(key = "search") {
            SheetField(state.query, viewModel::setQuery, stringResource(R.string.search_users_hint), Modifier.fillMaxWidth().padding(bottom = 10.dp).testTag("people_search"), leading = { SearchIcon() })
        }
        if (state.searching) {
            val found = state.results
            when {
                found == null -> item(key = "wait") { DiaryNotice(state.error == null, state.error, viewModel::retry) }
                found.isEmpty() -> item(key = "none") { EmptyNotice(stringResource(R.string.follow_search_empty)) }
                else -> cardOf("found", found, { it.uid }, row = row)
            }
            return@FloatingListPage
        }
        if (state.suggested.isEmpty() && state.recents.isEmpty()) item(key = "hint") { EmptyNotice(stringResource(R.string.search_users_screen_v3_escribe_al_menos_2_letras)) }
        cardOf("suggested", state.suggested, { it.uid }, { GroupTitle(stringResource(R.string.search_users_suggested), state.suggested.size) }, row)
        cardOf("recent", state.recents, { it.uid }, { GroupTitle(stringResource(R.string.search_users_recent), state.recents.size) }) { r ->
            PersonRow(r.uid, r.name.ifBlank { stringResource(com.meteomontana.android.feature.chat.R.string.w_user) }, r.username, r.photoUrl, { closeKeyboard(); onUserClick(r.uid) })
        }
    }
    FailureSheet(followFailure, viewModel.follow::dismissFailure)
}
