package com.meteomontana.android.ui.screens.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.meteomontana.android.R
import com.meteomontana.android.ui.theme.EyebrowTextStyle
import com.meteomontana.android.ui.theme.Spacing
import com.meteomontana.android.ui.theme.Terra

/**
 * Guía paso a paso al proponer: dice lo SIGUIENTE que hay que hacer según lo que ya está hecho.
 * No se cierra: avanza sola.
 */
@Composable
internal fun ProposeGuideCard(hasPhoto: Boolean, hasData: Boolean, hasLines: Boolean, modifier: Modifier = Modifier) {
    val steps = listOf(
        Triple(hasPhoto, R.string.propose_guide_photo_title, R.string.propose_guide_photo_body),
        Triple(hasData, R.string.propose_guide_data_title, R.string.propose_guide_data_body),
        Triple(hasLines, R.string.propose_guide_draw_title, R.string.propose_guide_draw_body),
        Triple(false, R.string.propose_guide_send_title, R.string.propose_guide_send_body)
    )
    val current = steps.indexOfFirst { !it.first }
    val (_, title, body) = steps[current]
    Column(
        modifier
            .fillMaxWidth()
            .padding(vertical = Spacing.xs)
            .background(Terra.copy(alpha = 0.10f), RoundedCornerShape(10.dp))
            .padding(horizontal = Spacing.md, vertical = Spacing.sm)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            steps.indices.forEach { i ->
                Box(
                    Modifier.weight(1f).height(4.dp)
                        .background(if (i <= current) Terra else Terra.copy(alpha = 0.25f), CircleShape)
                )
            }
        }
        Text(
            stringResource(R.string.propose_guide_step, current + 1, steps.size, stringResource(title)),
            style = EyebrowTextStyle, color = Terra,
            modifier = Modifier.padding(top = Spacing.xs)
        )
        Text(stringResource(body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}
