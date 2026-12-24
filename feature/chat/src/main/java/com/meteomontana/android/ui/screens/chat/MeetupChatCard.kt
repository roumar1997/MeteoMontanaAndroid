package com.meteomontana.android.ui.screens.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.ui.components.ScoreRing
import com.meteomontana.android.ui.components.okColor
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.meetups.formatWeekday
import com.meteomontana.android.ui.meetups.gearKeysForPlace
import com.meteomontana.android.ui.meetups.gearLabelRes
import com.meteomontana.android.ui.theme.Sans

/** Arriba del chat de una quedada: dónde y cuándo, el material que hay o falta, y lo que más se usa. */
@Composable
fun MeetupChatCard(
    state: GroupChatUiState, onOpen: () -> Unit, onInvite: () -> Unit, onGear: () -> Unit, onDirections: (Double, Double) -> Unit
) = Column(Modifier.fillMaxWidth().floatingCard().padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (state.isGym) Box(Modifier.size(46.dp).clip(CircleShape).background(GymTerra), contentAlignment = Alignment.Center) {
            Icon(CumbreIcons.Groups, contentDescription = null, tint = Color.White, modifier = Modifier.size(24.dp))
        } else ScoreRing(state.dayScore, diameter = 46.dp)
        Column(Modifier.weight(1f)) {
            Text(
                state.placeName ?: state.name, color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            val people = pluralStringResource(R.plurals.chat_header_people, state.members.size, state.members.size)
            Text(
                listOfNotNull(state.firstDay?.let(::formatWeekday), people).joinToString(" · "), color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontFamily = Sans, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
            )
        }
        Icon(CumbreIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
    GearTags(state)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        val lat = state.schoolLat
        val lon = state.schoolLon
        if (lat != null && lon != null) CardPill(CumbreIcons.Directions, stringResource(R.string.group_chat_screen_v3_como_llegar)) { onDirections(lat, lon) }
        CardPill(CumbreIcons.PersonAdd, stringResource(R.string.chat_invite), onInvite)
        if (gearKeysForPlace(state.discipline, state.isGym).isNotEmpty()) {
            CardPill(CumbreIcons.Backpack, stringResource(R.string.meetup_detail_my_gear), onGear)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GearTags(state: GroupChatUiState) {
    val summary = state.gearSummary
    if (state.gearLines.isEmpty() && summary == null) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        state.gearLines.forEach { l ->
            val label = stringResource(gearLabelRes(l.item))
            Tag(if (l.ok) "✓ $label" else stringResource(R.string.meetup_list_gear_missing, label.lowercase()), if (l.ok) okColor() else MaterialTheme.colorScheme.error)
        }
        if (state.gearLines.isEmpty() && summary != null) Tag(summary, okColor())
    }
}

@Composable
private fun Tag(text: String, color: Color) = Text(
    text, Modifier.clip(CircleShape).background(color.copy(alpha = 0.15f)).padding(horizontal = 9.dp, vertical = 3.dp),
    color = color, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp
)

@Composable
private fun CardPill(icon: ImageVector, label: String, onClick: () -> Unit) = Row(
    Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface).clickable(role = Role.Button, onClick = onClick).padding(start = 10.dp, end = 13.dp, top = 9.dp, bottom = 9.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
) {
    Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, maxLines = 1)
}
