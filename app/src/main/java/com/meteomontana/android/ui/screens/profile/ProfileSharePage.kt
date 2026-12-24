package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.model.UserRewards
import com.meteomontana.android.domain.util.BubbleLabelSide
import com.meteomontana.android.domain.util.ClimbedSchool
import com.meteomontana.android.domain.util.GeoFrame
import com.meteomontana.android.domain.util.MapTiles
import com.meteomontana.android.domain.util.SchoolBubble
import com.meteomontana.android.domain.util.SchoolBubbles
import com.meteomontana.android.ui.components.RewardsViewModel
import com.meteomontana.android.ui.components.TOP_TITLE
import com.meteomontana.android.ui.components.colorFromHexOrNull
import com.meteomontana.android.ui.components.rewardTitle
import com.meteomontana.android.ui.components.userRing
import com.meteomontana.android.ui.screens.FloatingPage
import com.meteomontana.android.ui.screens.share.SHARE_WIDTH
import com.meteomontana.android.ui.screens.share.ShareChoices
import com.meteomontana.android.ui.screens.share.ShareFooter
import com.meteomontana.android.ui.screens.share.ShareFormat
import com.meteomontana.android.ui.screens.share.ShareGrade
import com.meteomontana.android.ui.screens.share.ShareImage
import com.meteomontana.android.ui.screens.share.ShareMap
import com.meteomontana.android.ui.screens.share.ShareMapCredit
import com.meteomontana.android.ui.screens.share.SharePage
import com.meteomontana.android.ui.screens.share.ShareText
import com.meteomontana.android.ui.screens.share.lineColor
import com.meteomontana.android.ui.screens.users.PublicProfileUiState
import com.meteomontana.android.ui.screens.users.PublicProfileViewModel
import com.meteomontana.android.ui.share.shareBaseUrl
import com.meteomontana.android.ui.theme.NoFontPadding
import com.meteomontana.android.ui.theme.Sans
import com.meteomontana.android.ui.theme.Serif
import kotlin.math.log2

/** Lo que sale en la imagen de un perfil. */
private data class ProfileShot(val profile: PublicProfile, val boulders: Tally, val routes: Tally, val schools: List<ClimbedSchool>, val rewards: UserRewards?) {
    val name: String get() = profile.displayName ?: profile.username.orEmpty()
    val handle: String get() = profile.username ?: profile.uid.take(HANDLE_LENGTH)
}

/** Cuántos y el grado más duro. */
private data class Tally(val count: Int, val best: String?)

/** Compartir un perfil, el mío o el de otra persona: quién es, su mapa y sus números. */
@Composable
internal fun ProfileSharePage(
    onBack: () -> Unit, vm: PublicProfileViewModel = hiltViewModel(), journalVm: ProfileJournalViewModel = hiltViewModel(), rewardsVm: RewardsViewModel = hiltViewModel()
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val journal by journalVm.state.collectAsStateWithLifecycle()
    val rewards by rewardsVm.rewards.collectAsStateWithLifecycle()
    val s = state as? PublicProfileUiState.Success
    LaunchedEffect(s?.profile?.uid) {
        if (s == null) return@LaunchedEffect
        val uid = s.profile.uid.takeUnless { s.me }
        rewardsVm.load(uid)
        if (!s.profile.locked) journalVm.load(uid)
    }
    // Con el diario a medias la imagen saldría sin mapa y con ceros.
    if (s == null || (!s.profile.locked && (journal.loading || journal.failed))) {
        val failed = state is PublicProfileUiState.Error || journal.failed
        FloatingPage(stringResource(R.string.pf_share), onBack) { PageNote(stringResource(if (failed) R.string.pf_action_failed else R.string.pf_loading)) }
        return
    }
    val stats = journal.stats ?: s.stats
    val shot = remember(s.profile, stats, journal.climbed, rewards) {
        ProfileShot(
            s.profile, Tally(stats?.boulderCount ?: 0, stats?.maxBoulderGrade), Tally(stats?.routeCount ?: 0, stats?.maxRouteGrade),
            journal.climbed, rewards
        )
    }
    var format by rememberSaveable { mutableStateOf(ShareFormat.STORY) }
    val link = "${shareBaseUrl()}/s/u/${shot.handle}"
    val text = ShareText(stringResource(if (s.me) R.string.pf_share_text_own else R.string.pf_share_text_other, shot.name, link), link)
    SharePage(format, text, onBack, options = {
        ShareChoices(listOf(ShareFormat.STORY to stringResource(R.string.fl_share_story), ShareFormat.POST to stringResource(R.string.fl_share_post)), format) { format = it }
    }, title = stringResource(R.string.pf_share)) { ProfileCard(shot, format) }
}

