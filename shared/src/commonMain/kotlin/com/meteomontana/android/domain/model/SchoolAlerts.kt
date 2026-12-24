package com.meteomontana.android.domain.model

/** Avisos sobre mis escuelas: [dry] cuando una favorita vuelve a estar seca y [wind] si hay mucho viento el día de una quedada mía. */
data class SchoolAlerts(val dry: Boolean = false, val wind: Boolean = false)
