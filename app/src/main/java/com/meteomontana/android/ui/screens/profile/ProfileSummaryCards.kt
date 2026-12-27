package com.meteomontana.android.ui.screens.profile

import com.meteomontana.android.ui.theme.scoreInk
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.JournalSession
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.LineThumb
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif

/** Las tarjetas del Resumen, encima del mapa: cuánto ha hecho, en qué anda y a dónde seguir. */
@Composable
internal fun ColumnScope.ProfileSummaryCards(m: ProfilePageModel, go: (Destination) -> Unit) {
    val uid = m.person.uidOrNull
    CountsCard(m, uid, go)
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        ProjectsCard(m) { go(Destination.Projects(uid)) }
        LastCard(m) { go(Destination.JournalEntries(uid = uid)) }
    }
    LinksCard(m, uid, go)
}

@Composable
private fun CountsCard(m: ProfilePageModel, uid: String?, go: (Destination) -> Unit) =
    Row(Modifier.fillMaxWidth().guideTarget("profile.diary").floatingCard().height(IntrinsicSize.Min).padding(vertical = 9.dp, horizontal = 2.dp)) {
        CountCell(m.stats?.boulderCount, stringResource(R.string.pf_boulders), { go(Destination.JournalEntries(DIARY_BOULDERS, uid)) }) { GradePill(m.stats?.maxBoulderGrade) }
        Line()
        CountCell(m.stats?.routeCount, stringResource(R.string.pf_routes), { go(Destination.JournalEntries(DIARY_ROUTES, uid)) }) { GradePill(m.stats?.maxRouteGrade) }
        Line()
        if (m.gymsOn) {
            CountCell(m.gym.summary.ascents.takeIf { m.gym.summaryKnown }, stringResource(R.string.pf_gym), { go(Destination.GymAscents(uid)) }) { GradePill(m.gym.summary.maxGrade) }
            Line()
        }
        CountCell(m.stats?.schoolCount, stringResource(R.string.pf_schools), { go(Destination.JournalSchools(uid)) }) {
            Icon(CumbreIcons.Mountain, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        }
    }

@Composable
private fun Line() = VerticalDivider(Modifier.fillMaxHeight(), color = MaterialTheme.colorScheme.outline)

@Composable
private fun RowScope.CountCell(count: Int?, label: String, onClick: () -> Unit, under: @Composable () -> Unit) = Column(
    Modifier.weight(1f).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 3.dp).semantics(mergeDescendants = true) {},
    horizontalAlignment = Alignment.CenterHorizontally
) {
    FitText(count?.toString() ?: "—", MaterialTheme.colorScheme.onBackground, TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 23.sp))
    Box(Modifier.heightIn(min = 21.dp), contentAlignment = Alignment.Center) { under() }
    FitText(label.uppercase(), MaterialTheme.colorScheme.onSurfaceVariant, smallMono(), Modifier.padding(top = 4.dp))
}

@Composable
private fun RowScope.ProjectsCard(m: ProfilePageModel, onClick: () -> Unit) {
    val projects = m.journal.projects
    val cover = m.journal.projectCover()
    PhotoCard(cover, m, stringResource(R.string.pf_projects), onClick) {
        // Sin saberlo todavía no se dice «ninguno».
        val count = m.stats?.projectCount ?: projects.size.takeUnless { it == 0 && (m.journal.loading || m.journal.failed) }
        CardTitle(when (count) {
            null -> stringResource(if (m.journal.loading) R.string.pf_loading else R.string.pf_latest_failed)
            0 -> stringResource(R.string.pf_projects_none)
            else -> pluralStringResource(R.plurals.pf_projects_open, count, count)
        })
        BestToday(m)
    }
}

/** En lo mío, la escuela de mis proyectos con mejor nota hoy; en lo de otra persona, solo dónde los tiene. */
@Composable
private fun BestToday(m: ProfilePageModel) {
    val best = m.journal.bestProjectSchool() ?: return
    val name = best.name
    val score = best.score?.takeIf { m.person.own }
    CardLine(
        if (score != null) stringResource(R.string.pf_school_today, name, score) else name,
        if (score != null) scoreInk(score) else MaterialTheme.colorScheme.onSurfaceVariant, bold = score != null
    )
}

