package com.meteomontana.android.ui.screens.submissions

import com.meteomontana.android.ui.navigation.rememberLeaving
import com.meteomontana.android.ui.components.floating.SheetField
import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.data.api.dto.SubmitSchoolRequest
import com.meteomontana.android.domain.usecase.geo.SearchPlacesUseCase
import com.meteomontana.android.domain.util.PastedCoordinates
import com.meteomontana.android.ui.components.MiniSatellite
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.floating.WideButton
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.screens.meetups.Pills
import com.meteomontana.android.ui.screens.propose.CATALOG_STYLES
import com.meteomontana.android.ui.screens.propose.SentSheet
import com.meteomontana.android.ui.screens.propose.styleLabel
import com.meteomontana.android.ui.screens.schools.currentLocation
import com.meteomontana.android.ui.screens.schools.hasLocationPermission
import com.meteomontana.android.ui.theme.Mono
import com.meteomontana.android.ui.theme.Sans
import java.util.Locale
import kotlinx.coroutines.launch

/** Proponer una escuela que falta. Solo son obligatorios el nombre y el sitio; lo demás ayuda a revisarla antes. */
@Composable
fun SubmitSchoolScreen(onBack: () -> Unit, onMyProposals: () -> Unit, viewModel: SubmitSchoolViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()
    val countries by viewModel.countries.collectAsStateWithLifecycle()
    // Guardado: Android puede cerrar la app a mitad de rellenarlo.
    var name by rememberSaveable { mutableStateOf("") }
    var lat by rememberSaveable { mutableStateOf<Double?>(null) }
    var lon by rememberSaveable { mutableStateOf<Double?>(null) }
    var country by rememberSaveable { mutableStateOf("ES") }
    var region by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var styles by rememberSaveable { mutableStateOf(listOf<String>()) }
    var rock by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }

    val send = {
        val (la, lo) = lat to lon
        if (la != null && lo != null) viewModel.submit(SubmitSchoolRequest(
            name = name.trim(), region = region.ifBlank { null }, style = styles.sorted().joinToString(",").ifBlank { null }, rockType = rock.ifBlank { null },
            lat = la, lon = lo, location = location.ifBlank { null }, source = null, notes = notes.trim().ifBlank { null }, country = country
        ))
    }
    val changed = state !is SubmitState.Done && (lat != null || styles.isNotEmpty() || listOf(name, region, location, rock, notes).any { it.isNotBlank() })
    val sending = state is SubmitState.Submitting
    FloatingPage(stringResource(R.string.submit_school_title), rememberLeaving(changed, onBack = onBack), footer = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            (state as? SubmitState.Error)?.let { Problem(it.message) }
            WideButton(
                stringResource(if (sending) R.string.pr_sending else R.string.pr_send), send, Modifier.fillMaxWidth(), enabled = name.isNotBlank() && lat != null && !sending
            )
        }
    }) {
        PageCard(stringResource(R.string.submit_school_name)) { SheetField(name, { name = it }, stringResource(R.string.submit_school_screen_v2_ej_la_pedriza), properName = true) }
        PlaceCard(lat, lon, viewModel.searchPlaces) { la, lo -> lat = la; lon = lo }
        PageCard(stringResource(R.string.pr_fix_style)) {
            Pills { CATALOG_STYLES.forEach { s -> ChoicePill(styleLabel(s), s in styles, { styles = if (s in styles) styles - s else styles + s }) } }
        }
        PageCard(stringResource(R.string.submit_school_rock_type)) { CatalogField(rock, options.rockTypes, stringResource(R.string.submit_school_rock_type), { rock = it }) }
        PageCard(stringResource(R.string.sb_area)) {
            // Las regiones salen del país, y las localidades de la región: al cambiar uno, lo de dentro ya no vale.
            if (countries.size > 1) CatalogField(countries.firstOrNull { it.code == country }?.name.orEmpty(), countries.map { it.name }, stringResource(R.string.sb_country), { picked ->
                country = countries.firstOrNull { it.name == picked }?.code ?: country; region = ""; location = ""
            }, free = false)
            CatalogField(region, viewModel.regionOptions(country).ifEmpty { options.regions }, stringResource(R.string.submit_school_region), { region = it; location = "" })
            CatalogField(location, viewModel.locationOptions(region), stringResource(R.string.sb_town), { location = it })
        }
        PageCard(stringResource(R.string.pr_notes)) { SheetField(notes, { notes = it }, stringResource(R.string.sb_notes_example), maxLines = 6) }
    }
    if (state is SubmitState.Done) SentSheet(queued = false, trusted = false, onClose = onBack, onMyProposals = onMyProposals)
}

/** Dónde está: pegando lo que copia Google Maps, estando allí o señalándolo en el mapa. */
@Composable
private fun PlaceCard(lat: Double?, lon: Double?, searchPlaces: SearchPlacesUseCase, onChange: (Double, Double) -> Unit) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var problem by remember { mutableStateOf<Int?>(null) }
    var showMap by remember { mutableStateOf(false) }
    fun set(la: Double, lo: Double) { problem = null; onChange(la, lo) }
    fun here() { scope.launch { currentLocation(context)?.let { set(it.lat, it.lon) } ?: run { problem = R.string.sb_no_location } } }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { granted -> if (granted.values.any { it }) here() else problem = R.string.sb_no_location }
    PageCard(stringResource(R.string.sb_where)) {
        if (lat != null && lon != null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MiniSatellite(lat, lon, side = 60.dp, zoom = 15)
            Text("%.5f\n%.5f".format(Locale.US, lat, lon), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Mono, fontSize = 12.5.sp, lineHeight = 18.sp))
        } else SheetNote(stringResource(R.string.sb_where_note))
        problem?.let { Problem(stringResource(it)) }
        Pills {
            ChoicePill(stringResource(R.string.map_pick_map), false, { showMap = true })
            ChoicePill(stringResource(R.string.map_pick_here), false, {
                if (hasLocationPermission(context)) here() else askLocation.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
            })
            ChoicePill(stringResource(R.string.sb_paste), false, {
                PastedCoordinates.parse(clipboard.getText()?.text.orEmpty())?.let { set(it.lat, it.lon) } ?: run { problem = R.string.submit_school_paste_bad }
            })
        }
    }
    if (showMap) MapPointPicker(lat?.let { la -> lon?.let { la to it } }, searchPlaces, onDismiss = { showMap = false }) { la, lo -> set(la, lo); showMap = false }
}

@Composable
private fun Problem(text: String) = Text(text, color = MaterialTheme.colorScheme.error, style = TextStyle(fontFamily = Sans, fontSize = 13.5.sp, lineHeight = 18.sp))
