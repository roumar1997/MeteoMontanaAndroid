package com.meteomontana.android.ui.screens.detail


import com.meteomontana.android.util.AppLanguage
import com.meteomontana.android.util.AppText
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton

/** Las fotos para ver una escuela sin cobertura: se ofrecen, se ve cómo bajan y se cuenta si ha faltado alguna. */
@Composable
fun FotosOfflineDialogs(oferta: OfertaFotosOffline?, progreso: Float?, fallidas: Int?, onDescargar: () -> Unit, onRechazar: () -> Unit, onCerrarAviso: () -> Unit) {
    oferta?.let { o ->
        FloatingSheet(
            stringResource(R.string.fotos_offline_dialogs_guardar_tambien_las_fotos), onRechazar,
            footer = { WideButton(stringResource(R.string.fotos_offline_dialogs_v2_descargar), onDescargar, Modifier.fillMaxWidth()) }
        ) { SheetNote(stringResource(R.string.fotos_offline_dialogs_v2_la_escuela_ya_esta_guardada, o.cuantas, enMegas(o.bytesEstimados))) }
    }
    // Cerrar la hoja no para la descarga: se sigue usando la app mientras baja.
    var hidden by remember(progreso == null) { mutableStateOf(false) }
    if (progreso != null && !hidden) progreso.let { p ->
        FloatingSheet(stringResource(R.string.fotos_offline_dialogs_v2_guardando_las_fotos), { hidden = true }) {
            SheetNote(stringResource(R.string.fotos_offline_dialogs_v2_puedes_seguir_usando_la_app))
            LinearProgressIndicator({ p.coerceIn(0f, 1f) }, Modifier.fillMaxWidth().padding(vertical = 12.dp))
            SheetNote("${(p * 100).toInt()} %")
        }
    }
    fallidas?.let { n ->
        FloatingSheet(stringResource(R.string.fotos_offline_dialogs_v2_faltaron_algunas_fotos), onCerrarAviso) {
            SheetNote(if (n == 1) stringResource(R.string.fotos_offline_dialogs_v3_una_foto_no_se_pudo) else stringResource(R.string.fotos_offline_dialogs_v3_fotos_no_se_pudieron_guardar, n))
        }
    }
}

/** "7,0 MB" / "820 KB" — en la unidad que el usuario entiende de un vistazo. */
private fun enMegas(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb < 1.0) "${(bytes / 1024.0).toInt()} KB"
    else "${((mb * 10).toInt() / 10.0).toString().let { if (AppText.lang() == AppLanguage.ES) it.replace('.', ',') else it }} MB"
}
