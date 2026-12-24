package com.meteomontana.android.ui.screens.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.navigation.Routes
import com.meteomontana.android.ui.components.LocalSheetChrome
import com.meteomontana.android.ui.components.LocalSheetInsets
import com.meteomontana.android.ui.components.bleedInto
import com.meteomontana.android.ui.navigation.Navigator
import com.meteomontana.android.ui.screens.users.PublicProfileScreen

/** Pantallas de perfil y diario dentro del overlay. Navegan solo con [Navigator]. */
fun NavGraphBuilder.profileRoutes(nav: Navigator) {
    composable(Routes.PROFILE) { ProfileOverMap { onBubble -> ProfileScreen(visible = true, go = nav::navigate, onBubble = onBubble, opening = ProfileOpening(nav::back)) } }
    // El mismo perfil, abierto ya en Estadísticas.
    composable(
        Routes.JOURNAL_STATS,
        arguments = listOf(
            navArgument("uid") { type = NavType.StringType; nullable = true; defaultValue = null },
            navArgument("tab") { type = NavType.StringType; nullable = true; defaultValue = null }
        )
    ) { entry ->
        val uid = entry.arguments?.getString("uid")?.takeIf { it.isNotBlank() }
        val opening = ProfileOpening(nav::back, stats = true, gym = entry.arguments?.getString("tab") == GYM_TAB)
        ProfileOverMap { onBubble ->
            if (uid == null) ProfileScreen(visible = true, go = nav::navigate, onBubble = onBubble, opening = opening)
            else PublicProfileScreen(nav::navigate, onBubble, opening)
        }
    }
    composable(Routes.PROFILE_SETTINGS) { ProfileSettingsScreen(nav::back, nav::navigate) }
    composable(Routes.PROFILE_GEAR) { MyGearScreen(nav::back) }
    composable(Routes.PROFILE_TITLE) { ProfileTitleScreen(nav::back) }
    composable(Routes.HOME_GYM) { HomeGymScreen(nav::back) }
    composable(Routes.YEAR_GOAL) { YearGoalScreen(nav::back) }
    composable(Routes.SHARE_PROFILE, arguments = listOf(navArgument("uid") { type = NavType.StringType })) { ProfileSharePage(nav::back) }
    composable(Routes.ACHIEVEMENTS, arguments = listOf(navArgument("uid") { type = NavType.StringType; nullable = true; defaultValue = null })) { entry ->
        AchievementsScreen(entry.arguments?.getString("uid")?.takeIf { it.isNotBlank() }, nav::back)
    }
    journalRoutes(nav)
}

private const val GYM_TAB = "gym"

/** Un perfil abierto encima de otra pantalla: el mapa llega hasta detrás del reloj y de la barra. */
@Composable
internal fun ProfileOverMap(content: @Composable (onBubble: (Dp?) -> Unit) -> Unit) {
    val chrome = LocalSheetChrome.current
    DisposableEffect(Unit) {
        chrome.mapBehindClock = true
        onDispose { chrome.reset() }
    }
    Box(Modifier.fillMaxSize().bleedInto(LocalSheetInsets.current).background(MaterialTheme.colorScheme.background)) {
        content { height ->
            chrome.bubbleHidden = height == null
            chrome.bubbleLift = height ?: 0.dp
        }
    }
}

/** Diario: listados de ascensiones, escuelas, sectores y proyectos. */
private fun NavGraphBuilder.journalRoutes(nav: Navigator) {
    composable(Routes.EDIT_PROFILE) { EditProfileScreen(nav::back, { nav.navigate(Destination.ProfileGear) }) }
    composable(Routes.WEEKEND_ALERT) { WeekendAlertScreen(onBack = nav::back) }
    composable(
        route = Routes.JOURNAL_ENTRIES,
        arguments = listOf(
            navArgument("filter") { type = NavType.StringType; nullable = true; defaultValue = null },
            navArgument("uid") { type = NavType.StringType; nullable = true; defaultValue = null }
        )
    ) { entry ->
        DiaryScreen(DiaryOpening.of(entry.arguments?.getString("filter")), nav::back, nav::navigate)
    }
    composable(
        route = Routes.JOURNAL_SCHOOLS,
        arguments = listOf(navArgument("uid") { type = NavType.StringType; nullable = true; defaultValue = null })
    ) { DiarySchoolsScreen(nav::back, nav::navigate) }
    composable(
        route = Routes.JOURNAL_SECTORS,
        arguments = listOf(
            navArgument("school") { type = NavType.StringType; defaultValue = "" },
            navArgument("uid") { type = NavType.StringType; nullable = true; defaultValue = null }
        )
    ) { entry -> DiarySectorsScreen(entry.arguments?.getString("school").orEmpty(), nav::back, nav::navigate) }
    composable(
        route = Routes.PROJECTS,
        arguments = listOf(navArgument("uid") { type = NavType.StringType; nullable = true; defaultValue = null })
    ) { ProjectsScreen(nav::back, nav::navigate) }
}
