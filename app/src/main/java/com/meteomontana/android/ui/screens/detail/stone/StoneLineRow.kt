package com.meteomontana.android.ui.screens.detail.stone

import com.meteomontana.android.ui.components.ProjectIcons
import com.meteomontana.android.ui.screens.detail.ascent.ascentSummary
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.ui.guide.guideTarget
import androidx.compose.material.icons.outlined.VideoCall
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.IosShare
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.ui.components.GradeBadge
import com.meteomontana.android.ui.components.startTypeLabel
import com.meteomontana.android.ui.screens.detail.GradePill
import com.meteomontana.android.ui.screens.detail.guide.LineNumber
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans

/** Lo que cambia de una línea según quién mira: hecha, proyecto, notas, vídeos y comentarios. */
internal data class LineMarks(
    val done: Boolean, val ascent: JournalSession?, val project: Boolean, val stars: LineStars, val videos: Int, val comments: Int, val badge: GradeBadge?, val voted: Boolean
)

/** Nota media y la mía. */
internal data class LineStars(val average: Float?, val mine: Int)

/** Lo que se puede hacer con una línea. */
internal class LineActions(
    val onSelect: () -> Unit, val onVote: () -> Unit, val onTick: () -> Unit, val onRate: (Int) -> Unit,
    val onVideos: () -> Unit, val onComments: () -> Unit, val onProject: () -> Unit, val onShare: () -> Unit
)

/** Una línea en dos filas: qué es, su grado y el ✓; debajo, estrellas, vídeos, comentarios, proyecto y compartir. Nada se despliega. */
@Composable
internal fun StoneLineRow(item: StoneLine, marks: LineMarks, selected: Boolean, dimmed: Boolean, guided: Boolean, actions: LineActions) {
    val line = item.line
    val bar = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    Column(
        Modifier.fillMaxWidth().alpha(if (dimmed) 0.35f else 1f)
            .drawBehind { drawRoundRect(bar, androidx.compose.ui.geometry.Offset(-4.dp.toPx(), 9.dp.toPx()), androidx.compose.ui.geometry.Size(8.dp.toPx(), size.height - 18.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(4.dp.toPx())) }
            .padding(start = 14.dp, end = 14.dp, top = 9.dp, bottom = 3.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).clickable(onClick = actions.onSelect).padding(vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                LineNumber(item.number, line.grade)
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Text(
                        line.name.ifBlank { stringResource(R.string.fl_unnamed) }, color = MaterialTheme.colorScheme.onBackground,
                        style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 18.sp)
                    )
                    LineFacts(line, marks)
                }
            }
            Row(if (guided) Modifier.guideTarget("detail_stone.done") else Modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                GradeToVote(line.grade, marks, actions.onVote)
                TickCircle(marks.done, actions.onTick)
            }
        }
        line.lineDescription?.takeIf { it.isNotBlank() }?.let {
            Text(it, Modifier.padding(start = 34.dp, top = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 13.sp, lineHeight = 18.sp))
        }
        Box(if (guided) Modifier.guideTarget("detail_stone.tools") else Modifier) { LineTools(marks, actions) }
    }
}

/** Variante y salida; si está hecha, lo dice en verde. */
@Composable
private fun LineFacts(line: BlockLine, marks: LineMarks) {
    val facts = listOfNotNull(line.variant?.takeIf { it.isNotBlank() }, startTypeLabel(line.startType)).joinToString(" · ")
    val style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp)
    if (marks.done) Text(
        listOf(ascentSummary(marks.ascent), facts).filter { it.isNotEmpty() }.joinToString(" · "),
        color = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF8FB47A) else Color(0xFF3F6B4A), style = style.copy(fontWeight = FontWeight.SemiBold)
    ) else if (facts.isNotEmpty()) Text(facts, color = MaterialTheme.colorScheme.onSurfaceVariant, style = style)
}

