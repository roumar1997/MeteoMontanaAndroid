package com.meteomontana.android.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.ui.components.floating.FloatingTextButton
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif

/** Tarjeta para cuando no hay nada que enseñar: qué pasa y el botón que lo arregla. */
@Composable
internal fun MessageCard(title: String, text: String?, action: String, onAction: () -> Unit) = Column(
    Modifier.fillMaxWidth().floatingCard().padding(horizontal = 20.dp, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp)
) {
    Text(
        title, color = MaterialTheme.colorScheme.onBackground, fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center
    )
    if (text != null) Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = Sans, fontSize = 14.sp, textAlign = TextAlign.Center)
    FloatingTextButton(action, Modifier.padding(top = 10.dp), onClick = onAction)
}
