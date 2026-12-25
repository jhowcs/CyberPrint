package com.cyberlap.btprint.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cyberlap.btprint.R
import com.cyberlap.btprint.ui.components.IOrderCard
import com.cyberlap.btprint.ui.components.IOrderDivider
import com.cyberlap.btprint.ui.components.IOrderIcons
import com.cyberlap.btprint.ui.components.IOrderNavRow
import com.cyberlap.btprint.ui.components.IOrderSegmentedControl
import com.cyberlap.btprint.ui.components.IOrderSwitchRow
import com.cyberlap.btprint.ui.components.PrimaryButton
import com.cyberlap.btprint.ui.components.SecondaryButton
import com.cyberlap.btprint.ui.components.SectionLabel
import com.cyberlap.btprint.ui.components.StatusChip
import com.cyberlap.btprint.ui.components.StatusIconTile
import com.cyberlap.btprint.ui.components.StatusTone
import com.cyberlap.btprint.ui.components.TextActionButton
import com.cyberlap.btprint.ui.theme.IOrderDimens
import com.cyberlap.btprint.ui.theme.IOrderShapes
import com.cyberlap.btprint.ui.theme.IOrderTheme

/** Callbacks for all user actions on the Compose Início screen. */
data class HomeActions(
    val onPrimaryAction: () -> Unit,
    val onChangePrinter: () -> Unit,
    val onPairNewPrinter: () -> Unit,
    val onTestQuestionYes: () -> Unit,
    val onTestQuestionNo: () -> Unit,
    val onSelectPaperMm: (Int) -> Unit,
    val onToggleAlwaysReady: (Boolean) -> Unit,
    val onOpenBattery: () -> Unit,
    val onOpenAndroidPrinting: () -> Unit,
    val onOpenProblems: () -> Unit,
    val onOpenAllSettings: () -> Unit,
    val onOpenLog: () -> Unit,
)

/**
 * Início screen matching design_handoff_iorder_print/screens/01-*.
 * Scrolls vertically and keeps a single filled primary button on the screen.
 */
@Composable
fun HomeScreen(
    state: HomeUiState,
    actions: HomeActions,
    modifier: Modifier = Modifier,
) {
    val colors = IOrderTheme.colors
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()),
    ) {
        HomeHeader()

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(IOrderDimens.pageMargin),
            verticalArrangement = Arrangement.spacedBy(IOrderDimens.sectionGap),
        ) {
            PrinterStatusCard(
                state = state,
                actions = actions,
            )

            // Largura do papel
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionLabel(text = stringResource(R.string.ds_paper_width))
                IOrderSegmentedControl(
                    options = listOf(
                        58 to stringResource(R.string.paper_58),
                        80 to stringResource(R.string.paper_80),
                    ),
                    selected = if (state.paperMm <= 58) 58 else 80,
                    onSelect = actions.onSelectPaperMm,
                    groupDescription = stringResource(R.string.ds_paper_width),
                )
            }

            // Neste celular
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionLabel(text = stringResource(R.string.ds_section_phone))
                IOrderCard {
                    IOrderSwitchRow(
                        title = stringResource(R.string.ds_always_ready),
                        subtitle = stringResource(R.string.ds_always_ready_text),
                        checked = state.alwaysReady,
                        onCheckedChange = actions.onToggleAlwaysReady,
                    )
                    IOrderDivider()
                    IOrderNavRow(
                        title = stringResource(R.string.ds_battery),
                        subtitle = stringResource(R.string.ds_battery_text),
                        onClick = actions.onOpenBattery,
                    )
                    IOrderDivider()
                    IOrderNavRow(
                        title = stringResource(R.string.ds_android_title),
                        subtitle = stringResource(R.string.ds_android_row_text),
                        onClick = actions.onOpenAndroidPrinting,
                        trailing = state.printServiceEnabled?.let { enabled ->
                            {
                                StatusChip(
                                    label = stringResource(
                                        if (enabled) R.string.ds_android_on else R.string.ds_android_off,
                                    ),
                                    tone = if (enabled) StatusTone.Success else StatusTone.Neutral,
                                )
                            }
                        },
                    )
                }
            }

            // Ajustes e ajuda + version
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionLabel(text = stringResource(R.string.ds_section_help))
                IOrderCard {
                    IOrderNavRow(
                        title = stringResource(R.string.ds_problems_row),
                        subtitle = stringResource(R.string.ds_problems_row_text),
                        onClick = actions.onOpenProblems,
                    )
                    IOrderDivider()
                    IOrderNavRow(
                        title = stringResource(R.string.ds_all_settings),
                        subtitle = stringResource(R.string.ds_all_settings_text),
                        onClick = actions.onOpenAllSettings,
                    )
                    IOrderDivider()
                    IOrderNavRow(
                        title = stringResource(R.string.ds_log_row),
                        onClick = actions.onOpenLog,
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.ds_version, state.versionName, state.versionCode),
                    style = IOrderTheme.typography.secondLine,
                    color = colors.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun HomeHeader() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        BrandAppIcon()
        Text(
            text = stringResource(R.string.app_name),
            style = IOrderTheme.typography.screenTitle,
            color = IOrderTheme.colors.text,
            modifier = Modifier.semantics { heading() },
        )
    }
}

