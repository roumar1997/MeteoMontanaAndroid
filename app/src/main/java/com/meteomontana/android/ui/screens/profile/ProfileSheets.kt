package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.util.ClimbedSchool
import com.meteomontana.android.ui.components.GradePill
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import com.meteomontana.android.ui.theme.Sans

/** Lo que hay en el círculo tocado: una escuela, o la lista si están todas en el mismo sitio. */
@Composable
internal fun SchoolsHereSheet(m: ProfilePageModel, schools: List<ClimbedSchool>, go: (Destination) -> Unit, onDismiss: () -> Unit) {
    var school by remember(schools) { mutableStateOf(schools.singleOrNull()) }
    val s = school
    if (s == null) FloatingSheet(stringResource(R.string.pf_schools_here, schools.size), onDismiss) {
        schools.forEachIndexed { i, one ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { school = one }.heightIn(min = 54.dp).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically
            ) {
                TwoLines(one.name, pluralStringResource(R.plurals.pf_ascents_count, one.ascents, one.ascents), Modifier.weight(1f))
                GradePill(one.maxGrade)
            }
        }
    } else FloatingSheet(s.name, onDismiss) {
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            GradePill(s.maxGrade, large = true)
            TwoLines(
                pluralStringResource(R.plurals.pf_ascents_count, s.ascents, s.ascents),
                s.maxGrade?.let { stringResource(if (m.person.own) R.string.pf_max_here_own else R.string.pf_max_here_other, it.uppercase()) }.orEmpty(), Modifier.weight(1f)
            )
        }
        SheetAction(CumbreIcons.List, stringResource(if (m.person.own) R.string.pf_ascents_here_own else R.string.pf_ascents_here_other), {
            onDismiss(); go(Destination.JournalSectors(s.name, m.person.uidOrNull))
        })
        SheetAction(CumbreIcons.Mountain, stringResource(R.string.pf_open_school), { onDismiss(); go(Destination.SchoolDetail(s.id)) })
    }
}

/** Perfil privado de alguien a quien no se sigue, o de alguien a quien tengo bloqueado. */
@Composable
internal fun LockedCard(blocked: Boolean = false) = Column(
    Modifier.fillMaxWidth().floatingCard().padding(horizontal = 18.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(8.dp)
) {
    Icon(CumbreIcons.Lock, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(28.dp))
    Text(stringResource(if (blocked) R.string.pf_blocked else R.string.pf_private), style = rowTitle(18))
    Text(
        stringResource(if (blocked) R.string.pf_blocked_note else R.string.pf_private_note), color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
    )
}
