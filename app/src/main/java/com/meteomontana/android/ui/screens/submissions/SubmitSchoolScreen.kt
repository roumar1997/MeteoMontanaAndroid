package com.meteomontana.android.ui.screens.submissions

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.meteomontana.android.ui.screens.schools.currentLocation
import com.meteomontana.android.ui.screens.schools.hasLocationPermission
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalClipboardManager
import com.meteomontana.android.ui.theme.EyebrowTextStyle
import com.meteomontana.android.ui.theme.Terra
import com.meteomontana.android.ui.theme.TerraBg
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.data.api.dto.SubmitSchoolRequest

@Composable
fun SubmitSchoolScreen(
    onBack: () -> Unit,
    viewModel: SubmitSchoolViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val options by viewModel.options.collectAsStateWithLifecycle()

    // rememberSaveable: el formulario sobrevive a que el SO mate el proceso
    // (MIUI lo hace agresivamente) o a un giro de pantalla — no se pierde lo escrito.
    var name by rememberSaveable { mutableStateOf("") }
    // Pais primero: de el salen las regiones. Espana por defecto, que es de
    // donde son todas las escuelas de hoy.
    var country by rememberSaveable { mutableStateOf("ES") }
    var region by rememberSaveable { mutableStateOf("") }
    // Estilo: multi-select (una escuela puede ser Bloque Y Vía, ej. La
    // Pedriza) — se guarda como texto "Bloque,Vía" para sobrevivir a
    // rememberSaveable (no hay Saver de Set<String> a mano) y se deriva el
    // Set en cada recomposición.
    var styleText by rememberSaveable { mutableStateOf("") }
    val selectedStyles = remember(styleText) {
        styleText.split(",").map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }
    var rockType by rememberSaveable { mutableStateOf("") }
    var lat by rememberSaveable { mutableStateOf("") }
    var lon by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(state) {
        if (state is SubmitState.Done) onBack()
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.Outlined.ArrowBack, contentDescription = stringResource(com.meteomontana.android.feature.chat.R.string.common_back),
                    tint = MaterialTheme.colorScheme.onBackground)
            }
            Text(stringResource(R.string.submit_school_title), style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground)
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Field("NOMBRE", name, { name = it }, placeholder = stringResource(R.string.submit_school_screen_v2_ej_la_pedriza))
            // Desplegables con valores del catálogo (+ "Otro…") para evitar erratas.
            // PAIS antes que REGION: las regiones dependen del país elegido, y
            // salen del catálogo del servidor — si se dedujeran de las escuelas
            // existentes, el primer país abierto tendría el desplegable vacío.
            val paises by viewModel.countries.collectAsStateWithLifecycle()
            if (paises.size > 1) {
                DropdownField(
                    stringResource(R.string.submit_school_screen_v3_pais),
                    paises.firstOrNull { it.code == country }?.name ?: "España",
                    paises.map { it.name },
                    onChange = { elegido ->
                        country = paises.firstOrNull { it.name == elegido }?.code ?: "ES"
                        region = ""      // cada país tiene sus regiones
                        location = ""
                    }
                )
            }
            DropdownField(stringResource(R.string.submit_school_screen_v3_region), region,
                viewModel.regionOptions(country).ifEmpty { options.regions },
                onChange = {
                    region = it
                    location = "" // resetea la localidad al cambiar de región
                })
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                FieldLabel(stringResource(R.string.submit_school_screen_v2_estilo))
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(options.styles) { opt ->
                        StyleChip(
                            label = opt,
                            selected = opt in selectedStyles,
                            onClick = {
                                val updated = if (opt in selectedStyles) selectedStyles - opt else selectedStyles + opt
                                styleText = updated.sorted().joinToString(",")
                            }
                        )
                    }
                }
            }
            DropdownField(stringResource(R.string.school_filters_bar_v3_tipo_de_roca), rockType, options.rockTypes, onChange = { rockType = it })

            CoordinatesCard(lat, lon, onChange = { la, lo -> lat = la; lon = lo })

            // Localidad filtrada por la región elegida (igual que iOS).
            DropdownField(stringResource(R.string.submit_school_screen_v3_ubicacion), location, viewModel.locationOptions(region),
                onChange = { location = it })
            Field(stringResource(R.string.submit_school_screen_notas), notes, { notes = it }, placeholder = stringResource(R.string.submit_school_screen_cualquier_info_util), height = 80.dp)

            if (state is SubmitState.Error) {
                Text((state as SubmitState.Error).message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium)
            }

            Spacer(Modifier.height(8.dp))

            if (state is SubmitState.Submitting) {
                CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            } else {
                Button(
                    onClick = {
                        val latD = lat.replace(",", ".").toDoubleOrNull()
                        val lonD = lon.replace(",", ".").toDoubleOrNull()
                        if (name.isNotBlank() && latD != null && lonD != null) {
                            viewModel.submit(SubmitSchoolRequest(
                                name = name.trim(),
                                region = region.takeIf { it.isNotBlank() },
                                style = selectedStyles.sorted().joinToString(",").takeIf { it.isNotBlank() },
                                rockType = rockType.takeIf { it.isNotBlank() },
                                lat = latD, lon = lonD,
                                location = location.takeIf { it.isNotBlank() },
                                source = null,
                                notes = notes.takeIf { it.isNotBlank() },
                                country = country
                            ))
                        }
                    },
                    enabled = name.isNotBlank() && lat.isNotBlank() && lon.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Terra, contentColor = Color.White),
                    shape = CircleShape
                ) {
                    Text(stringResource(R.string.propose_submit))
                }
            }

            Spacer(Modifier.height(40.dp))
        }
    }
}

