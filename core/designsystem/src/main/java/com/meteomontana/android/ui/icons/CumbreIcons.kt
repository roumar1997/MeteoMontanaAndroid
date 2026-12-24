package com.meteomontana.android.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Los iconos de la app, dibujados aquí con la misma forma que los del iPhone para que las dos apps se vean iguales. Los de
 * Apple no se pueden usar fuera de sus sistemas. Al lado de cada uno va su gemelo de iOS. Trazo de 1,7 en 24×24.
 */
object CumbreIcons {
    /** `square.and.arrow.up` */
    val Share: ImageVector by icon("Share",
        stroke = "M8.5 9.5H7a2 2 0 0 0-2 2V19a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-7.5a2 2 0 0 0-2-2h-1.5M12 15V3M8.5 6.3L12" +
            " 2.8l3.5 3.5")

    /** `bubble.left` */
    val Bubble: ImageVector by icon("Bubble",
        stroke = "M12 4c5 0 8.7 3.1 8.7 7s-3.7 7-8.7 7c-.9 0-1.7-.1-2.5-.3-1.2 1.1-2.9 2-5 2.2.8-1 1.3-2.2 1.3-3.4C4.2" +
            " 15.2 3.3 13.2 3.3 11c0-3.9 3.7-7 8.7-7Z")

    /** `bubble.left.and.bubble.right` */
    val Bubbles: ImageVector by icon("Bubbles",
        stroke = "M9 3.5c3.8 0 6.6 2.3 6.6 5.2S12.8 13.9 9 13.9c-.6 0-1.2 0-1.7-.2-.9.9-2.2 1.5-3.7 1.6.6-.7.9-1.6.9-2.5" +
            "C3.2 11.8 2.4 10.3 2.4 8.7 2.4 5.8 5.2 3.5 9 3.5ZM18.4 8.8c1.9.9 3.2 2.6 3.2 4.6 0 1.6-.8 3-2.1 4 0 .9.3" +
            " 1.7.9 2.4-1.5-.1-2.8-.7-3.7-1.6-.5.1-1.1.2-1.7.2-2.1 0-3.9-.7-5.1-1.8")

    /** `person` */
    val Person: ImageVector by icon("Person",
        stroke = "M8.2 7.8a3.8 3.8 0 1 0 7.6 0a3.8 3.8 0 1 0 -7.6 0ZM4.6 20c.4-3.8 3.4-6 7.4-6s7 2.2 7.4 6Z")

    /** `person.crop.circle` */
    val PersonCircle: ImageVector by icon("PersonCircle",
        stroke = "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0ZM8.9 9.8a3.1 3.1 0 1 0 6.2 0a3.1 3.1 0 1 0 -6.2 0ZM6.2 18.7c1.2-2.3" +
            " 3.3-3.5 5.8-3.5s4.6 1.2 5.8 3.5")

    /** `person.badge.plus` */
    val PersonAdd: ImageVector by icon("PersonAdd",
        stroke = "M6.1 8a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0 -6.8 0ZM2.8 19.5c.4-3.5 3-5.5 6.7-5.5s6.3 2 6.7 5.5ZM19 7.5v6" +
            "M16 10.5h6")

    /** `person.badge.minus` */
    val PersonRemove: ImageVector by icon("PersonRemove",
        stroke = "M6.1 8a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0 -6.8 0ZM2.8 19.5c.4-3.5 3-5.5 6.7-5.5s6.3 2 6.7 5.5ZM16 10.5h6")

    /** `person.2` */
    val People: ImageVector by icon("People",
        stroke = "M5.8 8.2a3.2 3.2 0 1 0 6.4 0a3.2 3.2 0 1 0 -6.4 0ZM2.8 18.8c.3-3.2 2.8-5 6.2-5s5.9 1.8 6.2 5ZM15.5 5.1" +
            "a3.1 3.1 0 0 1 0 6.2M17.2 14c2.4.5 3.8 2.2 4.1 4.8h-3")

