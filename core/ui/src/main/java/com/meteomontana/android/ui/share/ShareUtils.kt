package com.meteomontana.android.ui.share

import com.meteomontana.android.util.AppText
import com.meteomontana.android.domain.util.MeetupShareText
import android.content.Context
import android.content.Intent
import com.meteomontana.android.core.ui.R

/** Invita a una quedada: el mismo mensaje en Android y en iOS ([MeetupShareText]). */
fun shareMeetup(context: Context, name: String, place: String?, days: List<String>, inviteLink: String?) = shareText(
    context, MeetupShareText.of(name, place, days, inviteLink, AppText.lang()), context.getString(R.string.share_utils_v3_compartir_quedada)
)

private fun shareText(context: Context, text: String, title: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, title))
}

/**
 * P7: base de los enlaces compartidos SEGUN EL BUILD. El debug apunta a
 * staging (donde viven tus datos de prueba); release sigue en prod. OJO:
 * abrir la app directa desde el enlace (App Links) solo funciona con el
 * dominio de prod — en staging se abre la landing web, que es lo esperado.
 */
fun shareBaseUrl(): String =
    if (com.meteomontana.android.util.AppBuild.isDebug)
        "https://meteomontanaapi-staging.up.railway.app"
    else "https://api.climbingteams.com"
