package com.meteomontana.android.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.UserRewards
import com.meteomontana.android.domain.repository.AchievementRarity
import com.meteomontana.android.domain.usecase.journal.AchievementGroup
import com.meteomontana.android.domain.usecase.journal.AchievementTier

/** Texto del título de cada nivel (0, 1, 5 … 50). */
@Composable
fun rewardTitle(level: Int): String = stringResource(when (level) {
    0 -> R.string.title_l0; 1 -> R.string.title_l1; 5 -> R.string.title_l5; 10 -> R.string.title_l10
    15 -> R.string.title_l15; 20 -> R.string.title_l20; 25 -> R.string.title_l25; 30 -> R.string.title_l30
    35 -> R.string.title_l35; 40 -> R.string.title_l40; 45 -> R.string.title_l45; else -> R.string.title_l50
})

/** El título más alto y los especiales brillan. */
internal const val TOP_TITLE = 50

@Composable
internal fun climberTypeLabel(type: String?): String = stringResource(when (type) {
    "ROUTES" -> R.string.climber_routes; "BOULDER" -> R.string.climber_boulder; "BOTH" -> R.string.climber_both
    else -> R.string.climber_none
})

@Composable
internal fun tierLabel(tier: AchievementTier): String = stringResource(when (tier) {
    AchievementTier.COMMON -> R.string.tier_common
    AchievementTier.UNCOMMON -> R.string.tier_uncommon
    AchievementTier.RARE -> R.string.tier_rare
    AchievementTier.EPIC -> R.string.tier_epic
    AchievementTier.LEGENDARY -> R.string.tier_legendary
})

@Composable
internal fun groupLabel(group: AchievementGroup): String = stringResource(when (group) {
    AchievementGroup.GRADES -> R.string.ach_group_grades
    AchievementGroup.IN_A_DAY -> R.string.ach_group_day
    AchievementGroup.TOTALS -> R.string.ach_group_totals
    AchievementGroup.VOLUME -> R.string.ach_group_volume
    AchievementGroup.STYLE -> R.string.ach_group_style
    AchievementGroup.EXPLORE -> R.string.ach_group_explore
    AchievementGroup.CONSISTENCY -> R.string.ach_group_consistency
    AchievementGroup.PROJECTS -> R.string.ach_group_projects
})

/** «Lo tiene el 3 % de los escaladores»; null mientras haya tan poca gente apuntada que el porcentaje no diga nada. */
@Composable
internal fun rarityLabel(id: String, rarity: AchievementRarity?): String? {
    if (rarity == null || rarity.totalUsers < MIN_USERS_FOR_PERCENT) return null
    val percent = rarity.percentById[id] ?: 0
    return if (percent < 1) stringResource(R.string.ach_pct_lt1) else stringResource(R.string.ach_pct, percent)
}

private const val MIN_USERS_FOR_PERCENT = 5

/** Qué es su título y cómo se consigue (espejo de titleInfo de iOS). */
@Composable
internal fun titleInfoText(r: UserRewards): String {
    val special = r.specialTitle
    if (!special.isNullOrBlank()) {
        val base = stringResource(R.string.title_info_special, special)
        val effect = rememberTitleEffectCatalog().find(r.titleEffect)
        return when (effect?.key) {
            null -> base
            "FAIRIES" -> base + " " + stringResource(R.string.title_info_fairies)
            "DRAGONS" -> base + " " + stringResource(R.string.title_info_dragons)
            else -> base + " " + stringResource(R.string.title_info_effect, effect?.name.orEmpty())
        }
    }
    if (r.titleLevel <= 0) return stringResource(R.string.title_info_starter, rewardTitle(0))
    return stringResource(R.string.title_info_level, rewardTitle(r.titleLevel), r.titleLevel, r.approved)
}
