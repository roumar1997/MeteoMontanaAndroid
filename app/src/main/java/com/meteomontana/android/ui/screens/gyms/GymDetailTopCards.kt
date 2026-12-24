package com.meteomontana.android.ui.screens.gyms

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.Gym
import com.meteomontana.android.domain.model.gym.GymLinks
import com.meteomontana.android.domain.model.SchoolPresence
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.presence.HereButton
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.screens.profile.MenuCard
import com.meteomontana.android.ui.screens.profile.MenuLine
import com.meteomontana.android.ui.screens.profile.MenuRow
import com.meteomontana.android.ui.screens.profile.TwoLines
import com.meteomontana.android.ui.screens.schools.map.openDirections
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.util.openInApp

/** Qué sitio es, dónde está y cómo llegar o llamar. Solo salen los botones que tienen dato. */
@Composable
internal fun GymPlaceCard(gym: Gym, distanceKm: Double?) = PageCard {
    GymTags(gym, gym.openStatusNow())
    val address = gym.address?.takeIf { it.isNotBlank() } ?: listOf(gym.city, gym.province).filter { it.isNotBlank() }.distinct().joinToString(", ")
    val line = listOfNotNull(address.ifEmpty { null }, GymPresentation.distanceText(distanceKm)).joinToString(" · ")
    if (line.isNotEmpty()) Text(line, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 14.sp, lineHeight = 19.sp)
    if (gym.closed) SheetNote(stringResource(R.string.gp_closed))
    gymPlaceButtons(gym, LocalContext.current).chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pair.forEach { WideButton(stringResource(it.label), it.onClick, Modifier.weight(1f), look = WideButtonLook.Soft, icon = it.icon) }
        }
    }
}

private class PlaceButton(val icon: ImageVector, val label: Int, val onClick: () -> Unit)

private fun gymPlaceButtons(gym: Gym, context: Context): List<PlaceButton> = buildList {
    add(PlaceButton(CumbreIcons.Directions, R.string.gym_directions) { openDirections(context, gym.lat, gym.lon) })
    add(PlaceButton(CumbreIcons.Map, R.string.gym_map_open) { openGymOnMap(context, gym) })
    gym.phone?.takeIf { it.isNotBlank() }?.let { add(PlaceButton(CumbreIcons.Phone, R.string.gym_call) { dial(context, it) }) }
    gym.website?.takeIf { it.isNotBlank() }?.let { add(PlaceButton(CumbreIcons.Globe, R.string.gym_web) { openInApp(context, GymLinks.webUrl(it)) }) }
    gym.instagram?.takeIf { it.isNotBlank() }?.let { add(PlaceButton(CumbreIcons.Camera, R.string.gym_instagram) { openInApp(context, GymLinks.instagramUrl(it)) }) }
}

/** Quién está aquí ahora, el botón «Aquí» (siempre lo pulsa la persona) y el chat, que se abre sin haberlo marcado. */
@Composable
internal fun GymPeopleCard(people: List<SchoolPresence>, here: Boolean, busy: Boolean, onHere: () -> Unit, onPeople: () -> Unit, onChat: () -> Unit) = MenuCard {
    Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clickable(enabled = people.isNotEmpty(), role = Role.Button, onClick = onPeople),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            if (people.isNotEmpty()) Faces(people)
            TwoLines(
                if (people.isEmpty()) stringResource(R.string.gp_people) else stringResource(R.string.gym_here_now, people.size),
                stringResource(if (here) R.string.gym_here_you else if (people.isEmpty()) R.string.gym_here_none else R.string.gym_section_who), Modifier.weight(1f)
            )
        }
        HereButton(here, busy, onHere)
    }
    MenuLine()
    MenuRow(CumbreIcons.Bubbles, stringResource(R.string.gym_chat_open), onChat)
}

@Composable
private fun Faces(people: List<SchoolPresence>) = Box {
    people.take(MAX_FACES).forEachIndexed { i, p -> Box(Modifier.padding(start = (i * 18).dp)) { PersonAvatar(p.photoUrl, p.username ?: p.displayName.orEmpty(), p.uid, 30.dp) } }
}

private const val MAX_FACES = 3

/** Abre el marcador del teléfono con el número puesto: no llama hasta que la persona pulse. */
private fun dial(context: Context, phone: String) {
    val number = phone.filter { it.isDigit() || it == '+' }
    runCatching { context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number"))) }
}

/** Nombre, dirección y enlace al mapa, con la hoja de compartir del móvil. */
internal fun shareGym(context: Context, gym: Gym) {
    val place = listOfNotNull(gym.address?.takeIf { it.isNotBlank() }, gym.city.takeIf { it.isNotBlank() }).joinToString(", ")
    val text = listOfNotNull(gym.name, place.ifEmpty { null }, "https://www.google.com/maps/search/?api=1&query=${gym.lat},${gym.lon}").joinToString("\n")
    val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, text) }
    runCatching { context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** El punto del rocódromo en el mapa del móvil. */
private fun openGymOnMap(context: Context, gym: Gym) {
    val uri = Uri.parse("geo:${gym.lat},${gym.lon}?q=${gym.lat},${gym.lon}(${Uri.encode(gym.name)})")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
