package com.gameshelper.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

private fun icon(name: String, pathData: String): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).addPath(
        pathData = addPathNodes(pathData),
        fill = SolidColor(Color.Black)
    ).build()

object AppIcons {
    val Home = icon("home", "M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z")
    val Back = icon("back", "M20 11H7.83l5.59-5.59L12 4l-8 8 8 8 1.41-1.41L7.83 13H20v-2z")
    val Search = icon(
        "search",
        "M15.5 14h-.79l-.28-.27A6.47 6.47 0 0 0 16 9.5 6.5 6.5 0 1 0 9.5 16c1.61 0 3.09-.59 4.23-1.57l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z"
    )
    val Tune = icon(
        "tune",
        "M3 17v2h6v-2H3zM3 5v2h10V5H3zm10 16v-2h8v-2h-8v-2h-2v6h2zM7 9v2H3v2h4v2h2V9H7zm14 4v-2H11v2h10zm-6-4h2V7h4V5h-4V3h-2v6z"
    )
    val Check = icon("check", "M9 16.17 4.83 12l-1.42 1.41L9 19 21 7l-1.41-1.41z")
    val Close = icon(
        "close",
        "M19 6.41 17.59 5 12 10.59 6.41 5 5 6.41 10.59 12 5 17.59 6.41 19 12 13.41 17.59 19 19 17.59 13.41 12z"
    )
    val Chest = icon(
        "chest",
        "M4 10h16v8a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-8zm1-4h14a1 1 0 0 1 1 1v1H4V7a1 1 0 0 1 1-1zm6 5h2v3h-2z"
    )
    val Quest = icon(
        "quest",
        "M12 2a10 10 0 1 0 0 20 10 10 0 0 0 0-20zm1 17h-2v-2h2v2zm2.07-7.75-.9.92C13.45 12.9 13 13.5 13 15h-2v-.5c0-1.1.45-2.1 1.17-2.83l1.24-1.26c.37-.36.59-.86.59-1.41 0-1.1-.9-2-2-2s-2 .9-2 2H8c0-2.21 1.79-4 4-4s4 1.79 4 4c0 .88-.36 1.68-.93 2.25z"
    )
    val Char = icon(
        "char",
        "M12 12a4 4 0 1 0 0-8 4 4 0 0 0 0 8zm0 2c-3.33 0-8 1.67-8 5v1h16v-1c0-3.33-4.67-5-8-5z"
    )
    val Guide = icon("guide", "M6 3h12v18l-6-4-6 4V3z")
    val Map = icon(
        "map",
        "M20.5 3l-.16.03L15 5.1 9 3 3.36 4.9C3.14 4.96 3 5.16 3 5.38V20.5c0 .28.22.5.5.5l.16-.03L9 18.9l6 2.1 5.64-1.9c.22-.06.36-.26.36-.48V3.5c0-.28-.22-.5-.5-.5zM15 19l-6-2.11V5l6 2.11V19z"
    )
    val Chevron = icon("chevron", "M10 6 8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z")
    val Open = icon(
        "open",
        "M19 19H5V5h7V3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14c1.1 0 2-.9 2-2v-7h-2v7zM14 3v2h3.59l-9.83 9.83 1.41 1.41L19 6.41V10h2V3h-7z"
    )
    val Filter = icon("filter", "M10 18h4v-2h-4v2zM3 6v2h18V6H3zm3 7h12v-2H6v2z")
    val Build = icon(
        "build",
        "M22.7 19l-9.1-9.1c.9-2.3.4-5-1.5-6.9-2-2-5-2.4-7.4-1.3L9 6 6 9 1.6 4.7C.4 7.1.9 10.1 2.9 12.1c1.9 1.9 4.6 2.4 6.9 1.5l9.1 9.1c.4.4 1 .4 1.4 0l2.3-2.3c.5-.4.5-1.1.1-1.4z"
    )
    val Tools = icon(
        "tools",
        "M4 4h6v6H4V4zm10 0h6v6h-6V4zM4 14h6v6H4v-6zm10 0h6v6h-6v-6z"
    )
    val LightCone = icon(
        "lightcone",
        "M6 3h12v18l-6-4-6 4V3z"
    )
    val Relic = icon(
        "relic",
        "M12 2l8 10-8 10L4 12 12 2z"
    )
    val Material = icon(
        "material",
        "M11 2h2v7.1l6.2-3.6 1 1.7L14 10.9l6.2 3.6-1 1.7L13 12.6V22h-2v-9.4l-6.2 3.6-1-1.7L10 10.9 3.8 7.4l1-1.7L11 9.1V2z"
    )
    val Gauge = icon(
        "gauge",
        "M12 4a9 9 0 0 0-9 9c0 2.4.9 4.5 2.4 6.1l1.4-1.4A7 7 0 1 1 19 13c0 1.9-.8 3.7-2.1 4.9l1.4 1.4A9 9 0 0 0 12 4zm0 5a4 4 0 0 0-4 4c0 1.1.5 2.1 1.2 2.8l1.4-1.4a2 2 0 1 1 2.8-2.8l1.4-1.4A4 4 0 0 0 12 9zm0 3a1 1 0 0 0-1 1c0 .3.1.5.3.7l4.9 4.9 1.4-1.4-4.9-4.9A1 1 0 0 0 12 12z"
    )
}
