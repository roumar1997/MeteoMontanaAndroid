package com.meteomontana.android.ui.presence

import android.Manifest
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.core.ui.R
import com.meteomontana.android.domain.model.SchoolPresence
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.terraFillColor

private const val PREFS = "presence"
private const val PRIVACY_SEEN = "privacy_seen"
private val HereGreen = Color(0xFF2E8B4A)

/**
 * Lo que pasa al pulsar «Aquí»: la primera vez se cuenta quién lo ve, se pide la ubicación si falta y se marca o se quita.
 * También enseña los avisos. Devuelve la acción para ponerla en el botón o en la fila de un menú.
 */
@Composable
fun rememberPresenceToggle(state: PresenceUiState, viewModel: PlacePresenceViewModel): () -> Unit {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var explaining by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted ->
        if (granted.values.any { it }) viewModel.toggle() else viewModel.locationDenied()
    }
    val mark = {
        if (viewModel.hasLocationPermission()) viewModel.toggle()
        else permission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }
    if (explaining) PresencePrivacySheet(onDismiss = { explaining = false }) {
        explaining = false
        prefs.edit().putBoolean(PRIVACY_SEEN, true).apply()
        mark()
    }
    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        val text = if (notice.arg != null) context.getString(notice.text, notice.arg) else context.getString(notice.text)
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        viewModel.noticeShown()
    }
    return {
        when {
            state.here -> viewModel.toggle()
            prefs.getBoolean(PRIVACY_SEEN, false) -> mark()
            else -> explaining = true
        }
    }
}

/** «Aquí»: terracota para marcarlo y verde con su marca cuando ya lo estás. */
@Composable
fun HereButton(here: Boolean, busy: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.clip(CircleShape).background(if (here) HereGreen else terraFillColor())
            .semantics { toggleableState = if (here) ToggleableState.On else ToggleableState.Off }
            .clickable(enabled = !busy, role = Role.Switch, onClick = onClick).alpha(if (busy) 0.6f else 1f)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(if (here) CumbreIcons.Check else CumbreIcons.Pin, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.here_button), color = Color.White, fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1)
    }
}

@Composable
private fun PresencePrivacySheet(onDismiss: () -> Unit, onConfirm: () -> Unit) = FloatingSheet(
    stringResource(R.string.here_privacy_title), onDismiss,
    footer = { FloatingTextButton(stringResource(R.string.here_privacy_ok), Modifier.fillMaxWidth(), onClick = onConfirm) }
) { SheetNote(stringResource(R.string.here_privacy_body)) }

/** Quién está aquí ahora; al tocar a alguien se abre su chat. */
@Composable
fun PresencePeopleSheet(people: List<SchoolPresence>, myUid: String?, onDismiss: () -> Unit, onOpenChat: (uid: String) -> Unit) {
    FloatingSheet(stringResource(R.string.here_sheet_title), onDismiss) {
        if (people.isEmpty()) SheetNote(stringResource(R.string.here_sheet_empty))
        people.forEach { person ->
            val mine = person.uid == myUid
            val name = if (mine) stringResource(R.string.here_me) else presenceName(person)
            Row(
                Modifier.fillMaxWidth().clickable(enabled = !mine) { onOpenChat(person.uid) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PersonAvatar(person.photoUrl, presenceName(person), person.uid, 40.dp)
                Text(
                    name, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontWeight = FontWeight.SemiBold,
                    fontSize = 14.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                if (!mine) Icon(CumbreIcons.Bubble, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
            }
        }
    }
}

private fun presenceName(person: SchoolPresence): String = person.username?.let { "@$it" } ?: person.displayName.orEmpty()
