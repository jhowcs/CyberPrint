package com.cyberlap.btprint.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 24x24 stroke icons matching the iOrder Print design handoff (1.75–2.25 stroke, round ends).
 * Defined directly as [ImageVector]s to avoid adding heavy icon-pack dependencies.
 */
object IOrderIcons {

    private fun strokeIcon(
        name: String,
        strokeWidth: Float = 2f,
        block: PathBuilder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block,
        )
    }.build()

    val Printer: ImageVector by lazy {
        strokeIcon("Printer", strokeWidth = 2f) {
            // Body
            moveTo(6f, 18f)
            horizontalLineTo(4f)
            arcToRelative(2f, 2f, 0f, false, true, -2f, -2f)
            verticalLineToRelative(-5f)
            arcToRelative(2f, 2f, 0f, false, true, 2f, -2f)
            horizontalLineToRelative(16f)
            arcToRelative(2f, 2f, 0f, false, true, 2f, 2f)
            verticalLineToRelative(5f)
            arcToRelative(2f, 2f, 0f, false, true, -2f, 2f)
            horizontalLineToRelative(-2f)
            // Top paper tray
            moveTo(6f, 9f)
            verticalLineTo(3f)
            arcToRelative(1f, 1f, 0f, false, true, 1f, -1f)
            horizontalLineToRelative(10f)
            arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
            verticalLineToRelative(6f)
            // Receipt output
            moveTo(7f, 14f)
            horizontalLineToRelative(10f)
            arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
            verticalLineToRelative(6f)
            arcToRelative(1f, 1f, 0f, false, true, -1f, 1f)
            horizontalLineTo(7f)
            arcToRelative(1f, 1f, 0f, false, true, -1f, -1f)
            verticalLineToRelative(-6f)
            arcToRelative(1f, 1f, 0f, false, true, 1f, -1f)
            close()
        }
    }

    val Warning: ImageVector by lazy {
        strokeIcon("Warning", strokeWidth = 2f) {
            moveTo(21.73f, 18f)
            lineToRelative(-8f, -14f)
            arcToRelative(2f, 2f, 0f, false, false, -3.48f, 0f)
            lineToRelative(-8f, 14f)
            arcToRelative(2f, 2f, 0f, false, false, 1.75f, 3f)
            horizontalLineToRelative(16f)
            arcToRelative(2f, 2f, 0f, false, false, 1.73f, -3f)
            moveTo(12f, 9f)
            verticalLineToRelative(4f)
            moveTo(12f, 17f)
            horizontalLineToRelative(0.01f)
        }
    }

    val Bluetooth: ImageVector by lazy {
        strokeIcon("Bluetooth", strokeWidth = 2f) {
            moveTo(7f, 7f)
            lineToRelative(10f, 10f)
            lineToRelative(-5f, 5f)
            verticalLineTo(2f)
            lineToRelative(5f, 5f)
            lineTo(7f, 17f)
        }
    }

    val Lock: ImageVector by lazy {
        strokeIcon("Lock", strokeWidth = 2f) {
            moveTo(5f, 11f)
            horizontalLineToRelative(14f)
            arcToRelative(1f, 1f, 0f, false, true, 1f, 1f)
            verticalLineToRelative(8f)
            arcToRelative(1f, 1f, 0f, false, true, -1f, 1f)
            horizontalLineTo(5f)
            arcToRelative(1f, 1f, 0f, false, true, -1f, -1f)
            verticalLineToRelative(-8f)
            arcToRelative(1f, 1f, 0f, false, true, 1f, -1f)
            close()
            moveTo(8f, 11f)
            verticalLineTo(7f)
            arcToRelative(4f, 4f, 0f, false, true, 8f, 0f)
            verticalLineToRelative(4f)
        }
    }

    val ChevronRight: ImageVector by lazy {
        strokeIcon("ChevronRight", strokeWidth = 2f) {
            moveTo(9f, 6f)
            lineToRelative(6f, 6f)
            lineToRelative(-6f, 6f)
        }
    }

    val ChevronDown: ImageVector by lazy {
        strokeIcon("ChevronDown", strokeWidth = 2f) {
            moveTo(6f, 9f)
            lineToRelative(6f, 6f)
            lineToRelative(6f, -6f)
        }
    }

    val ChevronLeft: ImageVector by lazy {
        strokeIcon("ChevronLeft", strokeWidth = 2.25f) {
            moveTo(15f, 18f)
            lineToRelative(-6f, -6f)
            lineToRelative(6f, -6f)
        }
    }

    val Close: ImageVector by lazy {
        strokeIcon("Close", strokeWidth = 2.25f) {
            moveTo(18f, 6f)
            lineTo(6f, 18f)
            moveTo(6f, 6f)
            lineToRelative(12f, 12f)
        }
    }

    val Plus: ImageVector by lazy {
        strokeIcon("Plus", strokeWidth = 2.25f) {
            moveTo(5f, 12f)
            horizontalLineToRelative(14f)
            moveTo(12f, 5f)
            verticalLineToRelative(14f)
        }
    }

    val Minus: ImageVector by lazy {
        strokeIcon("Minus", strokeWidth = 2.25f) {
            moveTo(5f, 12f)
            horizontalLineToRelative(14f)
        }
    }

    val Check: ImageVector by lazy {
        strokeIcon("Check", strokeWidth = 2.25f) {
            moveTo(20f, 6f)
            lineTo(9f, 17f)
            lineToRelative(-5f, -5f)
        }
    }

    val Info: ImageVector by lazy {
        strokeIcon("Info", strokeWidth = 2.25f) {
            moveTo(12f, 8f)
            horizontalLineToRelative(0.01f)
            moveTo(12f, 12f)
            verticalLineToRelative(5f)
        }
    }

    val Share: ImageVector by lazy {
        strokeIcon("Share", strokeWidth = 2.25f) {
            moveTo(12f, 15f)
            verticalLineTo(3f)
            moveTo(7f, 8f)
            lineToRelative(5f, -5f)
            lineToRelative(5f, 5f)
            moveTo(5f, 13f)
            verticalLineToRelative(7f)
            horizontalLineToRelative(14f)
            verticalLineToRelative(-7f)
        }
    }
}