private val W = SHARE_WIDTH.dp

@Composable
private fun ProfileCard(shot: ProfileShot, format: ShareFormat) {
    val story = format == ShareFormat.STORY
    val h = format.height.dp
    // El hueco del mapa entre el nombre y los números.
    val area = if (story) 322.dp to 458.dp else 200.dp to 300.dp
    SchoolsMap(shot.schools, h, area.first, area.second, circles = story)
    Shade()
    Column(
        Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = if (story) 18.dp else 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Face(shot.profile, if (story) 72.dp else 60.dp)
        Words(shot.name, if (shot.name.length > 16) 24 else 30, serif = true)
        Words("@${shot.handle}", 13, alpha = 0.85f)
        shot.rewards?.let { ShotTitle(it) }
    }
    Column(Modifier.fillMaxSize().padding(start = 18.dp, end = 18.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(18.dp, Alignment.Bottom)) {
        if (!shot.profile.locked) Numbers(shot)
        ShareFooter("Cumbre", stringResource(R.string.pf_climb_with_me), null)
    }
    ShareMapCredit(Modifier.fillMaxSize().wrapContentSize(Alignment.BottomEnd))
}

@Composable
private fun Shade() {
    val dark = Color(0xFF141412)
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to dark.copy(alpha = 0.72f), 0.42f to dark.copy(alpha = 0.25f), 0.62f to dark.copy(alpha = 0.2f), 1f to dark.copy(alpha = 0.88f))))
}

@Composable
private fun Face(p: PublicProfile, size: Dp) {
    val frame = Modifier.padding(6.dp).userRing(p.uid, size).size(size).clip(CircleShape).background(Color(0xFFEBE7DD))
    val url = p.photoUrl
    if (url != null) ShareImage(url, frame, maxSide = 400)
    else Box(frame, contentAlignment = Alignment.Center) {
        Text((p.displayName ?: p.username ?: "?").take(1).uppercase(), color = Color(0xFFC2410C), style = TextStyle(fontFamily = Serif, fontWeight = FontWeight.Bold, fontSize = 36.sp))
    }
}

@Composable
private fun ShotTitle(r: UserRewards) {
    if (r.titleHidden) return
    val special = r.specialTitle?.takeIf { it.isNotBlank() }
    val shines = special != null || r.titleLevel >= TOP_TITLE
    val gold = Color(0xFFF1C644)
    val border = colorFromHexOrNull(r.specialColor).takeIf { special != null } ?: if (shines) gold else Color.White.copy(alpha = 0.7f)
    val name = special ?: rewardTitle(r.titleLevel)
    Text(
        if (shines) "✦ $name ✦" else name, Modifier.clip(CircleShape).background(Color(0x66141412)).border(1.dp, border, CircleShape).padding(horizontal = 12.dp, vertical = 5.dp),
        color = if (special == null && shines) gold else Color.White, maxLines = 1,
        style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, platformStyle = NoFontPadding)
    )
}

@Composable
private fun Numbers(shot: ProfileShot) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(26.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.Top) {
    Number(shot.boulders.count, stringResource(R.string.pf_boulders).lowercase(), shot.boulders.best)
    Number(shot.routes.count, stringResource(R.string.pf_routes).lowercase(), shot.routes.best)
    Number(shot.schools.size, stringResource(R.string.pf_schools).lowercase(), null)
}

@Composable
private fun Number(count: Int, label: String, best: String?) = Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
    Words("$count", 30, serif = true)
    Words(label, 12)
    if (count > 0) ShareGrade(best, 11)
}

@Composable
private fun Words(text: String, size: Int, serif: Boolean = false, alpha: Float = 1f) = Text(
    text, color = Color.White.copy(alpha = alpha), maxLines = 1, overflow = TextOverflow.Ellipsis,
    style = TextStyle(
        fontFamily = if (serif) Serif else Sans, fontWeight = if (serif) FontWeight.Bold else FontWeight.Medium, fontSize = size.sp, lineHeight = (size * 1.15f).sp,
        shadow = Shadow(Color.Black.copy(alpha = 0.6f), blurRadius = 6f), textAlign = TextAlign.Center, platformStyle = NoFontPadding
    )
)

