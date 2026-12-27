package com.meteomontana.android.help

/** La ayuda escrita, en inglés. */
internal val HELP_EN: List<HelpTopic> = listOf(
    HelpTopic(
        "schools", "Schools",
        "Climbing schools with today's score, from 0 to 100: green, good day; amber, fair; red, better not.",
        listOf(
            HelpItem(
                "Filters",
                "Distance, rock, style and order. In \"Routes and boulders\", also the lowest and highest grade.",
                icon = "filter"
            ),
            HelpItem(
                "Several days",
                "Tap \"Today\" and pick up to 5 days: the score becomes the average and rainy days are flagged.",
                icon = "calendar"
            ),
            HelpItem(
                "Favorites",
                "Tap a school's star to save it. The star at the top shows only your favorites and compares them day by day.",
                icon = "star"
            ),
            HelpItem(
                "Compare schools",
                "Press and hold a school, then tap another, up to 3. \"Compare\" appears at the bottom.",
                icon = "compare"
            ),
            HelpItem(
                "The map",
                "It sits behind the list: pull the list down to see it all. Tap a point to jump to that school.",
                icon = "map"
            ),
            HelpItem(
                "Routes and boulders",
                "Search for a line by name across all schools, or filter by grade. Tap it to see its boulder.",
                icon = "search"
            ),
            HelpItem(
                "Climbing gyms",
                "Gyms near you, with opening hours, price and who is there now. If one is missing, you can add it.",
                icon = "wall"
            ),
            HelpItem(
                "Contribute",
                "Send a photo of a boulder or suggest a missing school.",
                icon = "plus"
            ),
            HelpItem(
                "The assistant (Cumbri)",
                "If it's enabled for you, you'll see its bubble. Ask by typing or speaking: lines by grade, where to go without rain, " +
                    "your logbook… Before saving anything, it always asks you to confirm.",
                icon = "chat"
            )
        )
    ),
    HelpTopic(
        "detail", "A school",
        "The climbing forecast, the map with its boulders and the community notes.",
        listOf(
            HelpItem(
                "Whether you can climb today",
                "Yes or no, the score and how the rock is. Tap it for the next hours and why the score is what it is.",
                icon = "info"
            ),
            HelpItem(
                "Best time per sector",
                "Today's best window for each sector, based on the way it faces. If the rock is wet, it counts from when it dries.",
                icon = "clock"
            ),
            HelpItem(
                "The map",
                "S is a sector and P a car park. From afar, each sector is an area with its boulders; zoom in to tap one.",
                icon = "map"
            ),
            HelpItem(
                "The guide",
                "The three most repeated climbs and every sector. Search by name or filter by grade and by beta videos from people your" +
                    " height.",
                icon = "book"
            ),
            HelpItem(
                "Which boulder is this?",
                "With the camera at the top, take a photo of a boulder or pick one: it shows the 3 that look most alike. The photo " +
                    "never leaves your phone.",
                icon = "camera", id = "detail.photo"
            ),
            HelpItem(
                "Mark as done",
                "Inside a boulder, tap a climb's circle to add it to your logbook. Works offline.",
                icon = "tick"
            ),
            HelpItem(
                "Propose and correct",
                "Add a boulder, a car park or a sector, or correct what is wrong. It is reviewed before going live.",
                icon = "plus"
            ),
            HelpItem(
                "When you are there",
                "Under \"···\", next to the tabs, you will find the school chat, open to everyone, wherever you are. Inside, \"Here\" lets others know you are " +
                    "at the school.",
                icon = "chat"
            ),
            HelpItem(
                "Offline",
                "The download arrow at the top saves the school with its forecast, map and photos.",
                icon = "download"
            ),
            HelpItem(
                "Restrictions",
                "If an area is closed or regulated, a notice with \"!\" appears. Tap it to see where, until when and the source. When in " +
                    "doubt, the signs on site rule.",
                icon = "info"
            )
        )
    ),
    HelpTopic(
        "propose", "Propose on the map",
        "What you add to the map is reviewed before going live.",
        listOf(
            HelpItem(
                "What you can propose",
                "A boulder, a car park or a sector. With “Fix something” you tap what is wrong on the map: its place, its name or its lines.",
                icon = "plus"
            ),
            HelpItem(
                "Where it is",
                "First the photo, then the place: move the map until the tip is on it. If the photo has its location, it is placed for you.",
                icon = "map"
            ),
            HelpItem(
                "Draw the lines",
                "First its grade and start, then run your finger over the photo. With “Join to others”, it follows another line when you touch it.",
                icon = "edit"
            ),
            HelpItem(
                "Long walls",
                "Trace the wall by tapping several points and choose which side numbering starts from.",
                icon = "wall"
            ),
            HelpItem(
                "No signal",
                "It is saved on your phone and sent on its own when you are back online. If you leave it halfway, you can carry on later.",
                icon = "wifioff"
            )
        )
    ),
    HelpTopic(
        "profile", "Your profile",
        "What you've climbed, your projects and your settings.",
        listOf(
            HelpItem(
                "Your logbook",
                "Tap \"Boulders\", \"Routes\" or \"Schools\" to see what you've done. The map shows where.",
                icon = "book"
            ),
            HelpItem(
                "Log something",
                "A climb that isn't on the map or a gym session.",
                icon = "plus"
            ),
            HelpItem(
                "Statistics and goal",
                "Your pyramid, a goal for the year that only you see, and your achievements.",
                icon = "tick"
            ),
            HelpItem(
                "Boards",
                "What you've done on Kilter, MoonBoard, Tension and others, with their grades.",
                icon = "wall"
            ),
            HelpItem(
                "Your people",
                "Tap \"Following\" or \"Followers\" to see and manage them.",
                icon = "person"
            ),
            HelpItem(
                "Your height",
                "Say it once, in your gear. It's private: it only serves to compare grades among people your height.",
                icon = "person"
            ),
            HelpItem(
                "School alert",
                "On the day you choose it tells you how your schools look, or when they are dry again.",
                icon = "bell"
            ),
            HelpItem(
                "Your title",
                "It comes from your level. Tap it to choose the route one, the boulder one or none.",
                icon = "star"
            )
        )
    ),
    HelpTopic(
        "chat", "Chats",
        "Write to people you follow, people who follow you and public profiles, and join the chat of any school or gym.",
        listOf(
            HelpItem(
                "New message or group",
                "With the icons at the top.",
                icon = "chat"
            ),
            HelpItem(
                "In the list",
                "Swipe a chat left to delete it or right to mark it as unread.",
                icon = "edit"
            ),
            HelpItem(
                "Reply",
                "Inside a chat, swipe a message right to reply quoting it.",
                icon = "reply"
            ),
            HelpItem(
                "Send something from the app",
                "With \"+\" you send a boulder problem or route, a school, a board problem or a meetup.",
                icon = "plus"
            ),
            HelpItem(
                "Offline",
                "In chats you already have you can write without internet: it is sent when you reconnect.",
                icon = "wifioff"
            )
        )
    ),
    HelpTopic(
        "weather", "Weather and radar",
        "The climbing forecast wherever you want, and the rain on the map.",
        listOf(
            HelpItem(
                "Pick the place",
                "Your location, a favorite or any school on the map.",
                icon = "star"
            ),
            HelpItem(
                "See a day",
                "Tap a day to see it hour by hour.",
                icon = "calendar"
            ),
            HelpItem(
                "The radar",
                "Today's and yesterday's rain. Drag the bar to go to a time.",
                icon = "clock"
            )
        )
    ),
    HelpTopic(
        "meetups", "Meetups",
        "Go climbing with more people, on rock or at a gym.",
        listOf(
            HelpItem(
                "Create a meetup",
                "Choose place, days, who can join and how many spots there are.",
                icon = "plus"
            ),
            HelpItem(
                "The map",
                "Each point says how many meetups there are at that place. Tap it to see them.",
                icon = "map"
            ),
            HelpItem(
                "Filters",
                "Days, distance and group type. They are remembered for next time.",
                icon = "filter"
            ),
            HelpItem(
                "Alerts",
                "The bell tells you when someone creates a meetup that suits you.",
                icon = "bell"
            )
        )
    ),
    HelpTopic(
        "meetup_detail", "A meetup",
        "The place, the days with their score, who's going and the chat.",
        listOf(
            HelpItem(
                "Each day's score",
                "Green, good day to climb; red, bad.",
                icon = "info"
            ),
            HelpItem(
                "Join or leave",
                "When you join you also enter the chat. You can leave whenever you want.",
                icon = "person"
            ),
            HelpItem(
                "If you organize it",
                "Use the pencil to add gear, level or meeting point.",
                icon = "edit"
            ),
            HelpItem(
                "Directions",
                "Opens the route in your maps app.",
                icon = "map"
            )
        )
    ),
    HelpTopic(
        "community", "Feed",
        "What people climb: each send with the boulder photo and its line drawn on top.",
        listOf(
            HelpItem(
                "Views",
                "\"Explore\" is everyone; \"Following\", people you follow; \"Mine\", your own. With \"Show all\" you choose between sends and " +
                    "new boulders.",
                icon = "filter"
            ),
            HelpItem(
                "Post a send",
                "When you mark it as done you choose whether it goes to the feed or stays in your logbook.",
                icon = "tick"
            ),
            HelpItem(
                "React",
                "The heart to like and the bubble to comment.",
                icon = "chat"
            ),
            HelpItem(
                "Open the boulder",
                "Tap the photo or the climb's name.",
                icon = "map"
            ),
            HelpItem(
                "Share",
                "Prepares an image for Instagram or WhatsApp. Someone else's name can only be added if their profile is public.",
                icon = "star"
            ),
            HelpItem(
                "Report",
                "The flag reports something inappropriate. It gets reviewed.",
                icon = "info"
            )
        )
    ),
    // Panel de administración: solo existe en iOS.
    HelpTopic(
        "admin", "Admin",
        "What needs reviewing, how many people come in and the team's tools.",
        listOf(
            HelpItem(
                "To review",
                "Proposals on top; below, reports, suggestions and gyms with whatever is pending.",
                icon = "tick"
            ),
            HelpItem(
                "People in the app",
                "Drag along the line to see each hour, day or week, and tap below to see who they are.",
                icon = "person"
            )
        )
    ),
    HelpTopic(
        "proposals", "Proposals",
        "What people send to improve the guide.",
        listOf(
            HelpItem(
                "Pending, approved and rejected",
                "All three open the same way, showing what changes.",
                icon = "tick"
            ),
            HelpItem(
                "By type",
                "The pills keep only boulders, changes, sectors, parkings or crags.",
                icon = "filter"
            )
        )
    ),
    HelpTopic(
        "proposal", "Reviewing a proposal",
        "See what changes before you decide.",
        listOf(
            HelpItem(
                "Before and now",
                "In the photo, the dashed line is how it was. Tap it to enlarge.",
                icon = "compare"
            ),
            HelpItem(
                "Reject",
                "Whoever sent it gets the reason.",
                icon = "info"
            ),
            HelpItem(
                "Edit",
                "Change whatever is needed and approve it that way.",
                icon = "edit"
            )
        )
    )
)
