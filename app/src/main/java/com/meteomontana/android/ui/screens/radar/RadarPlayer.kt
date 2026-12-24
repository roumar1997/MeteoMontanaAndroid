package com.meteomontana.android.ui.screens.radar

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.SlimSlider
import com.meteomontana.android.ui.components.StageArrow
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.terraFillColor
import kotlin.math.roundToInt

private val WEAK = Color(0xFF5C8FD6)
private val MEDIUM = Color(0xFF3D6FBF)
private val STRONG = Color(0xFF274F98)

/** El mando del radar: entero (día, hora, barra y leyenda) o solo la barra con la hora. */
@Composable
internal fun RadarPlayer(
    state: RadarUiState, playback: RadarPlayback, expanded: Boolean, onExpand: (Boolean) -> Unit, onDay: (RadarDay) -> Unit, onRetry: () -> Unit
) = Column(Modifier.fillMaxWidth().floatingCard().padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    if (expanded) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ChoicePill(stringResource(R.string.fl_today), state.day == RadarDay.HOY, { onDay(RadarDay.HOY) })
            ChoicePill(stringResource(R.string.rt_yesterday), state.day == RadarDay.AYER, { onDay(RadarDay.AYER) })
            Spacer(Modifier.weight(1f))
            Moment(state, playback)
            StageArrow(CumbreIcons.ChevronDown, stringResource(R.string.rt_player_less)) { onExpand(false) }
        }
    }
    if (state.frames.isEmpty()) NothingToPlay(state, onRetry) else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PlayButton(state, playback)
        val moment = state.frames.getOrNull(playback.position)?.timeLabel.orEmpty()
        val name = stringResource(R.string.rt_moment)
        SlimSlider(
            playback.position.toFloat(), { playback.seek(it.roundToInt()) }, 0f..playback.last.coerceAtLeast(1).toFloat(),
            Modifier.weight(1f).semantics { contentDescription = name; stateDescription = moment }, enabled = state.ready
        )
        if (!expanded) Moment(state, playback)
        if (!expanded) StageArrow(CumbreIcons.ChevronUp, stringResource(R.string.rt_player_more)) { onExpand(true) }
    }
    if (!expanded && state.frames.isEmpty()) StageArrow(CumbreIcons.ChevronUp, stringResource(R.string.rt_player_more)) { onExpand(true) }
    if (expanded) Legend()
}

/** «14:00 Ahora». */
@Composable
private fun Moment(state: RadarUiState, playback: RadarPlayback) {
    val frame = state.frames.getOrNull(playback.position) ?: return
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(frame.timeLabel, color = MaterialTheme.colorScheme.onBackground,
            style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 21.sp, platformStyle = NoFontPadding), maxLines = 1)
        if (state.upToDate && playback.position == playback.last) Text(
            stringResource(R.string.rt_now), color = MaterialTheme.colorScheme.primary, maxLines = 1,
            style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 12.sp, platformStyle = NoFontPadding)
        )
    }
}

@Composable
private fun PlayButton(state: RadarUiState, playback: RadarPlayback) = Box(
    Modifier.size(42.dp).clip(CircleShape).background(terraFillColor()).clickable(enabled = state.ready && state.frames.size > 1, role = Role.Button, onClick = playback::toggle),
    contentAlignment = Alignment.Center
) {
    // Mientras bajan las imágenes no se puede reproducir: se ve que está en ello.
    if (state.framesLoading) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
    else Icon(
        if (playback.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
        stringResource(if (playback.playing) R.string.w_pause else R.string.w_play), tint = Color.White
    )
}

@Composable
private fun NothingToPlay(state: RadarUiState, onRetry: () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
) {
    if (state.loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    val text = when {
        state.loading -> stringResource(R.string.rt_loading_radar)
        state.error != null -> state.error
        else -> stringResource(if (state.day == RadarDay.HOY) R.string.rt_no_images_today else R.string.rt_no_images_yesterday)
    }
    Text(text, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.5.sp))
    if (state.error != null) FloatingPill(stringResource(R.string.common_retry), onRetry, active = true)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Legend() = FlowRow(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    listOf(WEAK to R.string.radar_screen_debil, MEDIUM to R.string.radar_screen_v2_media, STRONG to R.string.radar_screen_v2_fuerte).forEach { (color, label) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(color))
            Text(stringResource(label), color = MaterialTheme.colorScheme.onSurfaceVariant, style = legendStyle)
        }
    }
    Spacer(Modifier.weight(1f))
    Text(stringResource(R.string.radar_screen_v2_aemet), color = MaterialTheme.colorScheme.onSurfaceVariant, style = legendStyle)
}

private val legendStyle = TextStyle(fontFamily = Sans, fontSize = 12.sp, platformStyle = NoFontPadding)
