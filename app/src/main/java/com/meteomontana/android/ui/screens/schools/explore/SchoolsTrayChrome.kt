package com.meteomontana.android.ui.screens.schools.explore

import com.meteomontana.android.ui.components.HelpIcon
import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingAction
import com.meteomontana.android.ui.components.floating.FloatingHeader
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.floatingBar
import com.meteomontana.android.ui.screens.schools.ThemeToggleViewModel
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.ThemeMode
import com.meteomontana.android.ui.theme.terraFillColor
import com.meteomontana.android.util.CalendarLabels
import java.time.LocalDate

// Lo que flota sobre el mapa de Escuelas: cabecera, buscador y tira de días.

/** A dónde lleva cada botón de la cabecera. */
data class SchoolsHeaderActions(
    val onPeople: () -> Unit,
    val onChats: () -> Unit,
    val onNotifications: () -> Unit,
    val onContribute: () -> Unit
)

@Composable
fun SchoolsFloatingHeader(actions: SchoolsHeaderActions, unread: Long, chatUnread: Long, tab: SchoolsTab) {
    FloatingHeader {
        val icon = Modifier.weight(1f)
        FloatingHeaderIcon(CumbreIcons.People, stringResource(R.string.search_users_title), actions.onPeople, icon)
        FloatingHeaderIcon(CumbreIcons.Bubbles, stringResource(R.string.chat_title), actions.onChats, icon, badge = chatUnread)
        ThemeIcon(icon)
        FloatingHeaderIcon(CumbreIcons.Bell, stringResource(R.string.notifications_title), actions.onNotifications, icon, badge = unread)
        // La guía señala las tarjetas de las escuelas: en las otras pestañas, la ayuda escrita, que las explica todas.
        HelpIcon("schools", icon, guided = tab == SchoolsTab.SCHOOLS)
        FloatingAction(stringResource(R.string.bar_contribute), CumbreIcons.Camera, actions.onContribute, fontFamily = Mono)
    }
}

@Composable
private fun ThemeIcon(modifier: Modifier) {
    val vm: ThemeToggleViewModel = hiltViewModel()
    val mode by vm.mode.collectAsStateWithLifecycle()
    val dark = mode == ThemeMode.DARK || (mode == ThemeMode.SYSTEM && androidx.compose.foundation.isSystemInDarkTheme())
    FloatingHeaderIcon(if (dark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode, stringResource(R.string.a11y_toggle_theme), vm::toggle, modifier)
}

/** Los siete próximos días, a partes iguales. «Hoy» quita la selección; se pueden juntar hasta cinco. */
@Composable
fun FloatingDaysRow(open: Boolean, selected: Set<String>, onToggle: (String) -> Unit, onToday: () -> Unit) {
    AnimatedVisibility(open) {
        // Sin recordarlo: la app puede llevar abierta desde ayer.
        val today = LocalDate.now()
        val letters = remember { CalendarLabels.daysShortMonFirst() }
        Row(Modifier.fillMaxWidth().padding(top = Floating.Gap).floatingBar(RoundedCornerShape(16.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(7) { i ->
                val day = today.plusDays(i.toLong())
                val iso = day.toString()
                val on = if (selected.isEmpty()) i == 0 else iso in selected
                DayCell(if (i == 0) stringResource(R.string.w_today_caps).lowercase().replaceFirstChar(Char::uppercase) else letters[day.dayOfWeek.value - 1], day.dayOfMonth, on, Modifier.weight(1f)) {
                    if (i == 0 && selected == setOf(iso)) onToday() else onToggle(iso)
                }
            }
        }
    }
}

@Composable
private fun DayCell(name: String, number: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val fg = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.clip(RoundedCornerShape(12.dp)).background(if (on) terraFillColor() else Color.Transparent)
            .selectable(on, onClick = onClick).defaultMinSize(minHeight = 44.dp).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
    ) {
        Text(name, color = fg, fontFamily = Sans, fontSize = 11.sp, maxLines = 1, lineHeight = 14.sp)
        Text("$number", color = fg, fontFamily = Mono, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, lineHeight = 18.sp)
    }
}
