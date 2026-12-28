package com.meteomontana.android.domain.social

import com.meteomontana.android.domain.model.FollowStatus
import com.meteomontana.android.domain.model.PublicProfile
import com.meteomontana.android.domain.model.TopContributor
import com.meteomontana.android.domain.repository.SocialRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** El botón de seguir decía una cosa en la lista y otra en el perfil (2026-12-27). */
class FollowStoreTest {
    private val server = object : SocialRepository {
        var online = true
        val following = mutableSetOf("ana")
        val asked = mutableSetOf<String>()
        val privates = setOf("pri")
        var checks = 0
        var hold: CompletableDeferred<Unit>? = null
        private fun reach() { if (!online) error("sin red") }
        override suspend fun follow(uid: String) { reach(); if (uid in privates) asked += uid else following += uid }
        override suspend fun unfollow(uid: String) { reach(); following -= uid; asked -= uid }
        override suspend fun getFollowStatus(uid: String): FollowStatus { reach(); checks++; return FollowStatus(0, 0, uid in following, false, uid in asked) }
        override suspend fun getFollowing(uid: String): List<PublicProfile> {
            reach()
            val now = following.map { PublicProfile(it, it, it, null, null, null) }
            hold?.await()
            return now
        }
        override suspend fun searchUsers(query: String, limit: Int) = emptyList<PublicProfile>()
        override suspend fun getUserProfile(uid: String): PublicProfile = error("")
        override suspend fun getTopContributors(limit: Int, year: Int?, month: Int?) = emptyList<TopContributor>()
        override suspend fun removeFollower(uid: String) = Unit
        override suspend fun getFollowers(uid: String) = emptyList<PublicProfile>()
        override suspend fun getMyFollowRequests() = emptyList<PublicProfile>()
        override suspend fun acceptFollowRequest(requesterUid: String) = Unit
        override suspend fun rejectFollowRequest(requesterUid: String) = Unit
    }
    private var me: String? = "me"
    private var clock = 1_000_000L
    private val store = FollowStore(server, { clock }) { me }
    private fun mark(uid: String) = store.current.markOf(uid)

    @Test fun withoutNetworkNothingIsKnown() = runTest {
        server.online = false
        assertNull(store.load())
        store.check("leo")
        assertTrue(store.current.marks.isEmpty())
    }

    @Test fun aPrivateProfileStaysRequestedAndCanBeWithdrawn() = runTest {
        store.check("pri")
        assertEquals(FollowMark.NOT_FOLLOWING, mark("pri"))
        store.toggle("pri")
        assertEquals(FollowMark.REQUESTED, mark("pri"))
        store.load()
        assertEquals(FollowMark.REQUESTED, mark("pri"), "la lista de seguidos no dice nada de las solicitudes")
        store.toggle("pri")
        assertEquals(FollowMark.NOT_FOLLOWING, mark("pri"))
    }

    @Test fun whatFailsDoesNotChange() = runTest {
        store.load()
        server.online = false
        assertFails { store.toggle("ana") }
        assertEquals(FollowMark.FOLLOWING, mark("ana"))
        assertTrue(store.current.busy.isEmpty())
    }

    @Test fun someoneWhoIsNoLongerInMyListIsNotFollowed() = runTest {
        store.load()
        server.following.clear()
        store.load()
        assertEquals(FollowMark.NOT_FOLLOWING, mark("ana"))
        assertEquals(setOf("ana"), store.current.notFollowed)
    }

    @Test fun anAnswerAskedBeforeTheTapDoesNotUndoIt() = runTest {
        store.load()
        server.hold = CompletableDeferred()
        launch { store.load() }
        runCurrent()
        store.toggle("ana")
        server.hold!!.complete(Unit)
        runCurrent()
        assertEquals(FollowMark.NOT_FOLLOWING, mark("ana"))
    }

    @Test fun theButtonAnswersBeforeTheServerDoes() {
        val none = FollowStatus(5, 0, iFollowThem = false, theyFollowMe = true)
        val mine = FollowStatus(6, 0, iFollowThem = true, theyFollowMe = true)
        val asked = none.copy(requestPending = true)
        assertEquals(mine, FollowMark.afterTap(none, isPublic = true))
        assertEquals(none, FollowMark.afterTap(mine, isPublic = true))
        assertEquals(asked, FollowMark.afterTap(none, isPublic = false))
        assertEquals(none, FollowMark.afterTap(asked, isPublic = false))
    }

    @Test fun someoneInMyFeedHasAcceptedMyRequest() = runTest {
        store.know("pri", FollowStatus(0, 0, iFollowThem = false, theyFollowMe = false), store.moment())
        store.toggle("pri")
        assertEquals(FollowMark.REQUESTED, mark("pri"))
        val before = store.moment()
        store.accepted(setOf("pri", "leo"), before)
        assertEquals(FollowMark.FOLLOWING, mark("pri"))
        assertNull(mark("leo"))
        store.toggle("pri")
        store.accepted(setOf("pri"), before)
        assertEquals(FollowMark.NOT_FOLLOWING, mark("pri"))
    }

    @Test fun itDoesNotAskTwiceInARow() = runTest {
        store.check("leo"); store.check("leo")
        assertEquals(1, server.checks)
        clock += 61_000
        store.check("leo")
        assertEquals(2, server.checks)
    }

    @Test fun anotherAccountDoesNotInheritThem() = runTest {
        store.load()
        me = "otra"
        assertNull(mark("ana"))
        me = "me"
        store.blocked("ana")
        assertEquals(FollowMark.NOT_FOLLOWING, mark("ana"))
    }
}
