package com.cyberlap.btprint.ui.androidprint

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cyberlap.btprint.R
import com.cyberlap.btprint.ui.components.IOrderCard
import com.cyberlap.btprint.ui.components.IOrderNavRow
import com.cyberlap.btprint.ui.components.IOrderSubHeader
import com.cyberlap.btprint.ui.components.PrimaryButton
import com.cyberlap.btprint.ui.components.SecondaryButton
import com.cyberlap.btprint.ui.components.StatusChip
import com.cyberlap.btprint.ui.components.StatusTone
import com.cyberlap.btprint.ui.theme.IOrderDimens
import com.cyberlap.btprint.ui.theme.IOrderTheme

/** Callbacks for the "Impressão pelo Android" screen. */
data class AndroidPrintActions(
    val onBack: () -> Unit,
    val onOpenAndroidPrintSettings: () -> Unit,
    val onOpenAllSettings: () -> Unit,
)

/**
 * "Impressão pelo Android" screen matching design spec Section 4 and screens/04-*.
 *
 * [printServiceEnabled]:
 * - `true` (Android 13+): shows "Ativada" chip, Chrome print steps, and secondary settings button.
 * - `false` (Android 13+): shows "Desativada" chip, enable steps, and primary "Ativar no Android" button.
 * - `null` (Android 8–12): omits the unconfirmable status chip and shows the enable steps.
 */
@Composable
fun AndroidPrintScreen(
    printServiceEnabled: Boolean?,
    actions: AndroidPrintActions,
    modifier: Modifier = Modifier,
) {
    val colors = IOrderTheme.colors
    val isOn = printServiceEnabled == true
    val stackHeader = LocalDensity.current.fontScale >= 1.5f

    val cardTitle = stringResource(
        if (isOn) R.string.ds_android_use_title else R.string.ds_android_enable_title,
    )
    val step1 = stringResource(
        if (isOn) R.string.ds_android_use_1 else R.string.ds_android_enable_1,
    )
    val step2 = stringResource(
        if (isOn) R.string.ds_android_use_2 else R.string.ds_android_enable_2,
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()),
    ) {
        IOrderSubHeader(
            title = stringResource(R.string.ds_android_title),
            onBack = actions.onBack,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = IOrderDimens.pageMargin)
                .padding(top = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(IOrderDimens.sectionGap),
        ) {
            Text(
                text = stringResource(R.string.ds_android_intro),
                style = IOrderTheme.typography.screenIntro,
                color = colors.textMuted,
            )

            IOrderCard {
                Column(modifier = Modifier.padding(IOrderDimens.cardPadding)) {
                    if (stackHeader && printServiceEnabled != null) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = cardTitle,
                                style = IOrderTheme.typography.cardTitle,
                                color = colors.text,
                                modifier = Modifier.semantics { heading() },
                            )
                            AndroidServiceStatusChip(enabled = printServiceEnabled)
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = cardTitle,
                                style = IOrderTheme.typography.cardTitle,
                                color = colors.text,
                                modifier = Modifier
                                    .weight(1f)
                                    .semantics { heading() },
                            )
                            if (printServiceEnabled != null) {
                                AndroidServiceStatusChip(enabled = printServiceEnabled)
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        NumberedStepRow(number = 1, text = step1)
                        NumberedStepRow(number = 2, text = step2)
                    }

                    Spacer(Modifier.height(16.dp))

                    if (isOn) {
                        SecondaryButton(
                            text = stringResource(R.string.ds_android_settings),
                            onClick = actions.onOpenAndroidPrintSettings,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        PrimaryButton(
                            text = stringResource(R.string.ds_android_enable_action),
                            onClick = actions.onOpenAndroidPrintSettings,
                            minHeight = IOrderDimens.buttonHeight,
                        )
                    }
                }
            }

            IOrderCard {
                IOrderNavRow(
                    title = stringResource(R.string.ds_all_settings),
                    subtitle = stringResource(R.string.ds_all_settings_from_android),
                    onClick = actions.onOpenAllSettings,
                )
            }
        }
    }
}

@Composable
private fun AndroidServiceStatusChip(enabled: Boolean) {
    StatusChip(
        label = stringResource(if (enabled) R.string.ds_android_on else R.string.ds_android_off),
        tone = if (enabled) StatusTone.Success else StatusTone.Neutral,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
private fun NumberedStepRow(
    number: Int,
    text: String,
) {
    val colors = IOrderTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = "$number. $text" },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .size(28.dp)
                .clip(CircleShape)
                .background(colors.surfaceMuted),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = number.toString(),
                style = IOrderTheme.typography.body.copy(
                    fontSize = 13.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                ),
                color = colors.text,
            )
        }
        Text(
            text = text,
            style = IOrderTheme.typography.body.copy(
                fontSize = 15.sp,
                lineHeight = 22.sp,
            ),
            color = colors.text,
            modifier = Modifier
                .weight(1f)
                .padding(top = 3.dp),
        )
    }
}
