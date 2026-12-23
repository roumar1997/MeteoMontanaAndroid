package com.meteomontana.android.ui.screens.detail.stone

import com.meteomontana.android.ui.screens.detail.BackIcon
import com.meteomontana.android.util.AppText
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.outlined.Directions
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.BetaLink
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.usecase.blocks.RatingResult
import com.meteomontana.android.ui.components.BlockSectorPickerDialog
import com.meteomontana.android.ui.components.CumbreDropdownMenu
import com.meteomontana.android.ui.components.LocalSchoolRestrictions
import com.meteomontana.android.ui.components.LocalSheetInsets
import com.meteomontana.android.ui.components.RestrictionMark
import com.meteomontana.android.ui.components.RestrictionsSheet
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingHeader
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.restrictionColor
import com.meteomontana.android.ui.components.restrictionWhenText
import com.meteomontana.android.ui.screens.schools.explore.HelpIcon
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import com.meteomontana.android.ui.screens.schools.explore.stoneName
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.Sans
import kotlinx.coroutines.launch

/** Dónde está la piedra, para la línea de debajo de la foto. */
internal data class StonePlace(val school: String, val sector: String?, val rock: String?)

/** Lo del diario: qué líneas están hechas y cuáles en proyecto. */
internal data class StoneJournal(val done: Set<String>, val projects: Set<String>)

/** Lo que la piedra pide a la escuela. [onTick] y [onProject] reciben la posición de la línea dentro de su foto. */
internal class StoneHost(
    val onClose: () -> Unit, val onSchool: () -> Unit, val onShowOnMap: () -> Unit,
    val onTick: (BlockLine, Int, Boolean) -> Unit, val onProject: (BlockLine, Int, Boolean) -> Unit,
    val onRate: suspend (String, Int) -> RatingResult?,
    /** null = la piedra entera, con todas sus líneas. */
    val onShare: (BlockLine?) -> Unit,
    val onEdit: () -> Unit, val onAssignSector: ((String) -> Unit)?
)

/** Qué hoja hay abierta y de qué línea. */
private sealed interface StoneSheet {
    data class Vote(val line: BlockLine) : StoneSheet
    data class Comments(val line: BlockLine) : StoneSheet
    data class Videos(val of: VideosOf) : StoneSheet
    data class AddVideo(val of: VideosOf) : StoneSheet
    data class Aspect(val photo: Int?) : StoneSheet
    data class Unmark(val line: BlockLine, val index: Int) : StoneSheet
    data object Sector : StoneSheet
}

/** Una piedra a pantalla completa: sus fotos y, debajo, cada línea con todo a la vista. */
@Composable
internal fun StonePage(
    block: Block, place: StonePlace, journal: StoneJournal, sectors: List<Block>, openLine: String?, matching: Set<String>?, host: StoneHost
) {
    val faces = remember(block) { stoneFaces(block) }
    var selected by remember(block.id, openLine) { mutableStateOf(openLine) }
    var sheet by remember { mutableStateOf<StoneSheet?>(null) }
    val pages = remember(faces) { faces.count { it.photo != null } }
    val pager = rememberPagerState(remember(block.id, openLine) { faces.pageOf(openLine) ?: 0 }) { pages }
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val community = rememberStoneCommunity(block)
    val bars = LocalSheetInsets.current
    BackHandler(onBack = host.onClose)
    fun goTo(page: Int?) = scope.launch {
        if (page != null) launch { pager.animateScrollToPage(page) }
        scroll.animateScrollTo(0)
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pointerInput(Unit) {}) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = Floating.Side)
                .padding(top = bars.top + Floating.HeaderHeight + 14.dp, bottom = bars.bottom + 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StoneRestriction(block)
            StonePhotos(faces, pager, selected)
            StonePlaceRow(block, place, host)
            if (block.lines.isNotEmpty()) StoneLines(
                block, faces, selected, matching, journal, community, host,
                onSelect = { selected = it; goTo(faces.pageOf(it)) }, onFace = { goTo(it) }, onSheet = { sheet = it }
            )
            val title = stoneName(block.name)
            StoneAbout(block, community.linksOf(null)) { sheet = StoneSheet.Videos(VideosOf(null, title, faces.firstOrNull()?.photo)) }
            StoneAspectCard(pages, community.aspects, community.sun) { sheet = StoneSheet.Aspect(it); community.votes.loadSun(block.id, it) }
        }
        Box(Modifier.fillMaxWidth().height(bars.top + 6.dp + Floating.HeaderHeight / 2).background(MaterialTheme.colorScheme.background))
        StoneHeader(block, sectors, host, Modifier.padding(top = bars.top + 6.dp).padding(horizontal = Floating.Side)) { sheet = StoneSheet.Sector }
    }
    StoneSheets(sheet, block, sectors, journal, community, host) { sheet = it }
}