@Composable
private fun RowScope.LastCard(m: ProfilePageModel, onClick: () -> Unit) {
    val last = m.journal.done.firstOrNull()
    PhotoCard(last, m, stringResource(R.string.pf_latest), onClick) {
        CardTitle(last?.blockName ?: stringResource(when { m.journal.loading -> R.string.pf_loading; m.journal.failed -> R.string.pf_latest_failed; else -> R.string.pf_latest_none }))
        if (last != null) GradePill(m.journal.gradeOf(last))
    }
}

@Composable
private fun RowScope.PhotoCard(e: JournalSession?, m: ProfilePageModel, label: String, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Row(
    Modifier.weight(1f).fillMaxHeight().floatingCard().clickable(role = Role.Button, onClick = onClick).padding(6.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically
) {
    val info = e?.let { m.journal.info[it.id] }
    LineThumb(info?.photoUrl, info?.linePath, e?.let(m.journal::gradeOf), side = 54.dp)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp), horizontalAlignment = Alignment.Start) {
        FitText(label.uppercase(), MaterialTheme.colorScheme.onSurfaceVariant, smallMono())
        content()
    }
}

@Composable
private fun CardTitle(text: String) {
    val style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, lineHeight = 17.sp, platformStyle = NoFontPadding)
    val ink = MaterialTheme.colorScheme.onBackground
    // Una palabra sola se encoge: en dos líneas se partiría por la mitad.
    if (' ' !in text.trim()) FitText(text, ink, style) else Text(text, color = ink, maxLines = 2, overflow = TextOverflow.Ellipsis, style = style)
}

@Composable
private fun CardLine(text: String, color: androidx.compose.ui.graphics.Color, bold: Boolean) = Text(
    text, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis,
    style = TextStyle(fontFamily = Sans, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, fontSize = 11.5.sp, lineHeight = 14.sp)
)

@Composable
private fun LinksCard(m: ProfilePageModel, uid: String?, go: (Destination) -> Unit) = Row(Modifier.fillMaxWidth().floatingCard().padding(horizontal = 2.dp)) {
    LinkCell(CumbreIcons.Book, stringResource(R.string.pf_diary), null) { go(Destination.JournalEntries(uid = uid)) }
    LinkCell(CumbreIcons.Trophy, stringResource(R.string.pf_achievements), m.journal.achievements.count { it.unlocked }.takeIf { !m.journal.loading && !m.journal.failed }) { go(Destination.Achievements(uid)) }
    LinkCell(CumbreIcons.Photos, stringResource(R.string.pf_photos), m.posts) { go(Destination.MyPosts(uid)) }
    if (m.gymsOn) LinkCell(CumbreIcons.Grid, stringResource(R.string.pf_boards), m.boards) { go(Destination.GymBoards(uid)) }
}

@Composable
private fun RowScope.LinkCell(icon: ImageVector, label: String, count: Int?, onClick: () -> Unit) = Column(
    Modifier.weight(1f).clickable(role = Role.Button, onClick = onClick).heightIn(min = 50.dp).padding(horizontal = 2.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
) {
    Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
    val ink = MaterialTheme.colorScheme.onBackground
    val text = buildAnnotatedString {
        append(label.uppercase())
        if (count != null) { append(" "); withStyle(SpanStyle(color = ink, fontWeight = FontWeight.Bold)) { append(count.toString()) } }
    }
    androidx.compose.foundation.text.BasicText(
        text, style = smallMono().copy(color = MaterialTheme.colorScheme.onSurfaceVariant), maxLines = 1, softWrap = false,
        autoSize = androidx.compose.foundation.text.TextAutoSize.StepBased(7.sp, 10.5.sp, 0.5.sp)
    )
}

private fun smallMono() = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Medium, fontSize = 10.5.sp, platformStyle = NoFontPadding)

internal const val DIARY_BOULDERS = "discipline:BOULDER"
internal const val DIARY_ROUTES = "discipline:ROUTE"
