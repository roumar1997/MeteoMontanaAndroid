package com.meteomontana.android.ui.screens.schools.explore

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.domain.model.gym.GymListItem
import com.meteomontana.android.domain.model.gym.GymOpenStatus
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.screens.gyms.GymFavoriteStar
import com.meteomontana.android.ui.screens.gyms.GymMarkerIcons
import com.meteomontana.android.ui.screens.gyms.GymPresentation
import com.meteomontana.android.ui.screens.gyms.GymTags
import com.meteomontana.android.ui.theme.gymTone
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif

/** Tarjeta de un rocódromo: icono del tipo, nombre, ciudad y distancia, etiquetas y estrella. */
@Composable
internal fun GymCard(item: GymListItem, status: GymOpenStatus, isFavorite: Boolean, onClick: () -> Unit, onToggleFavorite: () -> Unit) {
    val gym = item.gym
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).floatingCard().clickable(onClick = onClick).padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 12.dp),
        verticalAlignment = Alignment.Top
    ) {
        Column(Modifier.weight(1f).padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(painterResource(GymMarkerIcons.glyph(gym.kind)), contentDescription = null, tint = gymTone(gym.kind).text, modifier = Modifier.size(22.dp))
                Text(
                    gym.name, color = MaterialTheme.colorScheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 17.sp, platformStyle = NoFontPadding)
                )
            }
            val place = listOfNotNull(gym.city.takeIf { it.isNotBlank() }, GymPresentation.distanceText(item.distanceKm)).joinToString(" · ")
            if (place.isNotEmpty()) Text(place, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 13.sp)
            GymTags(gym, status, showKind = false)
        }
        GymFavoriteStar(isFavorite, onToggleFavorite)
    }
}
