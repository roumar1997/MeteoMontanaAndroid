package com.meteomontana.android.ui.screens.schools

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import com.meteomontana.android.R
import com.meteomontana.android.domain.usecase.forecast.GetForecastUseCase
import com.meteomontana.android.domain.usecase.forecast.RockDryOutlook
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.datetime.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

/** Carga (y recuerda) la previsión de una escuela para pintar «seca en ~X h» en la tarjeta del mapa. */
@HiltViewModel
class RockDryOutlookViewModel @Inject constructor(private val getForecast: GetForecastUseCase) : ViewModel() {
    private val cache = java.util.concurrent.ConcurrentHashMap<String, RockDryOutlook>()
    // Una sola petición por escuela aunque varias tarjetas la pidan a la vez (al desplazar la lista).
    private val inFlight = HashMap<String, Deferred<RockDryOutlook?>>()

    /** Lo ya calculado, sin esperar: la tarjeta que vuelve a entrar en pantalla pinta el texto bueno a la primera. */
    fun cached(schoolId: String): RockDryOutlook? = cache[schoolId]

    suspend fun outlook(schoolId: String): RockDryOutlook? {
        cache[schoolId]?.let { return it }
        val job = inFlight.getOrPut(schoolId) {
            // El cálculo de la previsión sale del hilo principal.
            viewModelScope.async(Dispatchers.Default) { load(schoolId) }
        }
        return try { job.await() } finally { if (job.isCompleted) inFlight.remove(schoolId) }
    }

    private suspend fun load(schoolId: String): RockDryOutlook? {
        val result = runCatching {
            val f = getForecast(schoolId)
            val today = java.time.LocalDate.now()
            RockDryOutlook.of(f.current, f.days, LocalDate(today.year, today.monthValue, today.dayOfMonth))
        }.getOrNull()
        if (result != null) cache[schoolId] = result
        return result
    }
}

internal fun dayName(d: LocalDate, full: Boolean = true, locale: Locale = Locale.getDefault()): String {
    val name = java.time.DayOfWeek.of(d.dayOfWeek.ordinal + 1)
        .getDisplayName(if (full) TextStyle.FULL else TextStyle.SHORT, locale)
    // En español los días van en minúscula dentro de la frase; en inglés, con mayúscula.
    return if (locale.language == "en") name else name.lowercase(locale)
}

/** Texto principal y secundario del estado de la roca. */
@Composable
internal fun rockDryTexts(o: RockDryOutlook): Pair<String, String?> = when {
    o.wet && o.dryInHours != null -> stringResource(R.string.dry_wet_hours, o.dryInHours!!) to null
    o.wet && o.dryFromDate != null -> stringResource(R.string.dry_wet_day, dayName(o.dryFromDate!!)) to null
    o.wet -> stringResource(R.string.dry_wet) to null
    o.worsensOnDate != null -> {
        val head = o.dryUntilDate?.let { stringResource(R.string.dry_until, dayName(it)) } ?: stringResource(R.string.dry_now)
        head to stringResource(R.string.dry_worsens, dayName(o.worsensOnDate!!))
    }
    else -> stringResource(R.string.dry_now) to stringResource(R.string.dry_all_week)
}
