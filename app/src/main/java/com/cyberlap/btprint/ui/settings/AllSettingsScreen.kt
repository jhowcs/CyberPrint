package com.cyberlap.btprint.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.cyberlap.btprint.AppSettings
import com.cyberlap.btprint.R
import com.cyberlap.btprint.SettingsStore
import com.cyberlap.btprint.ui.components.IOrderCard
import com.cyberlap.btprint.ui.components.IOrderCompactStepper
import com.cyberlap.btprint.ui.components.IOrderDivider
import com.cyberlap.btprint.ui.components.IOrderSegmentedControl
import com.cyberlap.btprint.ui.components.IOrderSubHeader
import com.cyberlap.btprint.ui.components.IOrderSwitchRow
import com.cyberlap.btprint.ui.components.SecondaryButton
import com.cyberlap.btprint.ui.components.SectionLabel
import com.cyberlap.btprint.ui.components.darknessToPercent
import com.cyberlap.btprint.ui.theme.IOrderDimens
import com.cyberlap.btprint.ui.theme.IOrderTheme

/** Callbacks for "Todos os ajustes". */
data class AllSettingsActions(
    val onBack: () -> Unit,
    val onSetDarkness: (Int) -> Unit,
    val onSetMargin: (Int) -> Unit,
    val onSetFeed: (Int) -> Unit,
    val onSetDither: (Boolean) -> Unit,
    val onSetAutoCut: (Boolean) -> Unit,
    val onSetCashDrawer: (Boolean) -> Unit,
    val onSetSlowMode: (Boolean) -> Unit,
    val onSetKeepConnection: (Boolean) -> Unit,
    val onToggleAlwaysReady: (Boolean) -> Unit,
    val onSetRasterMode: (Int) -> Unit,
    val onSetSingleRaster: (Boolean) -> Unit,
    val onTestPrint: () -> Unit,
)

/**
 * Full settings list ("Todos os ajustes") matching design spec Section 5 and screens/05-*.
 * Four groups: Impressão, Depois de imprimir, Conexão, Técnico, ending with "Imprimir teste".
 */
