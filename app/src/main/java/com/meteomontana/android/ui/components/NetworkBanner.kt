package com.meteomontana.android.ui.components

import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.background
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import com.meteomontana.android.domain.port.NetworkMonitor
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R

@HiltViewModel
class NetworkBannerViewModel @Inject constructor(
    networkMonitor: NetworkMonitor
) : ViewModel() {
    val isOnline = networkMonitor.isOnline
}

/** true mientras hay conexión (la misma señal que usa el banner global). */
@Composable
fun rememberIsOnline(viewModel: NetworkBannerViewModel = hiltViewModel()): Boolean {
    val online by viewModel.isOnline.collectAsStateWithLifecycle()
    return online
}

/**
 * Banner global «Sin conexión» que se muestra solo cuando NetworkMonitor reporta offline.
 * Pónlo arriba del NavHost en MainScreen para que aparezca en todas las pantallas.
 */
@Composable
fun NetworkBanner(viewModel: NetworkBannerViewModel = hiltViewModel()) {
    val online by viewModel.isOnline.collectAsStateWithLifecycle()
    if (online) return
    Box(
        modifier = Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.error.copy(alpha = 0.12f))
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Text(
            stringResource(R.string.network_banner_v2_sin_conexion_usando_datos_guardados),
            fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.error
        )
    }
}
