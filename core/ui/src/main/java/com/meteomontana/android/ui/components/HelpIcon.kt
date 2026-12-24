package com.meteomontana.android.ui.components

import com.meteomontana.android.ui.icons.CumbreIcons
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.ui.components.floating.FloatingHeaderIcon
import com.meteomontana.android.ui.guide.LocalGuideController
import com.meteomontana.android.ui.guide.pulseRing
import com.meteomontana.android.core.ui.R

/** «?»: lanza la guía de la pantalla y late las primeras visitas; si no hay guía que enseñar, o aquí no está lo que señala ([guided] = false), abre la ayuda escrita. */
@Composable
fun HelpIcon(topic: String, modifier: Modifier = Modifier, guided: Boolean = true) {
    val guides = LocalGuideController.current
    var pulsing by remember { mutableStateOf(false) }
    var helpOpen by remember { mutableStateOf(false) }
    LaunchedEffect(topic) { pulsing = guides.registerVisitAndShouldPulse(topic) }
    LaunchedEffect(guides.usedVersion) { if (guides.isUsed(topic)) pulsing = false }
    FloatingHeaderIcon(
        CumbreIcons.Help, stringResource(R.string.fl_help),
        onClick = { if (!guided || !guides.start(topic)) { guides.markUsed(topic); helpOpen = true } },
        modifier = if (pulsing) modifier.pulseRing() else modifier
    )
    if (helpOpen) HelpSheet(topicKey = topic, onDismiss = { helpOpen = false })
}