    /** `person.3` */
    val Groups: ImageVector by icon("Groups",
        stroke = "M9.1 8a2.9 2.9 0 1 0 5.8 0a2.9 2.9 0 1 0 -5.8 0ZM6.7 18.6c.3-3 2.4-4.6 5.3-4.6s5 1.6 5.3 4.6ZM2.9 9.4a2" +
            " 2 0 1 0 4 0a2 2 0 1 0 -4 0ZM4.6 17.2H1.8c.2-2.2 1.4-3.5 3.3-3.7M17.1 9.4a2 2 0 1 0 4 0a2 2 0 1 0 -4 0Z" +
            "M19.4 17.2h2.8c-.2-2.2-1.4-3.5-3.3-3.7")

    /** `bell` */
    val Bell: ImageVector by icon("Bell",
        stroke = "M12 3.2c-3.3 0-5.5 2.4-5.5 5.7 0 3.9-1 5.4-2.3 6.9-.5.6-.2 1.5.6 1.5h14.4c.8 0" +
            " 1.1-.9.6-1.5-1.3-1.5-2.3-3-2.3-6.9 0-3.3-2.2-5.7-5.5-5.7ZM9.7 20.1c.5.7 1.3 1.1 2.3 1.1s1.8-.4 2.3-1.1")

    /** `bell.slash` */
    val BellOff: ImageVector by icon("BellOff",
        stroke = "M12 3.2c-3.3 0-5.5 2.4-5.5 5.7 0 3.9-1 5.4-2.3 6.9-.5.6-.2 1.5.6 1.5h14.4c.8 0" +
            " 1.1-.9.6-1.5-1.3-1.5-2.3-3-2.3-6.9 0-3.3-2.2-5.7-5.5-5.7ZM9.7 20.1c.5.7 1.3 1.1 2.3 1.1s1.8-.4 2.3-1.1" +
            "M3.8 3.5l16.7 17")

    /** `trash` */
    val Trash: ImageVector by icon("Trash",
        stroke = "M4.2 6.3h15.6M9.2 6.1V4.8a1.5 1.5 0 0 1 1.5-1.5h2.6a1.5 1.5 0 0 1 1.5 1.5v1.3M6 6.5l.8 12.3a2 2 0 0 0 2" +
            " 1.9h6.4a2 2 0 0 0 2-1.9L18 6.5M9.7 10l.3 7M14.3 10l-.3 7")

    /** `pencil` */
    val Pencil: ImageVector by icon("Pencil",
        stroke = "M4.5 19.5l1-4.2L16.3 4.5a1.9 1.9 0 0 1 2.7 0l.5.5a1.9 1.9 0 0 1 0 2.7L8.7 18.5ZM14.3 6.5l3.2 3.2")

    /** `square.and.pencil` */
    val Compose: ImageVector by icon("Compose",
        stroke = "M12.5 4.5H6.5a2.5 2.5 0 0 0-2.5 2.5v10.5a2.5 2.5 0 0 0 2.5 2.5H17a2.5 2.5 0 0 0 2.5-2.5V11.5M9.5 14.5" +
            "l.6-2.7 8.3-8.3a1.5 1.5 0 0 1 2.1 2.1l-8.3 8.3Z")

    /** `magnifyingglass` */
    val Search: ImageVector by icon("Search",
        stroke = "M4 10.5a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0ZM15.4 15.4l5.1 5.1")

    /** `camera` */
    val Camera: ImageVector by icon("Camera",
        stroke = "M4.8 7.5h2.4c.6 0 1-.3 1.3-.8l.7-1.2c.3-.6.9-.9 1.5-.9h2.6c.6 0 1.2.3 1.5.9l.7 1.2c.3.5.7.8 1.3.8h2.4a2" +
            " 2 0 0 1 2 2v8a2 2 0 0 1-2 2H4.8a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2ZM8.4 13a3.6 3.6 0 1 0 7.2 0a3.6 3.6 0 1" +
            " 0 -7.2 0Z")

    /** `photo` */
    val Photo: ImageVector by icon("Photo",
        stroke = "M5.5 4.8h13a2.5 2.5 0 0 1 2.5 2.5v9.4a2.5 2.5 0 0 1 -2.5 2.5h-13a2.5 2.5 0 0 1 -2.5 -2.5v-9.4a2.5 2.5 0" +
            " 0 1 2.5 -2.5ZM6.7 9.5a1.5 1.5 0 1 0 3 0a1.5 1.5 0 1 0 -3 0ZM3.5 17l4.6-4.1 3.2 2.8 4.2-4.2 5.2 4.9")

