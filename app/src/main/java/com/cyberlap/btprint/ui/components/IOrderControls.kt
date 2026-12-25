package com.cyberlap.btprint.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.cyberlap.btprint.ui.theme.IOrderDimens
import com.cyberlap.btprint.ui.theme.IOrderShapes
import com.cyberlap.btprint.ui.theme.IOrderTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Converts a raw darkness setting into the displayed percentage (0..100).
 * Keeps the raw value stored in DataStore untouched.
 */
fun darknessToPercent(value: Int, min: Int, max: Int): Int {
    if (max <= min) return 0
    val clamped = value.coerceIn(min, max)
    return ((clamped - min) * 100.0 / (max - min)).roundToInt()
}

/**
 * Custom iOrder switch: 48x28dp pill track (primary when on, switchOff when off)
 * with a 22dp circle knob (honey accent when on, white when off).
 * Respects system reduced-motion.
 */
@Composable
fun IOrderSwitch(
    checked: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = IOrderTheme.colors
    val reducedMotion = rememberReducedMotion()
    val knobTravel = IOrderDimens.switchTrackWidth -
        IOrderDimens.switchKnobSize -
        (IOrderDimens.switchKnobPadding * 2)
    val knobOffset by animateDpAsState(
        targetValue = if (checked) knobTravel else 0.dp,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 180),
        label = "switchKnobOffset",
    )
    val trackColor = if (checked) colors.primary else colors.switchOff
    val knobColor = if (checked) colors.accent else colors.switchKnobOff

    Box(
        modifier = modifier
            .size(width = IOrderDimens.switchTrackWidth, height = IOrderDimens.switchTrackHeight)
            .alpha(if (enabled) 1f else IOrderDimens.disabledAlpha)
            .clip(CircleShape)
            .background(trackColor)
            .padding(IOrderDimens.switchKnobPadding),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .offset { IntOffset(knobOffset.roundToPx(), 0) }
                .size(IOrderDimens.switchKnobSize)
                .clip(CircleShape)
                .background(knobColor),
        )
    }
}

/**
 * Full-row switch with merged TalkBack semantics: the whole row toggles the switch
 * and reads label, on/off state, and description together.
 */
@Composable
fun IOrderSwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    enabled: Boolean = true,
) {
    val colors = IOrderTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (subtitle != null) IOrderDimens.rowMinHeight else IOrderDimens.rowCompactMinHeight)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(horizontal = IOrderDimens.cardPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = IOrderTheme.typography.rowTitle,
                color = colors.text,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = IOrderTheme.typography.secondLine,
                    color = colors.textMuted,
                )
            }
        }
        IOrderSwitch(checked = checked, enabled = enabled)
    }
}

/**
 * Clickable navigation row with optional subtitle, optional trailing badge/chip, and chevron.
 */
@Composable
fun IOrderNavRow(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val colors = IOrderTheme.colors
    val stackTrailing = trailing != null && LocalDensity.current.fontScale >= 1.5f
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = if (subtitle != null) IOrderDimens.rowMinHeight else IOrderDimens.rowCompactMinHeight)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = IOrderDimens.cardPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(IOrderDimens.rowGap),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = IOrderTheme.typography.rowTitle,
                color = colors.text,
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = IOrderTheme.typography.secondLine,
                    color = colors.textMuted,
                )
            }
            if (stackTrailing) {
                Spacer(Modifier.height(8.dp))
                trailing()
            }
        }
        if (trailing != null && !stackTrailing) {
            trailing()
        }
        Icon(
            imageVector = IOrderIcons.ChevronRight,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Segmented control: 10dp surfaceMuted track, 4dp padding, 8dp selected surface thumb.
 * Every segment has a minimum 48dp touch height and proper radio-group semantics.
 */
@Composable
fun <T> IOrderSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    groupDescription: String? = null,
) {
    val colors = IOrderTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(IOrderShapes.control)
            .background(colors.surfaceMuted)
            .padding(4.dp)
            .selectableGroup()
            .then(
                if (groupDescription != null) {
                    Modifier.semantics { contentDescription = groupDescription }
                } else {
                    Modifier
                }
            ),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { (value, label) ->
            val isSelected = value == selected
            Surface(
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = IOrderDimens.touchMin)
                    .clip(IOrderShapes.segmentThumb)
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { onSelect(value) },
                    ),
                shape = IOrderShapes.segmentThumb,
                color = if (isSelected) colors.surface else Color.Transparent,
                shadowElevation = if (isSelected) 1.dp else 0.dp,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        style = IOrderTheme.typography.rowTitle,
                        color = if (isSelected) colors.text else colors.textMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

/**
 * Large stepper for "Problemas na impressão": 72x48dp minus/plus buttons with 24sp ExtraBold
 * tabular value and label centered between them. Supports press-and-hold auto-repeat.
 */
@Composable
fun IOrderLargeStepper(
    valueText: String,
    label: String,
    canDecrement: Boolean,
    canIncrement: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    decrementDescription: String,
    incrementDescription: String,
    modifier: Modifier = Modifier,
) {
    val colors = IOrderTheme.colors
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        RepeatingStepperButton(
            icon = IOrderIcons.Minus,
            contentDescriptionText = decrementDescription,
            enabled = canDecrement,
            onStep = onDecrement,
            width = 72.dp,
            height = IOrderDimens.touchMin,
            iconSize = 20.dp,
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 8.dp)
                .clearAndSetSemantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = "$label: $valueText"
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = valueText,
                style = IOrderTheme.typography.stepperValueLarge,
                color = colors.text,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = label,
                style = IOrderTheme.typography.captionBold,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )
        }
        RepeatingStepperButton(
            icon = IOrderIcons.Plus,
            contentDescriptionText = incrementDescription,
            enabled = canIncrement,
            onStep = onIncrement,
            width = 72.dp,
            height = IOrderDimens.touchMin,
            iconSize = 20.dp,
        )
    }
}

