package com.meteomontana.android.ui.components

import com.meteomontana.android.ui.theme.onSoftTerraColor
import com.meteomontana.android.ui.theme.softTerraColor
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.help.HelpItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalConfiguration
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.SheetField
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.util.AppText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.ViewColumn
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.meteomontana.android.help.HelpCatalog
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.core.ui.R

/**
 * Botón de ayuda de una pantalla. [topicKey] = clave del [HelpCatalog] y de la guía ("schools", "detail", "profile"…).
 *
 * Por defecto es la píldora "? AYUDA" (la misma en todas las pantallas): abre la GUÍA de la pantalla (foco sobre sus
 * elementos) y, si esa pantalla aún no tiene guía, la hoja de ayuda de texto de siempre. [compact] = solo el "?" en
 * un IconButton, para cabeceras donde la píldora no cabe todavía.
 */
@Composable
fun HelpButton(topicKey: String, modifier: Modifier = Modifier, compact: Boolean = false, tint: androidx.compose.ui.graphics.Color? = null) {
    var open by remember { mutableStateOf(false) }
    val guides = com.meteomontana.android.ui.guide.LocalGuideController.current
    val onClick = {
        if (!guides.start(topicKey)) {
            guides.markUsed(topicKey)
            open = true
        }
    }
    if (compact) {
        IconButton(onClick = onClick, modifier = modifier) {
            Icon(
                CumbreIcons.Help,
                contentDescription = stringResource(R.string.help_sheet_v2_ayuda_2),
                tint = tint ?: MaterialTheme.colorScheme.onBackground
            )
        }
    } else {
        com.meteomontana.android.ui.guide.GuidePill(topicKey, modifier.padding(horizontal = 4.dp), onClick)
    }
    if (open) HelpSheet(topicKey = topicKey, onDismiss = { open = false })
}

private fun helpIcon(name: String): ImageVector = when (name) {
    "filter" -> CumbreIcons.Sliders
    "calendar" -> CumbreIcons.Calendar
    "star" -> Icons.Outlined.Star
    "compare" -> Icons.Outlined.CompareArrows
    "map" -> CumbreIcons.Map
    "plus" -> CumbreIcons.PlusCircle
    "clock" -> CumbreIcons.Clock
    "download" -> CumbreIcons.Download
    "tick" -> CumbreIcons.CheckCircle
    "edit" -> CumbreIcons.Pencil
    "wall" -> Icons.Outlined.ViewColumn
    "book" -> Icons.AutoMirrored.Outlined.MenuBook
    "person" -> CumbreIcons.People
    "bell" -> CumbreIcons.Bell
    "chat" -> CumbreIcons.Bubble
    "reply" -> CumbreIcons.Reply
    "wifioff" -> Icons.Outlined.CloudOff
    "camera" -> CumbreIcons.Camera
    else -> CumbreIcons.Info
}

/** Hoja de ayuda de una pantalla: de qué va, qué se puede hacer en ella y cómo avisarnos de un fallo o una idea. */
@Composable
fun HelpSheet(topicKey: String, onDismiss: () -> Unit) {
    val topic = HelpCatalog.byKey(topicKey, LocalConfiguration.current.locales[0].language, com.meteomontana.android.ui.guide.NOT_YET_ON_ANDROID) ?: return
    val context = LocalContext.current
    var suggesting by remember { mutableStateOf(false) }
    FloatingSheet(topic.title, onDismiss, subtitle = topic.intro) {
        topic.items.forEach { HelpRow(it) }
        HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outline)
        SheetAction(Icons.Outlined.Feedback, stringResource(R.string.help_sheet_v2_sugerir_algo_reportar_un_fallo), { suggesting = true })
        SheetAction(CumbreIcons.Undo, stringResource(R.string.profile_show_hints), {
            resetAllHints(context)
            android.widget.Toast.makeText(context, AppText.get(R.string.help_sheet_v3_pistas_reactivadas_vuelve_a_cada), android.widget.Toast.LENGTH_SHORT).show()
        })
    }
    if (suggesting) SuggestionSheet { suggesting = false }
}

@Composable
private fun HelpRow(item: HelpItem) = Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Box(Modifier.size(38.dp).background(softTerraColor(), CircleShape), contentAlignment = Alignment.Center) {
        Icon(helpIcon(item.icon), null, Modifier.size(20.dp), tint = onSoftTerraColor())
    }
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(item.title, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.5.sp, lineHeight = 20.sp))
        Text(item.body, color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 14.sp, lineHeight = 19.sp))
    }
}

/** Una idea o un fallo, escrito con tus palabras. Si no se puede enviar, lo escrito sigue ahí. */
@Composable
private fun SuggestionSheet(onDismiss: () -> Unit) {
    val vm: SuggestionViewModel = hiltViewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    // Lo enviado antes no cuenta: cada vez se puede escribir otra.
    DisposableEffect(Unit) { vm.reset(); onDispose { vm.reset() } }
    val sent = state == SuggestionSendState.SENT
    FloatingSheet(
        stringResource(R.string.help_sheet_v2_sugerir_algo_o_reportar_un), onDismiss,
        footer = {
            if (sent) WideButton(stringResource(R.string.common_close), onDismiss, Modifier.fillMaxWidth())
            else WideButton(stringResource(R.string.help_sheet_v2_enviar), { vm.send(text) }, Modifier.fillMaxWidth(), enabled = text.isNotBlank() && state != SuggestionSendState.SENDING)
        }
    ) {
        if (sent) { SheetNote(stringResource(R.string.help_sheet_gracias_lo_hemos_recibido)); return@FloatingSheet }
        SheetNote(stringResource(R.string.help_sheet_v2_cuentanos_que_te_gustaria_que))
        SheetField(text, { text = it }, stringResource(R.string.help_sheet_escribe_aqui), Modifier.fillMaxWidth().padding(vertical = 8.dp), maxLines = 8, onCard = false)
        if (state == SuggestionSendState.ERROR) Text(stringResource(R.string.help_sheet_v2_no_se_pudo_enviar_intentalo), color = MaterialTheme.colorScheme.error, fontFamily = Sans, fontSize = 14.sp)
    }
}