    /** `photo.on.rectangle` */
    val Photos: ImageVector by icon("Photos",
        stroke = "M8.4 7.3h10.9a2.2 2.2 0 0 1 2.2 2.2v7.8a2.2 2.2 0 0 1 -2.2 2.2h-10.9a2.2 2.2 0 0 1 -2.2 -2.2v-7.8a2.2" +
            " 2.2 0 0 1 2.2 -2.2ZM6.5 17.3l3.9-3.3 2.8 2.4 3.5-3.5 4.5 4.1M3 15.8V7a2.5 2.5 0 0 1 2.5-2.5H17.5")

    /** `calendar` */
    val Calendar: ImageVector by icon("Calendar",
        stroke = "M6 5h12a2.5 2.5 0 0 1 2.5 2.5v10.5a2.5 2.5 0 0 1 -2.5 2.5h-12a2.5 2.5 0 0 1 -2.5 -2.5v-10.5a2.5 2.5 0 0" +
            " 1 2.5 -2.5ZM3.5 9.8h17M8 3v3.5M16 3v3.5")

    /** `map` */
    val Map: ImageVector by icon("Map",
        stroke = "M9 4.5L3.8 6.5a.8.8 0 0 0-.5.7v11.5c0 .5.5.9 1 .7L9 17.5l6 2 5.2-2a.8.8 0 0 0 .5-.7V5.3c0-.5-.5-.9-1-.7" +
            "L15 6.5ZM9 4.5v13M15 6.5v13")

    /** `mappin.and.ellipse` */
    val Pin: ImageVector by icon("Pin",
        stroke = "M8.6 6.3a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0 -6.8 0ZM12 9.7v8.5M8.3 15.4c-2.9.4-4.8 1.3-4.8 2.5 0 1.6 3.8" +
            " 2.8 8.5 2.8s8.5-1.2 8.5-2.8c0-1.2-1.9-2.1-4.8-2.5")

    /** `location` */
    val Location: ImageVector by icon("Location",
        stroke = "M20.5 3.5L3.5 10.8l7.3 2.4 2.4 7.3Z")

    /** `lock` */
    val Lock: ImageVector by icon("Lock",
        stroke = "M7.8 10.5h8.4a2.3 2.3 0 0 1 2.3 2.3v5.4a2.3 2.3 0 0 1 -2.3 2.3h-8.4a2.3 2.3 0 0 1 -2.3 -2.3v-5.4a2.3 2.3" +
            " 0 0 1 2.3 -2.3ZM8 10.5V7.5a4 4 0 0 1 8 0v3")

    /** `ellipsis` */
    val More: ImageVector by icon("More",
        fill = "M3.6 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0ZM10.4 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0ZM17.2" +
            " 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0 -3.2 0Z")

    /** `arrow.triangle.turn.up.right.diamond` */
    val Directions: ImageVector by icon("Directions",
        stroke = "M12 2.9L21.1 12 12 21.1 2.9 12ZM9 15v-2.5a1.5 1.5 0 0 1 1.5-1.5H15M13 8.8l2.3 2.2-2.3 2.2")

    /** `square.3.layers.3d` */
    val Layers: ImageVector by icon("Layers",
        stroke = "M12 4L3.5 8.5 12 13l8.5-4.5ZM3.5 12.2L12 16.7l8.5-4.5M3.5 15.9l8.5 4.5 8.5-4.5")

    /** `slider.horizontal.3` */
    val Sliders: ImageVector by icon("Sliders",
        stroke = "M3.5 6.5h9.3M17.2 6.5h3.3M12.8 6.5a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0ZM3.5 12h2.8M10.7 12h9.8M6.3" +
            " 12a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0ZM3.5 17.5h9.3M17.2 17.5h3.3M12.8 17.5a2.2 2.2 0 1 0 4.4 0" +
            "a2.2 2.2 0 1 0 -4.4 0Z")

    /** `arrow.clockwise` */
    val Refresh: ImageVector by icon("Refresh",
        stroke = "M19.5 12a7.5 7.5 0 1 1-2.4-5.5l2.4 2.3M19.7 4.3v4.5h-4.5")

