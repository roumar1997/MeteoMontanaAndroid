package com.meteomontana.android.ui.screens.users

import com.meteomontana.android.domain.social.FollowMarks
import com.meteomontana.android.domain.social.FollowMark
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.screens.profile.TwoLines

/** El nombre que se enseña de alguien: el suyo, su usuario o «Alguien». */
@Composable
internal fun PublicProfile.shownName(): String =
    displayName?.takeIf { it.isNotBlank() } ?: username?.takeIf { it.isNotBlank() } ?: stringResource(com.meteomontana.android.feature.chat.R.string.w_user)

/** Una persona en una lista: foto, nombre, usuario y lo que se pueda hacer con ella. */
@Composable
internal fun PersonRow(uid: String, name: String, username: String?, photoUrl: String?, onClick: () -> Unit, detail: String? = null, trailing: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 60.dp).padding(vertical = 8.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
) {
    PersonAvatar(photoUrl, name, uid, 42.dp)
    TwoLines(name, listOfNotNull(username?.takeIf { it.isNotBlank() }?.let { "@$it" }, detail?.takeIf { it.isNotBlank() }).joinToString(" · "), Modifier.weight(1f))
    trailing()
}

@Composable
internal fun PersonRow(p: PublicProfile, onClick: () -> Unit, detail: String? = null, trailing: @Composable () -> Unit = {}) =
    PersonRow(p.uid, p.shownName(), p.username, p.photoUrl, onClick, detail, trailing)

/** Seguir a alguien desde la lista. Dejar de seguir y retirar la solicitud se preguntan antes. */
@Composable
internal fun FollowButton(uid: String, name: String, state: FollowMarks, me: String?, onSeen: suspend () -> Unit, onToggle: () -> Unit) {
    if (uid == me) return
    LaunchedEffect(uid) { onSeen() }
    val mark = state.marks[uid] ?: return
    var asking by remember { mutableStateOf(false) }
    val label = when (mark) {
        FollowMark.NOT_FOLLOWING -> R.string.pf_follow
        FollowMark.FOLLOWING -> R.string.pf_unfollow
        FollowMark.REQUESTED -> R.string.profile_requested
    }
    ChoicePill(stringResource(label), mark == FollowMark.NOT_FOLLOWING, { if (uid !in state.busy) { if (mark == FollowMark.NOT_FOLLOWING) onToggle() else asking = true } })
    if (!asking) return
    val pending = mark == FollowMark.REQUESTED
    ConfirmSheet(
        stringResource(if (pending) R.string.pf_cancel_request_title else R.string.public_profile_unfollow_title, name),
        stringResource(if (pending) R.string.pf_cancel_request_note else R.string.pf_unfollow_note),
        stringResource(if (pending) R.string.pf_cancel_request else R.string.pf_unfollow_confirm), onToggle
    ) { asking = false }
}

@Composable
internal fun FollowButton(p: PublicProfile, state: FollowMarks, me: String?, onSeen: suspend () -> Unit, onToggle: () -> Unit) =
    FollowButton(p.uid, p.shownName(), state, me, onSeen, onToggle)

/** Lo que no se ha podido hacer, con su porqué. */
@Composable
internal fun FailureSheet(message: String?, onDismiss: () -> Unit) {
    if (message != null) FloatingSheet(stringResource(R.string.ac_failed), onDismiss) { SheetNote(message) }
}
