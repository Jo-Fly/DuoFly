package io.github.jofly.duofly.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Eigener Symbolsatz: Linien mit runden Enden im 24er-Raster, überall gleich stark. */
object Icons {
    val Back by icon("M19 12H5.5M11.5 6l-6 6 6 6", isMirrored = true)
    val Forward by icon("M5 12h13.5M12.5 6l6 6-6 6", isMirrored = true)
    val Expand by icon("M7 10l5 5 5-5")
    val Close by icon("M6.5 6.5l11 11M17.5 6.5l-11 11")
    val Check by icon("M5 12.5l4.5 4.5L19 7.5")
    val More by icon("M12 5.5h.01M12 12h.01M12 18.5h.01", width = 3f)
    val Search by icon("M10.5 4a6.5 6.5 0 1 1 0 13a6.5 6.5 0 1 1 0-13zM15.3 15.3L20 20")
    val Add by icon("M12 5.5v13M5.5 12h13")

    val Grid by icon(
        "M5.5 4H9a1.5 1.5 0 0 1 1.5 1.5V9A1.5 1.5 0 0 1 9 10.5H5.5A1.5 1.5 0 0 1 4 9V5.5A1.5 1.5 0 0 1 5.5 4z" +
            "M15 4h3.5A1.5 1.5 0 0 1 20 5.5V9a1.5 1.5 0 0 1-1.5 1.5H15A1.5 1.5 0 0 1 13.5 9V5.5A1.5 1.5 0 0 1 15 4z" +
            "M5.5 13.5H9a1.5 1.5 0 0 1 1.5 1.5v3.5A1.5 1.5 0 0 1 9 20H5.5A1.5 1.5 0 0 1 4 18.5V15a1.5 1.5 0 0 1 1.5-1.5z" +
            "M15 13.5h3.5A1.5 1.5 0 0 1 20 15v3.5a1.5 1.5 0 0 1-1.5 1.5H15a1.5 1.5 0 0 1-1.5-1.5V15a1.5 1.5 0 0 1 1.5-1.5z",
    )
    val Bookmark by icon("M7.5 4h9A1.5 1.5 0 0 1 18 5.5V20l-6-4.5L6 20V5.5A1.5 1.5 0 0 1 7.5 4z")
    val Repeat by icon("M17 3.5l3 3-3 3M20 6.5H8.5A4.5 4.5 0 0 0 4 11M7 20.5l-3-3 3-3M4 17.5h11.5A4.5 4.5 0 0 0 20 13")
    val Weak by icon("M4 18.5V15M9.3 18.5V12M14.7 18.5v-3.5M20 18.5v-1.5M4 7.5l5.3-3 5.4 4.5L20 6")

    val Edit by icon("M4.5 19.5l1-4.3L16.2 4.5a1.8 1.8 0 0 1 2.5 0l.8.8a1.8 1.8 0 0 1 0 2.5L8.8 18.5zM14 6.7l3.3 3.3")
    val Note by icon("M6.5 4h7.5l4.5 4.5V18.5A1.5 1.5 0 0 1 17 20H6.5A1.5 1.5 0 0 1 5 18.5v-13A1.5 1.5 0 0 1 6.5 4zM8.5 12h6.5M8.5 15.5h4")
    val Rename by icon("M9.5 4.5h.5a2 2 0 0 1 2 2 2 2 0 0 1 2-2h.5M12 6.5v11M9.5 19.5h.5a2 2 0 0 0 2-2 2 2 0 0 0 2 2h.5M8 8.5H4v7h4M16 8.5h4v7h-4")
    val Languages by icon("M12 4a8 8 0 1 1 0 16a8 8 0 1 1 0-16zM4 12h16M12 4c4.5 4.5 4.5 11.5 0 16M12 4c-4.5 4.5-4.5 11.5 0 16")
    val Trash by icon("M4.5 7h15M9.5 7V5.5A1.5 1.5 0 0 1 11 4h2a1.5 1.5 0 0 1 1.5 1.5V7M6.5 7l.7 11.6A1.5 1.5 0 0 0 8.7 20h6.6a1.5 1.5 0 0 0 1.5-1.4L17.5 7M10.2 11v5M13.8 11v5")
    val Restore by icon("M4.5 5v5h5M5 10a7.5 7.5 0 1 1-.5 4")
    val Exclude by icon("M12 4a8 8 0 1 1 0 16a8 8 0 1 1 0-16zM6.5 6.5l11 11")