/** Dónde se abre el mapa cuando aún no hay escuelas: la península. */
private const val HOME_LAT = 40.4
private const val HOME_LON = -3.7
private const val HOME_ZOOM = 7

/** Lado de tesela más grande que se pinta, y el de un mapa normal: de ahí sale el zoom equivalente. */
private const val TILE = 128.0
private const val MAP_TILE = 512.0

/** El satélite con sus escuelas dentro del hueco [top]–[bottom]. */
@Composable
private fun SchoolsMap(schools: List<ClimbedSchool>, height: Dp, top: Dp, bottom: Dp, circles: Boolean) {
    val middle = DpOffset(W / 2, (top + bottom) / 2)
    val frame = remember(schools) { SchoolBubbles.frame(schools) }
    if (frame == null) {
        ShareMap(HOME_LAT, HOME_LON, W, height, middle, zoom = HOME_ZOOM)
        return
    }
    // El zoom más cercano en el que caben; las teselas se encogen lo justo para llenar el hueco.
    val (zoom, side) = remember(frame, top, bottom) { fitTiles(frame, (bottom - top).value) }
    val lat = (frame.north + frame.south) / 2
    val lon = (frame.west + frame.east) / 2
    ShareMap(lat, lon, W, height, middle, zoom = zoom, side = side.dp)
    if (!circles) return
    val (cx, cy) = MapTiles.position(lat, lon, zoom)
    remember(schools, zoom, side) { SchoolBubbles.group(schools, zoom + log2(side / MAP_TILE), ::bubbleLabel) }.forEach { b ->
        val (x, y) = MapTiles.position(b.main.lat, b.main.lon, zoom)
        Circle(b, middle.x + (side * (x - cx)).dp, middle.y + (side * (y - cy)).dp)
    }
}

/** Zoom y lado de tesela (de medio a uno entero) con los que [frame] llena el hueco. */
private fun fitTiles(frame: GeoFrame, height: Float): Pair<Int, Double> {
    for (z in MAX_ZOOM downTo MIN_ZOOM) {
        val (west, north) = MapTiles.position(frame.north, frame.west, z)
        val (east, south) = MapTiles.position(frame.south, frame.east, z)
        val side = minOf(MAP_WIDTH / (east - west), height / (south - north))
        if (side >= TILE / 2) return z to minOf(side, TILE)
    }
    return MIN_ZOOM to TILE
}

private const val MAX_ZOOM = 12
private const val MIN_ZOOM = 2
private const val MAP_WIDTH = 250.0

@Composable
private fun Circle(b: SchoolBubble, x: Dp, y: Dp) {
    val size = b.size.dp
    Box(Modifier.offset(x - size / 2, y - size / 2).size(size).background(lineColor(b.maxGrade), CircleShape).padding(3.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
        Text("${b.ascents}", color = Color(0xFF1C1C1A), style = TextStyle(fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 12.sp, platformStyle = NoFontPadding))
    }
    if (b.side == BubbleLabelSide.NONE) return
    val r = size / 2
    val (at, align) = when (b.side) {
        BubbleLabelSide.ABOVE -> DpOffset(x - LABEL / 2, y - r - 16.dp) to TextAlign.Center
        BubbleLabelSide.RIGHT -> DpOffset(x + r + 3.dp, y - 7.dp) to TextAlign.Start
        BubbleLabelSide.LEFT -> DpOffset(x - r - 3.dp - LABEL, y - 7.dp) to TextAlign.End
        else -> DpOffset(x - LABEL / 2, y + r + 2.dp) to TextAlign.Center
    }
    Text(
        bubbleLabel(b.schools), Modifier.offset(at.x, at.y).widthIn(min = LABEL, max = LABEL), color = Color.White, maxLines = 1, softWrap = false,
        style = TextStyle(
            fontFamily = Sans, fontWeight = FontWeight.Bold, fontSize = 11.sp, textAlign = align, shadow = Shadow(Color.Black, blurRadius = 6f), platformStyle = NoFontPadding
        )
    )
}

private val LABEL = 180.dp