/**
 * Compact inline stepper for "Todos os ajustes": 48x48dp minus/plus buttons (Android minimum
 * touch target) with 16sp Bold tabular value between them. Supports press-and-hold auto-repeat.
 */
@Composable
fun IOrderCompactStepper(
    valueText: String,
    label: String,
    canDecrement: Boolean,
    canIncrement: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    decrementDescription: String,
    incrementDescription: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RepeatingStepperButton(
            icon = IOrderIcons.Minus,
            contentDescriptionText = decrementDescription,
            enabled = canDecrement,
            onStep = onDecrement,
            width = IOrderDimens.touchMin,
            height = IOrderDimens.touchMin,
            iconSize = 18.dp,
        )
        Text(
            text = valueText,
            style = IOrderTheme.typography.stepperValueCompact,
            color = IOrderTheme.colors.text,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .defaultMinSize(minWidth = 52.dp)
                .padding(horizontal = 4.dp)
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = "$label: $valueText"
                },
        )
        RepeatingStepperButton(
            icon = IOrderIcons.Plus,
            contentDescriptionText = incrementDescription,
            enabled = canIncrement,
            onStep = onIncrement,
            width = IOrderDimens.touchMin,
            height = IOrderDimens.touchMin,
            iconSize = 18.dp,
        )
    }
}

/**
 * Stepper button that supports both single taps (and TalkBack click activation) and
 * press-and-hold auto-repeat for multi-step controls like darkness.
 */
@Composable
private fun RepeatingStepperButton(
    icon: ImageVector,
    contentDescriptionText: String,
    enabled: Boolean,
    onStep: () -> Unit,
    width: Dp,
    height: Dp,
    iconSize: Dp,
) {
    val colors = IOrderTheme.colors
    val currentEnabled by rememberUpdatedState(enabled)
    val currentOnStep by rememberUpdatedState(onStep)
    val scope = rememberCoroutineScope()

    Box(
        modifier = Modifier
            .size(width = width, height = height)
            .alpha(if (enabled) 1f else IOrderDimens.disabledAlpha)
            .clip(IOrderShapes.control)
            .background(colors.surfaceMuted)
            .clickable(
                enabled = enabled,
                role = Role.Button,
                onClickLabel = contentDescriptionText,
                onClick = onStep,
            )
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    if (!currentEnabled) return@awaitEachGesture
                    var repeated = false
                    val repeatJob = scope.launch {
                        delay(450L)
                        while (currentEnabled) {
                            repeated = true
                            currentOnStep()
                            delay(90L)
                        }
                    }
                    val up = waitForUpOrCancellation()
                    repeatJob.cancel()
                    if (repeated) {
                        up?.consume()
                    }
                }
            }
            .semantics { contentDescription = contentDescriptionText },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.text,
            modifier = Modifier.size(iconSize),
        )
    }
}
