package com.meteomontana.android.ui.screens.schools.explore

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.People
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.HelpSheet
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingAction
import com.meteomontana.android.ui.components.floating.FloatingHeader
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.components.floating.floatingBar
import com.meteomontana.android.ui.components.rememberKeyboardDismisser
import com.meteomontana.android.ui.guide.LocalGuideController
import com.meteomontana.android.ui.guide.pulseRing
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
fun SchoolsFloatingHeader(actions: SchoolsHeaderActions, unread: Long, chatUnread: Long) {
    FloatingHeader {
        val icon = Modifier.weight(1f)
        FloatingHeaderIcon(Icons.Outlined.People, stringResource(R.string.search_users_title), actions.onPeople, icon)
        FloatingHeaderIcon(Icons.Outlined.Forum, stringResource(R.string.chat_title), actions.onChats, icon, badge = chatUnread)
        ThemeIcon(icon)
        FloatingHeaderIcon(Icons.Outlined.Notifications, stringResource(R.string.notifications_title), actions.onNotifications, icon, badge = unread)
        HelpIcon("schools", icon)
        FloatingAction(stringResource(R.string.bar_contribute), Icons.Filled.PhotoCamera, actions.onContribute, fontFamily = Mono)
    }
}

@Composable
private fun ThemeIcon(modifier: Modifier) {
    val vm: ThemeToggleViewModel = hiltViewModel()
    val mode by vm.mode.collectAsStateWithLifecycle()
    val dark = mode == ThemeMode.DARK || (mode == ThemeMode.SYSTEM && androidx.compose.foundation.isSystemInDarkTheme())
    FloatingHeaderIcon(if (dark) Icons.Outlined.LightMode else Icons.Outlined.DarkMode, stringResource(R.string.a11y_toggle_theme), vm::toggle, modifier)
}

/** «?»: lanza la guía de la pantalla y late las primeras visitas; si no hay guía que enseñar, abre la ayuda escrita. */
@Composable
fun HelpIcon(topic: String, modifier: Modifier = Modifier) {
    val guides = LocalGuideController.current
    var pulsing by remember { mutableStateOf(false) }
    var helpOpen by remember { mutableStateOf(false) }
    LaunchedEffect(topic) { pulsing = guides.registerVisitAndShouldPulse(topic) }
    LaunchedEffect(guides.usedVersion) { if (guides.isUsed(topic)) pulsing = false }
    FloatingHeaderIcon(
        Icons.AutoMirrored.Outlined.HelpOutline, stringResource(R.string.fl_help),
        onClick = { if (!guides.start(topic)) { guides.markUsed(topic); helpOpen = true } },
        modifier = if (pulsing) modifier.pulseRing() else modifier
    )
    if (helpOpen) HelpSheet(topicKey = topic, onDismiss = { helpOpen = false })
}

/** Buscador flotante: misma altura que los botones redondos que lleva al lado. */
@Composable
fun FloatingSearchField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val closeKeyboard = rememberKeyboardDismisser()
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val style = TextStyle(fontFamily = Sans, fontSize = 15.sp, color = MaterialTheme.colorScheme.onBackground)
    Row(
        modifier.floatingBar().defaultMinSize(minHeight = Floating.ControlHeight).padding(start = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(Icons.Outlined.Search, contentDescription = null, tint = muted, modifier = Modifier.size(20.dp))
        BasicTextField(
            value, onChange, Modifier.weight(1f).padding(vertical = 9.dp), singleLine = true, textStyle = style,
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { closeKeyboard() }),
            decorationBox = { field ->
                Box {
                    if (value.isEmpty()) Text(placeholder, style = style, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    field()
                }
            }
        )
        if (value.isEmpty()) Spacer(Modifier.size(6.dp))
        else IconButton(onClick = { onChange("") }, modifier = Modifier.size(Floating.ControlHeight)) {
            Icon(Icons.Outlined.Close, stringResource(com.meteomontana.android.core.ui.R.string.common_close), Modifier.size(18.dp), tint = muted)
        }
    }
}

/** Los siete próximos días, a partes iguales. «Hoy» quita la selección; se pueden juntar hasta cinco. */
@Composable
fun FloatingDaysRow(open: Boolean, selected: Set<Int>, onToggle: (Int) -> Unit, onToday: () -> Unit) {
    AnimatedVisibility(open) {
        val today = remember { LocalDate.now() }
        val letters = remember { CalendarLabels.daysShortMonFirst() }
        Row(Modifier.fillMaxWidth().padding(top = Floating.Gap).floatingBar(RoundedCornerShape(16.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            repeat(7) { i ->
                val day = today.plusDays(i.toLong())
                val iso = day.dayOfWeek.value
                val on = if (selected.isEmpty()) i == 0 else iso in selected
                DayCell(if (i == 0) stringResource(R.string.w_today_caps).lowercase().replaceFirstChar(Char::uppercase) else letters[iso - 1], day.dayOfMonth, on, Modifier.weight(1f)) {
                    if (i == 0 && selected.isNotEmpty() && iso in selected && selected.size == 1) onToday() else onToggle(iso)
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
