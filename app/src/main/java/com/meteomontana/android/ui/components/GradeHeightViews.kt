package com.meteomontana.android.ui.components

import com.meteomontana.android.ui.theme.onSoftTerraColor
import com.meteomontana.android.ui.theme.softTerraColor
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.domain.util.gradeArgb
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.GradeSummary
import com.meteomontana.android.domain.model.HeightGroup
import com.meteomontana.android.domain.model.HeightSplit

// Votar el grado teniendo en cuenta la ALTURA (2026-10-15). Espejo de GradeHeightViews.swift de iOS: cada persona elige
// UNA vez si mide más o menos de 1,70 m (privado, en la mochilita) y sus votos se agrupan con los de su altura. Si los
// dos grupos votan un grado muy distinto, el grado se "parte" en dos colores.

/** Los grados sueltos de un grado, en minúsculas ("6b+/6c" → ["6b+", "6c"]; "6b" → ["6b"]; vacío → []). */
fun gradeParts(grade: String?): List<String> =
    grade?.trim()?.lowercase()?.split("/")?.map { it.trim() }?.filter { it.isNotEmpty() } ?: emptyList()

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

/** El aviso de la hoja de votar cuando todavía no has dicho tu altura: se pide UNA vez, dentro del propio voto. */
@Composable
fun HeightPromptCard(selected: HeightGroup?, onSelect: (HeightGroup) -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(softTerraColor()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(R.string.height_prompt_title), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = onSoftTerraColor())
        Text(stringResource(R.string.height_prompt_body), fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onBackground)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(HeightGroup.TALL, HeightGroup.SHORT).forEach { g -> ChoicePill(heightLabel(g), selected == g, { onSelect(g) }, Modifier.weight(1f)) }
        }
        ChoicePill(stringResource(R.string.height_prefer_not), selected == HeightGroup.UNSPECIFIED, { onSelect(HeightGroup.UNSPECIFIED) }, Modifier.fillMaxWidth())
    }
}

/** Los votos de un grado separados por la altura de quien vota: «Más de 1,70 · 9 votos» y sus barras. */
@Composable
fun HeightVoteGroups(summary: GradeSummary) {
    val groups = listOf("TALL" to R.string.height_group_tall, "SHORT" to R.string.height_group_short, "NONE" to R.string.height_group_none)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        groups.forEach { (key, title) ->
            val votes = summary.votesByHeight[key].orEmpty()
            val total = votes.values.sum()
            if (total > 0) Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "${stringResource(title)} · ${pluralStringResource(R.plurals.height_votes, total, total)}",
                    fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                VoteBars(votes, summary.displayedGrade, summary.myVote) { g -> Color(gradeArgb(g).first.toInt()) }
            }
        }
    }
}

/** ¿Hay votos separados por altura? Si todos son "sin dato" se enseña la barra única de siempre. */
fun hasHeightData(summary: GradeSummary): Boolean =
    (summary.votesByHeight["TALL"].orEmpty().values.sum() + summary.votesByHeight["SHORT"].orEmpty().values.sum()) > 0
