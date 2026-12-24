package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.AscentFilter
import com.meteomontana.android.domain.model.gym.Attempts
import com.meteomontana.android.domain.model.gym.BoardAngles
import com.meteomontana.android.domain.model.gym.BoardBlockDay
import com.meteomontana.android.domain.model.gym.BoardBlockRow
import com.meteomontana.android.domain.model.gym.BoardBlocks
import com.meteomontana.android.domain.model.gym.BoardEditing
import com.meteomontana.android.domain.model.gym.BoardEntry
import com.meteomontana.android.domain.model.gym.BoardGrades
import com.meteomontana.android.domain.model.gym.BoardKind
import com.meteomontana.android.domain.model.gym.GymAscent
import com.meteomontana.android.domain.model.gym.GymAscentKeys
import com.meteomontana.android.domain.model.gym.GymBreakdown
import com.meteomontana.android.domain.model.gym.GymSession
import com.meteomontana.android.domain.model.gym.GymSummary
import com.meteomontana.android.ui.components.FlashBadge
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.attemptsText
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetField
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.screens.FloatingListPage
import com.meteomontana.android.ui.screens.gyms.BoardBlockPage
import com.meteomontana.android.ui.screens.gyms.BoardFace
import com.meteomontana.android.ui.screens.gyms.FieldTitle
import com.meteomontana.android.ui.screens.gyms.WorkoutViewModel
import com.meteomontana.android.ui.screens.gyms.boardName
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif

/** Los tableros de una persona. Un bloque de Kilter es el mismo en cualquier sala: por eso van todos juntos, sin rocódromo. */
@Composable
internal fun BoardsScreen(uid: String?, onBack: () -> Unit, go: (Destination) -> Unit) {
    val gym = rememberGymDiary(uid)
    val items = GymBreakdown.filter(gym.state.summary.items, AscentFilter.BOARDS)
    var adding by remember { mutableStateOf<BoardKind?>(null) }
    val count = GymBreakdown.boardCount(items)
    FloatingListPage(stringResource(R.string.pf_boards), onBack) {
        if (!gym.own && count == 0) return@FloatingListPage item { EmptyNotice(CumbreIcons.Grid, stringResource(R.string.bd_empty), stringResource(R.string.bd_empty_other)) }
        item(key = "lead") { SheetNote(if (count == 1) stringResource(R.string.bd_lead_one) else stringResource(R.string.bd_lead_other, count), Modifier.padding(horizontal = 4.dp, vertical = 2.dp)) }
        BoardKind.selectable.forEach { kind ->
            val mine = GymAscentKeys.boards(items, kind)
            if (gym.own || mine.isNotEmpty()) item(key = kind.wire) {
                BoardCard(kind, mine, if (gym.own) ({ adding = kind }) else null) { go(Destination.GymBoard(kind.wire, uid)) }
            }
        }
    }
    adding?.let { kind -> BoardBlockPage(kind, null, { adding = null; gym.reload() }, hiltViewModel(key = "board")) }
}

/** Un tablero: su cara arriba con el «+» y, debajo, cuánto se ha hecho y de qué grados. */
@Composable
private fun BoardCard(kind: BoardKind, items: List<GymAscent>, onAdd: (() -> Unit)?, onOpen: () -> Unit) = Column(
    Modifier.padding(bottom = 10.dp).fillMaxWidth().floatingCard().clip(Floating.CardShape).clickable(role = Role.Button, onClick = onOpen)
) {
    val count = items.sumOf { it.count }
    Box(Modifier.fillMaxWidth().height(104.dp)) {
        BoardFace(kind, Modifier.fillMaxSize())
        if (onAdd != null) Box(
            Modifier.align(Alignment.TopEnd).padding(8.dp).size(44.dp).clip(CircleShape).background(Color.White).clickable(role = Role.Button, onClick = onAdd), contentAlignment = Alignment.Center
        ) { Icon(CumbreIcons.Plus, stringResource(R.string.bd_add_in, boardName(kind)), Modifier.size(22.dp), tint = Color(0xFF1C1C1A)) }
    }
    Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(boardName(kind), Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp))
            Text(
                if (count == 0) stringResource(R.string.bd_empty) else pluralStringResource(R.plurals.pf_boulders_count, count, count), color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = TextStyle(fontFamily = Sans, fontSize = 13.sp)
            )
            GradePill(GymBreakdown.maxGrade(items))
        }
        ShareStrip(items, { null })
    }
}