    /** `xmark` */
    val Close: ImageVector by icon("Close",
        stroke = "M5.5 5.5l13 13M18.5 5.5l-13 13")

    /** `checkmark` */
    val Check: ImageVector by icon("Check",
        stroke = "M4.5 12.8l5 5.2L19.5 6.5")

    /** `checkmark.circle` */
    val CheckCircle: ImageVector by icon("CheckCircle",
        stroke = "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0ZM7.8 12.3l3 3.1 5.5-6.6")

    /** `circle` */
    val Circle: ImageVector by icon("Circle",
        stroke = "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0Z")

    /** `chevron.right` */
    val ChevronRight: ImageVector by icon("ChevronRight",
        stroke = "M9 4.8l7.2 7.2L9 19.2")

    /** `chevron.left` */
    val ChevronLeft: ImageVector by icon("ChevronLeft",
        stroke = "M15 4.8L7.8 12l7.2 7.2")

    /** `chevron.down` */
    val ChevronDown: ImageVector by icon("ChevronDown",
        stroke = "M4.8 8.5L12 15.7l7.2-7.2")

    /** `chevron.up` */
    val ChevronUp: ImageVector by icon("ChevronUp",
        stroke = "M4.8 15.5L12 8.3l7.2 7.2")

    /** `eye` */
    val Eye: ImageVector by icon("Eye",
        stroke = "M2.5 12c2-3.8 5.4-6 9.5-6s7.5 2.2 9.5 6c-2 3.8-5.4 6-9.5 6s-7.5-2.2-9.5-6ZM9.1 12a2.9 2.9 0 1 0 5.8 0" +
            "a2.9 2.9 0 1 0 -5.8 0Z")

    /** `eye.slash` */
    val EyeOff: ImageVector by icon("EyeOff",
        stroke = "M2.5 12c2-3.8 5.4-6 9.5-6s7.5 2.2 9.5 6c-2 3.8-5.4 6-9.5 6s-7.5-2.2-9.5-6ZM9.1 12a2.9 2.9 0 1 0 5.8 0" +
            "a2.9 2.9 0 1 0 -5.8 0ZM4 4l16 16")

    /** `questionmark.circle` */
    val Help: ImageVector by icon("Help",
        stroke = "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0ZM9.5 9.5c.2-1.5 1.2-2.3 2.6-2.3 1.5 0 2.6.9 2.6 2.3 0 2-2.6 2.1-2.6" +
            " 4.2",
        fill = "M11.05 16.6a1.05 1.05 0 1 0 2.1 0a1.05 1.05 0 1 0 -2.1 0Z")

    /** `info.circle` */
    val Info: ImageVector by icon("Info",
        stroke = "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0ZM10.7 11h1.5v5.5M10.3 16.5h3.8",
        fill = "M10.95 7.8a1.05 1.05 0 1 0 2.1 0a1.05 1.05 0 1 0 -2.1 0Z")

    /** `arrowshape.turn.up.left` */
    val Reply: ImageVector by icon("Reply",
        stroke = "M10 5.5L3.5 11.5l6.5 6v-3.5c4.5 0 7.5 1 10.5 4.5-.5-5.5-4-9.3-10.5-9.5Z")

    /** `arrow.up` */
    val Send: ImageVector by icon("Send",
        stroke = "M12 19.5V4.8M5.8 11L12 4.8l6.2 6.2")

    /** `video.badge.plus` */
    val VideoAdd: ImageVector by icon("VideoAdd",
        stroke = "M5.2 6.2h7.8a2.6 2.6 0 0 1 2.6 2.6v6.4a2.6 2.6 0 0 1 -2.6 2.6h-7.8a2.6 2.6 0 0 1 -2.6 -2.6v-6.4a2.6 2.6" +
            " 0 0 1 2.6 -2.6ZM15.6 10.9L20 8c.6-.4 1.2 0 1.2.6v6.8c0 .6-.6 1-1.2.6l-4.4-2.9M9.1 9.5v5M6.6 12h5")

    /** `arrow.down.circle` */
    val Download: ImageVector by icon("Download",
        stroke = "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0ZM12 7.2v9M8.3 12.7l3.7 3.7 3.7-3.7")

