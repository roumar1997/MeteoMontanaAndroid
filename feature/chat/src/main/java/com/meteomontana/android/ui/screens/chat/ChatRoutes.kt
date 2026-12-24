package com.meteomontana.android.ui.screens.chat

import com.meteomontana.android.domain.chat.ChatTarget
import androidx.compose.ui.unit.Dp
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.meteomontana.android.domain.chat.ChatLink
import com.meteomontana.android.domain.model.presence.PresencePlace
import com.meteomontana.android.navigation.Routes
import com.meteomontana.android.ui.navigation.Destination
import com.meteomontana.android.ui.navigation.GymNav
import com.meteomontana.android.ui.navigation.Navigator

/** Lista de chats, chat entre dos, grupos, sitios (escuelas y rocódromos) y «nuevo grupo» dentro del overlay. */
fun NavGraphBuilder.chatRoutes(nav: Navigator, bottomInset: Dp) {
    val exits = ChatExits(
        onBack = nav::back,
        onOpenProfile = { uid -> nav.navigate(Destination.PublicProfile(uid)) },
        onOpenChat = { uid -> nav.navigate(Destination.Chat(uid)) },
        onOpenLink = { link -> destinationOf(link)?.let(nav::navigate) },
        onOpenPlace = { place -> nav.navigate(if (place is PresencePlace.Gym) Destination.GymDetail(place.id) else Destination.SchoolDetail(place.chatId)) }
    )
    composable(Routes.CHAT_LIST) {
        ChatListScreen(onBack = nav::back, onOpen = { nav.navigate(destinationOf(it)) }, onNewGroup = { nav.navigate(Destination.NewGroup) })
    }
    composable(Routes.CHAT, arguments = listOf(navArgument("uid") { type = NavType.StringType })) { ChatScreen(exits, bottomInset) }
    composable(Routes.NEW_GROUP) {
        NewGroupScreen(onBack = nav::back, onCreated = { convId -> nav.replace(Destination.GroupChat(convId)) })
    }
    composable(Routes.GROUP_CHAT, arguments = listOf(navArgument("convId") { type = NavType.StringType })) {
        GroupChatScreen(exits, bottomInset, onOpenMeetup = { nav.navigate(Destination.MeetupDetail(it)) })
    }
    composable(Routes.SCHOOL_CHAT, arguments = placeArguments("schoolId")) { PlaceChatScreen(exits, bottomInset) }
    composable(GymNav.CHAT, arguments = placeArguments("gymId")) { PlaceChatScreen(exits, bottomInset) }
}

private fun placeArguments(id: String) = listOf(
    navArgument(id) { type = NavType.StringType }, navArgument("name") { type = NavType.StringType; defaultValue = "" }
)

private fun destinationOf(target: ChatTarget): Destination = when (target) {
    is ChatTarget.Person -> Destination.Chat(target.uid)
    is ChatTarget.Group -> Destination.GroupChat(target.convId)
    is ChatTarget.Place -> when (val place = target.place) {
        is PresencePlace.School -> Destination.SchoolChat(place.id, target.name)
        is PresencePlace.Gym -> Destination.GymChat(place.id, target.name)
    }
}

/** null: un bloque de board no tiene ficha propia. */
private fun destinationOf(link: ChatLink): Destination? = when (link) {
    is ChatLink.Line -> Destination.SchoolDetail(link.schoolId, viaId = link.lineId)
    is ChatLink.School -> Destination.SchoolDetail(link.schoolId)
    is ChatLink.Meetup -> Destination.MeetupDetail(link.id)
    is ChatLink.Board -> null
}