@Composable
private fun StoneHeader(block: Block, sectors: List<Block>, host: StoneHost, modifier: Modifier, onSector: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    FloatingHeader(modifier) {
        BackIcon(host.onClose)
        Box(Modifier.weight(1f)) { FitText(stoneName(block.name), MaterialTheme.colorScheme.onBackground, rowTitle(20)) }
        if (block.lines.isNotEmpty()) FloatingHeaderIcon(Icons.Outlined.Share, stringResource(R.string.fl_share_stone), { host.onShare(null) })
        HelpIcon("detail_stone")
        Box {
            FloatingHeaderIcon(Icons.Outlined.MoreVert, stringResource(R.string.fl_menu), { menu = true })
            CumbreDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem({ Text(stringResource(if (block.lines.isEmpty()) R.string.fl_add_lines else R.string.fl_edit_lines)) }, { menu = false; host.onEdit() })
                if (host.onAssignSector != null && sectors.isNotEmpty()) DropdownMenuItem(
                    { Text(stringResource(if (block.sectorBlockId == null) R.string.fl_put_sector else R.string.fl_change_sector)) }, { menu = false; onSector() }
                )
            }
        }
    }
}

/** Prohibición o aviso en vigor: arriba del todo, y tocarlo cuenta por qué. */
@Composable
private fun StoneRestriction(block: Block) {
    val ui = LocalSchoolRestrictions.current ?: return
    val items = ui.forBlockId(block.id)
    val strongest = items.minByOrNull { it.kind.ordinal } ?: return
    var open by remember { mutableStateOf(false) }
    val color = restrictionColor(strongest.kind)
    Row(
        Modifier.fillMaxWidth().clip(Floating.CardShape).background(color.copy(alpha = 0.13f)).clickable { open = true }.padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        RestrictionMark(strongest.kind, size = 20)
        Column(Modifier.weight(1f)) {
            Text(restrictionWhenText(strongest), color = color, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp))
            Text(strongest.reason, color = MaterialTheme.colorScheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis, style = TextStyle(fontFamily = Sans, fontSize = 13.sp))
        }
    }
    if (open) RestrictionsSheet(items, ui.blocks) { open = false }
}

/** «Zarzalejo · Mundo al revés · Granito», el mapa y cómo llegar. */
@Composable
private fun StonePlaceRow(block: Block, place: StonePlace, host: StoneHost) {
    val context = LocalContext.current
    Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        val rest = listOfNotNull(place.sector, place.rock).joinToString("") { " · $it" }
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)) { append(place.school) }
                append(rest)
            },
            Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(onClick = host.onSchool).padding(vertical = 10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 18.sp)
        )
        FloatingHeaderIcon(Icons.Outlined.Map, stringResource(R.string.fl_see_on_map), host.onShowOnMap)
        FloatingHeaderIcon(Icons.Outlined.Directions, stringResource(R.string.fl_menu_directions), {
            val uri = android.net.Uri.parse("https://www.google.com/maps/dir/?api=1&destination=${block.lat},${block.lon}")
            runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri)) }
        })
    }
}

/** Todas las líneas en una tarjeta, agrupadas por foto si hay varias. */
@Composable
private fun StoneLines(
    block: Block, faces: List<StoneFace>, selected: String?, matching: Set<String>?, journal: StoneJournal, community: StoneCommunity, host: StoneHost,
    onSelect: (String) -> Unit, onFace: (Int?) -> Unit, onSheet: (StoneSheet) -> Unit
) {
    val ratings = remember(block) { mutableStateMapOf<String, LineStars>() }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxWidth().floatingCard()) {
        faces.forEachIndexed { f, face ->
            if (faces.size > 1) {
                if (f > 0) Box(Modifier.fillMaxWidth().height(6.dp).background(MaterialTheme.colorScheme.background))
                val number = faces.take(f + 1).count { it.photo != null }
                FaceHeader(face, number, AppText.lineCount(face.lines.size, block.discipline)) { onFace(if (face.photo != null) number - 1 else null) }
            }
            face.lines.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.outline)
                val line = item.line
                val videos = VideosOf(line, line.name.ifBlank { stoneName(block.name) }, face.photo)
                val stars = ratings[line.id] ?: LineStars(line.avgStars, line.myStars ?: 0)
                val marks = community.marks(line, journal, stars)
                StoneLineRow(item, marks, line.id == selected, dimmed = matching != null && line.id !in matching, LineActions(
                    onSelect = { onSelect(line.id) },
                    onVote = { community.votes.loadGrade(line.id); onSheet(StoneSheet.Vote(line)) },
                    onTick = { if (marks.done) onSheet(StoneSheet.Unmark(line, item.indexInFace)) else host.onTick(line, item.indexInFace, true) },
                    onRate = { n ->
                        ratings[line.id] = LineStars(stars.average ?: n.toFloat(), n)
                        scope.launch { ratings[line.id] = host.onRate(line.id, n)?.let { LineStars(it.avgStars, it.myStars) } ?: stars }
                    },
                    onVideos = { onSheet(if (marks.videos > 0) StoneSheet.Videos(videos) else StoneSheet.AddVideo(videos)) },
                    onComments = { onSheet(StoneSheet.Comments(line)) },
                    onProject = { host.onProject(line, item.indexInFace, !marks.project) },
                    onShare = { host.onShare(line) }
                ))
            }
        }
    }
}

