package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.ui.components.hidesBubble
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.SheetField
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Icon
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.ui.components.FloatingSearchField
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif

/** Un grupo nuevo: cómo se llama y quién entra. */
@Composable
fun NewGroupScreen(onBack: () -> Unit, onCreated: (convId: String) -> Unit, viewModel: NewGroupViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var chosen by remember { mutableStateOf(setOf<String>()) }
    val shown = remember(state.contacts, query) {
        state.contacts.filter { p -> query.isBlank() || listOfNotNull(p.username, p.displayName).any { it.contains(query.trim(), ignoreCase = true) } }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).imePadding()) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            FloatingHeaderIcon(CumbreIcons.ChevronLeft, stringResource(R.string.common_back), onBack)
            Box(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                FitText(
                    stringResource(R.string.new_group_screen_v2_nuevo_grupo), MaterialTheme.colorScheme.onBackground,
                    TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp, platformStyle = NoFontPadding)
                )
            }
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
            item(key = "name") {
                SheetField(name, { name = it }, stringResource(R.string.new_group_screen_v2_nombre_del_grupo), Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 10.dp), onCard = false)
            }
            if (state.contacts.isEmpty()) item(key = "none") { NoPeople(state, viewModel::load) }
            else {
                item(key = "search") {
                    FloatingSearchField(query, { query = it }, stringResource(R.string.new_group_screen_v2_buscar_contacto), Modifier.fillMaxWidth(), onPage = true)
                    SheetNote(
                        if (shown.isEmpty()) stringResource(R.string.new_group_screen_v2_ningun_contacto_coincide_con_1, query.trim())
                        else stringResource(R.string.new_group_screen_v2_elige_miembros_1_s, chosen.size),
                        Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp)
                    )
                }
                items(shown, key = { it.uid }) { p -> MemberRow(p, p.uid in chosen) { chosen = if (p.uid in chosen) chosen - p.uid else chosen + p.uid } }
            }
        }
        Column(Modifier.fillMaxWidth().hidesBubble().padding(horizontal = 12.dp, vertical = 10.dp)) {
            state.failure?.let { Text(it, Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.error, fontFamily = Sans, fontSize = 14.sp) }
            WideButton(
                stringResource(R.string.new_group_screen_v2_crear_grupo), { viewModel.create(name, chosen, onCreated) }, Modifier.fillMaxWidth(),
                enabled = name.isNotBlank() && chosen.isNotEmpty() && !state.creating
            )
        }
    }
}

@Composable
private fun NoPeople(state: NewGroupState, onRetry: () -> Unit) = Column(
    Modifier.fillMaxWidth().padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
) {
    if (state.loading) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp); return@Column }
    Text(
        state.error ?: stringResource(R.string.new_group_screen_sigue_a_alguien_o), color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center, fontFamily = Sans, fontSize = 14.5.sp
    )
    if (state.error != null) FloatingTextButton(stringResource(R.string.common_retry), onClick = onRetry)
}

@Composable
private fun MemberRow(p: PublicProfile, on: Boolean, onToggle: () -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox) { onToggle() }.padding(horizontal = 4.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
) {
    PersonAvatar(p.photoUrl, p.username ?: p.displayName, p.uid, 40.dp)
    Text(
        p.username?.let { "@$it" } ?: p.displayName ?: p.uid.take(6), Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground,
        fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp
    )
    Icon(
        if (on) CumbreIcons.CheckCircle else CumbreIcons.Circle, null, Modifier.size(24.dp),
        tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    )
}
