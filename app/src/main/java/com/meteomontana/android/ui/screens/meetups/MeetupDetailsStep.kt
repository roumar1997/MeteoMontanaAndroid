package com.meteomontana.android.ui.screens.meetups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.MeetupDraft
import com.meteomontana.android.domain.model.MeetupGearItem
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.meetups.gearLabelRes
import com.meteomontana.android.ui.screens.PageCard

/** Paso 2 de 3: qué se hace, de qué grado y cuánta gente se busca. Todo es opcional. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MeetupDetailsStep(draft: MeetupDraft, onDraft: (MeetupDraft) -> Unit) {
    WizardQuestion(stringResource(R.string.mw_step2_q))
    PageCard(stringResource(R.string.mw_modality_both)) {
        Pills {
            ChoicePill(stringResource(R.string.mw_boulder_title), draft.hasBoulder, { onDraft(draft.toggleBoulder()) })
            ChoicePill(stringResource(R.string.mw_route_title), draft.hasRoute, { onDraft(draft.toggleRoute()) })
        }
    }
    val range = gradeRange(draft.gradeMin, draft.gradeMax)
    PageCard(listOfNotNull(stringResource(R.string.mw_grade_group), range).joinToString(" · ")) {
        Pills { MeetupDraft.GRADE_LADDER.forEach { g -> ChoicePill(g.uppercase(), draft.isGradeSelected(g), { onDraft(draft.toggleGrade(g)) }) } }
        SheetNote(stringResource(R.string.fl_meetup_grade_hint))
    }
    PageCard(stringResource(R.string.mw_partners_q)) {
        StepperRow(
            pluralStringResource(R.plurals.mw_people, draft.partners), draft.partners,
            onMinus = { onDraft(draft.withPartners(draft.partners - 1)) }.takeIf { draft.partners > MeetupDraft.MIN_PARTNERS },
            onPlus = { onDraft(draft.withPartners(draft.partners + 1)) }.takeIf { draft.partners < MeetupDraft.MAX_PARTNERS }
        )
        Pills { ChoicePill(stringResource(R.string.create_meetup_rope_team), draft.isRopeTeam, { onDraft(draft.toggleRopeTeam()) }) }
        if (draft.isRopeTeam) SheetNote(stringResource(R.string.mw_rope_team_hint))
    }
}

/** Material mínimo: se marca lo que hace falta y, si se cuenta, cuánto. Solo sale lo que tiene sentido en ese sitio. */
@Composable
internal fun MeetupGearPicker(draft: MeetupDraft, onDraft: (MeetupDraft) -> Unit) {
    val items = MeetupGearItem.forPlace(draft.discipline, draft.placeIsGym)
    if (items.isEmpty()) return
    PageCard(stringResource(R.string.mw_gear_tap)) {
        Pills { items.forEach { item -> ChoicePill(stringResource(gearLabelRes(item)), item in draft.gear, { onDraft(draft.toggleGear(item)) }) } }
        items.filter { MeetupGearItem.hasQuantity(it) }.forEach { item ->
            val qty = draft.gear[item] ?: return@forEach
            StepperRow(
                stringResource(gearLabelRes(item)), qty, onMinus = { onDraft(draft.withGearQty(item, qty - 1)) }.takeIf { qty > 1 },
                onPlus = { onDraft(draft.withGearQty(item, qty + 1)) }.takeIf { qty < MeetupGearItem.MAX_QTY }
            )
        }
    }
}

/** Píldoras que saltan de línea cuando no caben. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun Pills(content: @Composable () -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
