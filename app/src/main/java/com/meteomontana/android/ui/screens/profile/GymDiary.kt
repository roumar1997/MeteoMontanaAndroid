package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.auth.FirebaseAuth
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.AscentEntries
import com.meteomontana.android.domain.model.gym.AscentFilter
import com.meteomontana.android.domain.model.gym.AscentTabOrder
import com.meteomontana.android.domain.model.gym.Gym
import com.meteomontana.android.domain.model.gym.GymAscent
import com.meteomontana.android.domain.model.gym.GymBreakdown
import com.meteomontana.android.domain.model.gym.GymOrder
import com.meteomontana.android.domain.model.gym.GymSummaryGym
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FloatingPill
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.screens.gyms.parseHex

/** Lo de rocódromo dentro del diario: qué se mira y en qué orden. */
@Stable
internal class GymDiary(val uid: String?, private val me: String?, private val vm: ProfileClimbViewModel) {
    val own: Boolean = uid == null || uid == me
    var state by mutableStateOf(ProfileClimbState())
    var filter by mutableStateOf(AscentFilter.ALL)
    var grades by mutableStateOf(emptySet<String>())
    private var sorting by mutableStateOf(false)

    val order: List<AscentFilter> get() = AscentTabOrder.parse(state.ascentOrder)

    fun pick(f: AscentFilter) { filter = f; grades = emptySet() }

    fun colorOf(gymId: Long, key: String): Color? = vm.colorHexFor(gymId, key)?.let(::parseHex)

    fun gym(id: Long): Gym? = vm.gym(id)

    fun reload() { vm.load(uid, me) }

    @Composable
    fun SortButton() {
        if (own && !state.summary.isEmpty) FloatingPill(stringResource(R.string.dy_order), { sorting = true }, leading = CumbreIcons.Sort)
    }

    @Composable
    fun Sheets() {
        if (sorting) SortSheet(order, state.summary.byGym, { vm.setAscentOrder(AscentTabOrder.serialize(it)) }, vm::setGymOrder) { sorting = false }
    }
}

@Composable
internal fun rememberGymDiary(uid: String?, vm: ProfileClimbViewModel = hiltViewModel()): GymDiary {
    val me = FirebaseAuth.getInstance().currentUser?.uid
    LaunchedEffect(uid) { vm.load(uid, me) }
    val now by vm.state.collectAsStateWithLifecycle()
    return remember(uid, vm) { GymDiary(uid, me, vm) }.also { g -> LaunchedEffect(now) { g.state = now } }
}

/** Todo, bloques, vías o boards; con un grado elegido, cada ascensión suelta de ese grado. */
internal fun LazyListScope.gymDiary(g: GymDiary, go: (Destination) -> Unit) {
    val s = g.state.summary
    if (s.ascents == 0 && GymBreakdown.projectCount(s.items) == 0) return item(key = "gym-empty") {
        EmptyNotice(
            CumbreIcons.House, stringResource(if (g.state.summaryKnown) R.string.dy_gym_empty else R.string.dy_failed),
            if (g.own && g.state.summaryKnown) stringResource(R.string.dy_gym_empty_own) else null
        )
    }
    val items = if (g.filter == AscentFilter.ALL) GymBreakdown.withoutBoards(s.items) else GymBreakdown.filter(s.items, g.filter)
    item(key = "gym-filters") { GymFilters(g, AscentEntries.grades(items).reversed()) }
    val visit = { id: Long -> go(if (id > 0) Destination.GymVisit(id, g.uid) else Destination.GymBoards(g.uid)) }
    if (g.grades.isNotEmpty()) {
        val rows = AscentEntries.entries(s, g.filter, g.grades, includeBoards = false).withIndex().toList()
        return cardOf("gym-rows", rows, { it.index }) { (_, r) -> GymAscentRow(r) { visit(r.gymId) } }
    }
    if (g.filter == AscentFilter.BOARDS) return item(key = "gym-boards") { MenuCard { BoardKindRows(s.items, g.uid, go) } }
    val gyms = GymBreakdown.gymsFilteredWithoutBoards(s, g.filter)
    cardOf("gyms", gyms, { it.gymId }) { gym -> GymRow(gym, { key -> g.colorOf(gym.gymId, key) }) { visit(gym.gymId) } }
    val boards = GymBreakdown.boardCount(s.items)
    if (g.filter == AscentFilter.ALL && boards > 0) item(key = "gym-boards-link") {
        MenuCard { MenuRow(CumbreIcons.Grid, stringResource(R.string.dy_gym_boards), { go(Destination.GymBoards(g.uid)) }, detail = "$boards") }
    }
    if (gyms.isEmpty() && boards == 0) item(key = "gym-none") { EmptyNotice(CumbreIcons.House, stringResource(R.string.dy_gym_nothing_here), null) }
}

