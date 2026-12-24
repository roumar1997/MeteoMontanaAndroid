package com.meteomontana.android.community

import com.meteomontana.android.domain.model.FeedAuthor
import com.meteomontana.android.domain.model.FeedComment
import com.meteomontana.android.domain.model.FeedPost

internal val ana = FeedAuthor("uid1", "ana", "Ana", null)

internal fun post(id: Long, likes: Long = 0, likedByMe: Boolean = false, kind: String = "TICK", mine: Boolean = false, author: FeedAuthor = ana) = FeedPost(
    id = id, kind = kind, createdAt = "2026-07-19T10:00:00", author = author,
    schoolId = "esc", schoolName = "Zarzalejo", blockId = "b1", blockName = "15",
    lineId = "l$id", lineName = "Vía $id", grade = "6b", discipline = "BOULDER",
    rockType = "Granito", photoPath = null, linePath = null,
    likeCount = likes, likedByMe = likedByMe, commentCount = 0, mine = mine
)

/** Una página entera del Feed, de la más nueva a la más vieja: [newest], newest-1… */
internal fun page(newest: Long, size: Int = 20): List<FeedPost> = (0 until size).map { post(newest - it) }
