package com.meteomontana.android.ui.screens.profile

import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.Icons
import com.meteomontana.android.ui.components.SuggestionSheet
import com.meteomontana.android.ui.components.PersonAvatar
import com.meteomontana.android.ui.components.floating.FloatingPill
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Arrangement
import android.app.Activity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.BuildConfig
import com.meteomontana.android.R
import com.meteomontana.android.data.api.ApiLanguage
import com.meteomontana.android.ui.components.LocalFeatureFlags
import com.meteomontana.android.ui.components.floating.ConfirmSheet
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetAction
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.components.floating.WideButtonLook
import com.meteomontana.android.ui.components.resetAllHints
import com.meteomontana.android.ui.guide.GuidesToggleRow
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.util.AppLanguage
import com.meteomontana.android.util.openInApp
import com.meteomontana.android.util.AppText

/** Ajustes: yo, mi actividad, cómo se comporta la app y la sesión. */
@Composable
internal fun ProfileSettingsScreen(onBack: () -> Unit, go: (Destination) -> Unit, vm: AccountViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var deleting by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    FloatingPage(stringResource(R.string.pf_settings), onBack) {
        MeCard(state) { go(Destination.EditProfile) }
        MenuTitle(stringResource(R.string.pf_section_activity))
        MenuCard {
            MenuRow(CumbreIcons.Download, stringResource(R.string.profile_saved_schools), { go(Destination.SavedSchools) })
            MenuLine()
            MenuRow(CumbreIcons.Pin, stringResource(R.string.profile_my_contributions), { go(Destination.MySubmissions) })
            if (state.isPrivate) {
                MenuLine()
                MenuRow(CumbreIcons.PersonAdd, stringResource(R.string.profile_follow_requests), { go(Destination.FollowRequests) })
            }
        }
        MenuTitle(stringResource(R.string.pf_section_prefs))
        MenuCard { Preferences(go) }
        PageCard { GuidesToggleRow() }
        MenuTitle(stringResource(R.string.support_section))
        MenuCard {
            SuggestionRow()
            MenuLine()
            SupportRow()
        }
        WideButton(stringResource(R.string.pf_sign_out), { leaving = true }, Modifier.fillMaxWidth(), look = WideButtonLook.Soft, enabled = !state.deleting)
        WideButton(
            stringResource(if (state.deleting) R.string.pf_deleting else R.string.pf_delete_account), { deleting = true }, Modifier.fillMaxWidth(),
            look = WideButtonLook.Danger, enabled = !state.deleting
        )
        About()
    }
    // Un toque sin querer no debe echar a nadie (Álvaro, 2026-12-25).
    if (leaving) ConfirmSheet(stringResource(R.string.pf_sign_out_ask), stringResource(R.string.pf_sign_out_note), stringResource(R.string.pf_sign_out), vm::signOut) { leaving = false }
    if (deleting) ConfirmSheet(
        stringResource(R.string.profile_screen_eliminar_tu_cuenta), stringResource(R.string.profile_screen_se_borraran_tu_perfil), stringResource(R.string.pf_delete_account),
        vm::deleteAccount
    ) { deleting = false }
    if (state.deleteFailed) FloatingSheet(stringResource(R.string.pf_delete_failed), vm::dismissFailure) { SheetNote(stringResource(R.string.pf_delete_failed_note)) }
}

/** Quién soy y cambiarlo. */
@Composable
private fun MeCard(state: AccountState, onEdit: () -> Unit) = PageCard {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PersonAvatar(state.photoUrl, state.name, null, 42.dp)
        TwoLines(state.name.ifBlank { stringResource(R.string.pf_section_you) }, state.handle?.let { "@$it" }.orEmpty(), Modifier.weight(1f))
        FloatingPill(stringResource(R.string.profile_edit), onEdit)
    }
}

@Composable
private fun Preferences(go: (Destination) -> Unit) {
    val context = LocalContext.current
    var hintsBack by remember { mutableStateOf(false) }
    MenuRow(CumbreIcons.Bell, stringResource(R.string.profile_weather_alert), { go(Destination.WeekendAlert) })
    MenuLine()
    LanguageRow()
    if (LocalFeatureFlags.current.isGymsEnabled) {
        MenuLine()
        HomeGymRow { go(Destination.HomeGym) }
    }
    MenuLine()
    MenuRow(
        CumbreIcons.Help, stringResource(com.meteomontana.android.core.ui.R.string.profile_show_hints), { resetAllHints(context); hintsBack = true },
        detail = if (hintsBack) stringResource(R.string.profile_screen_v3_pistas_reactivadas) else null
    )
}

/** Automático, español o inglés; al cambiar se vuelve a pintar toda la app. */
@Composable
private fun LanguageRow() {
    val context = LocalContext.current
    val current = AppLanguage.get(context)
    var open by remember { mutableStateOf(false) }
    val options = listOf(AppLanguage.SYSTEM to R.string.language_system, AppLanguage.ES to R.string.language_es, AppLanguage.EN to R.string.language_en)
    MenuRow(
        CumbreIcons.Globe, stringResource(R.string.settings_language), { open = true },
        detail = options.firstOrNull { it.first == current }?.let { stringResource(it.second) }
    )
    if (open) FloatingSheet(stringResource(R.string.settings_language), { open = false }) {
        options.forEach { (value, label) ->
            SheetAction(if (value == current) CumbreIcons.CheckCircle else CumbreIcons.Circle, stringResource(label), {
                open = false
                if (value != current) {
                    AppLanguage.set(context, value)
                    // El contexto de la app sigue con el idioma con el que arrancó: se envuelve otra vez para que los textos
                    // que no pasan por Compose cambien ya, sin tener que cerrar y abrir la app.
                    AppText.init(AppLanguage.wrap(context.applicationContext))
                    ApiLanguage.code = AppLanguage.effective(context)
                    (context as? Activity)?.recreate()
                }
            })
        }
    }
}

/** Una idea o un fallo, sin tener que buscar la ayuda de ninguna pantalla. */
@Composable
private fun SuggestionRow() {
    var open by remember { mutableStateOf(false) }
    MenuRow(Icons.Outlined.Feedback, stringResource(com.meteomontana.android.core.ui.R.string.help_sheet_v2_sugerir_algo_reportar_un_fallo), { open = true })
    if (open) SuggestionSheet { open = false }
}

/** Apoyar la app con un café (Ko-fi); se cuenta qué es antes de salir de la app. */
@Composable
private fun SupportRow() {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    MenuRow(CumbreIcons.Heart, stringResource(R.string.support_row), { open = true })
    if (open) FloatingSheet(
        stringResource(R.string.support_title), { open = false },
        footer = { WideButton(stringResource(R.string.support_button), { open = false; openInApp(context, SUPPORT_URL) }, Modifier.fillMaxWidth(), icon = CumbreIcons.Heart) }
    ) {
        SheetNote(stringResource(R.string.support_text))
        SheetNote(stringResource(R.string.support_thanks))
    }
}

private const val SUPPORT_URL = "https://ko-fi.com/climbingteams"

/** Qué versión es (sin esto, «no me ha llegado el arreglo» y «no está arreglado» no se distinguen) y de quién son los datos. */
@Composable
private fun About() = Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
    val version = "Cumbre ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${BuildConfig.BUILD_TIME}" + if (BuildConfig.DEBUG) " · staging" else ""
    listOf(version, stringResource(R.string.gym_osm_credit)).forEach {
        Text(
            it, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = TextStyle(fontFamily = Sans, fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center)
        )
    }
}