/** La descripción de la piedra, sus propios vídeos (si los tiene o no hay líneas que los lleven) y las coordenadas para copiar. */
@Suppress("DEPRECATION")
@Composable
private fun StoneAbout(block: Block, links: List<BetaLink>, onVideos: () -> Unit) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val copied = stringResource(R.string.fl_copied)
    // Punto decimal siempre: con coma no se pueden pegar en un mapa. Cinco decimales son un metro.
    val coordinates = "%.5f, %.5f".format(java.util.Locale.US, block.lat, block.lon)
    Column(Modifier.fillMaxWidth().floatingCard().padding(horizontal = 14.dp, vertical = 4.dp)) {
        block.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, Modifier.padding(vertical = 10.dp), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontSize = 14.5.sp, lineHeight = 20.sp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        }
        if (links.isNotEmpty() || block.lines.isEmpty()) SheetAction(
            Icons.Outlined.PlayCircle, stringResource(R.string.fl_stone_videos), onVideos, detail = links.size.takeIf { it > 0 }?.toString(), tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.fl_copy)) {
                clipboard.setText(AnnotatedString(coordinates))
                android.widget.Toast.makeText(context, copied, android.widget.Toast.LENGTH_SHORT).show()
            }.defaultMinSize(minHeight = 46.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Outlined.Place, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(coordinates, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Mono, fontSize = 13.sp))
            Icon(Icons.Outlined.ContentCopy, stringResource(R.string.fl_copy), Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StoneSheets(sheet: StoneSheet?, block: Block, sectors: List<Block>, journal: StoneJournal, community: StoneCommunity, host: StoneHost, show: (StoneSheet?) -> Unit) {
    val close = { show(null) }
    when (sheet) {
        null -> Unit
        is StoneSheet.Vote -> GradeVoteSheet(sheet.line, canVote = sheet.line.id in journal.done || sheet.line.id in journal.projects, community.votes, close)
        is StoneSheet.Comments -> LineCommentsSheet(sheet.line, block.id, community.commentsOf(sheet.line.id), community.myUid, community.comments, community.moderation, close)
        is StoneSheet.Videos -> LineVideosSheet(sheet.of, community.linksOf(sheet.of.line?.id), community.myUid, community.links, community.moderation, onAdd = { show(StoneSheet.AddVideo(sheet.of)) }, close)
        is StoneSheet.AddVideo -> AddVideoSheet(sheet.of, onAdd = { url, height, author, done ->
            community.links.add(block.id, sheet.of.line?.id, url, height, author) { ok -> done(ok); if (ok) show(StoneSheet.Videos(sheet.of)) }
        }, close)
        is StoneSheet.Aspect -> AspectVoteSheet(sheet.photo, community.aspects.firstOrNull { it.photoIndex == sheet.photo }, community.sunOf(sheet.photo), { community.votes.voteOrientation(block.id, sheet.photo, it) }, close)
        is StoneSheet.Unmark -> UnmarkDialog(onConfirm = { close(); host.onTick(sheet.line, sheet.index, false) }, close)
        StoneSheet.Sector -> BlockSectorPickerDialog(block, sectors, onPick = { close(); host.onAssignSector?.invoke(it) }, onDismiss = close)
    }
}

/** Quitar un «Hecho» borra esa entrada del diario: se pregunta. */
@Composable
private fun UnmarkDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, title = { Text(stringResource(R.string.sguide_unmark_title)) },
    confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.sguide_unmark), color = MaterialTheme.colorScheme.error) } },
    dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.common_cancel)) } }
)
