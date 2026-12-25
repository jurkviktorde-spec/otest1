package ru.smartsim.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Свои значки: линии на сетке 24×24. */
object Ico {
    private const val PHONE = "M8 3h8a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H8a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM10.5 18h3"
    private val src = mapOf(
        "back" to "M15 5l-7 7 7 7", "next" to "M9 5l7 7-7 7", "down" to "M5 9l7 7 7-7", "close" to "M6 6l12 12M18 6L6 18", "plus" to "M12 5v14M5 12h14", "skip" to "M4.500 6l7 6-7 6zM12.500 6l7 6-7 6z", "minus" to "M5 12h14", "check" to "M5 12.5l4.5 4.5L19 7.5",
        "gear" to "M12 9a3 3 0 1 0 0 6 3 3 0 1 0 0-6zM12 3v2.5M12 18.5V21M3 12h2.5M18.5 12H21M5.6 5.6l1.8 1.8M16.6 16.6l1.8 1.8M18.4 5.6l-1.8 1.8M7.4 16.6l-1.8 1.8",
        "search" to "M10.5 4a6.5 6.5 0 1 0 0 13 6.5 6.5 0 1 0 0-13zM15.5 15.5L20 20", "bell" to "M6 16V11a6 6 0 0 1 12 0v5l1.5 2h-15zM10 20.5h4", "phone" to PHONE, "phones" to "M4 6h6v13H4zM13 4h7v16h-7M7 16h.01M16.5 17h.01",
        "update" to "M12 4v10M8 10.5l4 4 4-4M5 19h14", "globe" to "M12 3a9 9 0 1 0 0 18 9 9 0 1 0 0-18zM3 12h18M12 3c3 3 3.5 6 3.5 9S15 18 12 21M12 3C9 6 8.500 9 8.500 12S9 18 12 21", "chart" to "M4 19h16M6.500 16V11M11 16V6M15.500 16v-7M19.500 16V4",
        "call" to "M6 3.500h3l1.700 4.300-2.200 1.700a12 12 0 0 0 6 6l1.700-2.200 4.300 1.700v3a2 2 0 0 1-2.200 2A16.500 16.500 0 0 1 4 5.700 2 2 0 0 1 6 3.500z",
        "plane" to "M10.500 10.500V5a1.500 1.500 0 0 1 3 0v5.500l7 4.200v2l-7-2.200v4l2 1.500v1.500l-3.500-1-3.500 1V20l2-1.500v-4l-7 2.200v-2z",
        "news" to "M4 5h13v14H5.500A1.500 1.500 0 0 1 4 17.500zM17 9h3v8.500a1.500 1.500 0 0 1-3 0M7 9h7M7 12.500h7M7 16h4", "star" to "M12 3.500l2.600 5.400 5.900.8-4.300 4.100 1.100 5.900-5.300-2.900-5.300 2.900 1.100-5.900L3.500 9.700l5.900-.8z", "heart" to "M12 20S4 15 4 9a4 4 0 0 1 8-1.500A4 4 0 0 1 20 9c0 6-8 11-8 11z",
        "camera" to "M4 8h3l1.500-2.500h7L17 8h3v11H4zM12 10a3.500 3.500 0 1 0 0 7 3.500 3.500 0 1 0 0-7z", "gallery" to "M4 5h16v14H4zM4 16l5-5 4 4 2.500-2.500L20 17M15.500 8.500h.01", "messages" to "M4 5h16v11H11l-4 4v-4H4zM8 9h8M8 12.500h5", "contacts" to "M12 4a4 4 0 1 0 0 8 4 4 0 1 0 0-8zM4.500 20c1-4 4-5.500 7.500-5.500s6.500 1.500 7.500 5.500",
        "browser" to "M12 3a9 9 0 1 0 0 18 9 9 0 1 0 0-18zM15.500 8.500l-2 5-5 2 2-5z", "clock" to "M12 3.500a8.500 8.500 0 1 0 0 17 8.500 8.500 0 1 0 0-17zM12 7.500V12l3 2", "calendar" to "M4 6h16v14H4zM4 10h16M8 3.500V7M16 3.500V7M8 14h.01M12 14h.01M16 14h.01",
        "weather" to "M8 18a4 4 0 0 1-.500-8A5.500 5.500 0 0 1 18 11a3.500 3.500 0 0 1-.500 7zM17 4v1.500M21 7l-1.200.8", "notes" to "M6 3.500h9L19 8v12.500H6zM9 11h7M9 14.500h7M9 18h4", "files" to "M3.500 6h6l2 2.500h9V19h-17z", "music" to "M9 18V6l10-2v12M9 18a2.500 2.500 0 1 1-5 0 2.500 2.500 0 1 1 5 0zM19 16a2.500 2.500 0 1 1-5 0 2.500 2.500 0 1 1 5 0z",
        "keyboard" to "M3 7h18v10H3zM6.500 10.500h.01M10 10.500h.01M13.500 10.500h.01M17 10.500h.01M8 14h8", "calculator" to "M6 3h12v18H6zM9 7h6M9 11.500h.01M12 11.500h.01M15 11.500h.01M9 14.500h.01M12 14.500h.01M15 14.500h.01M9 17.500h3M15 17.500h.01",
        "recorder" to "M12 3.500a2.800 2.800 0 0 1 2.800 2.800v5a2.800 2.800 0 0 1-5.600 0v-5A2.800 2.800 0 0 1 12 3.500zM6 11.500a6 6 0 0 0 12 0M12 17.500v3", "health" to "M3 12.500h4l2.500-6 4 11 2.500-5h5", "wallet" to "M4 7h15v12H4zM4 7l11-3v3M15 13h.01M19 11h-5a2 2 0 0 0 0 4h5", "store" to "M5 8h14l1 12H4zM8.500 8V7a3.500 3.500 0 0 1 7 0v1M9 12.500c1.500 2 4.500 2 6 0",
        "assistant" to "M12 3.500l1.800 5.200 5.200 1.800-5.200 1.800L12 17.500l-1.800-5.200L5 10.500l5.200-1.800zM18.500 16v4M16.500 18h4", "settings" to "M4 7h9M17 7h3M4 12h3M11 12h9M4 17h11M19 17h1M15 5v4M9 10v4M17 15v4", "launcher" to "M4 4h6v6H4zM14 4h6v6h-6zM4 14h6v6H4zM14 14h6v6h-6z", "security" to "M12 3l7.500 3v5.500c0 4.500-3 7.500-7.500 9.500-4.500-2-7.500-5-7.500-9.500V6zM9 12l2.200 2.200L15.200 10",
        "imgproc" to "M4 5h16v14H4zM8 15l3-6 3 6M9 13h4M17 8.500v7", "night" to "M19 14.500A7.500 7.500 0 0 1 9.500 5a7.500 7.500 0 1 0 9.500 9.500z", "fastcharge" to "M13 3L6 13.500h5L10.500 21 18 10h-5.500z", "batprotect" to "M4 8h14v9H4zM20.500 11v3M9 12.500l2 2 3.500-3.500", "powersave" to "M5 19C5 10 10 5 19 5c0 9-4 14-11 14M5 19l7-7", "thermal" to "M12 4a2 2 0 0 1 2 2v7.500a4 4 0 1 1-4 0V6a2 2 0 0 1 2-2zM12 9v7",
        "perf" to "M4 17a8 8 0 1 1 16 0M12 17l4-6", "refresh" to "M4 7h16M4 12h11M4 17h6", "autobright" to "M12 8a4 4 0 1 0 0 8 4 4 0 1 0 0-8zM12 3v2M12 19v2M3 12h2M19 12h2M5.600 5.600L7 7M17 17l1.400 1.400M18.400 5.600L17 7M7 17l-1.400 1.400", "aod" to "M7 3h10v18H7zM10 9h4M10 12h4", "fingerprint" to "M7 18c1.500-2 1.500-4 1.500-6a3.500 3.500 0 0 1 7 0c0 3-.5 5-1.500 7.500M5 13c0-4 3-7.500 7-7.500s7 3.500 7 7.500c0 1.500 0 2.500-.3 4M12 12c0 3-.5 5.500-2 8",
        "face" to "M4 8V5h3M17 5h3v3M20 16v3h-3M7 19H4v-3M9 10h.01M15 10h.01M9 14.500c1.500 1.500 4.500 1.500 6 0", "modem" to "M5 19v-3M9.500 19v-6M14 19V9M18.500 19V5", "wifi" to "M3.500 9.500a12 12 0 0 1 17 0M6.500 13a8 8 0 0 1 11 0M9.500 16a4 4 0 0 1 5 0M12 19.500h.01", "bluetooth" to "M7 8l10 8-5 4V4l5 4-10 8", "nfc" to "M6 8c1 2.500 1 5.500 0 8M10 6.500c1.500 3.500 1.500 7.500 0 11M14 5c2 4.500 2 9.500 0 14", "gps" to "M12 21s-6.500-6-6.500-11a6.500 6.500 0 0 1 13 0c0 5-6.500 11-6.500 11zM12 7.800a2.200 2.200 0 1 0 0 4.400 2.200 2.200 0 1 0 0-4.400z",
        "sound" to "M4 10h3.500L12 6v12l-4.500-4H4zM15 9.500c1.200 1.500 1.200 3.500 0 5M17.500 7c2.500 3 2.500 7 0 10", "vibration" to "M8.500 5h7v14h-7zM5 9v6M19 9v6", "notif" to "M6 16V11a6 6 0 0 1 12 0v5l1.500 2h-15zM10 20.500h4", "lock" to "M6 11h12v9H6zM8.500 11V8a3.500 3.500 0 0 1 7 0v3M12 14.500v2", "ai" to "M7 7h10v10H7zM10 3.500V7M14 3.500V7M10 17v3.500M14 17v3.500M3.500 10H7M3.500 14H7M17 10h3.500M17 14h3.500", "translate" to "M4 6h9M8.500 4v2M11 6c-.5 4-3 7-7 8.500M6 9c1 2.500 3.500 4.500 6 5M12.500 20l4-9.500 4 9.500M14 17h5",
        "finddev" to "M8 3h8v9M8 3v18h4M16.500 14a3.500 3.500 0 1 0 0 7 3.500 3.500 0 1 0 0-7zM19 20l2 2", "sos" to "M12 3.500L21 19.500H3zM12 9.500v5M12 17h.01", "off" to "M12 3.500v8M7 6.500a8 8 0 1 0 10 0", "reboot" to "M19.500 12a7.500 7.500 0 1 1-2.500-5.500M17.500 3v4h-4", "rollback" to "M4.500 12a7.500 7.500 0 1 0 2.500-5.500M6.500 3v4h4", "wipe" to "M5 7h14M9 7V4.500h6V7M7 7l1 13h8l1-13M10.500 11v5.500M13.500 11v5.500",
        "msg" to "M4 5h16v11H11l-4 4v-4H4z", "charge" to "M4 8h14v9H4zM20.500 11v3M7 10.500v4M10.500 10.500v4", "no5g" to "M5 19v-3M9.500 19v-6M14 19V9M18.500 19V5M4 4l16 16", "undo" to "M8 6L4 10l4 4M4 10h10a5.500 5.500 0 0 1 0 11h-3", "wrench" to "M14.500 5.500a4.500 4.500 0 0 0-5.700 5.700L3.500 16.500l4 4 5.300-5.300a4.500 4.500 0 0 0 5.700-5.700L15.500 12 12 8.500z", "eye" to "M2.500 12S6 5.500 12 5.500 21.500 12 21.500 12 18 18.500 12 18.500 2.500 12 2.500 12zM12 9a3 3 0 1 0 0 6 3 3 0 1 0 0-6z",
        "share" to "M12 14V3.500M8 7l4-3.500L16 7M6 11v9h12v-9", "trophy" to "M8 4h8v6a4 4 0 0 1-8 0zM8 5.500H4.500c0 3 1 5 3.800 5M16 5.500h3.500c0 3-1 5-3.800 5M12 14v3M8.500 20h7M10 17h4", "factory" to "M3.500 20V10l5 3v-3l5 3v-3l5 3V4h2v16zM8 16.500h.01M12.500 16.500h.01M17 16.500h.01", "money" to "M12 3v18M16.500 7c-1-1.500-2.500-2-4.500-2-2.500 0-4.500 1-4.500 3.200 0 4.800 9.500 2.300 9.500 7.300 0 2.500-2.300 3.500-5 3.500-2.300 0-4-.8-5-2.500",
        "people" to "M9 5a3.500 3.500 0 1 0 0 7 3.500 3.500 0 1 0 0-7zM2.500 19c.7-3.500 3-5 6.500-5s5.800 1.500 6.500 5M16 5.300a3.500 3.500 0 0 1 0 6.400M18 14.300c2 .7 3.200 2.300 3.700 4.700", "swap" to "M4 8h14M14.500 4.500L18 8l-3.500 3.500M20 16H6M9.500 12.500L6 16l3.500 3.500", "flag" to "M6 21V4M6 5h12l-2.500 4L18 13H6", "filter" to "M4 6h16M7 12h10M10 18h4", "info" to "M12 3.500a8.500 8.500 0 1 0 0 17 8.500 8.500 0 1 0 0-17zM12 11v5M12 8h.01", "pause" to "M8.500 5v14M15.500 5v14", "play" to "M7.500 4.500l11 7.500-11 7.500z", "fast" to "M4 5l8 7-8 7zM12 5l8 7-8 7z",
        "flip" to "M12 3v18M8 7l-4.500 5L8 17M16 7l4.500 5L16 17", "bulb" to "M9.500 17.500h5M10 20.500h4M8.500 14.500a6 6 0 1 1 7 0v3h-7z", "drop" to "M12 3.500s6 6.500 6 11a6 6 0 0 1-12 0c0-4.500 6-11 6-11z", "bend" to "M4 16c4-9 12-9 16 0M4 20h16", "chip" to "M7 7h10v10H7zM10.500 10.500h3v3h-3zM10 3.500V7M14 3.500V7M10 17v3.500M14 17v3.500M3.500 10H7M3.500 14H7M17 10h3.500M17 14h3.500", "compare" to "M4 5h6v14H4zM14 5h6v14h-6zM12 3v18", "book" to "M4 5c3-1 6-1 8 1 2-2 5-2 8-1v14c-3-1-6-1-8 1-2-2-5-2-8-1zM12 6v14", "home" to "M4 11l8-7 8 7v9h-5.500v-5.500h-5V20H4z", "wave" to "M3 14c2.500 0 2.500-5 5-5s2.500 6 5 6 2.500-8 5-8 2 3 3 3", "mask" to "M12 4v16M4 12h16", "crown" to "M4 18h16M4.500 15L4 7l4.500 3.500L12 5l3.500 5.500L20 7l-.5 8z",
    )
    private val cache = HashMap<String, Path>()
    fun path(id: String): Path = cache.getOrPut(id) { PathParser().parsePathString(src[id] ?: src.getValue("phone")).toPath() }
    fun has(id: String) = id in src
}

fun DrawScope.icon(id: String, c: Color, x: Float, y: Float, s: Float, w: Float = 1.7f) {
    withTransform({ translate(x, y); scale(s / 24f, s / 24f, androidx.compose.ui.geometry.Offset.Zero) }) { drawPath(Ico.path(id), c, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)) }
}

@Composable
fun Icon(id: String, m: Modifier = Modifier, c: Color = pal.ink, s: Dp = 24.dp, w: Float = 1.7f) = Canvas(m.size(s)) { icon(id, c, 0f, 0f, size.minDimension, w) }
