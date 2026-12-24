package com.meteomontana.android.ui.screens.detail.stone

import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.outlined.Map
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.firebase.auth.FirebaseAuth
import com.meteomontana.android.domain.model.BetaLink
import com.meteomontana.android.domain.model.Block
import com.meteomontana.android.domain.model.BlockLine
import com.meteomontana.android.domain.model.LineComment
import com.meteomontana.android.domain.model.OrientationSummary
import com.meteomontana.android.domain.model.SunHours
import com.meteomontana.android.ui.components.CommunityVoteViewModel
import com.meteomontana.android.ui.components.GradeBadge
import com.meteomontana.android.ui.components.ModerationViewModel

/** Lo que pone la gente en una piedra: orientación, sol, votos de grado, vídeos y comentarios. Se pide todo una vez al abrirla. */
@Stable
internal class StoneCommunity(
    val votes: CommunityVoteViewModel, val links: BetaLinksViewModel, val comments: LineCommentsViewModel, val moderation: ModerationViewModel,
    val myUid: String?, val aspects: List<OrientationSummary>, private val sunByPhoto: Map<Int?, SunHours>,
    private val badges: Map<String, GradeBadge>, private val allLinks: List<BetaLink>, private val allComments: List<LineComment>
) {
    val sun: SunHours? get() = sunByPhoto[null]
    fun sunOf(photo: Int?): SunHours? = sunByPhoto[photo]

    fun linksOf(lineId: String?): List<BetaLink> = allLinks.filter { it.lineId == lineId }.sortedByDescending { it.createdAt ?: "" }

    /** Los más útiles primero; a igualdad, los más nuevos. */
    fun commentsOf(lineId: String?): List<LineComment> = allComments.filter { it.lineId == lineId }
        .sortedWith(compareByDescending<LineComment> { it.upvotesCount - it.downvotesCount }.thenByDescending { it.createdAt ?: "" })

    fun marks(line: BlockLine, journal: StoneJournal, stars: LineStars) = LineMarks(
        done = line.id in journal.done, ascent = journal.ascents[line.id], project = line.id in journal.projects, stars = stars,
        videos = allLinks.count { it.lineId == line.id }, comments = allComments.count { it.lineId == line.id },
        badge = badges[line.id], voted = badges[line.id]?.mine != null
    )
}

/** Pide lo de la comunidad para [block] y lo mantiene al día. Lo denunciado desaparece al momento para quien lo denuncia. */
@Composable
internal fun rememberStoneCommunity(block: Block): StoneCommunity {
    val votes: CommunityVoteViewModel = hiltViewModel()
    val links: BetaLinksViewModel = hiltViewModel()
    val comments: LineCommentsViewModel = hiltViewModel()
    val moderation: ModerationViewModel = hiltViewModel()
    val context = LocalContext.current
    LaunchedEffect(block.id) {
        votes.clearForBlock()
        votes.loadOrientation(block.id)
        votes.loadSun(block.id, null)
        votes.loadGradeCounts(block.lines.map { it.id }.filter { it.isNotBlank() })
        votes.loadMyHeight()
        links.load(block.id)
        comments.load(block.id)
    }
    val error by votes.error.collectAsStateWithLifecycle()
    val linkError by links.failed.collectAsStateWithLifecycle()
    val commentError by comments.failed.collectAsStateWithLifecycle()
    LaunchedEffect(error, linkError, commentError) {
        listOfNotNull(error, linkError, commentError).forEach { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show() }
        votes.consumeError(); links.failureShown(); comments.failureShown()
    }
    val aspects by votes.orientation.collectAsStateWithLifecycle()
    val sun by votes.sun.collectAsStateWithLifecycle()
    val badges by votes.gradeBadges.collectAsStateWithLifecycle()
    val allLinks by links.links.collectAsStateWithLifecycle()
    val allComments by comments.comments.collectAsStateWithLifecycle()
    val hidden by moderation.hiddenIds.collectAsStateWithLifecycle()
    val uid = remember { FirebaseAuth.getInstance().currentUser?.uid }
    return remember(block.id, aspects, sun, badges, allLinks, allComments, hidden) {
        StoneCommunity(
            votes, links, comments, moderation, uid, aspects, sun, badges,
            allLinks.filter { it.blockId == block.id && "BETA_LINK:${it.id}" !in hidden },
            allComments.filter { it.blockId == block.id && "COMMENT:${it.id}" !in hidden }
        )
    }
}
