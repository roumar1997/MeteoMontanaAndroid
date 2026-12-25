package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.domain.chat.ChatFilter
import com.meteomontana.android.domain.chat.ChatRow
import com.meteomontana.android.domain.chat.ChatRows
import com.meteomontana.android.domain.chat.ChatTarget
import com.meteomontana.android.domain.util.SearchText
import com.meteomontana.android.ui.components.BubbleRoom
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.ui.components.EmptyState
import com.meteomontana.android.ui.components.FloatingSearchField
import com.meteomontana.android.ui.components.HelpIcon
import com.meteomontana.android.ui.components.LocalSheetInsets
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.SheetInsets
import com.meteomontana.android.ui.components.bleedInto
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif

/** Todos tus chats. Arriba, los sitios donde hay gente ahora mismo. */
@Composable
fun ChatListScreen(
    onBack: () -> Unit, onOpen: (ChatTarget) -> Unit, onNewGroup: () -> Unit, viewModel: ChatListViewModel = hiltViewModel()
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()
    var writing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<ChatRow?>(null) }
    var filter by rememberSaveable { mutableStateOf(ChatFilter.ALL) }
    var query by rememberSaveable { mutableStateOf("") }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    val shown = remember(ui.rows, filter, query) { ChatRows.visible(ui.rows, filter, query) }
    // La lista pasa por detrás de las pestañas, como en el resto de la app.
    val below = LocalSheetInsets.current.bottom
    Column(Modifier.bleedInto(SheetInsets(bottom = below)).fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        ListHeader(onBack, onNewGroup) { viewModel.loadContacts(); writing = true }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = below + BubbleRoom)) {
            item(key = "search") {
                FloatingSearchField(query, { query = it }, stringResource(R.string.chat_list_search), Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 9.dp), onPage = true)
                FilterRow(filter, ui.rows.count { it.pending }) { filter = it }
            }
            if (filter == ChatFilter.ALL && query.isBlank() && ui.places.isNotEmpty()) item(key = "now") {
                PeopleNow(ui.places) { onOpen(ChatTarget.Place(it.place, it.name)) }
            }
            if (shown.isEmpty()) item(key = "none") {
                if (ui.rows.isEmpty() && !ui.loading) EmptyState(
                    icon = CumbreIcons.Bubble, title = stringResource(R.string.chat_list_screen_v2_aun_no_tienes_conversaciones),
                    message = stringResource(R.string.chat_list_screen_v3_toca_el_lapiz_para_escribir)
                ) else if (!ui.loading) Text(
                    stringResource(R.string.chat_no_match), Modifier.fillMaxWidth().padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, fontFamily = Sans, fontSize = 14.sp
                )
            }
            chatRows(shown, onOpen, onDelete = { deleting = it }, onMarkUnread = viewModel::markUnread)
        }
    }
    if (writing) NewChatSheet(contacts, { writing = false }) { uid -> writing = false; onOpen(ChatTarget.Person(uid, "")) }
    val context = LocalContext.current
    val failed = stringResource(com.meteomontana.android.core.ui.R.string.error_unknown)
    deleting?.let { row -> DeleteSheet({ deleting = null }) { deleting = null; viewModel.delete(row) { Toast.makeText(context, failed, Toast.LENGTH_LONG).show() } } }
}

@Composable
private fun ListHeader(onBack: () -> Unit, onNewGroup: () -> Unit, onWrite: () -> Unit) =
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        FloatingHeaderIcon(CumbreIcons.ChevronLeft, stringResource(R.string.common_back), onBack)
        Box(Modifier.weight(1f).padding(horizontal = 6.dp)) {
            FitText(
                stringResource(R.string.chat_list_screen_v2_chats), MaterialTheme.colorScheme.onBackground,
                TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp, platformStyle = NoFontPadding)
            )
        }
        HelpIcon("chat")
        FloatingHeaderIcon(CumbreIcons.PersonAdd, stringResource(R.string.chat_list_screen_v2_nuevo_grupo), onNewGroup)
        FloatingHeaderIcon(CumbreIcons.Compose, stringResource(R.string.chat_list_screen_v2_nuevo_mensaje_2), onWrite)
    }

@Composable
private fun FilterRow(filter: ChatFilter, unread: Int, onFilter: (ChatFilter) -> Unit) =
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ChatFilter.entries.forEach { f ->
            val label = when (f) {
                ChatFilter.ALL -> stringResource(R.string.chat_filter_all)
                ChatFilter.UNREAD -> stringResource(R.string.chat_filter_new) + if (unread > 0) " · $unread" else ""
                ChatFilter.GROUPS -> stringResource(R.string.chat_filter_meetups)
                ChatFilter.PLACES -> stringResource(R.string.chat_filter_places)
            }
            ChoicePill(label, f == filter, { onFilter(f) })
        }
    }

/** Empezar un chat con alguien a quien sigues o que te sigue. */
@Composable
private fun NewChatSheet(contacts: List<PublicProfile>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val shown = contacts.filter { p -> SearchText.matches(query, p.username, p.displayName) }
    FloatingSheet(stringResource(R.string.chat_list_screen_v2_nuevo_mensaje), onDismiss) {
        if (contacts.isEmpty()) { SheetNote(stringResource(R.string.chat_list_screen_v2_sigue_a_alguien_o_que)); return@FloatingSheet }
        FloatingSearchField(query, { query = it }, stringResource(R.string.chat_list_screen_v2_buscar_entre_seguidores_seguidos), Modifier.fillMaxWidth().padding(vertical = 6.dp), onPage = true)
        shown.forEach { p ->
            Row(
                Modifier.fillMaxWidth().clickable { onPick(p.uid) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PersonAvatar(p.photoUrl, p.username ?: p.displayName, p.uid, 40.dp)
                Text(
                    p.username?.let { "@$it" } ?: p.displayName ?: p.uid.take(6), color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans,
                    fontWeight = FontWeight.SemiBold, fontSize = 15.sp
                )
            }
        }
    }
}

@Composable
private fun DeleteSheet(onDismiss: () -> Unit, onDelete: () -> Unit) = FloatingSheet(
    stringResource(R.string.chat_delete_title), onDismiss,
    footer = { FloatingTextButton(stringResource(R.string.chat_list_screen_v2_borrar), Modifier.fillMaxWidth(), onClick = onDelete) }
) { SheetNote(stringResource(R.string.chat_delete_note)) }
