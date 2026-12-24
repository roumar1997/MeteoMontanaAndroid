package com.meteomontana.android.ui.screens.schools

import com.meteomontana.android.ui.components.LocalBubbleLift
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.LocalTabBarInset
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.Sans

/** Las escuelas elegidas para comparar (manteniendo pulsada una), encima de las pestañas. Con una sola, dice qué falta. */
@Composable
internal fun CompareBar(selection: Set<String>, onClear: () -> Unit, onCompare: (List<String>) -> Unit, modifier: Modifier = Modifier) {
    // La cabra taparía «Comparar».
    val bubble = LocalBubbleLift.current
    DisposableEffect(Unit) { onDispose { bubble.value = 0.dp } }
    SideEffect { bubble.value = Dp.Unspecified }
    Bar(selection, onClear, onCompare, modifier)
}

@Composable
private fun Bar(selection: Set<String>, onClear: () -> Unit, onCompare: (List<String>) -> Unit, modifier: Modifier) = Row(
    modifier.fillMaxWidth().padding(bottom = LocalTabBarInset.current).padding(horizontal = Floating.Side, vertical = 8.dp).floatingCard()
        .padding(start = 4.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
) {
    FloatingHeaderIcon(CumbreIcons.Close, stringResource(R.string.cmp_cancel), onClear)
    Text(
        pluralStringResource(R.plurals.cmp_selected, selection.size, selection.size), Modifier.weight(1f),
        color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp
    )
    if (selection.size >= 2) WideButton(stringResource(R.string.compare_title), { onCompare(selection.toList()); onClear() })
    else SheetNote(stringResource(R.string.school_list_screen_v2_elige_otra_para_comparar), Modifier.padding(end = 6.dp))
}
