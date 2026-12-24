package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.UserRewards
import com.meteomontana.android.domain.usecase.journal.AchievementsCalculator
import com.meteomontana.android.ui.components.TOP_TITLE
import com.meteomontana.android.ui.components.VerifiedCheck
import com.meteomontana.android.ui.components.achievementText
import com.meteomontana.android.ui.components.climberTypeLabel
import com.meteomontana.android.ui.components.colorFromHexOrNull
import com.meteomontana.android.ui.components.floating.FitText
import com.meteomontana.android.ui.components.floating.FloatingSheet
import com.meteomontana.android.ui.components.floating.SheetNote
import com.meteomontana.android.ui.components.okColor
import com.meteomontana.android.ui.components.rememberHasTitleEffect
import com.meteomontana.android.ui.components.rewardTitle
import com.meteomontana.android.ui.components.tierColor
import com.meteomontana.android.ui.components.titleInfoText
import com.meteomontana.android.ui.guide.guideTarget
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import com.meteomontana.android.ui.theme.onSoftTerraColor
import com.meteomontana.android.ui.theme.softTerraColor

private val IdentityShape = RoundedCornerShape(24.dp)

/** Quién es: foto con su aureola, nombre, a quién sigue y quién le sigue, y su título. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfileIdentityCard(
    p: ProfilePerson, rewards: UserRewards?, onFollowing: () -> Unit, onFollowers: () -> Unit, onTitle: () -> Unit, onPhotoChanged: () -> Unit,
    modifier: Modifier = Modifier
) {
    // Las figuras del efecto (hadas, dragones, furgo, cámara) dan vueltas por fuera del círculo: la foto se encoge un
    // poco, la tarjeta les deja sitio y no recorta lo que asome.
    val effect = rememberHasTitleEffect(p.uid)
    val height = if (effect) 122.dp else 104.dp
    Row(
        modifier.fillMaxWidth().shadow(4.dp, IdentityShape, clip = false).background(MaterialTheme.colorScheme.background, IdentityShape).heightIn(min = height),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.width(if (effect) 118.dp else 100.dp).heightIn(min = height), contentAlignment = Alignment.Center) {
            ProfilePhoto(p, onPhotoChanged, size = if (effect) 50.dp else 58.dp, animated = effect)
        }
        IdentityText(p, rewards, onFollowing, onFollowers, onTitle)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RowScope.IdentityText(p: ProfilePerson, rewards: UserRewards?, onFollowing: () -> Unit, onFollowers: () -> Unit, onTitle: () -> Unit) =
    Column(Modifier.weight(1f).padding(end = 10.dp, top = 8.dp, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Box(Modifier.weight(1f, fill = false)) { FitText(p.name, MaterialTheme.colorScheme.onBackground, TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 22.sp, platformStyle = NoFontPadding)) }
            VerifiedCheck(p.uid, 18.dp)
        }
        Text("@${p.handle}", color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, style = identityText())
        FlowRow(Modifier.guideTarget("profile.follows"), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            FollowCount(p.following, stringResource(R.string.pf_following), !p.locked, onFollowing)
            FollowCount(p.followers, pluralStringResource(R.plurals.pf_followers, p.followers?.toInt() ?: 0), !p.locked, onFollowers)
        }
        ProfileTags(p, rewards, onTitle)
    }

private fun identityText() = TextStyle(fontFamily = Sans, fontSize = 13.5.sp, platformStyle = NoFontPadding)

@Composable
private fun FollowCount(count: Long?, label: String, enabled: Boolean, onClick: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onBackground
    Text(
        buildAnnotatedString { withStyle(SpanStyle(color = ink, fontWeight = FontWeight.Bold)) { append(count?.toString() ?: "—") }; append(" $label") },
        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 6.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, style = identityText()
    )
}

/** Título, si escala vías o bloque, y lo que se ha ganado. En lo mío se toca para elegirlo; en lo de otros, cuenta qué es. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileTags(p: ProfilePerson, r: UserRewards?, onTitle: () -> Unit) {
    var info by remember { mutableStateOf<String?>(null) }
    val titleInfo = r?.let { titleInfoText(it) }
    val trustedInfo = stringResource(R.string.badge_trusted_info)
    FlowRow(Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (r != null && !r.titleHidden) TitleTag(r) { if (p.own) onTitle() else info = titleInfo }
        val type = r?.climberType
        if (type != null) Tag(climberTypeLabel(type), onSoftTerraColor(), softTerraColor(), if (p.own) onTitle else null)
        else if (p.own && r != null) Tag(stringResource(R.string.pf_choose_type), onSoftTerraColor(), softTerraColor(), onTitle)
        r?.featuredAchievement?.let { AchievementsCalculator.byId(it) }?.let { a -> Tag("★ ${achievementText(a)}", tierColor(a.tier), tierColor(a.tier).copy(alpha = 0.14f), if (p.own) onTitle else null) }
        if (r != null && "TRUSTED" in r.badges) Tag(stringResource(R.string.badge_trusted), okColor(), okColor().copy(alpha = 0.18f)) { info = trustedInfo }
        if (p.premium) Tag(stringResource(R.string.pf_premium), onSoftTerraColor(), softTerraColor(), null)
        if (p.followsMe) Tag(stringResource(R.string.public_profile_screen_v2_te_sigue), MaterialTheme.colorScheme.onSurfaceVariant, MaterialTheme.colorScheme.surface, null)
    }
    info?.let { text -> FloatingSheet(stringResource(R.string.pf_title_info), { info = null }) { SheetNote(text) } }
}

/** Lo mismo que se ve bajo el nombre, para enseñar cómo queda al elegirlo. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RewardTags(r: UserRewards) = FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
    if (!r.titleHidden) TitleTag(r) {} else TagText(stringResource(R.string.pf_no_title), MaterialTheme.colorScheme.onSurfaceVariant, Modifier)
    r.climberType?.let { Tag(climberTypeLabel(it), onSoftTerraColor(), softTerraColor(), null) }
    r.featuredAchievement?.let { AchievementsCalculator.byId(it) }?.let { a -> Tag("★ ${achievementText(a)}", tierColor(a.tier), tierColor(a.tier).copy(alpha = 0.14f), null) }
}

@Composable
private fun TitleTag(r: UserRewards, onClick: () -> Unit) {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val special = r.specialTitle?.takeIf { it.isNotBlank() }
    val text = special ?: rewardTitle(r.titleLevel)
    val shines = special != null || r.titleLevel >= TOP_TITLE
    val ink = colorFromHexOrNull(r.specialColor).takeIf { special != null }
        ?: if (r.titleLevel >= TOP_TITLE) { if (dark) Color(0xFFF1C644) else Color(0xFF8F6A00) } else com.meteomontana.android.ui.components.rewardStyle(r.titleLevel).first
    val border = if (special == null && shines) Color(0xFFC79A1B) else ink
    TagText(if (shines) "✦ $text ✦" else text, ink, Modifier.clip(CircleShape).border(1.dp, border, CircleShape).clickable(role = Role.Button, onClick = onClick))
}

@Composable
private fun Tag(text: String, color: Color, background: Color, onClick: (() -> Unit)?) =
    TagText(text, color, Modifier.clip(CircleShape).background(background).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier))

@Composable
private fun TagText(text: String, color: Color, modifier: Modifier) = Text(
    text, modifier.padding(horizontal = 8.dp, vertical = 3.5.dp), color = color, maxLines = 1, softWrap = false,
    style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.SemiBold, fontSize = 10.5.sp, platformStyle = NoFontPadding)
)
