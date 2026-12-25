package com.cyberlap.btprint.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.cyberlap.btprint.AppSettings
import com.cyberlap.btprint.R
import com.cyberlap.btprint.SettingsStore
import com.cyberlap.btprint.ui.components.IOrderCompactStepper
import com.cyberlap.btprint.ui.components.IOrderDivider
import com.cyberlap.btprint.ui.components.IOrderSegmentedControl
import com.cyberlap.btprint.ui.components.IOrderSwitchRow
import com.cyberlap.btprint.ui.components.SecondaryButton
import com.cyberlap.btprint.ui.components.darknessToPercent
import com.cyberlap.btprint.ui.theme.IOrderDimens
import com.cyberlap.btprint.ui.theme.IOrderShapes
import com.cyberlap.btprint.ui.theme.IOrderTheme

/**
 * Bridge dialog keeping every 1.0.0 print setting reachable on main between PR 3 and PR 5
 * (when dedicated "Problemas na impressão" and "Todos os ajustes" screens replace it).
 */
@Composable
fun QuickSettingsDialog(
    settings: AppSettings,
    onSetDarkness: (Int) -> Unit,
    onSetMargin: (Int) -> Unit,
    onSetFeed: (Int) -> Unit,
    onSetDither: (Boolean) -> Unit,
    onSetAutoCut: (Boolean) -> Unit,
    onSetCashDrawer: (Boolean) -> Unit,
    onSetSlowMode: (Boolean) -> Unit,
    onSetKeepConnection: (Boolean) -> Unit,
    onSetRasterMode: (Int) -> Unit,
    onSetSingleRaster: (Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = IOrderTheme.colors
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(IOrderDimens.pageMargin),
            shape = IOrderShapes.dialog,
            color = colors.surface,
            border = BorderStroke(IOrderDimens.borderWidth, colors.border),
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 16.dp),
            ) {
                Text(
                    text = stringResource(R.string.ds_all_settings),
                    style = IOrderTheme.typography.sheetTitle,
                    color = colors.text,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                Spacer(Modifier.height(12.dp))

                StepperRow(
                    title = stringResource(R.string.ds_darkness),
                    subtitle = stringResource(R.string.ds_darkness_text),
                    valueText = "${darknessToPercent(settings.darkness, SettingsStore.DARKNESS_MIN, SettingsStore.DARKNESS_MAX)}%",
                    canDecrement = settings.darkness > SettingsStore.DARKNESS_MIN,
                    canIncrement = settings.darkness < SettingsStore.DARKNESS_MAX,
                    onDecrement = { onSetDarkness(settings.darkness - SettingsStore.DARKNESS_STEP) },
                    onIncrement = { onSetDarkness(settings.darkness + SettingsStore.DARKNESS_STEP) },
                    lessDesc = stringResource(R.string.ds_darkness_less),
                    moreDesc = stringResource(R.string.ds_darkness_more),
                )
                IOrderDivider()
                StepperRow(
                    title = stringResource(R.string.ds_margin),
                    subtitle = stringResource(R.string.ds_margin_text),
                    valueText = settings.marginDots.toString(),
                    canDecrement = settings.marginDots > SettingsStore.MARGIN_MIN,
                    canIncrement = settings.marginDots < SettingsStore.MARGIN_MAX,
                    onDecrement = { onSetMargin(settings.marginDots - SettingsStore.MARGIN_STEP) },
                    onIncrement = { onSetMargin(settings.marginDots + SettingsStore.MARGIN_STEP) },
                    lessDesc = stringResource(R.string.ds_margin_less),
                    moreDesc = stringResource(R.string.ds_margin_more),
                )
                IOrderDivider()
                StepperRow(
                    title = stringResource(R.string.ds_feed),
                    subtitle = stringResource(R.string.ds_feed_text),
                    valueText = settings.feedLines.toString(),
                    canDecrement = settings.feedLines > SettingsStore.FEED_MIN,
                    canIncrement = settings.feedLines < SettingsStore.FEED_MAX,
                    onDecrement = { onSetFeed(settings.feedLines - SettingsStore.FEED_STEP) },
                    onIncrement = { onSetFeed(settings.feedLines + SettingsStore.FEED_STEP) },
                    lessDesc = stringResource(R.string.ds_feed_less),
                    moreDesc = stringResource(R.string.ds_feed_more),
                )
                IOrderDivider()
                IOrderSwitchRow(
                    title = stringResource(R.string.ds_dither),
                    subtitle = stringResource(R.string.ds_dither_text),
                    checked = settings.dither,
                    onCheckedChange = onSetDither,
                )
                IOrderDivider()
                IOrderSwitchRow(
                    title = stringResource(R.string.ds_cut),
                    subtitle = stringResource(R.string.ds_cut_text),
                    checked = settings.autoCut,
                    onCheckedChange = onSetAutoCut,
                )
                IOrderDivider()
                IOrderSwitchRow(
                    title = stringResource(R.string.ds_drawer),
                    subtitle = stringResource(R.string.ds_drawer_text),
                    checked = settings.cashDrawer,
                    onCheckedChange = onSetCashDrawer,
                )
                IOrderDivider()
                IOrderSwitchRow(
                    title = stringResource(R.string.ds_slow),
                    subtitle = stringResource(R.string.ds_slow_text),
                    checked = settings.slowMode,
                    onCheckedChange = onSetSlowMode,
                )
                IOrderDivider()
                IOrderSwitchRow(
                    title = stringResource(R.string.ds_keep_open),
                    subtitle = stringResource(R.string.ds_keep_open_text),
                    checked = settings.keepConnection,
                    onCheckedChange = onSetKeepConnection,
                )
                IOrderDivider()
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        text = stringResource(R.string.ds_image_command),
                        style = IOrderTheme.typography.rowTitle,
                        color = colors.text,
                    )
                    Text(
                        text = stringResource(R.string.ds_image_command_text),
                        style = IOrderTheme.typography.secondLine,
                        color = colors.textMuted,
                    )
                    Spacer(Modifier.height(8.dp))
                    IOrderSegmentedControl(
                        options = listOf(
                            0 to stringResource(R.string.raster_gs),
                            1 to stringResource(R.string.raster_esc),
                        ),
                        selected = settings.rasterMode,
                        onSelect = onSetRasterMode,
                    )
                }
                IOrderDivider()
                IOrderSwitchRow(
                    title = stringResource(R.string.ds_image_whole),
                    subtitle = stringResource(R.string.ds_image_whole_text),
                    checked = settings.singleRaster,
                    onCheckedChange = onSetSingleRaster,
                )
                Spacer(Modifier.height(12.dp))
                SecondaryButton(
                    text = stringResource(R.string.ds_close),
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                )
            }
        }
    }
}

@Composable
private fun StepperRow(
    title: String,
    subtitle: String,
    valueText: String,
    canDecrement: Boolean,
    canIncrement: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    lessDesc: String,
    moreDesc: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = IOrderTheme.typography.rowTitle, color = IOrderTheme.colors.text)
            Text(text = subtitle, style = IOrderTheme.typography.secondLine, color = IOrderTheme.colors.textMuted)
        }
        IOrderCompactStepper(
            valueText = valueText,
            label = title,
            canDecrement = canDecrement,
            canIncrement = canIncrement,
            onDecrement = onDecrement,
            onIncrement = onIncrement,
            decrementDescription = lessDesc,
            incrementDescription = moreDesc,
        )
    }
}