/** Qué se está mirando de un tablero. */
private data class BoardLook(val angle: Int? = null, val grade: String? = null, val query: String = "")

/** Un tablero por dentro: sus números, los filtros y cada bloque. */
@Composable
internal fun BoardScreen(kind: BoardKind, uid: String?, onBack: () -> Unit) {
    val gym = rememberGymDiary(uid)
    val s = gym.state.summary
    val items = GymAscentKeys.boards(s.items, kind)
    var angle by rememberSaveable { mutableStateOf<Int?>(null) }
    var grade by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var open by remember { mutableStateOf<BoardBlockRow?>(null) }
    var form by remember { mutableStateOf<BoardForm?>(null) }
    val look = BoardLook(angle, grade, query)
    val rows = remember(s, look) { BoardGrades.filter(BoardBlocks.rows(s, kind, angle, query.trim()), grade) }
    val add: @Composable () -> Unit = { WideButton(stringResource(R.string.bd_add), { form = BoardForm(null) }, Modifier.fillMaxWidth(), icon = CumbreIcons.Plus) }
    FloatingListPage(boardName(kind), onBack, footer = if (gym.own) add else null) {
        item(key = "hero") { BoardHero(kind, s, items) }
        if (items.isEmpty()) return@FloatingListPage item(key = "empty") {
            EmptyNotice(CumbreIcons.Grid, stringResource(R.string.bd_empty), stringResource(if (gym.own) R.string.bd_empty_note else R.string.bd_empty_other))
        }
        item(key = "filters") { BoardFilters(kind, items, look, { angle = it; grade = null }, { grade = it }, { query = it }) }
        if (rows.isEmpty()) item(key = "none") { EmptyNotice(CumbreIcons.Search, stringResource(R.string.dy_nothing_match), null) }
        val total = BoardBlocks.total(rows)
        cardOf("blocks", rows, { "${it.grade}|${it.name}" }, header = { FieldTitle(pluralStringResource(R.plurals.pf_boulders_count, total, total)) }) { r -> BlockLine(r) { open = r } }
    }
    val vm: WorkoutViewModel = hiltViewModel(key = "board")
    open?.let { r -> BlockSheet(r, s, vm, gym.own, { form = BoardForm(BoardEditing.entry(r, it, angle)); open = null }, { gym.reload() }, angle) { open = null } }
    form?.let { f -> BoardBlockPage(kind, f.entry, { form = null; gym.reload() }, vm) }
}

/** El formulario abierto: para uno nuevo ([entry] null) o para corregir uno. */
private class BoardForm(val entry: BoardEntry?)

@Composable
private fun BoardHero(kind: BoardKind, s: GymSummary, items: List<GymAscent>) {
    val flash = remember(s, kind) { BoardBlocks.rows(s, kind, null, "").sumOf { r -> r.days.filter { Attempts.isFlash(it.attempts) }.sumOf { it.reps } } }
    Column(Modifier.padding(bottom = 10.dp).fillMaxWidth().floatingCard().clip(Floating.CardShape)) {
        Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.BottomStart) {
            BoardFace(kind, Modifier.fillMaxSize())
            // Se oscurece por abajo para que el nombre se lea sobre cualquier pared.
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.72f))))
            Text(boardName(kind), Modifier.padding(14.dp), color = Color.White, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 26.sp))
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
            HeroStat("${items.sumOf { it.count }}", stringResource(R.string.bd_blocks), Modifier.weight(1f))
            HeroStat(GymBreakdown.maxGrade(items)?.uppercase() ?: "—", stringResource(R.string.bd_max), Modifier.weight(1f))
            HeroStat("$flash", stringResource(R.string.bd_flash), Modifier.weight(1f))
        }
    }
}

@Composable
private fun HeroStat(value: String, label: String, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Text(value, color = MaterialTheme.colorScheme.onBackground, maxLines = 1, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp))
    Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp))
}