/** El grado; tocarlo es votarlo. */
@Composable
private fun GradeToVote(grade: String?, marks: LineMarks, onVote: () -> Unit) {
    val label = stringResource(R.string.fl_vote_grade)
    val split = marks.badge?.split
    Column(
        Modifier.defaultMinSize(minWidth = 44.dp, minHeight = 42.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClickLabel = label, onClick = onVote),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically)
    ) {
        if (split != null) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) { GradePill(split.tallGrade, small = true); GradePill(split.shortGrade, small = true) }
        else GradePill(grade?.takeIf { it.isNotBlank() } ?: "?")
        val votes = marks.badge?.count ?: 0
        Text(
            if (marks.voted) stringResource(R.string.fl_voted) else if (votes > 0) pluralStringResource(R.plurals.fl_votes, votes, votes) else stringResource(R.string.fl_vote),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 10.5.sp, platformStyle = NoFontPadding)
        )
    }
}

/** El ✓ grande: relleno en verde si está hecha. */
@Composable
internal fun TickCircle(done: Boolean, onClick: () -> Unit) {
    val label = stringResource(if (done) R.string.sguide_done else R.string.sguide_mark_done)
    val green = Color(0xFF2E8B4A)
    Box(
        Modifier.size(42.dp).clip(CircleShape).background(if (done) green else Color.Transparent)
            .border(2.dp, if (done) green else MaterialTheme.colorScheme.outline, CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { Icon(Icons.Outlined.Check, null, Modifier.size(22.dp), tint = if (done) Color.White else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)) }
}

/** La segunda fila. Con letra grande, los iconos bajan a la línea siguiente. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LineTools(marks: LineMarks, actions: LineActions) {
    val terra = MaterialTheme.colorScheme.primary
    val soft = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(Modifier.fillMaxWidth().padding(start = 29.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        StarsRow(marks.stars, actions.onRate)
        Row {
            Tool(if (marks.videos > 0) Icons.Outlined.PlayCircle else Icons.Outlined.VideoCall, stringResource(R.string.fl_videos), marks.videos, if (marks.videos > 0) terra else soft, actions.onVideos)
            Tool(Icons.Outlined.ChatBubbleOutline, stringResource(R.string.fl_comments), marks.comments, if (marks.comments > 0) terra else soft, actions.onComments)
            if (!marks.done) Tool(if (marks.project) ProjectIcons.Filled else ProjectIcons.Outlined, stringResource(if (marks.project) R.string.fl_project_on else R.string.fl_project), 0, if (marks.project) terra else soft, actions.onProject)
            Tool(Icons.Outlined.IosShare, stringResource(R.string.fl_share_line), 0, soft, actions.onShare)
        }
    }
}

@Composable
private fun Tool(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, count: Int, tint: Color, onClick: () -> Unit) {
    Row(
        Modifier.defaultMinSize(minWidth = 38.dp, minHeight = 40.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = label, onClick = onClick).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterHorizontally)
    ) {
        Icon(icon, label, Modifier.size(21.dp), tint = tint)
        if (count > 0) Text("$count", color = tint, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, platformStyle = NoFontPadding))
    }
}

/** Las estrellas enseñan la media; tocar una la vota y repetir la tuya la quita. */
@Composable
private fun StarsRow(stars: LineStars, onRate: (Int) -> Unit) {
    val shown = if (stars.mine > 0) stars.mine else Math.round(stars.average ?: 0f)
    val gold = Color(0xFFC98A12)
    Row(Modifier.height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        for (n in 1..5) {
            val label = pluralStringResource(R.plurals.fl_n_stars, n, n)
            Box(
                Modifier.size(23.dp, 40.dp).clickable(role = Role.Button, onClickLabel = label) { onRate(if (stars.mine == n) 0 else n) }.semantics { contentDescription = label },
                contentAlignment = Alignment.Center
            ) { Icon(if (n <= shown) Icons.Filled.Star else Icons.Outlined.StarBorder, null, Modifier.size(21.dp), tint = gold) }
        }
        val average = stars.average?.takeIf { it > 0f } ?: return@Row
        Text(
            "%.1f".format(average), Modifier.padding(start = 4.dp), color = if (stars.mine > 0) gold else MaterialTheme.colorScheme.onSurfaceVariant,
            style = TextStyle(fontFamily = Sans, fontWeight = if (stars.mine > 0) FontWeight.SemiBold else FontWeight.Normal, fontSize = 12.5.sp, platformStyle = NoFontPadding)
        )
    }
}
