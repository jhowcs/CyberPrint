package com.cyberlap.btprint.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** Layout spacing, control sizes, and corner radii from the iOrder Print design spec. */
object IOrderDimens {
    val pageMargin = 16.dp
    val sectionGap = 24.dp
    val sectionLabelGap = 10.dp
    val cardPadding = 16.dp
    val itemGap = 8.dp
    val rowGap = 12.dp

    val mainButtonHeight = 52.dp
    val buttonHeight = 48.dp
    val touchMin = 48.dp
    val rowMinHeight = 68.dp
    val rowCompactMinHeight = 56.dp

    val switchTrackWidth = 48.dp
    val switchTrackHeight = 28.dp
    val switchKnobSize = 22.dp
    val switchKnobPadding = 3.dp

    val statusIconTileSize = 48.dp
    val eventIconTileSize = 32.dp
    val appIconSize = 40.dp

    val borderWidth = 1.dp
    val selectedBorderWidth = 1.5.dp
    val focusRingWidth = 2.dp
    val disabledAlpha = 0.4f
}

object IOrderShapes {
    val segmentThumb = RoundedCornerShape(8.dp)
    val control = RoundedCornerShape(10.dp)
    val card = RoundedCornerShape(14.dp)
    val dialog = RoundedCornerShape(20.dp)
    val bottomSheet = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
    val chip = CircleShape
}
