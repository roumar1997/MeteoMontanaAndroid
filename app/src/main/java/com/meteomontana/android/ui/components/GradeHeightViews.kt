package com.meteomontana.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.GradeSummary
import com.meteomontana.android.domain.model.HeightGroup
import com.meteomontana.android.domain.model.HeightSplit
import com.meteomontana.android.ui.theme.EyebrowTextStyle
import com.meteomontana.android.ui.theme.Terra

// Votar el grado teniendo en cuenta la ALTURA (2026-10-15). Espejo de GradeHeightViews.swift de iOS: cada persona elige
// UNA vez si mide más o menos de 1,70 m (privado, en la mochilita) y sus votos se agrupan con los de su altura. Si los
// dos grupos votan un grado muy distinto, el grado se "parte" en dos colores.

/** Los grados sueltos de un grado, en minúsculas ("6b+/6c" → ["6b+", "6c"]; "6b" → ["6b"]; vacío → []). */
fun gradeParts(grade: String?): List<String> =
    grade?.trim()?.lowercase()?.split("/")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

/**
 * ¿Cuadra este grado con los filtros elegidos? Sin filtros, todo. Un grado doble cuadra si CUALQUIERA de sus dos grados
 * está elegido (así "6b+/6c" sale al filtrar por 6b+ y también al filtrar por 6c).
 */
fun gradeMatches(grade: String?, anyOf: Set<String>): Boolean =
    anyOf.isEmpty() || gradeParts(grade).any { it in anyOf }

/** Lo justo para pintar la pastilla del grado sin abrir la hoja: cuántos votos hay y si la altura parte la opinión. */
data class GradeBadge(val count: Int, val split: HeightSplit?, val mine: String? = null) {
    companion object {
        fun of(g: GradeSummary) = GradeBadge(g.votes.values.sum(), g.heightSplit, g.myVote)
    }
}

/** Texto de una altura ("+ 1,70", "− 1,70" o "sin decir"). */
@Composable
fun heightLabel(group: HeightGroup): String = when (group) {
    HeightGroup.TALL -> "+ 1,70"
    HeightGroup.SHORT -> "− 1,70"
    else -> stringResource(R.string.height_unsaid)
}

/** "+ 1,70 · − 1,70 · Prefiero no decirlo": la altura en tres opciones. */
@Composable
fun HeightChoiceView(selected: HeightGroup?, onSelect: (HeightGroup) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        HeightOption(HeightGroup.TALL, "+ 1,70", selected, onSelect, Modifier.weight(1f))
        HeightOption(HeightGroup.SHORT, "− 1,70", selected, onSelect, Modifier.weight(1f))
        HeightOption(HeightGroup.UNSPECIFIED, stringResource(R.string.height_prefer_not), selected, onSelect, Modifier.weight(1f))
    }
}

@Composable
private fun HeightOption(group: HeightGroup, label: String, selected: HeightGroup?, onSelect: (HeightGroup) -> Unit, modifier: Modifier) {
    val on = selected == group
    Box(
        modifier
            .background(if (on) Terra else MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
            .border(1.dp, if (on) Terra else MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
            .clickable { onSelect(group) }
            .padding(horizontal = 2.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = EyebrowTextStyle.copy(fontSize = 11.sp),
            textAlign = TextAlign.Center,
            color = if (on) Color.White else MaterialTheme.colorScheme.onSurface
        )
    }
}

/** El aviso de la hoja de votar cuando todavía no has dicho tu altura: se pide UNA vez, dentro del propio voto. */
@Composable
fun HeightPromptCard(selected: HeightGroup?, onSelect: (HeightGroup) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(Terra.copy(alpha = 0.12f), RoundedCornerShape(12.dp))
            .border(1.5.dp, Terra, RoundedCornerShape(12.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(stringResource(R.string.height_prompt_title), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Terra)
        Text(stringResource(R.string.height_prompt_body), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        HeightChoiceView(selected, onSelect)
    }
}

/** Los votos de un grado separados por la altura de quien vota: "MÁS DE 1,70 · 9 VOTOS" + sus barras, etc. */
@Composable
fun HeightVoteGroups(summary: GradeSummary) {
    val groups = listOf(
        "TALL" to stringResource(R.string.height_group_tall),
        "SHORT" to stringResource(R.string.height_group_short),
        "NONE" to stringResource(R.string.height_group_none)
    )
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        groups.forEach { (key, title) ->
            val votes = summary.votesByHeight[key].orEmpty()
            val total = votes.values.sum()
            if (total > 0) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val count = if (total == 1) stringResource(R.string.height_votes_one_caps)
                                else stringResource(R.string.height_votes_caps, total)
                    Text("$title · $count", style = EyebrowTextStyle.copy(fontSize = 10.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    VoteBars(votes, summary.displayedGrade, summary.myVote) { g ->
                        Color(com.meteomontana.android.domain.util.gradeArgb(g).first.toInt())
                    }
                }
            }
        }
    }
}

/** ¿Hay votos separados por altura? Si todos son "sin dato" se enseña la barra única de siempre. */
fun hasHeightData(summary: GradeSummary): Boolean =
    (summary.votesByHeight["TALL"].orEmpty().values.sum() + summary.votesByHeight["SHORT"].orEmpty().values.sum()) > 0
