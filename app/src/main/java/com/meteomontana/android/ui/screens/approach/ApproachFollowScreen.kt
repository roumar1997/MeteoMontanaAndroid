package com.meteomontana.android.ui.screens.approach

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.Approach
import com.meteomontana.android.domain.model.ApproachPin
import com.meteomontana.android.ui.components.DialogSystemBars
import com.meteomontana.android.ui.components.FullScreenPhotoDialog
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.Floating
import com.meteomontana.android.ui.components.floating.FloatingHeader
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.StatusBarShade
import com.meteomontana.android.ui.components.floating.floatingCard
import com.meteomontana.android.ui.components.okColor
import com.meteomontana.android.ui.components.rememberUserLocation
import com.meteomontana.android.ui.components.summaryLine
import com.meteomontana.android.ui.screens.detail.BackIcon
import com.meteomontana.android.ui.screens.schools.explore.rowTitle
import com.meteomontana.android.ui.theme.Sans

/** Seguir un camino a pantalla completa: la línea, sus chinchetas y tu punto azul. Sin indicaciones giro a giro. */
@Composable
internal fun ApproachFollowScreen(approach: Approach, schoolName: String, onDismiss: () -> Unit) {
    val user = rememberUserLocation()
    val density = LocalDensity.current
    var pin by remember { mutableStateOf<ApproachPin?>(null) }
    var card by remember { mutableStateOf(0.dp) }
    val clock = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Dialog(onDismiss, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        DialogSystemBars(onDark = true)
        Box(Modifier.fillMaxSize()) {
            ApproachMap(approach, user, top = clock + 76.dp, bottom = card + 24.dp) { pin = it }
            StatusBarShade()
            FloatingHeader(Modifier.statusBarsPadding().padding(horizontal = Floating.Side, vertical = 6.dp)) {
                BackIcon(onDismiss)
                Box(Modifier.weight(1f).padding(end = 12.dp)) {
                    FitText(approach.name ?: stringResource(R.string.approach_follow_screen_default_name, schoolName), MaterialTheme.colorScheme.onBackground, rowTitle(18))
                }
            }
            Column(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(Floating.Side).fillMaxWidth()
                    .onSizeChanged { card = with(density) { it.height.toDp() } }.floatingCard().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Checked(approach.isVerified)
                summaryLine(approach).takeIf { it.isNotBlank() }?.let {
                    Text(it, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
                }
                SheetNote(stringResource(if (approach.pins.isEmpty()) R.string.apr_follow else R.string.approach_follow_screen_v3_sigue_la_linea_si_te))
            }
        }
        pin?.let { PinSheet(it) { pin = null } }
    }
}

@Composable
private fun Checked(verified: Boolean) = Text(
    stringResource(if (verified) R.string.apr_verified else R.string.apr_unverified),
    color = if (verified) okColor() else MaterialTheme.colorScheme.primary,
    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
)

/** Lo que cuenta una chincheta; la foto se abre grande. */
@Composable
private fun PinSheet(pin: ApproachPin, onDismiss: () -> Unit) {
    var full by remember { mutableStateOf(false) }
    val photo = pin.photoPath?.takeIf { it.isNotBlank() }
    FloatingSheet(stringResource(PinLook.of(pin.kind).label), onDismiss) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Checked(pin.status == "VERIFIED")
            photo?.let {
                AsyncImage(
                    it, null, Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(RoundedCornerShape(14.dp)).clickable { full = true }, contentScale = ContentScale.FillWidth
                )
            }
            pin.message?.takeIf { it.isNotBlank() }?.let {
                Text(it, color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontSize = 15.sp, lineHeight = 21.sp))
            }
        }
    }
    if (full && photo != null) FullScreenPhotoDialog(photo) { full = false }
}
