package com.repodex.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// The icons of the app: single strokes on a 24 grid, the hand the Inkstone website draws in.
object InkIcons {
    val Alert: ImageVector = draw("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0M12 7.5v5.3M12 16.2v.1")
    val ArrowDown: ImageVector = draw("M12 5v14M6 13l6 6 6-6")
    val ArrowRight: ImageVector = draw("M5 12h14M13 6l6 6-6 6")
    val ArrowUp: ImageVector = draw("M12 19V5M6 11l6-6 6 6")
    val Bell: ImageVector = draw("M6.5 16.5V11a5.5 5.5 0 0 1 11 0v5.5l1.5 1.5H5ZM10 20.5h4M12 3.2v2")
    val Blocks: ImageVector = draw(
        "M5.8 4h3.4a1.8 1.8 0 0 1 1.8 1.8v3.4a1.8 1.8 0 0 1 -1.8 1.8h-3.4a1.8 1.8 0 0 1 -1.8 -1.8v-3.4a1.8 1." +
            "8 0 0 1 1.8 -1.8ZM5.8 13h3.4a1.8 1.8 0 0 1 1.8 1.8v3.4a1.8 1.8 0 0 1 -1.8 1.8h-3.4a1.8 1.8 0 0 1 -1." +
            "8 -1.8v-3.4a1.8 1.8 0 0 1 1.8 -1.8ZM14.8 13h3.4a1.8 1.8 0 0 1 1.8 1.8v3.4a1.8 1.8 0 0 1 -1.8 1.8h-3." +
            "4a1.8 1.8 0 0 1 -1.8 -1.8v-3.4a1.8 1.8 0 0 1 1.8 -1.8ZM16.5 3.5l4 4-4 4-4-4Z",
    )
    val Box: ImageVector = draw("M8.5 4.5h7a4 4 0 0 1 4 4v7a4 4 0 0 1 -4 4h-7a4 4 0 0 1 -4 -4v-7a4 4 0 0 1 4 -4Z")
    val BoxChecked: ImageVector = draw("M8.5 4.5h7a4 4 0 0 1 4 4v7a4 4 0 0 1 -4 4h-7a4 4 0 0 1 -4 -4v-7a4 4 0 0 1 4 -4ZM8.3 12.3l2.6 2.6 4.8-5.3")
    val Braces: ImageVector = draw(
        "M9 4.5H8A2.5 2.5 0 0 0 5.5 7v2.5A2.5 2.5 0 0 1 3.5 12a2.5 2.5 0 0 1 2 2.5V17A2.5 2.5 0 0 0 8 19.5h1M" +
            "15 4.5h1A2.5 2.5 0 0 1 18.5 7v2.5a2.5 2.5 0 0 0 2 2.5 2.5 2.5 0 0 0-2 2.5V17A2.5 2.5 0 0 1 16 19.5h-" +
            "1",
    )
    val Brush: ImageVector = draw(
        "M20.2 3.8c-3.4 1-8.2 5.2-10.2 8.7l1.6 1.6c3.5-2 7.7-6.9 8.6-10.3ZM9.3 13.3c-2.3-.2-3.6 1.3-3.7 3-.1 " +
            "1.5-.8 2.7-2.1 3.2 3.4 1.3 7.5-.3 7.6-3.9",
    )
    val Bulb: ImageVector = draw("M9.3 16.5c0-1.8-2.8-3.2-2.8-6.7a5.5 5.5 0 0 1 11 0c0 3.5-2.8 4.9-2.8 6.7ZM9.8 20h4.4")
    val Bullets: ImageVector = draw("M9 6.5h11M9 12h11M9 17.5h11M4.8 6.5v.01M4.8 12v.01M4.8 17.5v.01")
    val Check: ImageVector = draw("M5 12.5l4.5 4.5L19 7.5")
    val ChevronDown: ImageVector = draw("M6 9.5l6 6 6-6")
    val ChevronLeft: ImageVector = draw("M14.5 6l-6 6 6 6")
    val ChevronRight: ImageVector = draw("M9.5 6l6 6-6 6")
    val Chip: ImageVector = draw(
        "M8.5 6.5h7a2 2 0 0 1 2 2v7a2 2 0 0 1 -2 2h-7a2 2 0 0 1 -2 -2v-7a2 2 0 0 1 2 -2ZM10 10h4v4h-4ZM9.5 6." +
            "5V3.5M14.5 6.5V3.5M9.5 20.5v-3M14.5 20.5v-3M6.5 9.5h-3M6.5 14.5h-3M20.5 9.5h-3M20.5 14.5h-3",
    )
    val Circle: ImageVector = draw("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0")
    val Clock: ImageVector = draw("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0M12 7.5V12l3 2")
    val Close: ImageVector = draw("M6 6l12 12M18 6L6 18")
    val CloudDown: ImageVector = draw("M7 17.5a4 4 0 0 1-.6-7.95 5.5 5.5 0 0 1 10.7-1.1A4.2 4.2 0 0 1 17.5 17M12 12v8M9 17.5l3 3 3-3")
    val CloudUp: ImageVector = draw("M7 17.5a4 4 0 0 1-.6-7.95 5.5 5.5 0 0 1 10.7-1.1A4.2 4.2 0 0 1 17.5 17M12 20v-8M9 14.5l3-3 3 3")
    val Code: ImageVector = draw("M8.5 8l-4 4 4 4M15.5 8l4 4-4 4M13.5 5l-3 14")
    val Commit: ImageVector = draw("M8.5 12a3.5 3.5 0 1 0 7 0a3.5 3.5 0 1 0 -7 0M3 12h5.5M15.5 12H21")
    val Copy: ImageVector = draw(
        "M10.5 8.5h7a2 2 0 0 1 2 2v7a2 2 0 0 1 -2 2h-7a2 2 0 0 1 -2 -2v-7a2 2 0 0 1 2 -2ZM15.5 8.5V6A1.5 1.5 " +
            "0 0 0 14 4.5H6A1.5 1.5 0 0 0 4.5 6v8A1.5 1.5 0 0 0 6 15.5h2.5",
    )
    val Download: ImageVector = draw("M12 4v11M7.5 10.5L12 15l4.5-4.5M5 19.5h14")
    val Drop: ImageVector = draw("M12 3C12 3 5.5 10.5 5.5 15a6.5 6.5 0 0 0 13 0C18.5 10.5 12 3 12 3ZM8.8 15.2a3.2 3.2 0 0 0 2.7 3")
    val External: ImageVector = draw("M14 5h5v5M19 5l-8 8M17 14v4a1 1 0 0 1-1 1H6a1 1 0 0 1-1-1V8a1 1 0 0 1 1-1h4")
    val Eye: ImageVector = draw("M3 12c2.2-4 5.3-6 9-6s6.8 2 9 6c-2.2 4-5.3 6-9 6s-6.8-2-9-6ZM9.5 12a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0")
    val File: ImageVector = draw("M13.5 3.5H7A1.5 1.5 0 0 0 5.5 5v14A1.5 1.5 0 0 0 7 20.5h10a1.5 1.5 0 0 0 1.5-1.5V8.5ZM13.5 3.5v5h5")
    val FileText: ImageVector = draw(
        "M13.5 3.5H7A1.5 1.5 0 0 0 5.5 5v14A1.5 1.5 0 0 0 7 20.5h10a1.5 1.5 0 0 0 1.5-1.5V8.5ZM13.5 3.5v5h5M8" +
            ".8 12.5h6.4M8.8 16h4.5",
    )
    val Filter: ImageVector = draw("M4 5.5h16l-6.2 7.3v5.7l-3.6-2v-3.7Z")
    val FilterOff: ImageVector = draw("M4 5.5h16l-6.2 7.3v5.7l-3.6-2v-3.7ZM4 20L20 4")
    val Flask: ImageVector = draw("M9.5 3.5h5M10.5 3.5v6L5.2 18a1.7 1.7 0 0 0 1.5 2.5h10.6a1.7 1.7 0 0 0 1.5-2.5l-5.3-8.5v-6M7.7 14.5h8.6")
    val Folder: ImageVector = draw(
        "M3.5 7A1.5 1.5 0 0 1 5 5.5h4.2l2 2.5H19A1.5 1.5 0 0 1 20.5 9.5V17A1.5 1.5 0 0 1 19 18.5H5A1.5 1.5 0 " +
            "0 1 3.5 17Z",
    )
    val FolderOpen: ImageVector = draw(
        "M3.5 17V7A1.5 1.5 0 0 1 5 5.5h4.2l2 2.5H18A1.5 1.5 0 0 1 19.5 9.5V11M3.5 17l2.4-5.1A1.5 1.5 0 0 1 7." +
            "3 11h12.9a1 1 0 0 1 .9 1.4l-2.4 5.2a1.5 1.5 0 0 1-1.4.9H5A1.5 1.5 0 0 1 3.5 17Z",
    )
    val Globe: ImageVector = draw("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0M3.5 12h17M12 3.5c5 5 5 12 0 17M12 3.5c-5 5-5 12 0 17")
    val Hash: ImageVector = draw("M9.5 4L7.5 20M16.5 4l-2 16M4.5 9h15.5M4 15h15.5")
    val History: ImageVector = draw("M4.5 12a7.5 7.5 0 1 0 2.2-5.3L4.5 9M4.5 4.5V9H9M12 8v4.2l2.8 1.8")
    val Home: ImageVector = draw("M4 11l8-6.5 8 6.5M6 9.5V19h12V9.5")
    val Image: ImageVector = draw(
        "M6 5h12a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-12a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2ZM7.5 10a1.5 1.5 0 1 0" +
            " 3 0a1.5 1.5 0 1 0 -3 0M4.5 17l4.5-4 3 2.5 3.5-3.5 4 4",
    )
    val Info: ImageVector = draw("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0M12 11.2v5.3M12 7.8v.1")
    val Link: ImageVector = draw("M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1")
    val Minus: ImageVector = draw("M5.5 12h13")
    val Moon: ImageVector = draw("M20 14.5A8 8 0 0 1 9.5 4a8 8 0 1 0 10.5 10.5Z")
    val Network: ImageVector = draw(
        "M9.8 5.5a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0M3.5 17.5a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0M" +
            "16.1 17.5a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0M11 7.5l-4.2 8M13 7.5l4.2 8M8 17.5h8",
    )
    val Note: ImageVector = draw("M4.5 6.5h13M4.5 11h8M4.5 15.5h5M19.7 10.8l-6.9 6.9-.6 2.8 2.8-.6 6.9-6.9a1.5 1.5 0 0 0-2.2-2.2Z")
    val Play: ImageVector = draw("M7.5 5.2v13.6a.7.7 0 0 0 1.1.6l10-6.8a.7.7 0 0 0 0-1.2l-10-6.8a.7.7 0 0 0-1.1.6Z")
    val PlayCircle: ImageVector = draw("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0M10.2 8.7v6.6l5-3.3Z")
    val Plus: ImageVector = draw("M12 5v14M5 12h14")
    val PlusCircle: ImageVector = draw("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0M12 8.5v7M8.5 12h7")
    val Pointer: ImageVector = draw("M11 11l9 3.2-4 1.8-1.8 4ZM4 11a7 7 0 0 1 14-1M7.7 13.3A3.8 3.8 0 1 1 14 8.8")
    val Refresh: ImageVector = draw("M19.5 12a7.5 7.5 0 1 1-2.2-5.3L19.5 9M19.5 4.5V9H15")
    val Replay: ImageVector = draw("M4.5 12a7.5 7.5 0 1 0 2.2-5.3L4.5 9M4.5 4.5V9H9")
    val Restore: ImageVector = draw(
        "M6 8h8.5a1.5 1.5 0 0 1 1.5 1.5v8.5a1.5 1.5 0 0 1 -1.5 1.5h-8.5a1.5 1.5 0 0 1 -1.5 -1.5v-8.5a1.5 1.5 " +
            "0 0 1 1.5 -1.5ZM8.5 8V6A1.5 1.5 0 0 1 10 4.5h8A1.5 1.5 0 0 1 19.5 6v8A1.5 1.5 0 0 1 18 15.5h-2",
    )
    val Robot: ImageVector = draw(
        "M7.5 8h9a3 3 0 0 1 3 3v5a3 3 0 0 1 -3 3h-9a3 3 0 0 1 -3 -3v-5a3 3 0 0 1 3 -3ZM12 8V4.5M9.3 12.8v1.4M" +
            "14.7 12.8v1.4M2.5 12.5v3M21.5 12.5v3M11.3 3.9a0.7 0.7 0 1 0 1.4 0a0.7 0.7 0 1 0 -1.4 0",
    )
    val Rows: ImageVector = draw(
        "M5.5 5h13a1.5 1.5 0 0 1 1.5 1.5v2.5a1.5 1.5 0 0 1 -1.5 1.5h-13a1.5 1.5 0 0 1 -1.5 -1.5v-2.5a1.5 1.5 " +
            "0 0 1 1.5 -1.5ZM5.5 13.5h13a1.5 1.5 0 0 1 1.5 1.5v2.5a1.5 1.5 0 0 1 -1.5 1.5h-13a1.5 1.5 0 0 1 -1.5 " +
            "-1.5v-2.5a1.5 1.5 0 0 1 1.5 -1.5Z",
    )
    val Save: ImageVector = draw("M5 4.5h11l3.5 3.5V19a.5.5 0 0 1-.5.5H5a.5.5 0 0 1-.5-.5V5a.5.5 0 0 1 .5-.5ZM8 4.5v4.5h7V4.5M8 19.5v-6h8v6")
    val Seal: ImageVector = draw("M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0M8.2 12.3l2.7 2.7 5-5.5")
    val Search: ImageVector = draw("M4.5 11a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0M20 20l-4.2-4.2")
    val Send: ImageVector = draw("M20 4L3.5 10.2l6.8 3.5L13.8 20.5ZM20 4l-9.7 9.7")
    val Settings: ImageVector = draw(
        "M4 7h9M17.5 7H20M4 17h2.5M11 17h9M13 7a2.2 2.2 0 1 0 4.4 0a2.2 2.2 0 1 0 -4.4 0M6.6 17a2.2 2.2 0 1 0" +
            " 4.4 0a2.2 2.2 0 1 0 -4.4 0",
    )
    val Shelf: ImageVector = draw("M4.5 5h3.2v14H4.5ZM7.7 7h3.6v12H7.7ZM13 6.4l3.2-.9 3.5 12.9-3.2.9Z")
    val Shield: ImageVector = draw("M12 3.5L19 6v5.5c0 4.3-3 7.7-7 9-4-1.3-7-4.7-7-9V6ZM9 12l2 2 4-4")
    val Sidebar: ImageVector = draw(
        "M6.5 5h11a2.5 2.5 0 0 1 2.5 2.5v9a2.5 2.5 0 0 1 -2.5 2.5h-11a2.5 2.5 0 0 1 -2.5 -2.5v-9a2.5 2.5 0 0 " +
            "1 2.5 -2.5ZM9.5 5v14",
    )
    val Sparkles: ImageVector = draw("M11 4l1.9 5.6L18.5 11.5l-5.6 1.9L11 19l-1.9-5.6L3.5 11.5l5.6-1.9ZM18.5 3.5v3M17 5h3M19 17v3M17.5 18.5h3")
    val Square: ImageVector = draw(
        "M7 5.5h10a1.5 1.5 0 0 1 1.5 1.5v10a1.5 1.5 0 0 1 -1.5 1.5h-10a1.5 1.5 0 0 1 -1.5 -1.5v-10a1.5 1.5 0 " +
            "0 1 1.5 -1.5Z",
    )
    val Stop: ImageVector = draw(
        "M8.5 6h7a2.5 2.5 0 0 1 2.5 2.5v7a2.5 2.5 0 0 1 -2.5 2.5h-7a2.5 2.5 0 0 1 -2.5 -2.5v-7a2.5 2.5 0 0 1 " +
            "2.5 -2.5Z",
    )
    val Sun: ImageVector = draw(
        "M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0M12 2.5v2M12 19.5v2M4.6 4.6L6 6M18 18l1.4 1.4M2.5 12h2M19.5 12h2M4" +
            ".6 19.4L6 18M18 6l1.4-1.4",
    )
    val Sweep: ImageVector = draw(
        "M4 7h10M7 7V5.5a1 1 0 0 1 1-1h2a1 1 0 0 1 1 1V7M5.3 7l.8 11a1.5 1.5 0 0 0 1.5 1.5h2.8A1.5 1.5 0 0 0 " +
            "11.9 18l.8-11M16.5 11H20M16 14.5h3M15.5 18h2",
    )
    val Sync: ImageVector = draw("M4.5 11A7.5 7.5 0 0 1 17.7 7L19.5 9M19.5 4.5V9H15M19.5 13A7.5 7.5 0 0 1 6.3 17L4.5 15M4.5 19.5V15H9")
    val Target: ImageVector = draw(
        "M4.5 12a7.5 7.5 0 1 0 15 0a7.5 7.5 0 1 0 -15 0M9.5 12a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0M12 2.5V6M" +
            "12 18v3.5M2.5 12H6M18 12h3.5",
    )
    val Terminal: ImageVector = draw(
        "M5.5 5h13a2 2 0 0 1 2 2v10a2 2 0 0 1 -2 2h-13a2 2 0 0 1 -2 -2v-10a2 2 0 0 1 2 -2ZM7 9.5l2.8 2.5L7 14" +
            ".5M12.5 15h4",
    )
    val Trash: ImageVector = draw(
        "M5 7h14M9.5 7V5a1 1 0 0 1 1-1h3a1 1 0 0 1 1 1v2M6.8 7l.9 11.6A1.5 1.5 0 0 0 9.2 20h5.6a1.5 1.5 0 0 0" +
            " 1.5-1.4L17.2 7M10.3 10.5l.3 6M13.7 10.5l-.3 6",
    )
    val Undo: ImageVector = draw("M8.5 5L4.5 9l4 4M4.5 9h9a5.5 5.5 0 0 1 0 11H8")
    val Upload: ImageVector = draw("M12 15.5v-11M7.5 9L12 4.5 16.5 9M5 19.5h14")

    private fun draw(path: String): ImageVector =
        ImageVector.Builder("Ink", 24.dp, 24.dp, 24f, 24f).addPath(
            PathParser().parsePathString(path).toNodes(),
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.6f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ).build()
}
