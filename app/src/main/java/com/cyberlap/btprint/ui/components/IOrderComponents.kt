package com.cyberlap.btprint.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cyberlap.btprint.R
import com.cyberlap.btprint.ui.theme.IOrderDimens
import com.cyberlap.btprint.ui.theme.IOrderShapes
import com.cyberlap.btprint.ui.theme.IOrderTheme

/** Semantic tone shared across status tiles, chips, and Resumo log events. */
enum class StatusTone {
    Success,
    Warning,
    Danger,
    Neutral,
}

@Composable
fun StatusTone.backgroundColor(): Color {
    val colors = IOrderTheme.colors
    return when (this) {
        StatusTone.Success -> colors.successBg
        StatusTone.Warning -> colors.warningBg
        StatusTone.Danger -> colors.dangerBg
        StatusTone.Neutral -> colors.surfaceMuted
    }
}

@Composable
fun StatusTone.foregroundColor(): Color {
    val colors = IOrderTheme.colors
    return when (this) {
        StatusTone.Success -> colors.successFg
        StatusTone.Warning -> colors.warningFg
        StatusTone.Danger -> colors.dangerFg
        StatusTone.Neutral -> colors.text
    }
}

/** Standard rounded card with 1dp semantic border and subtle shadow-1 elevation. */
@Composable
fun IOrderCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = IOrderTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = IOrderShapes.card,
        color = colors.surface,
        border = BorderStroke(IOrderDimens.borderWidth, colors.border),
        shadowElevation = 1.dp,
    ) {
        Column(content = content)
    }
}

/** ALL-CAPS section heading (11sp ExtraBold, +0.06em) with TalkBack heading semantics. */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text.uppercase(),
        style = IOrderTheme.typography.sectionLabel,
        color = IOrderTheme.colors.textMuted,
        modifier = modifier
            .padding(bottom = IOrderDimens.sectionLabelGap)
            .semantics { heading() },
    )
}

/** Hairline row divider inside cards and sheets. */
@Composable
fun IOrderDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = IOrderDimens.borderWidth,
        color = IOrderTheme.colors.divider,
    )
}

/** Tinted icon tile used in the printer status card (48dp) and Resumo log rows (32dp). */
@Composable
fun StatusIconTile(
    icon: ImageVector,
    tone: StatusTone,
    modifier: Modifier = Modifier,
    tileSize: Dp = IOrderDimens.statusIconTileSize,
    iconSize: Dp = 24.dp,
) {
    Box(
        modifier = modifier
            .size(tileSize)
            .clip(if (tileSize >= 40.dp) IOrderShapes.control else IOrderShapes.segmentThumb)
            .background(tone.backgroundColor()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tone.foregroundColor(),
            modifier = Modifier.size(iconSize),
        )
    }
}

/** Full-radius pill chip for statuses such as Android print service On/Off. */
@Composable
fun StatusChip(
    label: String,
    tone: StatusTone,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(IOrderShapes.chip)
            .background(tone.backgroundColor())
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            style = IOrderTheme.typography.captionBold,
            color = tone.foregroundColor(),
        )
    }
}

/**
 * Primary filled button (Midnight in light, slate in dark).
 * There should be at most one filled primary button per screen.
 */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    loading: Boolean = false,
    leadingIcon: ImageVector? = null,
    minHeight: Dp = IOrderDimens.mainButtonHeight,
) {
    val colors = IOrderTheme.colors
    val reducedMotion = rememberReducedMotion()
    val interactive = enabled && !loading
    Button(
        onClick = onClick,
        enabled = interactive,
        shape = IOrderShapes.control,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primary,
            contentColor = colors.primaryFg,
            disabledContainerColor = colors.primary.copy(alpha = if (loading) 1f else IOrderDimens.disabledAlpha),
            disabledContentColor = colors.primaryFg.copy(alpha = if (loading) 1f else IOrderDimens.disabledAlpha),
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = minHeight),
    ) {
        if (loading) {
            if (reducedMotion) {
                CircularProgressIndicator(
                    progress = { 0.75f },
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.primaryFg,
                )
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = colors.primaryFg,
                )
            }
            Spacer(Modifier.width(10.dp))
        } else if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(10.dp))
        }
        Text(
            text = text,
            style = if (minHeight >= IOrderDimens.mainButtonHeight) {
                IOrderTheme.typography.mainButton
            } else {
                IOrderTheme.typography.rowTitle
            },
            textAlign = TextAlign.Center,
        )
    }
}