    /** `link` */
    val Link: ImageVector by icon("Link",
        stroke = "M10.2 13.8a4 4 0 0 0 5.7 0l3.2-3.2a4 4 0 0 0-5.7-5.7L12 6.3M13.8 10.2a4 4 0 0 0-5.7 0l-3.2 3.2a4 4 0 0 0" +
            " 5.7 5.7L12 17.7")

    /** `doc.on.doc` */
    val Copy: ImageVector by icon("Copy",
        stroke = "M10.4 8h7.7a2.4 2.4 0 0 1 2.4 2.4v7.7a2.4 2.4 0 0 1 -2.4 2.4h-7.7a2.4 2.4 0 0 1 -2.4 -2.4v-7.7a2.4 2.4 0" +
            " 0 1 2.4 -2.4ZM5.5 16H5.4A1.9 1.9 0 0 1 3.5 14.1V5.9A2.4 2.4 0 0 1 5.9 3.5h8.2A1.9 1.9 0 0 1 16 5.4v.1")

    /** `heart` */
    val Heart: ImageVector by icon("Heart",
        stroke = "M12 20.3C6.5 16.5 3 13.1 3 9.2 3 6.3 5.1 4.2 7.7 4.2c1.8 0 3.4 1 4.3 2.6.9-1.6 2.5-2.6 4.3-2.6 2.6 0 4.7" +
            " 2.1 4.7 5 0 3.9-3.5 7.3-9 11.1Z")

    /** `clock` */
    val Clock: ImageVector by icon("Clock",
        stroke = "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0ZM12 6.5V12.5h-4.2")

    /** `mountain.2` */
    val Mountain: ImageVector by icon("Mountain",
        stroke = "M2.3 18.5L8.9 7.2a.8.8 0 0 1 1.4 0l3.7 6.4M11.2 18.5l4.9-8.6a.8.8 0 0 1 1.4 0l4.4 8.6ZM2.3 18.5h8.9")

    /** `dot.radiowaves.left.and.right` */
    val Radar: ImageVector by icon("Radar",
        stroke = "M8.5 8.5a5 5 0 0 0 0 7M15.5 8.5a5 5 0 0 1 0 7M5.7 5.7a8.9 8.9 0 0 0 0 12.6M18.3 5.7a8.9 8.9 0 0 1 0 12.6",
        fill = "M10.1 12a1.9 1.9 0 1 0 3.8 0a1.9 1.9 0 1 0 -3.8 0Z")

    /** `square.stack` */
    val Stack: ImageVector by icon("Stack",
        stroke = "M5.9 9.3h12.2a2.4 2.4 0 0 1 2.4 2.4v6.4a2.4 2.4 0 0 1 -2.4 2.4h-12.2a2.4 2.4 0 0 1 -2.4 -2.4v-6.4a2.4" +
            " 2.4 0 0 1 2.4 -2.4ZM5.6 6.3h12.8M7.6 3.5h8.8")

    /** `list.bullet` */
    val List: ImageVector by icon("List",
        stroke = "M9 6.5h11.5M9 12h11.5M9 17.5h11.5",
        fill = "M3.3 6.5a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0ZM3.3 12a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0ZM3.3" +
            " 17.5a1.3 1.3 0 1 0 2.6 0a1.3 1.3 0 1 0 -2.6 0Z")

    /** `plus` */
    val Plus: ImageVector by icon("Plus",
        stroke = "M12 4.5v15M4.5 12h15")

    /** `minus` */
    val Minus: ImageVector by icon("Minus",
        stroke = "M4.5 12h15")

    /** `plus.circle` */
    val PlusCircle: ImageVector by icon("PlusCircle",
        stroke = "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0ZM12 7.8v8.4M7.8 12h8.4")

    /** `flag` */
    val Flag: ImageVector by icon("Flag",
        stroke = "M5.5 21V4.2M5.5 4.9c4-2 6.5 1.9 13.5.2v9c-7 1.7-9.5-2.2-13.5-.2")

    /** `arrow.up.left.and.arrow.down.right` */
    val Expand: ImageVector by icon("Expand",
        stroke = "M13.8 10.2L20 4M14.8 4H20v5.2M10.2 13.8L4 20M9.2 20H4v-5.2")

