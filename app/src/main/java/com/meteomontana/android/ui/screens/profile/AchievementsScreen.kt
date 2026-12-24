package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.repository.AchievementRarity
import com.meteomontana.android.domain.usecase.journal.Achievement
import com.meteomontana.android.domain.usecase.journal.AchievementGroup
import com.meteomontana.android.domain.usecase.journal.AchievementTier
import com.meteomontana.android.ui.components.floating.CumbreSwitch
import com.meteomontana.android.ui.components.achievementText
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FitWords
import com.meteomontana.android.ui.components.groupLabel
import com.meteomontana.android.ui.components.rarityLabel
import com.meteomontana.android.ui.components.tierColor
import com.meteomontana.android.ui.components.tierLabel
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.terraFillColor

/** Los logros de una persona ([uid] null = los míos), por apartados y con lo difícil que es cada uno. */
@Composable
internal fun AchievementsScreen(uid: String?, onBack: () -> Unit, vm: ProfileJournalViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(uid) { vm.load(uid) }
    var tier by rememberSaveable { mutableStateOf<AchievementTier?>(null) }
    var onlyGot by rememberSaveable { mutableStateOf(false) }
    FloatingPage(stringResource(R.string.pf_achievements), onBack) {
        val all = state.achievements
        if (state.loading || state.failed) {
            PageNote(stringResource(if (state.failed) R.string.pf_action_failed else R.string.pf_loading))
            return@FloatingPage
        }
        PageCard { Progress(all) }
        TierChips(all, tier) { tier = it }
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.ach_filter_only_got), Modifier.weight(1f), color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 14.5.sp))
            CumbreSwitch(onlyGot, { onlyGot = it })
        }
        val shown = all.filter { (tier == null || it.tier == tier) && (!onlyGot || it.unlocked) }
        if (shown.isEmpty()) PageNote(stringResource(R.string.pf_achievements_none))
        AchievementGroup.entries.forEach { group -> GroupCard(group, shown.filter { it.group == group }, state.rarity) }
    }
}

@Composable
private fun Progress(all: List<Achievement>) {
    val got = all.count { it.unlocked }
    val total = all.size
    Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("$got", color = MaterialTheme.colorScheme.onBackground, style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 28.sp))
        Text(stringResource(R.string.pf_of_total, total), Modifier.padding(bottom = 5.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 14.sp))
    }
    ShareBar(got, total, terraFillColor(), Modifier.fillMaxWidth())
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        AchievementTier.entries.forEach { t -> TierCount(t, all.filter { it.tier == t }, Modifier.weight(1f)) }
    }
}

/** «11/14» y de qué dificultad. */
@Composable
private fun TierCount(tier: AchievementTier, items: List<Achievement>, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text("${items.count { it.unlocked }}", color = tierColor(tier), style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 18.sp))
        Text("/${items.size}", Modifier.padding(bottom = 1.dp), color = tierColor(tier), style = TextStyle(fontFamily = Sans, fontSize = 12.sp))
    }
    FitWords(tierLabel(tier), MaterialTheme.colorScheme.onSurfaceVariant, TextStyle(fontFamily = Sans, fontSize = 11.sp))
}

@Composable
private fun TierChips(all: List<Achievement>, selected: AchievementTier?, onSelect: (AchievementTier?) -> Unit) =
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        ChoicePill(stringResource(R.string.pf_all_tiers), selected == null, { onSelect(null) })
        AchievementTier.entries.forEach { t ->
            if (all.any { it.tier == t }) ChoicePill(tierLabel(t), selected == t, { onSelect(t.takeIf { it != selected }) })
        }
    }

@Composable
private fun GroupCard(group: AchievementGroup, items: List<Achievement>, rarity: AchievementRarity?) {
    if (items.isEmpty()) return
    PageCard("${groupLabel(group)} · ${items.count { it.unlocked }}/${items.size}") {
        items.sortedWith(compareByDescending<Achievement> { it.unlocked }.thenBy { it.tier.ordinal }).forEachIndexed { i, a ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            AchievementRow(a, rarity)
        }
    }
}

@Composable
private fun AchievementRow(a: Achievement, rarity: AchievementRarity?) = Row(
    Modifier.fillMaxWidth().heightIn(min = 44.dp).alpha(if (a.unlocked) 1f else 0.55f), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically
) {
    Box(Modifier.size(38.dp).background(tierColor(a.tier).copy(alpha = 0.16f), CircleShape), contentAlignment = Alignment.Center) {
        Icon(if (a.unlocked) CumbreIcons.Trophy else CumbreIcons.Lock, null, tint = tierColor(a.tier), modifier = Modifier.size(20.dp))
    }
    TwoLines(achievementText(a), listOfNotNull(tierLabel(a.tier), rarityLabel(a.id, rarity)).joinToString(" · "), Modifier.weight(1f))
    a.unlockedOn?.takeIf { a.unlocked }?.let {
        Text(shortDay(it), color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontSize = 12.sp))
    }
}
