package com.meteomontana.android.ui.screens.meetups

import com.meteomontana.android.domain.model.MeetupGearItem
import com.meteomontana.android.ui.components.floating.SheetField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.MeetupDraft
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.meetups.formatWeekday
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.theme.Sans

private const val MAX_MESSAGE = 300

/** Paso 3 de 3: material, mensaje, quién puede ir, nombre y foto; al final, cómo queda. */
@Composable
internal fun MeetupFinalStep(
    draft: MeetupDraft, onDraft: (MeetupDraft) -> Unit, uploadingPhoto: Boolean, onPickPhoto: () -> Unit, defaultName: String
) {
    WizardQuestion(stringResource(if (MeetupGearItem.forPlace(draft.discipline, draft.placeIsGym).isEmpty()) R.string.mw_step3_details else R.string.mw_step3_q))
    MeetupGearPicker(draft, onDraft)
    PageCard(stringResource(R.string.mw_who_joins)) {
        Pills {
            listOf(
                "OPEN" to R.string.create_meetup_privacy_open, "FOLLOWERS" to R.string.create_meetup_privacy_followers, "WOMEN" to R.string.create_meetup_privacy_women
            ).forEach { (key, label) -> ChoicePill(stringResource(label), draft.privacy == key, { onDraft(draft.copy(privacy = key)) }) }
        }
        val who = when (draft.privacy) {
            "FOLLOWERS" -> R.string.mw_privacy_followers_sub
            "WOMEN" -> R.string.mw_privacy_women_sub
            else -> R.string.mw_privacy_open_sub
        }
        SheetNote(stringResource(who))
    }
    PageCard(stringResource(R.string.mw_message)) {
        SheetField(
            draft.description.orEmpty(), { onDraft(draft.copy(description = it.take(MAX_MESSAGE).ifBlank { null })) }, stringResource(R.string.mw_message_hint),
            maxLines = 5
        )
    }
    PageCard(stringResource(R.string.mw_name_label)) {
        SheetField(draft.name, { onDraft(draft.copy(name = it)) }, defaultName, Modifier.testTag("meetup_name"))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            draft.photoUrl?.let {
                AsyncImage(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.size(58.dp).clip(RoundedCornerShape(14.dp)))
            }
            WideButton(
                stringResource(if (draft.photoUrl == null) R.string.mw_photo_add else R.string.mw_photo_change), onPickPhoto, Modifier.weight(1f),
                WideButtonLook.Soft, enabled = !uploadingPhoto, icon = CumbreIcons.Camera
            )
            if (uploadingPhoto) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        }
    }
    MeetupSummaryCard(draft)
}

/** Lo que se va a crear, en dos líneas. */
@Composable
private fun MeetupSummaryCard(draft: MeetupDraft) = PageCard(stringResource(R.string.mw_summary)) {
    val days = draft.days.sorted().map { formatWeekday(it) }.joinToString(", ")
    Text(
        listOf(draft.placeName, days).filter { it.isNotBlank() }.joinToString(" · "), Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onBackground,
        fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp
    )
    val people = "${draft.partners} ${pluralStringResource(R.plurals.mw_people, draft.partners)}"
    SheetNote(listOfNotNull(draft.discipline?.let { disciplineLabel(it) }, people, gradeRange(draft.gradeMin, draft.gradeMax)).joinToString(" · "))
}