    val Inbox by icon("M4 13.5l2.3-7.4A1.5 1.5 0 0 1 7.7 5h8.6a1.5 1.5 0 0 1 1.4 1.1L20 13.5v4A1.5 1.5 0 0 1 18.5 19h-13A1.5 1.5 0 0 1 4 17.5zM4 13.5h4.5l1.2 2.3h4.6l1.2-2.3H20")
    val Copies by icon("M9.5 8.5h9A1.5 1.5 0 0 1 20 10v8.5a1.5 1.5 0 0 1-1.5 1.5h-9A1.5 1.5 0 0 1 8 18.5V10a1.5 1.5 0 0 1 1.5-1.5zM4 15.5v-10A1.5 1.5 0 0 1 5.5 4h10")
    val Settings by icon("M4 7.5h8.5M17.5 7.5H20M4 16.5h2.5M11.5 16.5H20M15 5a2.5 2.5 0 1 1 0 5a2.5 2.5 0 1 1 0-5zM9 14a2.5 2.5 0 1 1 0 5a2.5 2.5 0 1 1 0-5z")
    val Folder by icon("M4 17.5v-11A1.5 1.5 0 0 1 5.5 5h4l2 2.5h7A1.5 1.5 0 0 1 20 9v8.5a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 17.5z")
    val Lock by icon("M7 10.5h10a1.5 1.5 0 0 1 1.5 1.5v6.5A1.5 1.5 0 0 1 17 20H7a1.5 1.5 0 0 1-1.5-1.5V12A1.5 1.5 0 0 1 7 10.5zM8 10.5V8a4 4 0 0 1 8 0v2.5")
    val Save by icon("M12 4.5v10M7.5 10.5l4.5 4.5 4.5-4.5M5 19.5h14")
    val SelectAll by icon("M8 4H5.5A1.5 1.5 0 0 0 4 5.5V8M16 4h2.5A1.5 1.5 0 0 1 20 5.5V8M8 20H5.5A1.5 1.5 0 0 1 4 18.5V16M16 20h2.5a1.5 1.5 0 0 0 1.5-1.5V16M8.5 12.3l2.5 2.5 4.5-5")
    val Filter by icon("M4 7h16M7 12h10M10.5 17h3")

    val Crop by icon("M7 3v12.5A1.5 1.5 0 0 0 8.5 17H21M3 7h12.5A1.5 1.5 0 0 1 17 8.5V21")
    val Rotate by icon("M19.5 5v5h-5M19 10a7.5 7.5 0 1 0 .5 4")
    val Draw by icon("M4 18.5c2.5-7 4.5-9.5 6-8.5s-2.5 7.5-.5 8 3.5-6 5.5-5.5-.5 4.5 1 5 2.5-.5 4-2")
    /** Eine Karte fällt vom Stapel. */
    val OffRoll by icon("M7 4h7a1.5 1.5 0 0 1 1.5 1.5V10M7 4a1.5 1.5 0 0 0-1.5 1.5v9A1.5 1.5 0 0 0 7 16h1.5M15.5 13v7M12 16.8l3.5 3.4 3.5-3.4")
    val Group by icon("M10 8h8.5A1.5 1.5 0 0 1 20 9.5v9a1.5 1.5 0 0 1-1.5 1.5H10a1.5 1.5 0 0 1-1.5-1.5v-9A1.5 1.5 0 0 1 10 8zM4 15.5V6a2 2 0 0 1 2-2h9.5M11.5 12h5.5M11.5 16h3.5")
    val Help by icon("M12 4a8 8 0 1 1 0 16a8 8 0 1 1 0-16zM9.7 9.8a2.4 2.4 0 1 1 3.5 2.1c-.8.4-1.2.9-1.2 1.7M12 16.4h.01")
    val Undo by icon("M9 14.5l-4.5-4.5L9 5.5M4.5 10H14a5 5 0 0 1 0 10h-3")

    private fun icon(path: String, width: Float = 1.9f, isMirrored: Boolean = false) = lazy {
        ImageVector.Builder("DuoFly", 24.dp, 24.dp, 24f, 24f, autoMirror = isMirrored).addPath(
            pathData = addPathNodes(path),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
    }
}