    /** `arrow.down.right.and.arrow.up.left` */
    val Shrink: ImageVector by icon("Shrink",
        stroke = "M20 4l-6.2 6.2M13.8 5v5.2H19M4 20l6.2-6.2M10.2 19v-5.2H5")

    /** `arrow.up.arrow.down` */
    val Sort: ImageVector by icon("Sort",
        stroke = "M8 4.5v15M4.5 8L8 4.5 11.5 8M16 19.5v-15M12.5 16l3.5 3.5 3.5-3.5")

    /** `square.grid.2x2` */
    val Grid: ImageVector by icon("Grid",
        stroke = "M5.4 3.8h3.8a1.6 1.6 0 0 1 1.6 1.6v3.8a1.6 1.6 0 0 1 -1.6 1.6h-3.8a1.6 1.6 0 0 1 -1.6 -1.6v-3.8a1.6 1.6" +
            " 0 0 1 1.6 -1.6ZM14.8 3.8h3.8a1.6 1.6 0 0 1 1.6 1.6v3.8a1.6 1.6 0 0 1 -1.6 1.6h-3.8a1.6 1.6 0 0 1 -1.6" +
            " -1.6v-3.8a1.6 1.6 0 0 1 1.6 -1.6ZM5.4 13.2h3.8a1.6 1.6 0 0 1 1.6 1.6v3.8a1.6 1.6 0 0 1 -1.6 1.6h-3.8" +
            "a1.6 1.6 0 0 1 -1.6 -1.6v-3.8a1.6 1.6 0 0 1 1.6 -1.6ZM14.8 13.2h3.8a1.6 1.6 0 0 1 1.6 1.6v3.8a1.6 1.6 0" +
            " 0 1 -1.6 1.6h-3.8a1.6 1.6 0 0 1 -1.6 -1.6v-3.8a1.6 1.6 0 0 1 1.6 -1.6Z")

    /** `backpack` */
    val Backpack: ImageVector by icon("Backpack",
        stroke = "M6 20.5h12a1.5 1.5 0 0 0 1.5-1.5V11.5a7.5 6 0 0 0-15 0V19A1.5 1.5 0 0 0 6 20.5ZM9.3 6V4.8a1.5 1.5 0 0 1" +
            " 1.5-1.5h2.4a1.5 1.5 0 0 1 1.5 1.5V6M8 20.5v-5a1.3 1.3 0 0 1 1.3-1.3h5.4a1.3 1.3 0 0 1 1.3 1.3v5M9.3" +
            " 10.5h5.4")

    /** `play` */
    val Play: ImageVector by icon("Play",
        stroke = "M7 4.7v14.6c0 .7.7 1.1 1.3.7l11.2-7.2c.6-.4.6-1.2 0-1.6L8.3 4c-.6-.4-1.3 0-1.3.7Z")

    /** `globe` */
    val Globe: ImageVector by icon("Globe",
        stroke = "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0ZM3 12h18M12 3c-2.6 2.5-3.9 5.5-3.9 9s1.3 6.5 3.9 9c2.6-2.5 3.9-5.5" +
            " 3.9-9S14.6 5.5 12 3Z")

    /** `phone` */
    val Phone: ImageVector by icon("Phone",
        stroke = "M7.6 3.6l2 4.2c.2.5.1 1-.2 1.4L8 10.9c1 2.2 2.9 4.1 5.1 5.1l1.7-1.4c.4-.3.9-.4 1.4-.2l4.2 2c.5.3.8.8.7" +
            " 1.4-.3 1.6-1.6 2.9-3.3 2.9C10.200 20.700 3.300 13.800 3.300 6.200c0-1.700 1.300-3 2.900-3.300.600-.1 1.100.2 1.400.7Z")

    /** `house` */
    val House: ImageVector by icon("House",
        stroke = "M3 11.5L12 3.8l9 7.7M5.5 9.7V19a1.5 1.5 0 0 0 1.5 1.5h10a1.5 1.5 0 0 0 1.5-1.5V9.7M9.7 20.3V14.5h4.6v5.8")

    /** `arrow.uturn.backward` */
    val Undo: ImageVector by icon("Undo",
        stroke = "M8.5 4.5L4 9l4.5 4.5M4.5 9h9.7a5.3 5.3 0 0 1 0 10.6H9")