/** 40x40dp rounded brand mark matching the design handoff header (always Midnight + Cream + Honey). */
@Composable
private fun BrandAppIcon(modifier: Modifier = Modifier) {
    val midnight = Color(0xFF0E2538)
    val slate = Color(0xFF537BA1)
    val cream = Color(0xFFFAF7F1)
    val honey = Color(0xFFF39B3F)

    Box(
        modifier = modifier
            .size(IOrderDimens.appIconSize)
            .clip(IOrderShapes.control)
            .background(midnight),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Maps viewBox 18..90 (72x72) onto the 40dp tile
            val s = size.width / 72f
            fun x(v: Float) = (v - 18f) * s
            fun y(v: Float) = (v - 18f) * s

            // Top paper tray
            drawRoundRect(
                color = slate,
                topLeft = Offset(x(39f), y(27f)),
                size = Size(30f * s, 11.5f * s),
                cornerRadius = CornerRadius(2.5f * s, 2.5f * s),
            )
            // Printer body
            drawRoundRect(
                color = cream,
                topLeft = Offset(x(25f), y(38f)),
                size = Size(58f * s, 30f * s),
                cornerRadius = CornerRadius(7f * s, 7f * s),
            )
            // Inner slot cutout
            drawRoundRect(
                color = midnight,
                topLeft = Offset(x(37f), y(48f)),
                size = Size(34f * s, 21f * s),
                cornerRadius = CornerRadius(4f * s, 4f * s),
            )
            // Status LED dot
            drawCircle(
                color = slate,
                radius = 2.4f * s,
                center = Offset(x(75.5f), y(45.5f)),
            )
            // Receipt paper
            drawRoundRect(
                color = cream,
                topLeft = Offset(x(39f), y(50f)),
                size = Size(30f * s, 31f * s),
                cornerRadius = CornerRadius(2.5f * s, 2.5f * s),
            )
            // iOrder "i" stem
            drawRoundRect(
                color = midnight,
                topLeft = Offset(x(51.01f), y(62.33f)),
                size = Size(5.99f * s, 15.67f * s),
                cornerRadius = CornerRadius(2.99f * s, 2.99f * s),
            )
            // Honey dot
            drawCircle(
                color = honey,
                radius = 4.11f * s,
                center = Offset(x(54f), y(57.11f)),
            )
        }
    }
}

private data class CardPresentation(
    val tone: StatusTone,
    val icon: ImageVector,
    val titleRes: Int,
    val subtitleRes: Int,
    val actionRes: Int,
    val loading: Boolean,
)

private fun PrinterCardState.presentation(): CardPresentation = when (this) {
    PrinterCardState.MissingPermission -> CardPresentation(
        tone = StatusTone.Warning,
        icon = IOrderIcons.Lock,
        titleRes = R.string.ds_status_permission,
        subtitleRes = R.string.ds_status_permission_text,
        actionRes = R.string.ds_action_allow,
        loading = false,
    )
    PrinterCardState.BluetoothOff -> CardPresentation(
        tone = StatusTone.Warning,
        icon = IOrderIcons.Bluetooth,
        titleRes = R.string.ds_status_bt_off,
        subtitleRes = R.string.ds_status_bt_off_text,
        actionRes = R.string.ds_action_bt_on,
        loading = false,
    )
    PrinterCardState.NoPrinter -> CardPresentation(
        tone = StatusTone.Neutral,
        icon = IOrderIcons.Printer,
        titleRes = R.string.ds_status_none,
        subtitleRes = R.string.ds_status_none_text,
        actionRes = R.string.ds_action_choose,
        loading = false,
    )
    is PrinterCardState.Connecting -> CardPresentation(
        tone = tone,
        icon = if (fromError) IOrderIcons.Warning else IOrderIcons.Printer,
        titleRes = if (fromError) R.string.ds_status_no_answer else R.string.ds_status_ready,
        subtitleRes = if (fromError) R.string.ds_status_no_answer_text else R.string.ds_status_ready_idle,
        actionRes = R.string.ds_action_connecting,
        loading = true,
    )
    PrinterCardState.Printing -> CardPresentation(
        tone = StatusTone.Success,
        icon = IOrderIcons.Printer,
        titleRes = R.string.ds_status_ready,
        subtitleRes = R.string.ds_status_ready_connected,
        actionRes = R.string.ds_action_printing,
        loading = true,
    )
    PrinterCardState.Error -> CardPresentation(
        tone = StatusTone.Danger,
        icon = IOrderIcons.Warning,
        titleRes = R.string.ds_status_no_answer,
        subtitleRes = R.string.ds_status_no_answer_text,
        actionRes = R.string.ds_action_retry,
        loading = false,
    )
    is PrinterCardState.Ready -> CardPresentation(
        tone = StatusTone.Success,
        icon = IOrderIcons.Printer,
        titleRes = R.string.ds_status_ready,
        subtitleRes = if (connected) R.string.ds_status_ready_connected else R.string.ds_status_ready_idle,
        actionRes = R.string.ds_action_test,
        loading = false,
    )
}