@Composable
private fun GymFilters(g: GymDiary, grades: List<String>) = Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    ScrollRow { AscentTabOrder.tabs(g.order).forEach { f -> ChoicePill(ascentFilterLabel(f), g.filter == f, { g.pick(f) }) } }
    if (grades.isNotEmpty()) ScrollRow {
        ChoicePill(stringResource(R.string.bd_grade_all), g.grades.isEmpty(), { g.grades = emptySet() })
        grades.forEach { x -> GradeFilterPill(x, x.uppercase(), x in g.grades) { g.grades = if (x in g.grades) g.grades - x else g.grades + x } }
    }
}

@Composable
internal fun ScrollRow(content: @Composable () -> Unit) =
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) { content() }

/** Un rocódromo: cuánto se ha hecho allí, su máximo y el reparto con la escala de esa sala. */
@Composable
private fun GymRow(gym: GymSummaryGym, colorOf: (String) -> Color?, onClick: () -> Unit) = Column(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(42.dp).background(MaterialTheme.colorScheme.surface, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
            Icon(CumbreIcons.House, null, Modifier.size(21.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        val ascents = pluralStringResource(R.plurals.gv_ascents, gym.ascents, gym.ascents)
        TwoLines(gym.name ?: stringResource(R.string.pf_gym_unknown), listOfNotNull(ascents, gymProjects(gym.items)).joinToString(" · "), Modifier.weight(1f))
        GradePill(gym.maxGrade)
        MenuChevron()
    }
    ShareStrip(gym.items, colorOf)
}

/** «2 proyectos»: lo que se está probando se dice aparte, porque no suma en las ascensiones. null si no hay. */
@Composable
internal fun gymProjects(items: List<GymAscent>): String? =
    GymBreakdown.projectCount(items).takeIf { it > 0 }?.let { pluralStringResource(R.plurals.gv_projects, it, it) }

/** De qué está hecho un total: un tramo por color o grado, de fácil a difícil. */
@Composable
internal fun ShareStrip(items: List<GymAscent>, colorOf: (String) -> Color?, modifier: Modifier = Modifier) {
    val rest = MaterialTheme.colorScheme.outline
    val parts = GymBreakdown.byColor(items).map { (colorOf(it.key) ?: rest) to it.count } + GymBreakdown.byGrade(items).map { (g, n) -> gradeBarColor(g) to n }
    if (parts.isEmpty()) return
    Row(modifier.fillMaxWidth().height(9.dp).clip(CircleShape), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        parts.forEach { (color, n) -> Box(Modifier.weight(n.toFloat()).fillMaxHeight().background(color).edgeIfFaint(color, if (parts.size == 1) CircleShape else RectangleShape)) }
    }
}

/** Nombre de cada clase de ascensión de rocódromo. */
@Composable
internal fun ascentFilterLabel(f: AscentFilter): String = stringResource(
    when (f) {
        AscentFilter.ALL -> R.string.gym_asc_tab_all
        AscentFilter.BLOCKS -> R.string.gym_asc_tab_blocks
        AscentFilter.ROUTES -> R.string.gym_asc_tab_routes
        AscentFilter.BOARDS -> R.string.gym_asc_tab_boards
    }
)

/** Qué clase va primero y en qué orden salen los rocódromos; cada cambio se guarda al momento. */
@Composable
private fun SortSheet(
    order: List<AscentFilter>, gyms: List<GymSummaryGym>, onOrder: (List<AscentFilter>) -> Unit, onGyms: (List<Long>) -> Unit, onDismiss: () -> Unit
) = FloatingSheet(stringResource(R.string.dy_order_title), onDismiss) {
    MenuTitle(stringResource(R.string.dy_order_cats))
    SheetNote(stringResource(R.string.dy_order_cats_note))
    order.forEachIndexed { i, f -> SortRow(i, ascentFilterLabel(f), order.lastIndex) { by -> onOrder(AscentTabOrder.move(order, i, by)) } }
    if (gyms.size > 1) {
        MenuTitle(stringResource(R.string.dy_order_gyms))
        SheetNote(stringResource(R.string.dy_order_gyms_note))
        val ids = gyms.map { it.gymId }
        gyms.forEachIndexed { i, g -> SortRow(i, g.name ?: stringResource(R.string.pf_gym_unknown), gyms.lastIndex) { by -> onGyms(GymOrder.move(ids, i, by)) } }
    }
}

@Composable
private fun SortRow(index: Int, label: String, last: Int, onMove: (Int) -> Unit) {
    if (index > 0) MenuLine()
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground)
        MoveButton(CumbreIcons.ChevronUp, stringResource(R.string.dy_move_up, label), index > 0) { onMove(-1) }
        MoveButton(CumbreIcons.ChevronDown, stringResource(R.string.dy_move_down, label), index < last) { onMove(1) }
    }
}

@Composable
private fun MoveButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) = IconButton(onClick, enabled = enabled) {
    Icon(icon, label, tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
}
