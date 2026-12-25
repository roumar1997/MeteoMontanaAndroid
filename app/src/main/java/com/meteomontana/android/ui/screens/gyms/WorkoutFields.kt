package com.meteomontana.android.ui.screens.gyms

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.gym.AscentKey
import com.meteomontana.android.domain.model.gym.Attempts
import com.meteomontana.android.domain.model.gym.BoardAngleMemory
import com.meteomontana.android.domain.model.gym.BoardAngles
import com.meteomontana.android.domain.model.gym.BoardEntry
import com.meteomontana.android.domain.model.gym.BoardKind
import com.meteomontana.android.domain.model.gym.BoardLog
import com.meteomontana.android.domain.model.gym.BoardProblemRepeats
import com.meteomontana.android.domain.model.gym.BoardProblemSuggestion
import com.meteomontana.android.domain.model.gym.BoardProblems
import com.meteomontana.android.domain.model.gym.Gym
import com.meteomontana.android.domain.model.gym.GymAscent
import com.meteomontana.android.domain.model.gym.GymAscentKeys
import com.meteomontana.android.domain.model.gym.GymTraining
import com.meteomontana.android.domain.model.gym.RouteStyle
import com.meteomontana.android.domain.model.gym.StyleAttempts
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.SheetField
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.detail.ascent.HowSection
import com.meteomontana.android.ui.screens.profile.CountStepper
import com.meteomontana.android.ui.screens.profile.MenuCard
import com.meteomontana.android.ui.screens.profile.MenuLine
import com.meteomontana.android.ui.screens.profile.MenuTitle
import com.meteomontana.android.ui.screens.profile.TwoLines
import com.meteomontana.android.ui.screens.profile.gradeBarColor
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.gradeChipStyle
import com.meteomontana.android.util.CatalogLabels

/** La vía que se está apuntando. */
@Stable
internal class RouteDraft {
    var grades by mutableStateOf(emptyList<String>())
    var style by mutableStateOf(RouteStyle.PARTNER)
    var project by mutableStateOf(false)

    /** Su clave; null sin grado. */
    val key: String? get() = GymAscentKeys.gradeOf(grades)?.let { GymAscentKeys.route(style, project, it) }

    fun clear() { grades = emptyList() }
}

/** El bloque de board que se está apuntando o editando. */
@Stable
internal class BoardDraft(private val angles: BoardAngleMemory, kind: BoardKind) {
    var board by mutableStateOf(kind)
        private set
    var angle by mutableStateOf(angles.initial(kind))
        private set
    var grades by mutableStateOf(emptyList<String>())
    var name by mutableStateOf("")
    var reps by mutableStateOf(1)
    var attempts by mutableStateOf<Int?>(null)

    /** Lo que hay puesto; null sin grado. */
    val input: BoardInput? get() = GymAscentKeys.gradeOf(grades)?.let { BoardInput(board, it, angle, name, reps, attempts) }

    fun choose(kind: BoardKind) { board = kind; angle = angles.initial(kind) }

    fun tilt(a: Int) { angle = if (angle == a) null else a }

    fun use(s: BoardProblemSuggestion) {
        name = s.name
        grades = s.grade.split('/').filter { it in GymAscentKeys.GRID_GRADES }.take(2)
        s.angle?.takeIf { it in BoardAngles.anglesFor(board) }?.let { angle = it }
    }

    fun fill(e: BoardEntry) {
        board = e.board; angle = e.angle; grades = e.gridGrades; name = e.name.orEmpty()
        reps = e.reps.coerceIn(1, BoardProblemRepeats.MAX_REPS); attempts = e.attempts
    }

    /** Listo para el siguiente: se queda el tablero y la inclinación, que se recuerda. */
    fun next() { angles.remember(board, angle); grades = emptyList(); name = ""; reps = 1; attempts = null }
}

