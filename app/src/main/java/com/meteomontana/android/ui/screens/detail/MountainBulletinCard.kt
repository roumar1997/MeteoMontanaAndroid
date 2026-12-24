package com.meteomontana.android.ui.screens.detail

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.MountainBulletin
import com.meteomontana.android.domain.model.MountainSpot
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif

/** Boletín de montaña de AEMET, solo en los macizos que lo tienen. Si se esperan tormentas se ve sin abrirlo. */
@Composable
internal fun MountainBulletinCard(bulletin: MountainBulletin, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val storms = bulletin.stormWarning
    Column(modifier.fillMaxWidth().floatingCard().animateContentSize()) {
        Row(
            Modifier.fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = stringResource(if (open) R.string.mb_close else R.string.mb_open)) { open = !open }
                .heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(CumbreIcons.Mountain, null, Modifier.size(24.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.mb_title), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 18.sp))
                Text(bulletin.areaName, color = MaterialTheme.colorScheme.onSurfaceVariant, style = small)
                if (storms != null) Text(stringResource(R.string.mb_storms_expected, storms), color = MaterialTheme.colorScheme.error, style = small.copy(fontWeight = FontWeight.SemiBold))
            }
            Icon(if (open) CumbreIcons.ChevronUp else CumbreIcons.ChevronDown, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (open) BulletinBody(bulletin)
    }
}

private val small = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 18.sp)

@Composable
private fun BulletinBody(b: MountainBulletin) = Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
    Part(R.string.mb_sky, b.texts["nubosidad"])
    Part(R.string.mb_rain, b.texts["pcp"])
    Part(R.string.mb_storms, b.texts["tormentas"])
    Part(R.string.mb_temps, b.texts["temperatura"])
    Part(R.string.mb_wind, b.texts["viento"])
    val heights = listOfNotNull(
        b.texts["isocero"]?.let { stringResource(R.string.mb_iso, it) },
        b.texts["v1500"]?.let { stringResource(R.string.mb_height, "1500", it) },
        b.texts["v3000"]?.let { stringResource(R.string.mb_height, "3000", it) }
    )
    if (heights.isNotEmpty()) Column { heights.forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = small) } }
    if (b.spots.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.mb_spots), color = MaterialTheme.colorScheme.onBackground, style = small.copy(fontWeight = FontWeight.SemiBold))
        b.spots.forEach { SpotRow(it) }
    }
    SheetNote(stringResource(R.string.mb_source))
}

@Composable
private fun Part(label: Int, text: String?) {
    if (text.isNullOrBlank()) return
    Column {
        Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = small.copy(fontWeight = FontWeight.SemiBold))
        Text(text, color = MaterialTheme.colorScheme.onBackground, style = small.copy(fontSize = 14.5.sp, lineHeight = 20.sp))
    }
}

@Composable
private fun SpotRow(spot: MountainSpot) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    Text("${spot.nombre} · ${spot.altitud}", Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, style = small)
    Text("${spot.minima}° / ${spot.maxima}°", color = MaterialTheme.colorScheme.onBackground, style = small.copy(fontWeight = FontWeight.SemiBold))
}
