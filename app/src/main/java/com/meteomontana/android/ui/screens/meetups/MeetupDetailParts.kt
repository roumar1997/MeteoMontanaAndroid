package com.meteomontana.android.ui.screens.meetups

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.detail.stone.SheetField

/** Escribir los detalles de la quedada: hora, punto de encuentro, nivel… */
@Composable
internal fun EditDescriptionSheet(initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(initial) }
    FloatingSheet(stringResource(R.string.meetup_detail_screen_v2_detalles_de_la_quedada), onDismiss, footer = {
        WideButton(stringResource(R.string.fl_save), { onSave(text.trim()) }, Modifier.fillMaxWidth())
    }) { SheetField(text, { text = it }, stringResource(R.string.meetup_detail_screen_v2_material_nivel_punto_de_encuentro), maxLines = 8) }
}

/** Denunciar: se elige el motivo y se manda. */
@Composable
internal fun ReportMeetupSheet(onDismiss: () -> Unit, onReport: (String) -> Unit) = FloatingSheet(
    stringResource(R.string.meetup_detail_screen_v2_denunciar_quedada), onDismiss
) {
    SheetNote(stringResource(R.string.meetup_detail_screen_v2_selecciona_el_motivo))
    listOf(
        "SPAM" to R.string.report_dialog_v3_spam_o_publicidad, "INAPPROPRIATE" to R.string.meetup_detail_report_reason_inappropriate,
        "HARASSMENT" to R.string.meetup_detail_report_reason_harassment, "OTHER" to R.string.report_dialog_v3_otro_motivo
    ).forEach { (code, label) -> SheetAction(CumbreIcons.Flag, stringResource(label), { onReport(code) }) }
}
