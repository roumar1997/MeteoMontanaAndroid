package com.meteomontana.android.ui.screens.profile

import com.meteomontana.android.ui.theme.onSoftTerraColor
import com.meteomontana.android.ui.theme.softTerraColor
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.usecase.journal.GoalProgress
import com.meteomontana.android.domain.usecase.journal.YearGoal
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.components.okColor
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.terraFillColor

private val GOAL_GRADES = listOf("5", "6", "7", "8").flatMap { n -> listOf("a", "a+", "b", "b+", "c", "c+").map { n + it } }
private const val ASCENTS_STEP = 10
private const val DAYS_STEP = 5
private const val MAX_ASCENTS = 10_000
private const val MAX_DAYS = 366

/** El objetivo del año: grado, ascensiones y días de roca. Todo opcional; se guarda solo. */
@Composable
internal fun YearGoalScreen(onBack: () -> Unit, vm: YearGoalViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.load() }
    val goal = state.goal ?: YearGoal(state.year, null, null, null, null)
    // Sin ninguna meta puesta no hay objetivo que guardar.
    fun change(next: YearGoal) = if (next.grade == null && next.ascents == null && next.days == null) vm.remove() else vm.change(next)
    FloatingPage(stringResource(R.string.pf_goal_title, state.year), onBack) {
        if (!state.loaded) {
            PageNote(stringResource(if (state.failed) R.string.pf_action_failed else R.string.pf_loading))
            return@FloatingPage
        }
        state.progress?.let { p -> PageCard(stringResource(R.string.pf_goal_so_far)) { GoalLines(p) } }
        GoalGrade(goal, ::change)
        PageCard {
            Stepper(stringResource(R.string.goal_ascents), goal.ascents, ASCENTS_STEP, MAX_ASCENTS) { change(goal.copy(ascents = it)) }
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Stepper(stringResource(R.string.goal_days), goal.days, DAYS_STEP, MAX_DAYS) { change(goal.copy(days = it)) }
        }
        PageNote(stringResource(if (state.failed) R.string.pf_action_failed else R.string.pf_saves_itself))
        if (state.goal != null) WideButton(stringResource(R.string.pf_goal_remove), vm::remove, Modifier.fillMaxWidth(), look = WideButtonLook.Danger)
    }
}

@Composable
private fun GoalGrade(goal: YearGoal, onChange: (YearGoal) -> Unit) = PageCard(stringResource(R.string.pf_goal_grade)) {
    val discipline = goal.discipline ?: BOULDER
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(BOULDER to R.string.pf_boulders, ROUTE to R.string.pf_routes).forEach { (d, label) ->
            ChoicePill(stringResource(label), discipline == d, { if (goal.grade != null) onChange(goal.copy(discipline = d)) else onChange(goal.copy(discipline = d, grade = GOAL_GRADES[START_GRADE])) })
        }
    }
    val scroll = rememberScrollState()
    LaunchedEffect(scroll.maxValue) {
        val at = GOAL_GRADES.indexOf(goal.grade).takeIf { it >= 0 } ?: START_GRADE
        if (scroll.maxValue in 1 until Int.MAX_VALUE) scroll.scrollTo((scroll.maxValue * at / GOAL_GRADES.size))
    }
    Row(Modifier.horizontalScroll(scroll).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        GOAL_GRADES.forEach { g ->
            val on = goal.grade == g
            Box(
                Modifier.clip(CircleShape).then(if (on) Modifier.border(2.dp, terraFillColor(), CircleShape) else Modifier)
                    .clickable(role = Role.Button) { onChange(if (on) goal.copy(grade = null, discipline = null) else goal.copy(grade = g, discipline = discipline)) }
                    .semantics { selected = on }.padding(6.dp)
            ) { GradePill(g, large = true) }
        }
    }
}

/** «7a»: por donde se abre la fila de grados cuando aún no hay ninguno elegido. */
private const val START_GRADE = 12

@Composable
private fun Stepper(label: String, value: Int?, step: Int, max: Int, onChange: (Int?) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
) {
    Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
    CountStepper(value?.toString() ?: "—", label, canLess = value != null, onLess = { onChange(((value ?: 0) - step).takeIf { it > 0 }) }, onMore = { onChange(((value ?: 0) + step).coerceAtMost(max)) })
}

/** «−  3  +». */
@Composable
internal fun CountStepper(value: String, label: String, canLess: Boolean, onLess: () -> Unit, onMore: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    StepButton(CumbreIcons.Minus, stringResource(R.string.pf_less, label), canLess, onLess)
    Text(
        value, Modifier.widthIn(min = 40.dp), color = MaterialTheme.colorScheme.onBackground,
        style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 16.sp, textAlign = TextAlign.Center)
    )
    StepButton(CumbreIcons.Plus, stringResource(R.string.pf_more, label), true, onMore)
}

@Composable
private fun StepButton(icon: ImageVector, description: String, enabled: Boolean, onClick: () -> Unit) = Box(
    Modifier.minimumInteractiveComponentSize().size(36.dp).alpha(if (enabled) 1f else 0.4f).clip(CircleShape).background(softTerraColor())
        .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center
) { Icon(icon, description, Modifier.size(18.dp), tint = onSoftTerraColor()) }

/** Cómo va: el grado y cada meta con su barra. */
@Composable
internal fun GoalLines(p: GoalProgress) = Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
    p.goal.grade?.let { target ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(if (p.goal.discipline == ROUTE) R.string.goal_grade_route else R.string.goal_grade_boulder), Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = goalText()
            )
            GradePill(target)
            Text(
                if (p.gradeReached) stringResource(R.string.pf_goal_done) else p.maxGradeThisYear?.let { stringResource(R.string.goal_now, it.uppercase()) } ?: "—",
                color = if (p.gradeReached) okColor() else MaterialTheme.colorScheme.onSurfaceVariant, style = goalText()
            )
        }
    }
    p.goal.ascents?.let { GoalBar(stringResource(R.string.goal_ascents), p.ascentsDone, it) }
    p.goal.days?.let { GoalBar(stringResource(R.string.goal_days), p.daysDone, it) }
}

@Composable
private fun GoalBar(label: String, done: Int, target: Int) = Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
    val color = if (done >= target) okColor() else MaterialTheme.colorScheme.onSurfaceVariant
    Row {
        Text(label, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant, style = goalText())
        Text(stringResource(R.string.pf_goal_of, done, target), color = color, style = goalText().copy(fontWeight = FontWeight.Bold))
    }
    ShareBar(done, target, if (done >= target) okColor() else terraFillColor(), Modifier.fillMaxWidth().clip(CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape))
}

private fun goalText() = TextStyle(fontFamily = Sans, fontSize = 13.sp)

/** Una línea gris centrada debajo de las tarjetas. */
@Composable
internal fun PageNote(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = TextStyle(fontFamily = Sans, fontSize = 13.5.sp, lineHeight = 18.sp, textAlign = TextAlign.Center)
)