@Composable
private fun BoardFilters(kind: BoardKind, items: List<GymAscent>, look: BoardLook, onAngle: (Int?) -> Unit, onGrade: (String?) -> Unit, onQuery: (String) -> Unit) {
    val angles = remember(items) { BoardAngles.counts(items, kind) }
    val grades = remember(items, look.angle) { BoardGrades.slices(BoardAngles.filter(items, kind, look.angle)).map { it.grade }.reversed() }
    Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (angles.isNotEmpty()) {
            FieldTitle(stringResource(R.string.bd_angle))
            ScrollRow {
                ChoicePill(stringResource(R.string.dy_count, stringResource(R.string.bd_angle_all), items.sumOf { it.count }), look.angle == null, { onAngle(null) })
                angles.forEach { (a, n) -> ChoicePill(stringResource(R.string.dy_count, "$a°", n), look.angle == a, { onAngle(a.takeIf { it != look.angle }) }) }
            }
        }
        FieldTitle(stringResource(R.string.bd_grade))
        ScrollRow {
            ChoicePill(stringResource(R.string.bd_grade_all), look.grade == null, { onGrade(null) })
            grades.forEach { g -> GradeFilterPill(g, g.uppercase(), BoardGrades.isSelected(look.grade, g)) { onGrade(BoardGrades.toggle(look.grade, g)) } }
        }
        SheetField(look.query, onQuery, stringResource(R.string.bd_search, boardName(kind)), Modifier.fillMaxWidth(), leading = {
            Icon(CumbreIcons.Search, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        })
    }
}

/** Un bloque (o los sin nombre de un grado): cuántos días, el último y si salió al flash. */
@Composable
private fun BlockLine(r: BoardBlockRow, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 54.dp).padding(vertical = 6.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
) {
    GradePill(r.grade)
    TwoLines(
        r.name ?: stringResource(R.string.bd_unnamed),
        listOfNotNull(if (r.dates.size > 1) pluralStringResource(R.plurals.bd_days, r.dates.size, r.dates.size) else null, shortDay(r.lastDate)).joinToString(" · "), Modifier.weight(1f)
    )
    TriesNote(r.bestAttempts)
    if (r.reps > 1) Text("×${r.reps}", color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp))
    MenuChevron()
}

@Composable
private fun TriesNote(attempts: Int?) {
    if (Attempts.isFlash(attempts)) return FlashBadge()
    if (attempts != null) Text(attemptsText(attempts), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.5.sp))
}

/** Cada día que se hizo un bloque; en el mío, cada uno se corrige o se borra. */
@Composable
private fun BlockSheet(r: BoardBlockRow, s: GymSummary, vm: WorkoutViewModel, own: Boolean, onEdit: (BoardBlockDay) -> Unit, onDeleted: () -> Unit, angle: Int?, onDismiss: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf<BoardBlockDay?>(null) }
    var deleting by remember { mutableStateOf<BoardBlockDay?>(null) }
    LaunchedEffect(Unit) { vm.dismissFailure() }
    deleting?.let { d ->
        return ConfirmSheet(stringResource(R.string.bd_delete), stringResource(R.string.bd_delete_note), stringResource(R.string.dy_delete_yes), {
            vm.deleteEntry(BoardEditing.entry(r, d, angle)) { onDeleted(); onDismiss() }
            deleting = null
        }) { deleting = null }
    }
    val best = r.bestAttempts?.let { if (Attempts.isFlash(it)) stringResource(R.string.bd_at_flash) else stringResource(R.string.bd_best, attemptsText(it)) }
    val times = pluralStringResource(R.plurals.bd_times, r.reps, r.reps)
    FloatingSheet(r.name ?: stringResource(R.string.bd_unnamed), onDismiss, subtitle = listOfNotNull(boardName(r.board), r.grade.uppercase(), times, best).joinToString(" · ")) {
        r.days.forEachIndexed { i, d ->
            if (i > 0) MenuLine()
            val place = if (d.gymId == GymSession.NO_GYM) stringResource(R.string.bd_no_gym) else s.byGym.firstOrNull { it.gymId == d.gymId }?.name.orEmpty()
            Row(
                Modifier.fillMaxWidth().then(if (own) Modifier.clickable(role = Role.Button) { picked = if (picked == d) null else d } else Modifier).heightIn(min = 52.dp).padding(vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                TwoLines(dayLabel(d.date), place, Modifier.weight(1f))
                TriesNote(d.attempts)
                if (d.reps > 1) Text("×${d.reps}", color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 14.sp))
                if (own) Icon(CumbreIcons.More, stringResource(R.string.dy_more, dayLabel(d.date)), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (picked == d) Column(Modifier.padding(start = 10.dp)) {
                MenuRow(CumbreIcons.Pencil, stringResource(R.string.bd_edit), { onEdit(d) })
                MenuRow(CumbreIcons.Trash, stringResource(R.string.bd_delete), { deleting = d }, tint = MaterialTheme.colorScheme.error, labelColor = MaterialTheme.colorScheme.error)
            }
        }
        state.failure?.let { SheetNote(it) }
    }
}
