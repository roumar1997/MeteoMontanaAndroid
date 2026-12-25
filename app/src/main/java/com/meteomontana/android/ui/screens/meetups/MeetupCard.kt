package com.meteomontana.android.ui.screens.meetups

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.domain.model.MeetupGearStatus
import com.meteomontana.android.ui.components.ScoreRing
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.okColor
import com.meteomontana.android.ui.components.userRing
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.meetups.formatWeekday
import com.meteomontana.android.ui.meetups.gearLabelRes
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.onSoftTerraColor
import com.meteomontana.android.ui.theme.scoreColor
import com.meteomontana.android.ui.theme.softTerraColor
import com.meteomontana.android.ui.theme.terraFillColor

/** Más días que estos en la tarjeta la harían larguísima; el resto se ve dentro. */
private const val DAYS_ON_CARD = 3

/** Una quedada en la lista: quién la hace, dónde y qué días con su nota, y qué material hay o falta. [score]: nota de un día ISO. */
@Composable
internal fun MeetupCard(meetup: Meetup, distanceKm: Double?, highlighted: Boolean, score: (String) -> Int?, onClick: () -> Unit) {
    val mark = if (highlighted) Modifier.border(2.dp, terraFillColor(), Floating.CardShape) else Modifier
    Column(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).floatingCard().then(mark).clickable(onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(11.dp), verticalAlignment = Alignment.CenterVertically) {
            MeetupCover(meetup, 46.dp)
            Column(Modifier.weight(1f)) {
                Text(
                    meetup.name, color = MaterialTheme.colorScheme.onBackground, fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis
                )
                meetup.creatorUsername?.let { Small("@$it") }
            }
            MeetupStatus(meetup)
        }
        MeetupPlaceRow(meetup, distanceKm, score)
        MeetupTags(meetup)
    }
}

/** Foto de la quedada; sin ella, la cara de quien organiza con su aureola; sin nada, el icono. */
@Composable
internal fun MeetupCover(meetup: Meetup, size: Dp) {
    val photo = meetup.photoUrl
    val avatar = meetup.creatorPhotoUrl
    when {
        photo != null -> AsyncImage(photo, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(size).clip(CircleShape))
        avatar != null -> AsyncImage(
            avatar, contentDescription = null, contentScale = ContentScale.Crop,
            modifier = Modifier.userRing(meetup.creatorUid, size).size(size).clip(CircleShape)
        )
        else -> Box(Modifier.size(size).clip(CircleShape).background(softTerraColor()), contentAlignment = Alignment.Center) {
            Icon(CumbreIcons.Groups, contentDescription = null, tint = onSoftTerraColor(), modifier = Modifier.size(size * 0.52f))
        }
    }
}

/** «Apuntado» o «Llena», y cuánta gente va. */
@Composable
private fun MeetupStatus(meetup: Meetup) = Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
    if (meetup.joined) MeetupTag(stringResource(R.string.meetups_joined), Color.White, terraFillColor())
    else if (meetup.isFull) MeetupTag(stringResource(R.string.meetups_full))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        Icon(CumbreIcons.Person, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
        Small(meetup.memberLimit?.let { "${meetup.memberCount}/$it" } ?: "${meetup.memberCount}")
    }
}

/** El sitio, con la nota del primer día que la tenga, y los días a la derecha. */
@Composable
private fun MeetupPlaceRow(meetup: Meetup, distanceKm: Double?, score: (String) -> Int?) {
    val name = (meetup.placeName ?: meetup.schoolName)?.takeIf { it.isNotBlank() }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.background).padding(horizontal = 9.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        MeetupPlaceIcon(meetup.isGymMeetup, meetup.days.firstNotNullOfOrNull(score), 38.dp)
        Column(Modifier.weight(1f)) {
            if (name != null) Text(
                name, color = MaterialTheme.colorScheme.onBackground, fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 15.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (distanceKm != null) Small("${distanceKm.toInt()} km")
        }
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            meetup.days.take(DAYS_ON_CARD).forEach { MeetupDay(it, score(it)) }
            val more = meetup.days.size - DAYS_ON_CARD
            if (more > 0) Small(pluralStringResource(R.plurals.fl_meetups_more_days, more, more))
        }
    }
}

/** Anillo con la nota en roca; en rocódromo, su dibujo en azul, como en el mapa. */
@Composable
internal fun MeetupPlaceIcon(gym: Boolean, score: Int?, size: Dp) {
    if (!gym && score != null) return ScoreRing(score, diameter = size)
    Box(Modifier.size(size).clip(CircleShape).background(if (gym) GymBlue else softTerraColor()), contentAlignment = Alignment.Center) {
        val inner = Modifier.size(size * 0.52f)
        if (gym) Icon(painterResource(R.drawable.ic_gym), contentDescription = null, tint = Color.White, modifier = inner)
        else Icon(CumbreIcons.Mountain, contentDescription = null, tint = onSoftTerraColor(), modifier = inner)
    }
}

private val GymBlue = Color(0xFF2563C7)

/** «Jue 24» con su nota al lado. */
@Composable
internal fun MeetupDay(iso: String, score: Int?) = Row(
    Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surface).padding(start = 8.dp, end = if (score != null) 3.dp else 8.dp, top = 2.dp, bottom = 2.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)
) {
    Text(formatWeekday(iso), color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 11.5.sp, maxLines = 1)
    if (score != null) Text(
        "$score", Modifier.clip(CircleShape).background(scoreColor(score)).padding(horizontal = 6.dp), color = Color.White, fontFamily = Sans,
        fontWeight = FontWeight.Bold, fontSize = 11.5.sp, maxLines = 1
    )
}

/** Modalidad, nivel, cordada, quién puede ir y el material que ya hay o falta, sin tener que abrirla. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MeetupTags(meetup: Meetup) = FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
    meetup.discipline?.let { MeetupTag(disciplineLabel(it)) }
    gradeRange(meetup.gradeMin, meetup.gradeMax)?.let { MeetupTag(it) }
    if (meetup.isRopeTeam) MeetupTag(
        stringResource(R.string.fl_meetups_rope), onSoftTerraColor(), softTerraColor()
    )
    if (meetup.privacy != "OPEN") MeetupTag(privacyLabel(meetup.privacy))
    MeetupGearStatus.lines(meetup).forEach { MeetupGearTag(it.item, it.ok) }
}

/** «✓ Cuerda» en verde o «Falta gri-gri» en rojo. */
@Composable
internal fun MeetupGearTag(item: String, ok: Boolean, detail: String = "") {
    val label = stringResource(gearLabelRes(item))
    val color = if (ok) okColor() else MaterialTheme.colorScheme.error
    val text = if (ok) "✓ $label" else stringResource(com.meteomontana.android.feature.chat.R.string.meetup_list_gear_missing, label.lowercase())
    MeetupTag(text + detail, color, color.copy(alpha = 0.15f))
}

@Composable
internal fun MeetupTag(text: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant, background: Color = MaterialTheme.colorScheme.surface) = Text(
    text, Modifier.clip(CircleShape).background(background).padding(horizontal = 9.dp, vertical = 3.dp), color = color, fontFamily = Sans,
    fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp
)

@Composable
private fun Small(text: String) = Text(
    text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis
)
