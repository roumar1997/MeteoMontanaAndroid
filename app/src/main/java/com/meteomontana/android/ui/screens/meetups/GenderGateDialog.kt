package com.meteomontana.android.ui.screens.meetups


import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton

/** Una quedada no mixta pide decir el género en el perfil: se explica y se lleva directamente a editarlo. */
@Composable
fun GenderGateDialog(onEditProfile: () -> Unit, onDismiss: () -> Unit) = FloatingSheet(
    stringResource(R.string.gender_gate_dialog_quedadas_no_mixto), onDismiss,
    footer = { WideButton(stringResource(R.string.gender_gate_dialog_v2_editar_perfil), { onDismiss(); onEditProfile() }, Modifier.fillMaxWidth()) }
) { SheetNote(stringResource(R.string.gender_gate_dialog_v2_las_quedadas_no_mixto_son)) }
