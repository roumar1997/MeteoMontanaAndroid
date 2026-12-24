package com.meteomontana.android.ui.screens.community

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.FeedPost
import com.meteomontana.android.domain.usecase.feed.FeedScope
import com.meteomontana.android.domain.usecase.feed.GetFeedPageUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** Las vistas del Feed. En la clasificación no hay publicaciones: tiene su propio ViewModel. */
enum class FeedTab(internal val scope: String?) {
    ALL(FeedScope.ALL), FOLLOWING(FeedScope.FOLLOWING), MINE(FeedScope.MINE), RANKING(null)
}

/** «Mostrar»: solo esconde lo que ya se ha cargado; las páginas siguen viniendo enteras. */
enum class FeedFilter {
    ALL, SENDS, NEW_BLOCKS;

    fun accepts(post: FeedPost): Boolean = when (this) {
        ALL -> true
        SENDS -> post.isAscent
        NEW_BLOCKS -> !post.isAscent
    }
}

private const val PAGE_SIZE = 20

@HiltViewModel
class FeedViewModel @Inject constructor(
    @ApplicationContext context: Context,
    getFeedPage: GetFeedPageUseCase,
    actions: FeedPostActions
) : ViewModel() {

    // Se recuerda la última vista y el último filtro.
    private val prefs = context.getSharedPreferences("feed", Context.MODE_PRIVATE)

    private val _tab = MutableStateFlow(saved("tab", FeedTab.ALL))
    val tab: StateFlow<FeedTab> = _tab.asStateFlow()

    private val _filter = MutableStateFlow(saved("filter", FeedFilter.ALL))
    val filter: StateFlow<FeedFilter> = _filter.asStateFlow()

    private val pagers: Map<FeedTab, FeedPager> = FeedTab.entries.mapNotNull { t ->
        t.scope?.let { scope -> t to FeedPager(viewModelScope, actions, PAGE_SIZE) { before -> getFeedPage(scope, before, PAGE_SIZE) } }
    }.toMap()

    init { refreshSilent() }

    /** La lista de una vista; null en la clasificación. */
    fun pager(tab: FeedTab): FeedPager? = pagers[tab]

    fun selectFilter(filter: FeedFilter) {
        prefs.edit().putString("filter", filter.name).apply()
        _filter.value = filter
    }

    fun selectTab(tab: FeedTab) {
        if (tab == _tab.value) return
        prefs.edit().putString("tab", tab.name).apply()
        _tab.value = tab
        refreshSilent()
    }

    /** Pone al día la vista actual sin vaciar lo que ya se ve. */
    fun refreshSilent() { pagers[_tab.value]?.load() }

    private inline fun <reified T : Enum<T>> saved(key: String, default: T): T =
        prefs.getString(key, null)?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
}
