package com.meteomontana.android.ui.screens.users

import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.meteomontana.android.navigation.Routes
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.navigation.Navigator
import com.meteomontana.android.ui.screens.profile.ProfileOpening
import com.meteomontana.android.ui.screens.profile.ProfileOverMap

/** Perfil público, seguidores, solicitudes y búsqueda de personas dentro del overlay. */
fun NavGraphBuilder.userRoutes(nav: Navigator) {
    composable(
        route = Routes.PUBLIC_PROFILE,
        arguments = listOf(navArgument("uid") { type = NavType.StringType })
    ) {
        ProfileOverMap { onBubble -> PublicProfileScreen(nav::navigate, onBubble, ProfileOpening(nav::back)) }
    }
    composable(
        route = Routes.FOLLOW_LIST,
        arguments = listOf(
            navArgument("uid") { type = NavType.StringType },
            navArgument("mode") { type = NavType.StringType }
        )
    ) {
        FollowListScreen(
            onBack = nav::back,
            onUserClick = { uid -> nav.navigate(Destination.PublicProfile(uid)) }
        )
    }
    composable(Routes.FOLLOW_REQUESTS) {
        FollowRequestsScreen(
            onBack = nav::back,
            onUserClick = { uid -> nav.navigate(Destination.PublicProfile(uid)) }
        )
    }
    composable(Routes.SEARCH_USERS) {
        SearchUsersScreen(
            onBack = nav::back,
            onUserClick = { uid -> nav.navigate(Destination.PublicProfile(uid)) }
        )
    }
}
