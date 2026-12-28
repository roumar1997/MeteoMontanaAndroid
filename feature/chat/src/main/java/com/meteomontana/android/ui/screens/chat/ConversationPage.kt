package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.domain.chat.ChatPerson
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.domain.chat.ChatLink
import com.meteomontana.android.domain.chat.ChatLinks
import com.meteomontana.android.domain.chat.ChatMessages
import com.meteomontana.android.domain.port.ChatService
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.ui.components.SkeletonChat
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Serif

/** Lo que se ve en una conversación, sea entre dos, de un grupo o de un sitio. */
data class ConversationUi(
    val myUid: String,
    val messages: List<ChatService.ChatMessage> = emptyList(),
    /** Quién es cada uid. */
    val people: Map<String, ChatPerson> = emptyMap(),
    /** Con más de dos personas: cada mensaje lleva nombre y foto. */
    val group: Boolean = true,
    val loading: Boolean = true,
    val canLoadMore: Boolean = false,
    val canWrite: Boolean = true,
    /** Por qué no se puede escribir. */
    val closedReason: String = "",
    val replyingTo: ChatService.ChatMessage? = null,
    /** Lo último que no ha salido: se avisa una vez y vuelve a la caja. Vacío: ha fallado algo que no se había escrito. */
    val failedText: String? = null,
    val maxLength: Int = 1000
)

/** Lo que se puede hacer en una conversación. */
class ConversationActions(
    val onBack: () -> Unit,
    val onSend: (String) -> Unit,
    val onReply: (ChatService.ChatMessage) -> Unit,
    val onCancelReply: () -> Unit,
    val onLoadOlder: () -> Unit,
    val onOpenProfile: (String) -> Unit,
    val onOpenLink: (ChatLink) -> Unit,
    val onSendFailedShown: () -> Unit
)

/**
 * La única pantalla de conversación de Cumbre. Cada chat pone su título, los iconos de su cabecera y, si la tiene, su tarjeta
 * de arriba ([banner]). [bottomInset] es lo que ya reserva abajo quien la aloja: se descuenta para pegar la caja al teclado.
 */
@Composable
internal fun ConversationPage(
    title: String,
    ui: ConversationUi,
    actions: ConversationActions,
    cards: ChatCardsViewModel,
    bottomInset: Dp,
    onTitleClick: (() -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    headerActions: @Composable RowScope.() -> Unit = {},
    banner: (@Composable () -> Unit)? = null
) {
    var text by rememberSaveable { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf<ChatService.ChatMessage?>(null) }
    val context = LocalContext.current
    val failed = stringResource(R.string.chat_send_failed)
    LaunchedEffect(ui.failedText) {
        val unsent = ui.failedText ?: return@LaunchedEffect
        text = ChatMessages.draftAfterFailure(text, unsent)
        Toast.makeText(context, failed, Toast.LENGTH_LONG).show()
        actions.onSendFailedShown()
    }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).consumeWindowInsets(PaddingValues(bottom = bottomInset)).imePadding()
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            FloatingHeaderIcon(CumbreIcons.ChevronLeft, stringResource(R.string.common_back), actions.onBack)
            leading?.invoke()
            Box(Modifier.weight(1f).let { if (onTitleClick != null) it.clickable(onClick = onTitleClick) else it }.padding(horizontal = 6.dp, vertical = 8.dp)) {
                FitText(title, MaterialTheme.colorScheme.onBackground, TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp, platformStyle = NoFontPadding))
            }
            headerActions()
        }
        if (banner != null) Box(Modifier.padding(horizontal = 12.dp).padding(bottom = 6.dp)) { banner() }
        Box(Modifier.weight(1f)) {
            if (ui.messages.isEmpty() && ui.loading) SkeletonChat()
            else if (ui.messages.isEmpty()) ChatEmptyState()
            else ChatThread(ui, actions, onTap = { picked = it }) { link, caption, mine ->
                ChatCardView(link, caption, cards, if (mine) Color.White else MaterialTheme.colorScheme.onBackground, actions.onOpenLink)
            }
        }
        if (ui.canWrite) ChatComposer(
            text, { text = it.take(ui.maxLength) },
            onSend = { actions.onSend(text.trim()); text = "" },
            onAdd = { adding = true },
            reply = ui.replyingTo?.let { ReplyDraft(nameOf(it.fromUid, ui), ChatLinks.preview(it.text)) }, onCancelReply = actions.onCancelReply
        ) else if (!ui.loading) ChatClosedBar(ui.closedReason)
    }
    if (adding) SendToChatSheet(onDismiss = { adding = false }) { message -> adding = false; actions.onSend(message) }
    picked?.let { msg -> MessageMenu(msg, ui.canWrite, onReply = { actions.onReply(msg) }, onDismiss = { picked = null }) }
}

@Composable
internal fun nameOf(uid: String?, ui: ConversationUi): String =
    if (uid == ui.myUid) stringResource(R.string.school_presence_row_v3_tu) else ui.people[uid]?.name.orEmpty()

@Composable
private fun MessageMenu(msg: ChatService.ChatMessage, canReply: Boolean, onReply: () -> Unit, onDismiss: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    FloatingSheet(stringResource(R.string.chat_message), onDismiss) {
        if (canReply) SheetAction(CumbreIcons.Reply, stringResource(R.string.chat_reply), { onDismiss(); onReply() })
        SheetAction(CumbreIcons.Copy, stringResource(R.string.chat_copy), {
            clipboard.setText(AnnotatedString(ChatLinks.copyable(msg.text)))
            onDismiss()
        })
    }
}
