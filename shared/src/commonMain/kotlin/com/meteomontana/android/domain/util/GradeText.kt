package com.meteomontana.android.domain.util

/** El grado escrito siempre igual («6B+»). En el servidor los hay en mayúscula y en minúscula: sin esto, el mismo grado sale dos veces y los filtros se saltan vías. */
fun gradeText(raw: String?): String? = raw?.trim()?.uppercase()?.ifEmpty { null }
