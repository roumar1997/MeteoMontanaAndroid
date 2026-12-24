package com.meteomontana.android.ui.screens.schools

import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.theme.Sans
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R

/** Sin ubicación no hay distancias ni orden por cercanía: se dice siempre y se activa desde aquí. */
@Composable
fun LocationWarning(hasLocation: Boolean, onRequestLocation: () -> Unit) {
    if (hasLocation) return
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onRequestLocation).padding(horizontal = 14.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(CumbreIcons.Location, null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(R.string.explore_no_location), Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, fontFamily = Sans, fontSize = 14.5.sp)
        Text(stringResource(R.string.explore_activate), color = MaterialTheme.colorScheme.primary, fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp)
    }
}
