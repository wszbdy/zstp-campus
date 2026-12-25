package com.zstp.campus.ui.common

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Local outline icons inlined from Material Icons (Apache-2.0), viewport 24x24.
 * Replaces the multi-megabyte material-icons-extended dependency; tinted by Icon().
 */
object AppIcons {

    val WbSunny: ImageVector by lazy { icon("Outlined.WbSunny") {
            moveTo(6.76f, 4.84f).lineToRelative(-1.8f, -1.79f).lineToRelative(-1.41f, 1.41f)
            .lineToRelative(1.79f, 1.79f).close().moveTo(1.0f, 10.5f).horizontalLineToRelative(3.0f)
            .verticalLineToRelative(2.0f).lineTo(1.0f, 12.5f).close().moveTo(11.0f, 0.55f)
            .horizontalLineToRelative(2.0f).lineTo(13.0f, 3.5f).horizontalLineToRelative(-2.0f).close()
            .moveTo(19.04f, 3.045f).lineToRelative(1.408f, 1.407f).lineToRelative(-1.79f, 1.79f)
            .lineToRelative(-1.407f, -1.408f).close().moveTo(17.24f, 18.16f).lineToRelative(1.79f, 1.8f)
            .lineToRelative(1.41f, -1.41f).lineToRelative(-1.8f, -1.79f).close().moveTo(20.0f, 10.5f)
            .horizontalLineToRelative(3.0f).verticalLineToRelative(2.0f).horizontalLineToRelative(-3.0f).close()
            .moveTo(12.0f, 5.5f).curveToRelative(-3.31f, 0.0f, -6.0f, 2.69f, -6.0f, 6.0f)
            .reflectiveCurveToRelative(2.69f, 6.0f, 6.0f, 6.0f)
            .reflectiveCurveToRelative(6.0f, -2.69f, 6.0f, -6.0f)
            .reflectiveCurveToRelative(-2.69f, -6.0f, -6.0f, -6.0f).close().moveTo(12.0f, 15.5f)
            .curveToRelative(-2.21f, 0.0f, -4.0f, -1.79f, -4.0f, -4.0f)
            .reflectiveCurveToRelative(1.79f, -4.0f, 4.0f, -4.0f)
            .reflectiveCurveToRelative(4.0f, 1.79f, 4.0f, 4.0f)
            .reflectiveCurveToRelative(-1.79f, 4.0f, -4.0f, 4.0f).close().moveTo(11.0f, 19.5f)
            .horizontalLineToRelative(2.0f).verticalLineToRelative(2.95f).horizontalLineToRelative(-2.0f)
            .close().moveTo(3.55f, 18.54f).lineToRelative(1.41f, 1.41f).lineToRelative(1.79f, -1.8f)
            .lineToRelative(-1.41f, -1.41f).close()
        } }

