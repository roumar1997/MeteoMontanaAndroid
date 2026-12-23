package com.meteomontana.android.ui.screens.meetups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.HelpIcon
import com.meteomontana.android.ui.components.SkeletonCard
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.FloatingAction
import com.meteomontana.android.ui.components.floating.FloatingHeader
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.shimmer
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.schools.explore.trayItem
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif

/** «Quedadas 5», recargar, avisos, ayuda y crear. */
@Composable
internal fun MeetupsHeader(count: Int, alertOn: Boolean, actions: MeetupsActions, onRefresh: () -> Unit) = FloatingHeader {
    Row(Modifier.weight(1f).padding(start = 13.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.weight(1f, fill = false)) {
            FitText(
                stringResource(R.string.meetups_title), MaterialTheme.colorScheme.onBackground,
                TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            )
        }
        if (count > 0) Text("$count", color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 13.sp, maxLines = 1)
    }
    FloatingHeaderIcon(CumbreIcons.Refresh, stringResource(R.string.meetups_screen_v2_recargar), onRefresh)
    FloatingHeaderIcon(
        if (alertOn) CumbreIcons.Bell else CumbreIcons.BellOff, stringResource(R.string.meetups_screen_v2_configurar_alertas), actions.onAlert,
        Modifier.guideTarget("meetups.alert"), tint = if (alertOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    )
    HelpIcon("meetups")
    FloatingAction(stringResource(R.string.fl_meetups_create), CumbreIcons.Plus, actions.onCreate, Modifier.guideTarget("meetups.create"))
}

/** Sin nada que enseñar: cargando, sin red, sin quedadas o ninguna con esos filtros. */
internal fun LazyListScope.meetupsPlaceholder(
    state: MeetupsUiState, online: Boolean, filtered: Boolean, onRetry: () -> Unit, onClear: () -> Unit, onCreate: () -> Unit
) {
    if (state.isLoading) return repeat(3) { i ->
        trayItem("skeleton-$i", "skeleton") { Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).floatingCard().shimmer()) { SkeletonCard() } }
    }
    trayItem("empty", "state") {
        when {
            state.error != null -> MessageCard(
                stringResource(if (online) R.string.meetups_screen_v2_no_se_pudo_cargar else R.string.meetups_offline), null,
                stringResource(R.string.common_retry), onRetry
            )
            filtered -> MessageCard(stringResource(R.string.meetups_empty_filters), null, stringResource(R.string.fl_filters_clear), onClear)
            else -> MessageCard(
                stringResource(R.string.meetups_empty), stringResource(R.string.meetups_screen_v2_crea_una_para_quedar_a),
                stringResource(R.string.meetups_create), onCreate
            )
        }
    }
}

@Composable
private fun MessageCard(title: String, text: String?, action: String, onAction: () -> Unit) = Column(
    Modifier.fillMaxWidth().floatingCard().padding(horizontal = 20.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp)
) {
    Text(
        title, color = MaterialTheme.colorScheme.onBackground, fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center
    )
    if (text != null) Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 14.sp, textAlign = TextAlign.Center)
    FloatingTextButton(action, Modifier.padding(top = 10.dp), onClick = onAction)
}
