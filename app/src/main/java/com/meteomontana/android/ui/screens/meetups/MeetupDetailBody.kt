package com.meteomontana.android.ui.screens.meetups

import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.meetups.MeetupDay
import com.meteomontana.android.ui.meetups.meetupDay
import com.meteomontana.android.domain.model.MeetupGearItem
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.MeetupMember
import com.meteomontana.android.domain.usecase.meetups.MeetupSpot
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.meetups.gearSummaryText
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.onSoftTerraColor
import com.meteomontana.android.ui.theme.scoreColor
import com.meteomontana.android.ui.theme.softTerraColor

// Las tarjetas de una quedada por dentro.

@Composable
internal fun MeetupPhoto(meetup: Meetup) {
    val photo = meetup.photoUrl ?: return
    AsyncImage(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(Floating.CardShape))
}

/** Dónde es: tocarlo abre la escuela o el rocódromo. Debajo, de qué va la quedada. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MeetupPlaceCard(meetup: Meetup, distanceKm: Double?, score: Int?, onOpen: () -> Unit, onDirections: (Double, Double) -> Unit, spot: MeetupSpot?) = PageCard {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MeetupPlaceIcon(meetup.isGymMeetup, score, 46.dp)
        Column(Modifier.weight(1f)) {
            Strong(meetup.placeName ?: meetup.schoolName ?: "", 16)
            if (distanceKm != null) Soft("${distanceKm.toInt()} km")
        }
        Icon(CumbreIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        meetup.discipline?.let { MeetupTag(disciplineLabel(it)) }
        MeetupTag(privacyLabel(meetup.privacy))
        gradeRange(meetup.gradeMin, meetup.gradeMax)?.let { MeetupTag(stringResource(R.string.meetup_facts_level, it)) }
        if (meetup.isRopeTeam) MeetupTag(stringResource(R.string.fl_meetups_rope), onSoftTerraColor(), softTerraColor())
        else meetup.partnersWanted?.let { MeetupTag(pluralStringResource(R.plurals.meetup_facts_partners, it, it)) }
    }
    if (spot != null) SmallAction(stringResource(R.string.fl_menu_directions), CumbreIcons.Directions) { onDirections(spot.lat, spot.lon) }
}

/** El recuadro de calendario: el número grande y su mes. */
@Composable
private fun DayTile(day: MeetupDay) = Column(
    Modifier.clip(RoundedCornerShape(14.dp)).background(softTerraColor()).widthIn(min = 52.dp).padding(horizontal = 10.dp, vertical = 7.dp),
    horizontalAlignment = Alignment.CenterHorizontally
) {
    Text(day.number, color = MaterialTheme.colorScheme.onBackground, fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 24.sp)
    Text(day.month, color = onSoftTerraColor(), fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 10.5.sp, lineHeight = 12.sp)
}

/** «Hoy», «Mañana» o «Dentro de 9 días»; de un día pasado no se dice nada. */
@Composable
private fun daysLeft(days: Int): String? = when {
    days < 0 -> null
    days == 0 -> stringResource(R.string.fl_today)
    days == 1 -> stringResource(R.string.fl_meetup_tomorrow)
    else -> stringResource(R.string.fl_meetup_in_days, days)
}

@Composable
internal fun MeetupWhenCard(meetup: Meetup, scores: Map<String, Int>) = PageCard(stringResource(R.string.fl_meetup_when)) {
    meetup.days.sorted().forEach { day ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            val date = remember(day) { meetupDay(day) }
            if (date == null) Strong(day, 15, Modifier.weight(1f)) else {
                DayTile(date)
                Column(Modifier.weight(1f)) {
                    Strong(date.full, 16)
                    daysLeft(date.daysLeft)?.let { Soft(it) }
                }
            }
            scores[day]?.let {
                Text(
                    stringResource(R.string.fl_meetup_day_score, it), Modifier.clip(CircleShape).background(scoreColor(it)).padding(horizontal = 10.dp, vertical = 3.dp),
                    color = Color.White, fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 12.sp
                )
            }
        }
    }
}