    val CalendarMonth: ImageVector by lazy { icon("Outlined.CalendarMonth") {
            moveTo(19.0f, 4.0f).horizontalLineToRelative(-1.0f).verticalLineTo(2.0f)
            .horizontalLineToRelative(-2.0f).verticalLineToRelative(2.0f).horizontalLineTo(8.0f)
            .verticalLineTo(2.0f).horizontalLineTo(6.0f).verticalLineToRelative(2.0f).horizontalLineTo(5.0f)
            .curveTo(3.89f, 4.0f, 3.01f, 4.9f, 3.01f, 6.0f).lineTo(3.0f, 20.0f)
            .curveToRelative(0.0f, 1.1f, 0.89f, 2.0f, 2.0f, 2.0f).horizontalLineToRelative(14.0f)
            .curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f).verticalLineTo(6.0f)
            .curveTo(21.0f, 4.9f, 20.1f, 4.0f, 19.0f, 4.0f).close().moveTo(19.0f, 20.0f).horizontalLineTo(5.0f)
            .verticalLineTo(10.0f).horizontalLineToRelative(14.0f).verticalLineTo(20.0f).close()
            .moveTo(19.0f, 8.0f).horizontalLineTo(5.0f).verticalLineTo(6.0f).horizontalLineToRelative(14.0f)
            .verticalLineTo(8.0f).close().moveTo(9.0f, 14.0f).horizontalLineTo(7.0f)
            .verticalLineToRelative(-2.0f).horizontalLineToRelative(2.0f).verticalLineTo(14.0f).close()
            .moveTo(13.0f, 14.0f).horizontalLineToRelative(-2.0f).verticalLineToRelative(-2.0f)
            .horizontalLineToRelative(2.0f).verticalLineTo(14.0f).close().moveTo(17.0f, 14.0f)
            .horizontalLineToRelative(-2.0f).verticalLineToRelative(-2.0f).horizontalLineToRelative(2.0f)
            .verticalLineTo(14.0f).close().moveTo(9.0f, 18.0f).horizontalLineTo(7.0f)
            .verticalLineToRelative(-2.0f).horizontalLineToRelative(2.0f).verticalLineTo(18.0f).close()
            .moveTo(13.0f, 18.0f).horizontalLineToRelative(-2.0f).verticalLineToRelative(-2.0f)
            .horizontalLineToRelative(2.0f).verticalLineTo(18.0f).close().moveTo(17.0f, 18.0f)
            .horizontalLineToRelative(-2.0f).verticalLineToRelative(-2.0f).horizontalLineToRelative(2.0f)
            .verticalLineTo(18.0f).close()
        } }

    val School: ImageVector by lazy { icon("Outlined.School") {
            moveTo(12.0f, 3.0f).lineTo(1.0f, 9.0f).lineToRelative(4.0f, 2.18f).verticalLineToRelative(6.0f)
            .lineTo(12.0f, 21.0f).lineToRelative(7.0f, -3.82f).verticalLineToRelative(-6.0f)
            .lineToRelative(2.0f, -1.09f).lineTo(21.0f, 17.0f).horizontalLineToRelative(2.0f)
            .lineTo(23.0f, 9.0f).lineTo(12.0f, 3.0f).close().moveTo(18.82f, 9.0f).lineTo(12.0f, 12.72f)
            .lineTo(5.18f, 9.0f).lineTo(12.0f, 5.28f).lineTo(18.82f, 9.0f).close().moveTo(17.0f, 15.99f)
            .lineToRelative(-5.0f, 2.73f).lineToRelative(-5.0f, -2.73f).verticalLineToRelative(-3.72f)
            .lineTo(12.0f, 15.0f).lineToRelative(5.0f, -2.73f).verticalLineToRelative(3.72f).close()
        } }

    val WaterDrop: ImageVector by lazy { icon("Outlined.WaterDrop") {
            moveTo(12.0f, 2.0f).curveToRelative(-5.33f, 4.55f, -8.0f, 8.48f, -8.0f, 11.8f)
            .curveToRelative(0.0f, 4.98f, 3.8f, 8.2f, 8.0f, 8.2f)
            .reflectiveCurveToRelative(8.0f, -3.22f, 8.0f, -8.2f)
            .curveTo(20.0f, 10.48f, 17.33f, 6.55f, 12.0f, 2.0f).close().moveTo(12.0f, 20.0f)
            .curveToRelative(-3.35f, 0.0f, -6.0f, -2.57f, -6.0f, -6.2f)
            .curveToRelative(0.0f, -2.34f, 1.95f, -5.44f, 6.0f, -9.14f)
            .curveToRelative(4.05f, 3.7f, 6.0f, 6.79f, 6.0f, 9.14f)
            .curveTo(18.0f, 17.43f, 15.35f, 20.0f, 12.0f, 20.0f).close().moveTo(7.83f, 14.0f)
            .curveToRelative(0.37f, 0.0f, 0.67f, 0.26f, 0.74f, 0.62f)
            .curveToRelative(0.41f, 2.22f, 2.28f, 2.98f, 3.64f, 2.87f)
            .curveToRelative(0.43f, -0.02f, 0.79f, 0.32f, 0.79f, 0.75f)
            .curveToRelative(0.0f, 0.4f, -0.32f, 0.73f, -0.72f, 0.75f)
            .curveToRelative(-2.13f, 0.13f, -4.62f, -1.09f, -5.19f, -4.12f)
            .curveTo(7.01f, 14.42f, 7.37f, 14.0f, 7.83f, 14.0f).close()
        } }

    val Person: ImageVector by lazy { icon("Outlined.Person") {
            moveTo(12.0f, 6.0f).curveToRelative(1.1f, 0.0f, 2.0f, 0.9f, 2.0f, 2.0f)
            .reflectiveCurveToRelative(-0.9f, 2.0f, -2.0f, 2.0f)
            .reflectiveCurveToRelative(-2.0f, -0.9f, -2.0f, -2.0f)
            .reflectiveCurveToRelative(0.9f, -2.0f, 2.0f, -2.0f).moveToRelative(0.0f, 10.0f)
            .curveToRelative(2.7f, 0.0f, 5.8f, 1.29f, 6.0f, 2.0f).lineTo(6.0f, 18.0f)
            .curveToRelative(0.23f, -0.72f, 3.31f, -2.0f, 6.0f, -2.0f).moveToRelative(0.0f, -12.0f)
            .curveTo(9.79f, 4.0f, 8.0f, 5.79f, 8.0f, 8.0f).reflectiveCurveToRelative(1.79f, 4.0f, 4.0f, 4.0f)
            .reflectiveCurveToRelative(4.0f, -1.79f, 4.0f, -4.0f)
            .reflectiveCurveToRelative(-1.79f, -4.0f, -4.0f, -4.0f).close().moveTo(12.0f, 14.0f)
            .curveToRelative(-2.67f, 0.0f, -8.0f, 1.34f, -8.0f, 4.0f).verticalLineToRelative(2.0f)
            .horizontalLineToRelative(16.0f).verticalLineToRelative(-2.0f)
            .curveToRelative(0.0f, -2.66f, -5.33f, -4.0f, -8.0f, -4.0f).close()
        } }

    val ArrowBack: ImageVector by lazy { icon("Outlined.ArrowBack") {
            moveTo(20.0f, 11.0f).horizontalLineTo(7.83f).lineToRelative(5.59f, -5.59f).lineTo(12.0f, 4.0f)
            .lineToRelative(-8.0f, 8.0f).lineToRelative(8.0f, 8.0f).lineToRelative(1.41f, -1.41f)
            .lineTo(7.83f, 13.0f).horizontalLineTo(20.0f).verticalLineToRelative(-2.0f).close()
        } }

    val Lock: ImageVector by lazy { icon("Outlined.Lock") {
            moveTo(18.0f, 8.0f).horizontalLineToRelative(-1.0f).lineTo(17.0f, 6.0f)
            .curveToRelative(0.0f, -2.76f, -2.24f, -5.0f, -5.0f, -5.0f)
            .reflectiveCurveTo(7.0f, 3.24f, 7.0f, 6.0f).verticalLineToRelative(2.0f).lineTo(6.0f, 8.0f)
            .curveToRelative(-1.1f, 0.0f, -2.0f, 0.9f, -2.0f, 2.0f).verticalLineToRelative(10.0f)
            .curveToRelative(0.0f, 1.1f, 0.9f, 2.0f, 2.0f, 2.0f).horizontalLineToRelative(12.0f)
            .curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f).lineTo(20.0f, 10.0f)
            .curveToRelative(0.0f, -1.1f, -0.9f, -2.0f, -2.0f, -2.0f).close().moveTo(9.0f, 6.0f)
            .curveToRelative(0.0f, -1.66f, 1.34f, -3.0f, 3.0f, -3.0f)
            .reflectiveCurveToRelative(3.0f, 1.34f, 3.0f, 3.0f).verticalLineToRelative(2.0f).lineTo(9.0f, 8.0f)
            .lineTo(9.0f, 6.0f).close().moveTo(18.0f, 20.0f).lineTo(6.0f, 20.0f).lineTo(6.0f, 10.0f)
            .horizontalLineToRelative(12.0f).verticalLineToRelative(10.0f).close().moveTo(12.0f, 17.0f)
            .curveToRelative(1.1f, 0.0f, 2.0f, -0.9f, 2.0f, -2.0f)
            .reflectiveCurveToRelative(-0.9f, -2.0f, -2.0f, -2.0f)
            .reflectiveCurveToRelative(-2.0f, 0.9f, -2.0f, 2.0f)
            .reflectiveCurveToRelative(0.9f, 2.0f, 2.0f, 2.0f).close()
        } }

    val Info: ImageVector by lazy { icon("Outlined.Info") {
            moveTo(11.0f, 7.0f).horizontalLineToRelative(2.0f).verticalLineToRelative(2.0f)
            .horizontalLineToRelative(-2.0f).close().moveTo(11.0f, 11.0f).horizontalLineToRelative(2.0f)
            .verticalLineToRelative(6.0f).horizontalLineToRelative(-2.0f).close().moveTo(12.0f, 2.0f)
            .curveTo(6.48f, 2.0f, 2.0f, 6.48f, 2.0f, 12.0f)
            .reflectiveCurveToRelative(4.48f, 10.0f, 10.0f, 10.0f)
            .reflectiveCurveToRelative(10.0f, -4.48f, 10.0f, -10.0f)
            .reflectiveCurveTo(17.52f, 2.0f, 12.0f, 2.0f).close().moveTo(12.0f, 20.0f)
            .curveToRelative(-4.41f, 0.0f, -8.0f, -3.59f, -8.0f, -8.0f)
            .reflectiveCurveToRelative(3.59f, -8.0f, 8.0f, -8.0f)
            .reflectiveCurveToRelative(8.0f, 3.59f, 8.0f, 8.0f)
            .reflectiveCurveToRelative(-3.59f, 8.0f, -8.0f, 8.0f).close()
        } }

    val ChevronRight: ImageVector by lazy { icon("Outlined.ChevronRight") {
            moveTo(10.0f, 6.0f).lineTo(8.59f, 7.41f).lineTo(13.17f, 12.0f).lineToRelative(-4.58f, 4.59f)
            .lineTo(10.0f, 18.0f).lineToRelative(6.0f, -6.0f).lineToRelative(-6.0f, -6.0f).close()
        } }

    val EmojiEvents: ImageVector by lazy { icon("Outlined.EmojiEvents") {
            moveTo(19.0f, 5.0f).horizontalLineToRelative(-2.0f).verticalLineTo(3.0f).horizontalLineTo(7.0f)
            .verticalLineToRelative(2.0f).horizontalLineTo(5.0f).curveTo(3.9f, 5.0f, 3.0f, 5.9f, 3.0f, 7.0f)
            .verticalLineToRelative(1.0f).curveToRelative(0.0f, 2.55f, 1.92f, 4.63f, 4.39f, 4.94f)
            .curveToRelative(0.63f, 1.5f, 1.98f, 2.63f, 3.61f, 2.96f).verticalLineTo(19.0f)
            .horizontalLineTo(7.0f).verticalLineToRelative(2.0f).horizontalLineToRelative(10.0f)
            .verticalLineToRelative(-2.0f).horizontalLineToRelative(-4.0f).verticalLineToRelative(-3.1f)
            .curveToRelative(1.63f, -0.33f, 2.98f, -1.46f, 3.61f, -2.96f)
            .curveTo(19.08f, 12.63f, 21.0f, 10.55f, 21.0f, 8.0f).verticalLineTo(7.0f)
            .curveTo(21.0f, 5.9f, 20.1f, 5.0f, 19.0f, 5.0f).close().moveTo(5.0f, 8.0f).verticalLineTo(7.0f)
            .horizontalLineToRelative(2.0f).verticalLineToRelative(3.82f)
            .curveTo(5.84f, 10.4f, 5.0f, 9.3f, 5.0f, 8.0f).close().moveTo(12.0f, 14.0f)
            .curveToRelative(-1.65f, 0.0f, -3.0f, -1.35f, -3.0f, -3.0f).verticalLineTo(5.0f)
            .horizontalLineToRelative(6.0f).verticalLineToRelative(6.0f)
            .curveTo(15.0f, 12.65f, 13.65f, 14.0f, 12.0f, 14.0f).close().moveTo(19.0f, 8.0f)
            .curveToRelative(0.0f, 1.3f, -0.84f, 2.4f, -2.0f, 2.82f).verticalLineTo(7.0f)
            .horizontalLineToRelative(2.0f).verticalLineTo(8.0f).close()
        } }

    val Translate: ImageVector by lazy { icon("Outlined.Translate") {
            moveTo(12.87f, 15.07f).lineToRelative(-2.54f, -2.51f).lineToRelative(0.03f, -0.03f)
            .curveToRelative(1.74f, -1.94f, 2.98f, -4.17f, 3.71f, -6.53f).lineTo(17.0f, 6.0f)
            .lineTo(17.0f, 4.0f).horizontalLineToRelative(-7.0f).lineTo(10.0f, 2.0f).lineTo(8.0f, 2.0f)
            .verticalLineToRelative(2.0f).lineTo(1.0f, 4.0f).verticalLineToRelative(1.99f)
            .horizontalLineToRelative(11.17f).curveTo(11.5f, 7.92f, 10.44f, 9.75f, 9.0f, 11.35f)
            .curveTo(8.07f, 10.32f, 7.3f, 9.19f, 6.69f, 8.0f).horizontalLineToRelative(-2.0f)
            .curveToRelative(0.73f, 1.63f, 1.73f, 3.17f, 2.98f, 4.56f).lineToRelative(-5.09f, 5.02f)
            .lineTo(4.0f, 19.0f).lineToRelative(5.0f, -5.0f).lineToRelative(3.11f, 3.11f)
            .lineToRelative(0.76f, -2.04f).close().moveTo(18.5f, 10.0f).horizontalLineToRelative(-2.0f)
            .lineTo(12.0f, 22.0f).horizontalLineToRelative(2.0f).lineToRelative(1.12f, -3.0f)
            .horizontalLineToRelative(4.75f).lineTo(21.0f, 22.0f).horizontalLineToRelative(2.0f)
            .lineToRelative(-4.5f, -12.0f).close().moveTo(15.88f, 17.0f).lineToRelative(1.62f, -4.33f)
            .lineTo(19.12f, 17.0f).horizontalLineToRelative(-3.24f).close()
        } }

    private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).path(fill = SolidColor(Color.Black), pathBuilder = block).build()
}