@Composable
private fun PrinterStatusCard(
    state: HomeUiState,
    actions: HomeActions,
) {
    val colors = IOrderTheme.colors
    val pres = state.cardState.presentation()

    IOrderCard {
        // Status header (polite live region for TalkBack)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 16.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            StatusIconTile(icon = pres.icon, tone = pres.tone)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(pres.titleRes),
                    style = IOrderTheme.typography.printerStatus,
                    color = colors.text,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(pres.subtitleRes),
                    style = IOrderTheme.typography.body,
                    color = colors.textMuted,
                )
            }
        }

        // Selected printer row (shown whenever a printer is saved)
        if (state.printerMac != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .clip(IOrderShapes.control)
                    .background(colors.surfaceAlt)
                    .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 6.dp),
                ) {
                    Text(
                        text = state.printerName ?: state.printerMac,
                        style = IOrderTheme.typography.rowTitle,
                        color = colors.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = state.printerMac,
                        style = IOrderTheme.typography.tabularCaption,
                        color = colors.textMuted,
                    )
                }
                TextActionButton(
                    text = stringResource(R.string.ds_action_change),
                    contentDescriptionText = stringResource(R.string.ds_action_change_cd),
                    onClick = actions.onChangePrinter,
                )
            }
        }

        // Action area
        val buttonLoading = pres.loading || state.primaryActionInFlight
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(IOrderDimens.itemGap),
        ) {
            PrimaryButton(
                text = stringResource(pres.actionRes),
                onClick = actions.onPrimaryAction,
                loading = buttonLoading,
            )

            if (state.cardState is PrinterCardState.NoPrinter) {
                SecondaryButton(
                    text = stringResource(R.string.ds_action_pair),
                    onClick = actions.onPairNewPrinter,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (state.showTestQuestion && !buttonLoading && state.cardState is PrinterCardState.Ready) {
                TestQuestionRow(
                    onYes = actions.onTestQuestionYes,
                    onNo = actions.onTestQuestionNo,
                )
            }
        }
    }
}

@Composable
private fun TestQuestionRow(
    onYes: () -> Unit,
    onNo: () -> Unit,
) {
    val stack = LocalDensity.current.fontScale >= 1.5f
    val modifier = Modifier
        .fillMaxWidth()
        .padding(top = 6.dp)
        .semantics { liveRegion = LiveRegionMode.Polite }

    if (stack) {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(IOrderDimens.itemGap),
        ) {
            Text(
                text = stringResource(R.string.ds_test_question),
                style = IOrderTheme.typography.rowTitle,
                color = IOrderTheme.colors.text,
            )
            SecondaryButton(
                text = stringResource(R.string.ds_yes),
                onClick = onYes,
                modifier = Modifier.fillMaxWidth(),
            )
            SecondaryButton(
                text = stringResource(R.string.ds_no),
                onClick = onNo,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    } else {
        Row(
            modifier = modifier,
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(IOrderDimens.itemGap),
        ) {
            Text(
                text = stringResource(R.string.ds_test_question),
                style = IOrderTheme.typography.rowTitle,
                color = IOrderTheme.colors.text,
                modifier = Modifier.weight(1f),
            )
            SecondaryButton(
                text = stringResource(R.string.ds_yes),
                onClick = onYes,
            )
            SecondaryButton(
                text = stringResource(R.string.ds_no),
                onClick = onNo,
            )
        }
    }
}
