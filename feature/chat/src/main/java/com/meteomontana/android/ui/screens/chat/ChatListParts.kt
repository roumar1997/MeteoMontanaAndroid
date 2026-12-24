package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.domain.chat.ChatRow
import com.meteomontana.android.domain.chat.ChatRowKind
import com.meteomontana.android.domain.chat.ChatTarget
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.sp
import com.meteomontana.android.domain.model.presence.PlaceNow
import com.meteomontana.android.domain.model.presence.PresencePlace
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.ui.components.AerialPhoto
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.floating.floatingCardColor
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.terraFillColor
import kotlin.math.roundToInt
import com.meteomontana.android.core.ui.R as UiR

private val AVATAR = 50.dp
private val GroupGreen = Color(0xFF4C6A57)
private val NowGreen = Color(0xFF59D07A)

/** «Con gente ahora»: una tarjeta por sitio, con su foto aérea o el terracota de los rocódromos. */
@Composable
internal fun PeopleNow(places: List<PlaceNow>, onOpen: (PlaceNow) -> Unit) = Column(Modifier.padding(top = 6.dp, bottom = 10.dp)) {
    Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Icon(CumbreIcons.Location, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(15.dp))
        Text(stringResource(R.string.chat_people_now), color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 16.sp)
    }
    BoxWithConstraints(Modifier.padding(top = 8.dp)) {
        // Dos llenan el ancho; con más, se deslizan.
        val width = max(165.dp, (maxWidth - 10.dp) / 2)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            places.forEach { p -> PlaceNowCard(p, Modifier.width(width)) { onOpen(p) } }
        }
    }
}

@Composable
private fun PlaceNowCard(p: PlaceNow, modifier: Modifier, onClick: () -> Unit) = Box(
    modifier.heightIn(min = 92.dp).clip(RoundedCornerShape(18.dp)).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.BottomStart
) {
    if (p.place is PresencePlace.School) {
        AerialPhoto(p.lat, p.lon, Modifier.matchParentSize(), zoom = 15)
        Box(Modifier.matchParentSize().background(Shade))
    } else Box(Modifier.matchParentSize().background(GymTerra)) {
        Icon(CumbreIcons.Mountain, contentDescription = null, tint = Color.White.copy(alpha = 0.35f), modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(52.dp))
    }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
        Text(p.name, color = Color.White, fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            if (p.people > 0) Box(Modifier.size(8.dp).clip(CircleShape).background(NowGreen))
            val count = if (p.people > 0) stringResource(UiR.string.here_count, p.people) else stringResource(UiR.string.here_nobody)
            Text(
                listOfNotNull(count, p.km?.let { "${it.roundToInt()} km" }).joinToString(" · "), color = Color.White, fontFamily = Sans, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Las conversaciones: juntas forman una tarjeta. A la izquierda se borran; a la derecha se marcan sin leer. */
fun LazyListScope.chatRows(rows: List<ChatRow>, onOpen: (ChatTarget) -> Unit, onDelete: (ChatRow) -> Unit, onMarkUnread: (ChatRow) -> Unit) =
    itemsIndexed(rows, key = { _, r -> r.key }) { i, row ->
        val top = if (i == 0) 20.dp else 0.dp
        val bottom = if (i == rows.lastIndex) 20.dp else 0.dp
        Box(Modifier.clip(RoundedCornerShape(top, top, bottom, bottom))) {
            SwipeRow(row, onDelete, onMarkUnread) { ChatRowView(row) { onOpen(row.target) } }
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeRow(row: ChatRow, onDelete: (ChatRow) -> Unit, onMarkUnread: (ChatRow) -> Unit, content: @Composable () -> Unit) {
    val state = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        if (value == SwipeToDismissBoxValue.EndToStart) onDelete(row)
        if (value == SwipeToDismissBoxValue.StartToEnd) onMarkUnread(row)
        false // La fila vuelve a su sitio: borrar se confirma aparte.
    })
    SwipeToDismissBox(
        state, enableDismissFromStartToEnd = row.target !is ChatTarget.Place,
        backgroundContent = {
            when (state.dismissDirection) {
                SwipeToDismissBoxValue.EndToStart -> SwipeLabel(CumbreIcons.Trash, stringResource(R.string.chat_list_screen_v2_borrar), Color(0xFFB3261E), Alignment.CenterEnd)
                SwipeToDismissBoxValue.StartToEnd -> SwipeLabel(CumbreIcons.Bubble, stringResource(R.string.chat_list_screen_no_leido), terraFillColor(), Alignment.CenterStart)
                else -> Unit
            }
        }
    ) { content() }
}

@Composable
private fun SwipeLabel(icon: ImageVector, label: String, color: Color, alignment: Alignment) =
    Box(Modifier.fillMaxSize().background(color).padding(horizontal = 22.dp), contentAlignment = alignment) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            Text(label, color = Color.White, fontFamily = Sans, fontSize = 12.sp)
        }
    }

@Composable
private fun ChatRowView(row: ChatRow, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().background(floatingCardColor()).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
) {
    RowAvatar(row)
    val strong = row.pending
    Column(Modifier.weight(1f)) {
        Text(
            row.title, color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        val last = row.last.ifBlank { stringResource(R.string.chat_no_messages) }
        Text(
            if (row.from.isNotEmpty() && row.last.isNotBlank()) "${row.from}: $last" else last,
            color = if (strong) MaterialTheme.colorScheme.onBackground else MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans,
            fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
        )
    }
    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(chatListDate(row.atMillis, yesterday = stringResource(R.string.chat_day_yesterday).lowercase()), color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 11.5.sp, maxLines = 1)
        if (row.unread > 0) Box(
            Modifier.defaultMinSize(20.dp, 20.dp).clip(CircleShape).background(if (row.muted) MaterialTheme.colorScheme.onSurfaceVariant else terraFillColor()).padding(horizontal = 5.dp),
            contentAlignment = Alignment.Center
        ) { Text(if (row.unread > 9) "9+" else "${row.unread}", color = Color.White, fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 11.5.sp, lineHeight = 14.sp) }
    }
}

@Composable
private fun RowAvatar(row: ChatRow) {
    val lat = row.lat
    val lon = row.lon
    when {
        row.kind == ChatRowKind.PERSON -> PersonAvatar(row.photoUrl, row.title.removePrefix("@"), (row.target as? ChatTarget.Person)?.uid, AVATAR)
        (row.kind == ChatRowKind.SCHOOL || row.kind == ChatRowKind.MEETUP) && lat != null && lon != null -> Box(Modifier.size(AVATAR).clip(RoundedCornerShape(12.dp))) {
            AerialPhoto(lat, lon, Modifier.fillMaxSize(), zoom = 15)
            Box(
                Modifier.align(Alignment.BottomEnd).size(20.dp).clip(RoundedCornerShape(topStart = 8.dp)).background(terraFillColor()), contentAlignment = Alignment.Center
            ) { Icon(kindIcon(row.kind), contentDescription = null, tint = Color.White, modifier = Modifier.size(13.dp)) }
        }
        else -> Box(Modifier.size(AVATAR).clip(CircleShape).background(if (row.kind == ChatRowKind.GROUP) GroupGreen else terraFillColor()), contentAlignment = Alignment.Center) {
            Icon(kindIcon(row.kind), contentDescription = null, tint = Color.White, modifier = Modifier.size(25.dp))
        }
    }
}

private fun kindIcon(kind: ChatRowKind): ImageVector = if (kind == ChatRowKind.SCHOOL || kind == ChatRowKind.GYM) CumbreIcons.Mountain else CumbreIcons.Groups
