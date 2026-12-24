package com.meteomontana.android.ui.components

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meteomontana.android.domain.model.UserRewards
import com.meteomontana.android.domain.usecase.profile.GetMyRewardsUseCase
import com.meteomontana.android.domain.usecase.profile.GetUserRewardsUseCase
import com.meteomontana.android.domain.usecase.profile.UpdateMyRewardsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Título, si se es viero o bloquero y el logro que se enseña: los de una persona, o los míos para cambiarlos. */
@HiltViewModel
class RewardsViewModel @Inject constructor(
    private val getUserRewards: GetUserRewardsUseCase,
    private val getMyRewards: GetMyRewardsUseCase,
    private val updateMyRewards: UpdateMyRewardsUseCase,
    private val badgeStore: UserBadgeStore
) : ViewModel() {
    private val _rewards = MutableStateFlow<UserRewards?>(null)
    val rewards: StateFlow<UserRewards?> = _rewards.asStateFlow()

    /** No se han podido traer o guardar. */
    private val _failed = MutableStateFlow(false)
    val failed: StateFlow<Boolean> = _failed.asStateFlow()

    /** [uid] null = los míos. Si falla se queda lo que hubiera. */
    fun load(uid: String?): Job = attempt { _rewards.value = if (uid == null) getMyRewards() else getUserRewards(uid) }

    fun chooseType(type: String) = update(climberType = type)

    /** Poner un título vuelve a enseñarlo si estaba escondido. */
    fun chooseTitle(level: Int) = update(titleLevel = level, titleHidden = false)

    fun hideTitle() = update(titleHidden = true)

    /** Vuelve a enseñar el título especial, que manda sobre el del nivel. */
    fun showTitle() = update(titleHidden = false)

    /** «» = ninguno. */
    fun feature(achievement: String) = update(featured = achievement)

    private fun update(climberType: String? = null, titleLevel: Int? = null, featured: String? = null, titleHidden: Boolean? = null) = attempt {
        val saved = updateMyRewards(climberType, titleLevel, featured, titleHidden)
        _rewards.value = saved
        badgeStore.refresh(saved.uid) // la aureola sigue al título elegido
    }

    private fun attempt(block: suspend () -> Unit): Job =
        viewModelScope.launch {
            try {
                block()
                _failed.value = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _failed.value = true
            }
        }
}