/** Lo que escribió quien organiza; vacío solo lo ve quien puede rellenarlo. */
@Composable
internal fun MeetupDescriptionCard(text: String?, editable: Boolean, onEdit: () -> Unit) {
    if (text.isNullOrBlank() && !editable) return
    PageCard(stringResource(R.string.fl_meetup_details), trailing = {
        if (editable) SmallAction(stringResource(R.string.common_edit), CumbreIcons.Pencil, onEdit)
    }) {
        if (text.isNullOrBlank()) Soft(stringResource(R.string.meetup_detail_description_hint), lines = Int.MAX_VALUE)
        else Text(text, color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontSize = 15.sp, lineHeight = 21.sp)
    }
}

/** Lo que pide la quedada, cuánto hay ya, y lo que lleva uno. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MeetupGearCard(meetup: Meetup, canEdit: Boolean, onEdit: () -> Unit) {
    // En un rocódromo sin vía no hay nada que llevar: la tarjeta solo ofrecía una hoja vacía.
    val nothingToBring = MeetupGearItem.forPlace(meetup.discipline, meetup.gymId != null).isEmpty()
    if (meetup.gearCoverage.isEmpty() && (!canEdit || nothingToBring)) return
    PageCard(stringResource(R.string.fl_meetup_gear), trailing = {
        if (canEdit) SmallAction(stringResource(com.meteomontana.android.feature.chat.R.string.meetup_detail_my_gear), CumbreIcons.Backpack, onEdit)
    }) {
        if (meetup.gearCoverage.isEmpty()) return@PageCard Soft(stringResource(R.string.fl_meetup_gear_none), lines = Int.MAX_VALUE)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            meetup.gearCoverage.forEach { MeetupGearTag(it.item, it.ok, detail = if (it.required > 1) " ${it.provided}/${it.required}" else "") }
        }
        Soft(stringResource(if (meetup.gearMissing) R.string.meetup_gear_missing else R.string.meetup_gear_ok), lines = Int.MAX_VALUE)
    }
}

/** Quién va: tocar abre su perfil; quien organiza puede quitar a alguien. */
@Composable
internal fun MeetupPeopleCard(meetup: Meetup, myUid: String, onProfile: (String) -> Unit, onKick: ((MeetupMember) -> Unit)?) {
    val people = meetup.memberLimit?.let { stringResource(R.string.fl_meetup_people_of, meetup.memberCount, it) }
        ?: pluralStringResource(R.plurals.meetup_chip_going, meetup.memberCount, meetup.memberCount)
    val left = meetup.memberLimit?.minus(meetup.memberCount)?.takeIf { it > 0 }
    PageCard(people, trailing = { if (left != null) Soft(pluralStringResource(R.plurals.meetup_spots_left, left, left)) }) {
        // Quien organiza, el primero.
        meetup.members.sortedByDescending { it.uid == meetup.creatorUid }.forEach { m ->
            val name = m.displayName ?: m.username?.let { "@$it" } ?: stringResource(R.string.fl_meetup_someone)
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { onProfile(m.uid) }.defaultMinSize(minHeight = 48.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                PersonAvatar(m.photoUrl, name, m.uid, 42.dp)
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Strong(name, 15, Modifier.weight(1f, fill = false))
                        if (m.uid == meetup.creatorUid) MeetupTag(stringResource(R.string.meetup_detail_organized_by_short), onSoftTerraColor(), softTerraColor())
                    }
                    val gear = gearSummaryText(m.gearJson, meetup.discipline, meetup.gymId != null)
                    val line = listOfNotNull(m.username?.let { "@$it" }.takeIf { m.displayName != null }, gear.takeIf { it.isNotEmpty() }).joinToString(" · ")
                    if (line.isNotEmpty()) Soft(line, lines = 2)
                }
                if (onKick != null && m.uid != myUid) FloatingHeaderIcon(
                    CumbreIcons.PersonRemove, stringResource(R.string.meetup_detail_kick), { onKick(m) }, tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/** Píldora de papel dentro de una tarjeta. */
@Composable
private fun SmallAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) = Box {
    Row(
        Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface).clickable(role = Role.Button, onClick = onClick)
            .padding(start = 10.dp, end = 13.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(17.dp))
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp)
    }
}

@Composable
private fun Strong(text: String, size: Int, modifier: Modifier = Modifier) = Text(
    text, modifier, color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = size.sp, maxLines = 2,
    overflow = TextOverflow.Ellipsis
)

@Composable
private fun Soft(text: String, lines: Int = 1) = Text(
    text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 13.sp, maxLines = lines, overflow = TextOverflow.Ellipsis
)