/** Los bloques, cada color o grado de la sala con cuántos. */
@Composable
internal fun BlockFields(gym: Gym, ascents: List<GymAscent>, adjust: (String, Int) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    val scale = gym.scale?.takeIf { it.isColors }
    val blocks = GymAscentKeys.blocks(ascents)
    val known = scale?.levels?.map { it.name }.orEmpty() + GymAscentKeys.GRID_GRADES.takeIf { scale == null }.orEmpty()
    MenuCard {
        scale?.levels.orEmpty().forEachIndexed { i, lv ->
            if (i > 0) MenuLine()
            BlockRow(CatalogLabels.holdColor(lv.name), GymPresentation.gradeRange(lv.gradeFrom, lv.gradeTo), parseHex(lv.hex), GymTraining.countOf(blocks, lv.name)) { adjust(lv.name, it) }
        }
        if (scale == null) GymAscentKeys.GRID_GRADES.forEachIndexed { i, g ->
            if (i > 0) MenuLine()
            BlockRow(g.uppercase(), null, gradeBarColor(g), GymTraining.countOf(blocks, g)) { adjust(g, it) }
        }
    }
    // Lo apuntado con otra escala (la sala la cambió) también se ve y se puede quitar.
    val others = blocks.filter { a -> known.none { it.equals(a.key, ignoreCase = true) } }
    if (others.isNotEmpty()) MenuCard {
        others.forEachIndexed { i, a ->
            if (i > 0) MenuLine()
            BlockRow(CatalogLabels.holdColor(a.key), null, MaterialTheme.colorScheme.onSurfaceVariant, a.count) { adjust(a.key, it) }
        }
    }
}

@Composable
private fun BlockRow(label: String, detail: String?, color: Color, count: Int, onDelta: (Int) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 52.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
) {
    Box(Modifier.size(24.dp).background(color, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
    TwoLines(label, detail.orEmpty(), Modifier.weight(1f))
    CountStepper("$count", label, count > 0, { onDelta(-1) }) { onDelta(1) }
}

@Composable
internal fun RouteFields(d: RouteDraft) {
    FieldTitle(stringResource(R.string.bd_grade))
    GradeGrid(d.grades) { d.grades = GymAscentKeys.toggleGrade(d.grades, it) }
    FieldTitle(stringResource(R.string.wk_how))
    Choices {
        ChoicePill(stringResource(R.string.gym_style_partner), d.style == RouteStyle.PARTNER, { d.style = RouteStyle.PARTNER })
        ChoicePill(stringResource(R.string.gym_style_solo), d.style == RouteStyle.SOLO, { d.style = RouteStyle.SOLO })
    }
    Choices {
        ChoicePill(stringResource(R.string.gym_flow_sent), !d.project, { d.project = false })
        ChoicePill(stringResource(R.string.gym_flow_project), d.project, { d.project = true })
    }
}

/** Todo lo de un bloque de board. [fixed] = el tablero no se elige (se viene de él). */
@Composable
internal fun BoardFields(d: BoardDraft, vm: WorkoutViewModel, suggestions: List<BoardProblemSuggestion>, fixed: Boolean = false) {
    if (!fixed) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BoardKind.selectable.forEach { b -> BoardChoice(b, b == d.board, Modifier.weight(1f)) { d.choose(b); vm.onNameChanged(b, d.name) } }
    }
    SheetField(d.name, { d.name = it.take(BoardProblems.MAX_NAME); vm.onNameChanged(d.board, d.name) }, stringResource(R.string.wk_board_name), Modifier.fillMaxWidth(), onCard = true, properName = true)
    if (d.name.isNotBlank() && suggestions.isNotEmpty()) MenuCard {
        suggestions.forEachIndexed { i, s ->
            if (i > 0) MenuLine()
            Suggestion(s) { d.use(s); vm.clearSuggestions() }
        }
    }
    val tilts = BoardAngles.anglesFor(d.board)
    if (tilts.isNotEmpty()) {
        FieldTitle(stringResource(R.string.bd_angle))
        Choices { tilts.forEach { a -> ChoicePill("$a°", d.angle == a, { d.tilt(a) }) } }
    }
    FieldTitle(stringResource(R.string.bd_grade))
    GradeGrid(d.grades) { d.grades = GymAscentKeys.toggleGrade(d.grades, it) }
    HowSection(StyleAttempts(flash = Attempts.isFlash(d.attempts), attempts = d.attempts), withOnsight = false) { d.attempts = if (it.flash) Attempts.FLASH else it.attempts }
    MenuCard {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
            val label = stringResource(R.string.wk_reps)
            TwoLines(label, "", Modifier.weight(1f))
            CountStepper("×${d.reps}", label, d.reps > 1, { d.reps = BoardProblemRepeats.clampReps(d.reps - 1) }) { d.reps = BoardProblemRepeats.clampReps(d.reps + 1) }
        }
    }
}