@Composable
fun AllSettingsScreen(
    settings: AppSettings,
    testInFlight: Boolean,
    testButtonLabel: String,
    actions: AllSettingsActions,
    modifier: Modifier = Modifier,
) {
    val colors = IOrderTheme.colors
    val scopePrint = stringResource(R.string.ds_scope_print)

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()),
    ) {
        IOrderSubHeader(
            title = stringResource(R.string.ds_all_settings),
            onBack = actions.onBack,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = IOrderDimens.pageMargin)
                .padding(top = 12.dp, bottom = 24.dp),
        ) {
            // Group 1: Impressão
            SectionLabel(text = stringResource(R.string.ds_group_print))
            IOrderCard {
                val pct = darknessToPercent(
                    settings.darkness,
                    SettingsStore.DARKNESS_MIN,
                    SettingsStore.DARKNESS_MAX,
                )
                CompactStepperSettingRow(
                    title = stringResource(R.string.ds_darkness),
                    subtitle = stringResource(R.string.ds_darkness_text),
                    valueText = "$pct%",
                    canDecrement = settings.darkness > SettingsStore.DARKNESS_MIN,
                    canIncrement = settings.darkness < SettingsStore.DARKNESS_MAX,
                    onDecrement = { actions.onSetDarkness(SettingsStore.stepDarkness(settings.darkness, -1)) },
                    onIncrement = { actions.onSetDarkness(SettingsStore.stepDarkness(settings.darkness, +1)) },
                    decrementDescription = stringResource(R.string.ds_darkness_less),
                    incrementDescription = stringResource(R.string.ds_darkness_more),
                )
                IOrderDivider()
                CompactStepperSettingRow(
                    title = stringResource(R.string.ds_margin),
                    subtitle = stringResource(R.string.ds_margin_text),
                    valueText = settings.marginDots.toString(),
                    canDecrement = settings.marginDots > SettingsStore.MARGIN_MIN,
                    canIncrement = settings.marginDots < SettingsStore.MARGIN_MAX,
                    onDecrement = { actions.onSetMargin(SettingsStore.stepMargin(settings.marginDots, -1)) },
                    onIncrement = { actions.onSetMargin(SettingsStore.stepMargin(settings.marginDots, +1)) },
                    decrementDescription = stringResource(R.string.ds_margin_less),
                    incrementDescription = stringResource(R.string.ds_margin_more),
                )
                IOrderDivider()
                CompactStepperSettingRow(
                    title = stringResource(R.string.ds_feed),
                    subtitle = stringResource(R.string.ds_feed_text),
                    valueText = settings.feedLines.toString(),
                    canDecrement = settings.feedLines > SettingsStore.FEED_MIN,
                    canIncrement = settings.feedLines < SettingsStore.FEED_MAX,
                    onDecrement = { actions.onSetFeed(SettingsStore.stepFeed(settings.feedLines, -1)) },
                    onIncrement = { actions.onSetFeed(SettingsStore.stepFeed(settings.feedLines, +1)) },
                    decrementDescription = stringResource(R.string.ds_feed_less),
                    incrementDescription = stringResource(R.string.ds_feed_more),
                )
                IOrderDivider()
                IOrderSwitchRow(
                    title = stringResource(R.string.ds_dither),
                    subtitle = stringResource(R.string.ds_dither_text),
                    checked = settings.dither,
                    onCheckedChange = actions.onSetDither,
                )
            }
            GroupFootnote(text = scopePrint)

            Spacer(Modifier.height(IOrderDimens.sectionGap))

            // Group 2: Depois de imprimir
            SectionLabel(text = stringResource(R.string.ds_group_after))
            IOrderCard {
                IOrderSwitchRow(
                    title = stringResource(R.string.ds_cut),
                    subtitle = stringResource(R.string.ds_cut_text),
                    checked = settings.autoCut,
                    onCheckedChange = actions.onSetAutoCut,
                )
                IOrderDivider()
                IOrderSwitchRow(
                    title = stringResource(R.string.ds_drawer),
                    subtitle = stringResource(R.string.ds_drawer_text),
                    checked = settings.cashDrawer,
                    onCheckedChange = actions.onSetCashDrawer,
                )
            }
            GroupFootnote(text = scopePrint)

            Spacer(Modifier.height(IOrderDimens.sectionGap))

            // Group 3: Conexão
            SectionLabel(text = stringResource(R.string.ds_group_connection))
            IOrderCard {
                IOrderSwitchRow(
                    title = stringResource(R.string.ds_slow),
                    subtitle = stringResource(R.string.ds_slow_text),
                    checked = settings.slowMode,
                    onCheckedChange = actions.onSetSlowMode,
                )
                IOrderDivider()
                IOrderSwitchRow(
                    title = stringResource(R.string.ds_keep_open),
                    subtitle = stringResource(R.string.ds_keep_open_text),
                    checked = settings.keepConnection,
                    onCheckedChange = actions.onSetKeepConnection,
                )
                IOrderDivider()
                IOrderSwitchRow(
                    title = stringResource(R.string.ds_always_ready),
                    subtitle = stringResource(R.string.ds_always_ready_short),
                    checked = settings.alwaysReady,
                    onCheckedChange = actions.onToggleAlwaysReady,
                )
            }

            Spacer(Modifier.height(IOrderDimens.sectionGap))

            // Group 4: Técnico
            SectionLabel(text = stringResource(R.string.ds_group_technical))
            IOrderCard {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = IOrderDimens.cardPadding, vertical = 14.dp),
                ) {
                    Text(
                        text = stringResource(R.string.ds_image_command),
                        style = IOrderTheme.typography.rowTitle,
                        color = colors.text,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.ds_image_command_text),
                        style = IOrderTheme.typography.secondLine,
                        color = colors.textMuted,
                    )
                    Spacer(Modifier.height(12.dp))
                    IOrderSegmentedControl(
                        options = listOf(
                            0 to stringResource(R.string.raster_gs),
                            1 to stringResource(R.string.raster_esc),
                        ),
                        selected = settings.rasterMode,
                        onSelect = actions.onSetRasterMode,
                        groupDescription = stringResource(R.string.ds_image_command),
                    )
                }
                IOrderDivider()
                IOrderSwitchRow(
                    title = stringResource(R.string.ds_image_whole),
                    subtitle = stringResource(R.string.ds_image_whole_text),
                    checked = settings.singleRaster,
                    onCheckedChange = actions.onSetSingleRaster,
                )
            }
            GroupFootnote(
                text = "${stringResource(R.string.ds_technical_note)} $scopePrint",
            )

            Spacer(Modifier.height(IOrderDimens.sectionGap))

            SecondaryButton(
                text = testButtonLabel,
                onClick = actions.onTestPrint,
                enabled = !testInFlight,
                minHeight = IOrderDimens.buttonHeight,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CompactStepperSettingRow(
    title: String,
    subtitle: String,
    valueText: String,
    canDecrement: Boolean,
    canIncrement: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    decrementDescription: String,
    incrementDescription: String,
) {
    val colors = IOrderTheme.colors
    val stackControl = LocalDensity.current.fontScale >= 1.5f
    if (stackControl) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = IOrderDimens.rowMinHeight)
                .padding(horizontal = IOrderDimens.cardPadding, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = title,
                    style = IOrderTheme.typography.rowTitle,
                    color = colors.text,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = IOrderTheme.typography.secondLine,
                    color = colors.textMuted,
                )
            }
            IOrderCompactStepper(
                valueText = valueText,
                label = title,
                canDecrement = canDecrement,
                canIncrement = canIncrement,
                onDecrement = onDecrement,
                onIncrement = onIncrement,
                decrementDescription = decrementDescription,
                incrementDescription = incrementDescription,
            )
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = IOrderDimens.rowMinHeight)
                .padding(horizontal = IOrderDimens.cardPadding, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = IOrderTheme.typography.rowTitle,
                    color = colors.text,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = IOrderTheme.typography.secondLine,
                    color = colors.textMuted,
                )
            }
            IOrderCompactStepper(
                valueText = valueText,
                label = title,
                canDecrement = canDecrement,
                canIncrement = canIncrement,
                onDecrement = onDecrement,
                onIncrement = onIncrement,
                decrementDescription = decrementDescription,
                incrementDescription = incrementDescription,
            )
        }
    }
}

@Composable
private fun GroupFootnote(text: String) {
    Text(
        text = text,
        style = IOrderTheme.typography.secondLine,
        color = IOrderTheme.colors.textMuted,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    )
}
