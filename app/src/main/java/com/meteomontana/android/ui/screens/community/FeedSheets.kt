package com.meteomontana.android.ui.screens.community

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.meteomontana.android.R
import com.meteomontana.android.domain.model.FeedPost
import com.meteomontana.android.ui.components.ModerationViewModel
import com.meteomontana.android.ui.components.ReportDialog
import com.meteomontana.android.ui.components.floating.ConfirmSheet

/** Lo que se abre encima al tocar un botón de una publicación. */
internal sealed interface FeedAsk {
    val post: FeedPost

    data class Comments(override val post: FeedPost) : FeedAsk
    data class Share(override val post: FeedPost) : FeedAsk
    data class Delete(override val post: FeedPost) : FeedAsk
    data class Report(override val post: FeedPost) : FeedAsk
}

/** Lo que la lista tiene que cambiar por lo que se haga en la hoja. */
internal class FeedSheetHost(
    val moderation: ModerationViewModel,
    val onOpenUser: (String) -> Unit,
    /** Hay uno más (o uno menos) en los comentarios de esa publicación. */
    val onCommentCount: (postId: Long, delta: Int) -> Unit,
    val onDelete: (FeedPost, (Boolean) -> Unit) -> Unit
)

@Composable
internal fun FeedSheets(ask: FeedAsk?, host: FeedSheetHost, onDismiss: () -> Unit) {
    val context = LocalContext.current
    when (ask) {
        null -> Unit
        is FeedAsk.Comments -> FeedCommentsSheet(ask.post, host.onOpenUser, { host.onCommentCount(ask.post.id, it) }, onDismiss)
        is FeedAsk.Share -> FeedSharePage(ask.post, onDismiss)
        is FeedAsk.Delete -> {
            val done = stringResource(R.string.fd_deleted)
            val failed = stringResource(R.string.fd_delete_failed)
            ConfirmSheet(
                stringResource(R.string.fd_delete_title), stringResource(if (ask.post.isAscent) R.string.fd_delete_text else R.string.fd_delete_auto_text),
                stringResource(R.string.common_delete), onConfirm = { host.onDelete(ask.post) { ok -> Toast.makeText(context, if (ok) done else failed, Toast.LENGTH_LONG).show() } }, onDismiss
            )
        }
        is FeedAsk.Report -> ReportDialog(
            title = stringResource(R.string.feed_report_post), authorLabel = ask.post.author.shownName,
            onReport = { reason, alsoBlock, details ->
                host.moderation.report("FEED_POST", ask.post.id.toString(), reason, details = details, alsoBlockUid = if (alsoBlock) ask.post.author.uid else null)
            },
            onDismiss = onDismiss
        )
    }
}