@Composable
private fun BoardChoice(b: BoardKind, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.clip(shape).background(MaterialTheme.colorScheme.surface).border(2.dp, if (selected) MaterialTheme.colorScheme.primary else Color.Transparent, shape)
            .selectable(selected, role = Role.RadioButton, onClick = onClick).padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        BoardLogo(b, 36.dp)
        Text(boardName(b), color = MaterialTheme.colorScheme.onBackground, maxLines = 1, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp))
    }
}

@Composable
private fun Suggestion(s: BoardProblemSuggestion, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 50.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
) {
    GradePill(s.grade)
    TwoLines(s.name, listOfNotNull(s.angle?.let { "$it°" }, stringResource(R.string.gym_board_suggest_people, s.count)).joinToString(" · "), Modifier.weight(1f))
}

@Composable
internal fun FieldTitle(text: String) = Text(
    text, Modifier.fillMaxWidth().padding(top = 6.dp), color = MaterialTheme.colorScheme.onBackground,
    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Choices(content: @Composable () -> Unit) =
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }

private const val GRADES_PER_ROW = 7

/** Todos los grados en su color; se elige uno, o dos seguidos para un grado doble (6b+/6c). */
@Composable
private fun GradeGrid(selected: List<String>, onTap: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    GymAscentKeys.GRID_GRADES.chunked(GRADES_PER_ROW).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            row.forEach { g -> GradeCell(g, g in selected, Modifier.weight(1f)) { onTap(g) } }
            repeat(GRADES_PER_ROW - row.size) { Box(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun GradeCell(grade: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val ink = MaterialTheme.colorScheme.onBackground
    val inside = MaterialTheme.colorScheme.background
    Box(
        modifier.heightIn(min = 40.dp).clip(shape).background(gradeBarColor(grade)).then(if (selected) Modifier.border(3.dp, ink, shape).border(5.dp, inside, shape) else Modifier)
            .selectable(selected, role = Role.Checkbox, onClick = onClick).padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            grade.uppercase(), color = if (gradeChipStyle(grade).dark) Color(0xFF1C1C1A) else Color.White, maxLines = 1, softWrap = false,
            style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 13.sp, platformStyle = NoFontPadding)
        )
    }
}

/** Lo apuntado de vías o de boards; la papelera lo quita. */
@Composable
internal fun AddedCard(items: List<GymAscent>, log: BoardLog, adjust: (String, Int) -> Unit) {
    if (items.isEmpty()) return
    val names = BoardProblems.namesByKey(items, log.problems)
    val count = items.sumOf { it.count }
    Column {
        MenuTitle(pluralStringResource(R.plurals.wk_added, count, count))
        MenuCard {
            items.forEachIndexed { i, a ->
                if (i > 0) MenuLine()
                AddedRow(a, names[a.key].orEmpty()) { adjust(a.key, -a.count) }
            }
        }
    }
}

@Composable
private fun AddedRow(a: GymAscent, names: List<String>, onRemove: () -> Unit) {
    val (grade, title, detail) = describe(a.key)
    val named = BoardProblemRepeats.groupNames(names).map { (n, c) -> if (c > 1) "$n ×$c" else n }
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        GradePill(grade)
        TwoLines(if (a.count > 1) "$title ×${a.count}" else title, (listOf(detail) + named).joinToString(" · "), Modifier.weight(1f))
        IconButton(onRemove) { Icon(CumbreIcons.Trash, stringResource(R.string.wk_remove, title), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun describe(key: String): Triple<String?, String, String> = when (val k = GymAscentKeys.parse(key)) {
    is AscentKey.Board -> Triple(k.grade, boardName(k.board), k.angle?.let { "$it°" } ?: stringResource(R.string.gym_board_no_angle))
    is AscentKey.Route -> Triple(
        k.grade, stringResource(R.string.wk_route),
        "${stringResource(if (k.project) R.string.gym_flow_project else R.string.gym_flow_sent)} · ${stringResource(if (k.style == RouteStyle.PARTNER) R.string.gym_style_partner else R.string.gym_style_solo)}"
    )
    is AscentKey.Block -> Triple(null, CatalogLabels.holdColor(key), "")
}