    /** `book` */
    val Book: ImageVector by icon("Book",
        stroke = "M12 6.3C10 4.9 7.2 4.4 3.5 4.6v13.6c3.7-.2 6.5 .3 8.5 1.7c2-1.4 4.8-1.9 8.5-1.7V4.6C16.8 4.4 14 4.9 12 6.3ZM12 6.3v13.6")

    /** `trophy` */
    val Trophy: ImageVector by icon("Trophy",
        stroke = "M7.5 4h9v5.5a4.5 4.5 0 0 1-9 0ZM7.5 5.7H4.2v1.6a3.3 3.3 0 0 0 3.5 3.3M16.5 5.7h3.3v1.6a3.3 3.3 0 0 1-3.5 3.3M12 14v3.5M8.5 20h7M9.7 20c0-1.5.9-2.5 2.3-2.5s2.3 1 2.3 2.5")

    /** `chart.bar.fill` */
    val Bars: ImageVector by icon("Bars",
        stroke = "M5.5 19.5v-7M12 19.5V4.5M18.5 19.5v-10")

    /** `number` */
    val Hash: ImageVector by icon("Hash",
        stroke = "M9.5 4L7.5 20M16.5 4l-2 16M4.5 9h15.5M4 15h15.5")

    /** `bolt` */
    val Bolt: ImageVector by icon("Bolt",
        stroke = "M13.2 3L5.5 13.5h5.7L10.8 21l7.7-10.5h-5.7Z")

    /** `gauge` */
    val Gauge: ImageVector by icon("Gauge",
        stroke = "M5.6 18.5a9 9 0 1 1 12.8 0M12 13l4-4.5")

    /** `medal` */
    val Medal: ImageVector by icon("Medal",
        stroke = "M7 15a5 5 0 1 0 10 0a5 5 0 1 0 -10 0ZM9.3 10.6L6.5 3.5h11l-2.8 7.1M12 3.5v6.5")

    /** `checkmark.2` */
    val DoubleCheck: ImageVector by icon("DoubleCheck",
        stroke = "M2.5 12.7l4.3 4.3M7.5 12.5l4.3 4.5L21.5 7M12 11.5L16.2 7")

    /** `viewfinder` */
    val Viewfinder: ImageVector by icon("Viewfinder",
        stroke = "M4 8.5V6a2 2 0 0 1 2-2h2.5M15.5 4H18a2 2 0 0 1 2 2v2.5M20 15.5V18a2 2 0 0 1-2 2h-2.5M8.5 20H6a2 2 0 0 1-2-2v-2.5M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0Z")

    /** `gearshape` */
    val Gear: ImageVector by icon("Gear",
        stroke = "M9 12a3 3 0 1 0 6 0a3 3 0 1 0 -6 0ZM10.3 3.5h3.4l.5 2.6l1.7 1l2.5-.9l1.7 2.9l-2 1.7v2.4l2 1.7l-1.7 2.9l-2.5-.9l-1.7 1l-.5 2.6h-3.4l-.5-2.6l-1.7-1l-2.5 .9l-1.7-2.9l2-1.7v-2.4l-2-1.7l1.7-2.9l2.5 .9l1.7-1Z")

    /** `paintpalette` */
    val Palette: ImageVector by icon("Palette",
        stroke = "M12 3.5a8.5 8.5 0 1 0 0 17c1.5 0 2-1 1.7-2.2c-.4-1.7 .6-2.8 2.3-2.8h1.7c1.8 0 2.8-1.3 2.8-3.2C20.5 7.3 16.7 3.5 12 3.5Z",
        fill = "M6.7 12a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0ZM9 8a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0ZM13.5 7.7a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0Z")

    private fun icon(name: String, stroke: String? = null, fill: String? = null): Lazy<ImageVector> = lazy(LazyThreadSafetyMode.NONE) {
        val ink = SolidColor(Color.Black)
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            stroke?.let {
                addPath(
                    addPathNodes(it), stroke = ink, strokeLineWidth = 1.7f,
                    strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
                )
            }
            fill?.let { addPath(addPathNodes(it), fill = ink) }
        }.build()
    }
}
