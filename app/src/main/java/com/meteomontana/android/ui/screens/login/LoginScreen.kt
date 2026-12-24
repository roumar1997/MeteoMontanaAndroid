package com.meteomontana.android.ui.screens.login

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.data.auth.AuthManager
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.inkButtonColor
import com.meteomontana.android.ui.theme.onSoftTerraColor
import com.meteomontana.android.util.openInApp

@Composable
fun LoginScreen(viewModel: LoginViewModel = hiltViewModel()) {
    val context = LocalContext.current
    val state by viewModel.authState.collectAsStateWithLifecycle()
    LoginContent(state, onGoogle = { viewModel.signInWithGoogle(context) }, onOpen = { openInApp(context, it) })
}

/** Qué es Cumbre, entrar y lo legal. La marca se desplaza si no cabe; el botón está siempre a la vista. */
@Composable
internal fun LoginContent(state: AuthManager.AuthState, onGoogle: () -> Unit, onOpen: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).systemBarsPadding().padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
        ) {
            Image(painterResource(com.meteomontana.android.core.designsystem.R.drawable.logo_cumbre), null, Modifier.padding(bottom = 12.dp).size(112.dp).clip(CircleShape))
            Text("Cumbre", color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 38.sp))
            Centered(stringResource(R.string.login_subtitle), MaterialTheme.colorScheme.onBackground, 17)
            Centered(stringResource(R.string.login_tagline), MaterialTheme.colorScheme.onSurfaceVariant, 15)
        }
        if (state is AuthManager.AuthState.Error) Centered(state.message, MaterialTheme.colorScheme.error, 15)
        if (state == AuthManager.AuthState.Loading) CircularProgressIndicator(Modifier.size(32.dp)) else GoogleSignInButton(onGoogle)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Centered(stringResource(R.string.login_screen_v2_al_continuar_aceptas_los_terminos), MaterialTheme.colorScheme.onSurfaceVariant, 13)
            Row {
                LegalLink(stringResource(R.string.login_terms)) { onOpen("https://climbingteams.com/terms.html") }
                LegalLink(stringResource(R.string.login_privacy)) { onOpen("https://climbingteams.com/privacy.html") }
            }
        }
    }
}

@Composable
private fun Centered(text: String, color: Color, size: Int) =
    Text(text, color = color, textAlign = TextAlign.Center, style = TextStyle(fontFamily = Sans, fontSize = size.sp, lineHeight = (size * 1.35f).sp))

@Composable
private fun LegalLink(label: String, onClick: () -> Unit) = Text(
    label, Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
    color = onSoftTerraColor(), style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
)

@Composable
private fun GoogleSignInButton(onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(CircleShape).background(inkButtonColor()).clickable(role = Role.Button, onClick = onClick)
        .defaultMinSize(minHeight = 52.dp).padding(horizontal = 18.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally)
) {
    Text("G", color = Color(0xFF8AB4F8), style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 18.sp))
    Text(stringResource(R.string.login_google), color = Color.White, textAlign = TextAlign.Center, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 16.sp))
}