/** Outlined secondary button (1dp borderStrong, transparent fill, min 48dp height). */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    minHeight: Dp = IOrderDimens.buttonHeight,
) {
    val colors = IOrderTheme.colors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = IOrderShapes.control,
        border = BorderStroke(IOrderDimens.borderWidth, colors.borderStrong),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = Color.Transparent,
            contentColor = colors.text,
            disabledContentColor = colors.text,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = modifier
            .defaultMinSize(minWidth = 64.dp, minHeight = minHeight)
            .alpha(if (enabled) 1f else IOrderDimens.disabledAlpha),
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = IOrderTheme.typography.rowTitle,
            textAlign = TextAlign.Center,
        )
    }
}

/** Solid danger button (#C8442A with white text), used for destructive dialog confirmation. */
@Composable
fun DangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    minHeight: Dp = IOrderDimens.buttonHeight,
) {
    val colors = IOrderTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = IOrderShapes.control,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.dangerFill,
            contentColor = colors.dangerFillFg,
            disabledContainerColor = colors.dangerFill.copy(alpha = IOrderDimens.disabledAlpha),
            disabledContentColor = colors.dangerFillFg.copy(alpha = IOrderDimens.disabledAlpha),
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        modifier = modifier.defaultMinSize(minHeight = minHeight),
    ) {
        Text(
            text = text,
            style = IOrderTheme.typography.rowTitle,
            textAlign = TextAlign.Center,
        )
    }
}

/** Underlined inline action button (e.g. "Trocar", "Renomear") with 48dp minimum touch target. */
@Composable
fun TextActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescriptionText: String? = null,
) {
    Box(
        modifier = modifier
            .defaultMinSize(minWidth = IOrderDimens.touchMin, minHeight = IOrderDimens.touchMin)
            .clip(IOrderShapes.control)
            .clickable(role = Role.Button, onClick = onClick)
            .then(
                if (contentDescriptionText != null) {
                    Modifier.semantics { contentDescription = contentDescriptionText }
                } else {
                    Modifier
                }
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = IOrderTheme.typography.body.copy(
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                textDecoration = TextDecoration.Underline,
            ),
            color = IOrderTheme.colors.text,
        )
    }
}

/** Top header for sub-screens with a 48dp back button and 22sp ExtraBold screen title. */
@Composable
fun IOrderSubHeader(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val backLabel = stringResource(R.string.ds_back)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 16.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(IOrderDimens.touchMin)
                .clip(IOrderShapes.control)
                .clickable(
                    role = Role.Button,
                    onClickLabel = backLabel,
                    onClick = onBack,
                )
                .semantics { contentDescription = backLabel },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = IOrderIcons.ChevronLeft,
                contentDescription = null,
                tint = IOrderTheme.colors.text,
                modifier = Modifier.size(22.dp),
            )
        }
        Text(
            text = title,
            style = IOrderTheme.typography.screenTitle,
            color = IOrderTheme.colors.text,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
    }
}

/**
 * Confirmation dialog matching the design handoff (20dp radius, 24dp padding).
 * Stacks buttons vertically at large font scales (>= 1.5x) so labels never clip.
 */
@Composable
fun IOrderConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    cancelLabel: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    destructive: Boolean = false,
) {
    val colors = IOrderTheme.colors
    val stackButtons = LocalDensity.current.fontScale >= 1.5f
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = IOrderDimens.pageMargin),
            shape = IOrderShapes.dialog,
            color = colors.surface,
            border = BorderStroke(IOrderDimens.borderWidth, colors.border),
            shadowElevation = 6.dp,
        ) {
            Column(modifier = Modifier.padding(24.dp)) {
                Text(
                    text = title,
                    style = IOrderTheme.typography.cardTitle,
                    color = colors.text,
                    modifier = Modifier.semantics { heading() },
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = message,
                    style = IOrderTheme.typography.body,
                    color = colors.textMuted,
                )
                Spacer(Modifier.height(24.dp))
                if (stackButtons) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(IOrderDimens.itemGap),
                    ) {
                        if (destructive) {
                            DangerButton(
                                text = confirmLabel,
                                onClick = onConfirm,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            PrimaryButton(
                                text = confirmLabel,
                                onClick = onConfirm,
                                minHeight = IOrderDimens.buttonHeight,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        SecondaryButton(
                            text = cancelLabel,
                            onClick = onDismiss,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(IOrderDimens.itemGap),
                    ) {
                        SecondaryButton(
                            text = cancelLabel,
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                        )
                        if (destructive) {
                            DangerButton(
                                text = confirmLabel,
                                onClick = onConfirm,
                                modifier = Modifier.weight(1f),
                            )
                        } else {
                            PrimaryButton(
                                text = confirmLabel,
                                onClick = onConfirm,
                                minHeight = IOrderDimens.buttonHeight,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}
