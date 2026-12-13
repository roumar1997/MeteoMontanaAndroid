package com.meteomontana.android.ui.components

import android.content.Context

/** Lo usa el "Volver a ver las pistas" del perfil: el "? AYUDA" vuelve a parpadear y la guía de Escuelas sale sola otra vez. */
fun resetAllHints(context: Context) {
    com.meteomontana.android.ui.guide.GuideController.resetAll(com.meteomontana.android.ui.guide.SharedGuidePrefs(context))
}
