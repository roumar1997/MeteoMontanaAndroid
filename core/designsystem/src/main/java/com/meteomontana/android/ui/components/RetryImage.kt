package com.meteomontana.android.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import com.meteomontana.android.core.designsystem.R
import com.meteomontana.android.ui.theme.Sans

/** Una foto que, si no llega, lo dice y se vuelve a pedir al tocarla: sin esto, el hueco gris se quedaba para siempre. */
@Composable
fun RetryImage(
    model: Any,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    /** El hueco del aviso, cuando la foto da su propia altura. */
    failedModifier: Modifier = modifier,
    tint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    onSuccess: (AsyncImagePainter.State.Success) -> Unit = {}
) {
    var failed by remember(model) { mutableStateOf(false) }
    if (!failed) return AsyncImage(model, contentDescription, modifier, contentScale = contentScale, onSuccess = onSuccess, onError = { failed = true })
    Column(
        failedModifier.clickable(role = Role.Button) { failed = false }.padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically), horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(Icons.Filled.Refresh, null, tint = tint)
        Text(stringResource(R.string.esc_photo_failed), color = tint, textAlign = TextAlign.Center, style = TextStyle(fontFamily = Sans, fontSize = 13.5.sp))
    }
}
