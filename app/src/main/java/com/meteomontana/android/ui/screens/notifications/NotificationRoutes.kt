package com.meteomontana.android.ui.screens.notifications

import com.meteomontana.android.domain.usecase.notifications.NotificationPlace
import com.meteomontana.android.domain.usecase.notifications.NotificationTarget
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.meteomontana.android.navigation.Routes
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.navigation.Navigator

/** Campanita de avisos dentro del overlay. */
fun NavGraphBuilder.notificationRoutes(nav: Navigator) {
    composable(Routes.NOTIFICATIONS) {
        NotificationsScreen(nav::back, { nav.navigate(destinationOf(it)) })
    }
}

private fun destinationOf(target: NotificationTarget): Destination {
    val id = target.id.orEmpty()
    return when (target.place) {
        NotificationPlace.USER -> Destination.PublicProfile(id)
        NotificationPlace.SCHOOL -> Destination.SchoolDetail(id)
        NotificationPlace.CHAT -> Destination.Chat(id)
        NotificationPlace.MEETUP -> Destination.MeetupDetail(id)
        NotificationPlace.FEED_POST -> Destination.FeedPost(id)
        NotificationPlace.SUBMISSIONS -> Destination.MySubmissions
        NotificationPlace.FOLLOW_REQUESTS -> Destination.FollowRequests
    }
}
