package com.meteomontana.android.ui.components

import com.meteomontana.android.ui.components.floating.floatingCard
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.FeatureFlags

/**
 * Interruptores de funciones del servidor, disponibles en toda la app. Los provee AppRoot; sin proveedor
 * (previews, tests de capturas) todo cuenta como encendido.
 */
@Suppress("CompositionLocalAllowlist")
val LocalFeatureFlags = staticCompositionLocalOf { FeatureFlags.ALL_ON }

/** «En pausa»: una función apagada desde el servidor. Usa su mensaje si lo hay (ya viene traducido); si no, el de siempre. */
@Composable
fun FeatureOffNotice(message: String?, modifier: Modifier = Modifier) =
    Column(modifier.fillMaxWidth().floatingCard().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.feature_off_eyebrow), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
        Text(
            message?.takeIf { it.isNotBlank() } ?: stringResource(R.string.feature_off_message),
            color = MaterialTheme.colorScheme.onBackground, fontSize = 15.sp, lineHeight = 21.sp
        )
    }

/** Mismo aviso como Toast, para cuando un envío recibe el 503 y ya no hay pantalla donde pintar la tarjeta. */
fun showFeatureOffToast(context: android.content.Context, message: String?) {
    val text = message?.takeIf { it.isNotBlank() } ?: com.meteomontana.android.util.AppText.get(R.string.feature_off_message)
    android.widget.Toast.makeText(context, text, android.widget.Toast.LENGTH_LONG).show()
}