/**
 * Parsea texto pegado de Google Maps con formato "lat, lon".
 * Acepta: "40.4168, -3.7038" / "40.4168,-3.7038" / "40,4168 -3,7038" / etc.
 * Devuelve Pair<lat, lon> o null si no se reconoce.
 */
private fun parseLatLonPaste(raw: String): Pair<Double, Double>? {
    // Encuentra todos los números (con signo y decimales) en el texto.
    // Acepta tanto . como , como separador decimal.
    val matches = Regex("-?\\d+[\\.,]?\\d*").findAll(raw).map { it.value }.toList()
    if (matches.size < 2) return null
    val lat = matches[0].replace(",", ".").toDoubleOrNull() ?: return null
    val lon = matches[1].replace(",", ".").toDoubleOrNull() ?: return null
    // Sanity check: lat ∈ [-90,90], lon ∈ [-180,180]
    if (lat < -90.0 || lat > 90.0 || lon < -180.0 || lon > 180.0) return null
    return lat to lon
}

/**
 * Campo desplegable con valores del catálogo + opción "Otro…" que revela un
 * campo de texto para casos no listados. Espejo del pickerField de iOS.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DropdownField(
    label: String,
    value: String,
    options: List<String>,
    onChange: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    // "Otro" = hay un valor que no está en la lista (lo escribió el usuario).
    val isOther = value.isNotBlank() && options.none { it.equals(value, ignoreCase = true) }
    Column(modifier = Modifier.fillMaxWidth()) {
        FieldLabel(label)
        ExposedDropdownMenuBox(
            expanded = expanded,
            onExpandedChange = { expanded = !expanded }
        ) {
            OutlinedTextField(
                value = if (value.isBlank()) "" else value,
                onValueChange = {},
                readOnly = true,
                placeholder = { Text(stringResource(R.string.submit_school_screen_v2_seleccionar)) },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
                modifier = Modifier.menuAnchor().fillMaxWidth(),
                shape = FieldShape,
                colors = fieldColors()
            )
            com.meteomontana.android.ui.components.CumbreDropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false }
            ) {
                options.forEach { opt ->
                    DropdownMenuItem(
                        text = { Text(opt) },
                        onClick = { onChange(opt); expanded = false }
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.submit_school_screen_v2_otro)) },
                    onClick = { onChange(" "); expanded = false }
                )
            }
        }
        if (isOther) {
            OutlinedTextField(
                value = value.trimStart(),
                onValueChange = { onChange(it) },
                placeholder = { Text(stringResource(R.string.submit_school_screen_v2_escribe_el_valor)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit,
                  placeholder: String = "", height: androidx.compose.ui.unit.Dp = 56.dp) {
    Column(modifier = Modifier.fillMaxWidth()) {
        FieldLabel(label)
        OutlinedTextField(
            value = value, onValueChange = onChange,
            placeholder = { Text(placeholder) },
            singleLine = height == 56.dp,
            modifier = Modifier.fillMaxWidth().height(height),
            shape = FieldShape,
            colors = fieldColors()
        )
    }
}

private val FieldShape = RoundedCornerShape(16.dp)

@Composable
private fun FieldLabel(label: String) =
    Text(label.uppercase(), style = EyebrowTextStyle, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp))

@Composable
internal fun cardColor(): Color =
    if (MaterialTheme.colorScheme.background.luminance() > 0.5f) Color.White else Color(0xFF211F19)

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedContainerColor = cardColor(), unfocusedContainerColor = cardColor(),
    focusedBorderColor = Terra, unfocusedBorderColor = Color.Transparent
)

/** Se pega lo que copia Google Maps y la app separa latitud y longitud. */
@Composable
private fun CoordinatesCard(lat: String, lon: String, onChange: (String, String) -> Unit) {
    val clipboard = LocalClipboardManager.current
    var failed by remember { mutableStateOf(false) }
    var showMap by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    fun set(la: Double, lo: Double) =
        onChange("%.6f".format(la).replace(",", "."), "%.6f".format(lo).replace(",", "."))
    fun here() {
        scope.launch {
            val at = currentLocation(context)
            failed = at == null
            if (at != null) set(at.lat, at.lon)
        }
    }
    val askLocation = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { here() }
    if (showMap) {
        val start = lat.toDoubleOrNull()?.let { la -> lon.toDoubleOrNull()?.let { la to it } }
        MapPointPicker(start, onDismiss = { showMap = false }) { la, lo ->
            failed = false
            set(la, lo)
            showMap = false
        }
    }
    fun use(text: String) {
        val parsed = parseLatLonPaste(text)
        failed = parsed == null
        if (parsed != null) {
            onChange("%.6f".format(parsed.first).replace(",", "."), "%.6f".format(parsed.second).replace(",", "."))
        }
    }
    val done = lat.isNotBlank() && lon.isNotBlank()
    Column {
        FieldLabel(stringResource(R.string.submit_school_paste))
        Row(
            Modifier.fillMaxWidth().clip(FieldShape).background(cardColor()).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(Modifier.size(44.dp).clip(CircleShape).background(TerraBg), contentAlignment = Alignment.Center) {
                Icon(if (done) Icons.Outlined.Check else Icons.Outlined.Place, null, tint = Terra,
                    modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(if (done) "$lat, $lon" else stringResource(R.string.submit_school_paste_empty),
                    style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
                Text(stringResource(when {
                    failed -> R.string.submit_school_paste_bad
                    done -> R.string.submit_school_paste_ok
                    else -> R.string.submit_school_paste_hint
                }), style = MaterialTheme.typography.bodySmall,
                    color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CoordsAction(Icons.Outlined.ContentPaste, stringResource(R.string.submit_school_paste_paste), Modifier.weight(1f)) {
                use(clipboard.getText()?.text.orEmpty())
            }
            CoordsAction(Icons.Outlined.MyLocation, stringResource(R.string.map_pick_here), Modifier.weight(1f)) {
                if (hasLocationPermission(context)) here()
                else askLocation.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION))
            }
            CoordsAction(Icons.Outlined.Map, stringResource(R.string.map_pick_map), Modifier.weight(1f)) { showMap = true }
        }
    }
}

@Composable
private fun CoordsAction(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) =
    Column(
        modifier.clip(FieldShape).background(TerraBg).clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(icon, null, tint = Terra, modifier = Modifier.size(22.dp))
        Text(label, style = MaterialTheme.typography.titleSmall, color = Terra)
    }

@Composable
private fun StyleChip(label: String, selected: Boolean, onClick: () -> Unit) =
    Text(
        label, style = MaterialTheme.typography.titleMedium,
        color = if (selected) Color.White else Terra,
        modifier = Modifier.clip(CircleShape)
            .background(if (selected) Terra else TerraBg)
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp)
    )
