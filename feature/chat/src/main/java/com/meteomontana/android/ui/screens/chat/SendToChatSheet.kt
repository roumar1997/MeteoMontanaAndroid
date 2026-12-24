package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.domain.chat.ChatCaptions
import com.meteomontana.android.ui.share.shareBaseUrl
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.domain.chat.MyLine
import com.meteomontana.android.domain.model.Meetup
import com.meteomontana.android.feature.chat.R
import com.meteomontana.android.ui.components.FloatingSearchField
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.LineThumb
import com.meteomontana.android.ui.components.MiniSatellite
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.startTypeLabel
import com.meteomontana.android.ui.components.stoneName
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.meetups.formatDayMonth
import com.meteomontana.android.ui.theme.Sans

/** Las cuatro cosas de la app que se pueden mandar a un chat. */
enum class SendKind(val icon: ImageVector, @StringRes val label: Int, @StringRes val hint: Int, @StringRes val title: Int, @StringRes val search: Int) {
    LINE(CumbreIcons.Mountain, R.string.chat_send_line, R.string.chat_send_line_hint, R.string.chat_send_line_title, R.string.chat_send_line_search),
    SCHOOL(CumbreIcons.Map, R.string.chat_send_school, R.string.chat_send_school_hint, R.string.chat_send_school_title, R.string.chat_send_school_search),
    BOARD(CumbreIcons.Grid, R.string.chat_send_board, R.string.chat_send_board_hint, R.string.chat_send_board_title, R.string.chat_send_board_search),
    MEETUP(CumbreIcons.Groups, R.string.chat_send_meetup, R.string.chat_send_meetup_hint, R.string.chat_send_meetup_title, R.string.chat_send_meetup_search)
}

/** «Mandar al chat»: primero qué y luego cuál. Devuelve el mensaje ya escrito. */
@Composable
internal fun SendToChatSheet(onDismiss: () -> Unit, viewModel: SendToChatViewModel = hiltViewModel(), onSend: (String) -> Unit) {
    var kind by remember { mutableStateOf<SendKind?>(null) }
    when (val k = kind) {
        null -> FloatingSheet(stringResource(R.string.chat_send_title), onDismiss) {
            SendKind.entries.forEach { option ->
                PickRow(
                    { Icon(option.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(23.dp)) },
                    stringResource(option.label), stringResource(option.hint),
                    { Icon(CumbreIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp)) }
                ) { kind = option }
            }
        }
        else -> PickSheet(k, viewModel, onDismiss, onSend)
    }
}

@Composable
private fun PickSheet(kind: SendKind, viewModel: SendToChatViewModel, onDismiss: () -> Unit, onSend: (String) -> Unit) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    LaunchedEffect(kind) { viewModel.find(kind, "", now = true) }
    FloatingSheet(stringResource(kind.title), onDismiss) {
        FloatingSearchField(ui.query, { viewModel.find(kind, it) }, stringResource(kind.search), Modifier.fillMaxWidth().padding(vertical = 6.dp), onPage = true)
        // Alto fijo de salida: la hoja no da saltos cuando llegan los resultados.
        Column(Modifier.fillMaxWidth().heightIn(min = (LocalConfiguration.current.screenHeightDp * RESULTS_HEIGHT).dp)) {
            when (kind) {
                SendKind.LINE -> {
                    if (ui.query.isBlank() && !ui.lines.isNullOrEmpty()) SheetNote(stringResource(R.string.chat_send_line_mine), Modifier.padding(top = 4.dp))
                    Results(ui.lines) { LineChoiceRow(it) { onSend(ChatCaptions.line(it.hit, shareBaseUrl())) } }
                }
                SendKind.SCHOOL -> Results(ui.schools) { c ->
                    PickRow({ MiniSatellite(c.school.lat, c.school.lon, side = 46.dp, zoom = 14) }, c.school.name, listOfNotNull(c.km?.let { "$it km" }, c.school.region).joinToString(" · "),
                        { c.score?.let { ScoreTag(it) } }) { onSend(ChatCaptions.school(c.school, shareBaseUrl())) }
                }
                SendKind.BOARD -> {
                    if (ui.query.isBlank() && ui.boards?.isEmpty() == true) SheetNote(stringResource(R.string.chat_send_board_type), Modifier.padding(vertical = 10.dp))
                    else Results(ui.boards) { b ->
                        PickRow({ PickIcon(CumbreIcons.Grid) }, b.name, listOfNotNull(ChatCaptions.boardName(b.board.wire), b.angle?.let { "$it°" }).joinToString(" · "), { GradePill(b.grade) }) {
                            onSend(ChatCaptions.board(b, shareBaseUrl()))
                        }
                    }
                }
                SendKind.MEETUP -> if (ui.query.isBlank() && ui.meetups?.isEmpty() == true) SheetNote(stringResource(R.string.chat_send_meetup_empty), Modifier.padding(vertical = 10.dp))
                else Results(ui.meetups) { m -> PickRow({ PickIcon(CumbreIcons.Groups) }, m.name, meetupLine(m), { }) { onSend(ChatCaptions.meetup(m, shareBaseUrl())) } }
            }
        }
    }
}

private const val RESULTS_HEIGHT = 0.5f

@Composable
private fun <T> Results(items: List<T>?, row: @Composable (T) -> Unit) = when {
    items == null -> Box(Modifier.fillMaxWidth().padding(28.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(26.dp), strokeWidth = 3.dp) }
    items.isEmpty() -> SheetNote(stringResource(R.string.chat_send_none), Modifier.padding(vertical = 12.dp))
    else -> items.forEach { row(it) }
}

@Composable
private fun LineChoiceRow(line: MyLine, onClick: () -> Unit) {
    val hit = line.hit
    val done = if (line.done) stringResource(R.string.chat_send_done) else null
    PickRow(
        { LineThumb(hit.photoPath, hit.linePath, hit.grade, side = 50.dp) }, hit.lineName ?: hit.blockName,
        listOfNotNull(hit.schoolName.ifBlank { null }, stoneName(hit.blockName), startTypeLabel(hit.startType)?.lowercase(), done).joinToString(" · "),
        { GradePill(hit.grade, lineId = hit.lineId) }, onClick
    )
}

private fun meetupLine(m: Meetup) = (listOfNotNull(m.placeName ?: m.schoolName) + m.days.take(3).map(::formatDayMonth)).joinToString(" · ")

@Composable
private fun PickIcon(icon: ImageVector) = Box(
    Modifier.size(46.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surface), contentAlignment = Alignment.Center
) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(23.dp)) }

@Composable
private fun PickRow(leading: @Composable () -> Unit, title: String, detail: String, trailing: @Composable () -> Unit, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 58.dp).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        leading()
        Column(Modifier.weight(1f)) {
            Text(
                title, color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 15.5.sp, lineHeight = 19.sp,
                maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (detail.isNotEmpty()) Text(
                detail, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 12.5.sp, lineHeight = 16.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
        }
        trailing()
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
}
