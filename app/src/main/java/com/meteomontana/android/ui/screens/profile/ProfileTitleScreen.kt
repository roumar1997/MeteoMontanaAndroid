package com.meteomontana.android.ui.screens.profile

import com.meteomontana.android.domain.usecase.journal.ProfileJournalState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.UserRewards
import com.meteomontana.android.domain.usecase.journal.Achievement
import com.meteomontana.android.domain.usecase.journal.AchievementsCalculator
import com.meteomontana.android.ui.components.RewardsViewModel
import com.meteomontana.android.ui.components.achievementText
import com.meteomontana.android.ui.components.climberTypeLabel
import com.meteomontana.android.ui.components.colorFromHexOrNull
import com.meteomontana.android.ui.components.floating.ChoicePill
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.rewardStyle
import com.meteomontana.android.ui.components.rewardTitle
import com.meteomontana.android.ui.components.rarityLabel
import com.meteomontana.android.ui.components.tierColor
import com.meteomontana.android.ui.components.tierLabel
import com.meteomontana.android.ui.icons.CumbreIcons
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.PageCard
import com.meteomontana.android.ui.theme.Sans

/** Cómo te ven: si escalas vías o bloque, tu título y el logro que enseñas. Se guarda al tocarlo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileTitleScreen(onBack: () -> Unit, vm: RewardsViewModel = hiltViewModel(), journalVm: ProfileJournalViewModel = hiltViewModel()) {
    val rewards by vm.rewards.collectAsStateWithLifecycle()
    val failed by vm.failed.collectAsStateWithLifecycle()
    val journal by journalVm.state.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.load(null); journalVm.load(null) }
    FloatingPage(stringResource(R.string.pf_title_page), onBack) {
        val r = rewards
        if (failed) PageNote(stringResource(R.string.pf_action_failed))
        if (r == null) {
            if (!failed) PageNote(stringResource(R.string.pf_loading))
            return@FloatingPage
        }
        PageCard(stringResource(R.string.pf_how_they_see_you)) { RewardTags(r) }
        MenuTitle(stringResource(R.string.pf_choose_type))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            UserRewards.CLIMBER_TYPES.forEach { t -> ChoicePill(climberTypeLabel(t), r.climberType == t, { vm.chooseType(t) }) }
            ChoicePill(stringResource(R.string.pf_rather_not), r.climberType == null, { vm.chooseType("") })
        }
        TitleList(r, vm)
        FeaturedCard(r, journal, vm::feature)
    }
}

@Composable
private fun TitleList(r: UserRewards, vm: RewardsViewModel) {
    val unlocked = pluralStringResource(R.plurals.pf_titles_unlocked, r.approved, r.unlockedLevels.size, UserRewards.LEVELS.size, r.approved)
    MenuTitle(stringResource(R.string.pf_your_title), listOfNotNull(unlocked, r.nextLevel?.let { stringResource(R.string.pf_next_title, rewardTitle(it), it - r.approved) }).joinToString("\n"))
    MenuCard { Titles(r, vm) }
}

@Composable
private fun Titles(r: UserRewards, vm: RewardsViewModel) {
    val special = r.specialTitle?.takeIf { it.isNotBlank() }
    TitleRow(CumbreIcons.EyeOff, MaterialTheme.colorScheme.onSurfaceVariant, stringResource(R.string.pf_no_title), null, r.titleHidden, first = true, onClick = { vm.hideTitle() })
    if (special != null) {
        // El que ha puesto un admin manda sobre los de nivel: elegir otro no se vería.
        TitleRow(CumbreIcons.Trophy, colorFromHexOrNull(r.specialColor) ?: GOLD, special, stringResource(R.string.pf_special_title), !r.titleHidden, onClick = { vm.showTitle() })
        return
    }
    UserRewards.LEVELS.reversed().forEach { level ->
        val (color, icon) = rewardStyle(level)
        val open = level <= r.level
        TitleRow(
            if (open) icon else CumbreIcons.Lock, if (open) color else MaterialTheme.colorScheme.onSurfaceVariant, rewardTitle(level),
            if (level > 0) stringResource(R.string.pf_title_from, level) else null, !r.titleHidden && r.titleLevel == level
        ) { if (open) vm.chooseTitle(level) }
    }
}

private val GOLD = Color(0xFFB8860B)

@Composable
private fun TitleRow(icon: ImageVector, color: Color, label: String, detail: String?, on: Boolean, first: Boolean = false, onClick: () -> Unit) {
    if (!first) MenuLine()
    MenuRow(icon, label, onClick, detail, tint = color, labelColor = color, trailing = { MenuMark(on) })
}

@Composable
private fun Small(text: String) = Text(
    text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp)
)

/** El logro que se enseña bajo el nombre: uno de los conseguidos, o ninguno. */
@Composable
private fun FeaturedCard(r: UserRewards, journal: ProfileJournalState, onPick: (String) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val current = r.featuredAchievement?.let { AchievementsCalculator.byId(it) }
    MenuCard {
        MenuRow(CumbreIcons.Trophy, stringResource(R.string.pf_featured), { picking = true }, detail = current?.let { achievementText(it) } ?: stringResource(R.string.pf_featured_none))
    }
    if (!picking) return
    val mine = remember(journal.achievements) { journal.achievements.filter { it.unlocked }.sortedByDescending { it.tier.ordinal } }
    FloatingSheet(stringResource(R.string.pf_featured), { picking = false }) {
        fun pick(id: String) { picking = false; onPick(id) }
        TitleRow(CumbreIcons.EyeOff, MaterialTheme.colorScheme.onSurfaceVariant, stringResource(R.string.pf_featured_none), null, current == null, first = true) { pick("") }
        if (mine.isEmpty()) Small(stringResource(if (journal.loading) R.string.pf_loading else R.string.pf_achievements_none))
        mine.forEach { a: Achievement ->
            TitleRow(
                CumbreIcons.Trophy, tierColor(a.tier), achievementText(a), listOfNotNull(tierLabel(a.tier), rarityLabel(a.id, journal.rarity)).joinToString(" · "), a.id == r.featuredAchievement
            ) { pick(a.id) }
        }
    }
}
