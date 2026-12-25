package com.cyberlap.btprint.ui.problems

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.cyberlap.btprint.AppSettings
import com.cyberlap.btprint.R
import com.cyberlap.btprint.SettingsStore
import com.cyberlap.btprint.ui.components.IOrderCard
import com.cyberlap.btprint.ui.components.IOrderDivider
import com.cyberlap.btprint.ui.components.IOrderIcons
import com.cyberlap.btprint.ui.components.IOrderLargeStepper
import com.cyberlap.btprint.ui.components.IOrderNavRow
import com.cyberlap.btprint.ui.components.IOrderSubHeader
import com.cyberlap.btprint.ui.components.IOrderSwitch
import com.cyberlap.btprint.ui.components.SecondaryButton
import com.cyberlap.btprint.ui.components.darknessToPercent
import com.cyberlap.btprint.ui.components.rememberReducedMotion
import com.cyberlap.btprint.ui.theme.IOrderDimens
import com.cyberlap.btprint.ui.theme.IOrderTheme

/** Symptom accordion entries on "Problemas na impressão" (design spec Section 3). */
enum class ProblemKind {
    Darkness,
    Margin,
    Feed,
    SlowMode,
    Dither,
}

/** Callbacks for "Problemas na impressão". */
data class ProblemsActions(
    val onBack: () -> Unit,
    val onSetDarkness: (Int) -> Unit,
    val onSetMargin: (Int) -> Unit,
    val onSetFeed: (Int) -> Unit,
    val onSetSlowMode: (Boolean) -> Unit,
    val onSetDither: (Boolean) -> Unit,
    val onTestPrint: () -> Unit,
    val onOpenAllSettings: () -> Unit,
)

/**
 * Symptom-first troubleshooting screen ("Problemas na impressão").
 * One problem is open at a time, each with a short explanation, one control bound to the
 * same DataStore values as "Todos os ajustes", "Imprimir teste", and a scope note.
 */
@Composable
fun ProblemsScreen(
    settings: AppSettings,
    testInFlight: Boolean,
    testButtonLabel: String,
    actions: ProblemsActions,
    modifier: Modifier = Modifier,
    initialExpanded: ProblemKind? = ProblemKind.Darkness,
) {
    val colors = IOrderTheme.colors
    var expanded by rememberSaveable(initialExpanded) { mutableStateOf(initialExpanded) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()),
    ) {
        IOrderSubHeader(
            title = stringResource(R.string.ds_problems_title),
            onBack = actions.onBack,
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = IOrderDimens.pageMargin)
                .padding(top = 8.dp, bottom = 24.dp),
        ) {
            Text(
                text = stringResource(R.string.ds_problems_intro),
                style = IOrderTheme.typography.screenIntro,
                color = colors.textMuted,
                modifier = Modifier.padding(bottom = 16.dp),
            )

            IOrderCard {
                ProblemKind.entries.forEachIndexed { index, kind ->
                    if (index > 0) IOrderDivider()
                    val isOpen = expanded == kind
                    ProblemAccordionItem(
                        kind = kind,
                        expanded = isOpen,
                        onToggle = { expanded = if (isOpen) null else kind },
                        settings = settings,
                        testInFlight = testInFlight,
                        testButtonLabel = testButtonLabel,
                        actions = actions,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))

            IOrderCard {
                IOrderNavRow(
                    title = stringResource(R.string.ds_all_settings),
                    subtitle = stringResource(R.string.ds_all_settings_from_problems),
                    onClick = actions.onOpenAllSettings,
                )
            }
        }
    }
}

@Composable
private fun ProblemAccordionItem(
    kind: ProblemKind,
    expanded: Boolean,
    onToggle: () -> Unit,
    settings: AppSettings,
    testInFlight: Boolean,
    testButtonLabel: String,
    actions: ProblemsActions,
) {
    val colors = IOrderTheme.colors
    val reducedMotion = rememberReducedMotion()
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 180),
        label = "problemChevronRotation",
    )
    val stateDesc = stringResource(if (expanded) R.string.state_expanded else R.string.state_collapsed)
    val titleRes = when (kind) {
        ProblemKind.Darkness -> R.string.ds_problem_dark
        ProblemKind.Margin -> R.string.ds_problem_sides
        ProblemKind.Feed -> R.string.ds_problem_cut
        ProblemKind.SlowMode -> R.string.ds_problem_stops
        ProblemKind.Dither -> R.string.ds_problem_images
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = IOrderDimens.rowCompactMinHeight)
                .clickable(role = Role.Button, onClick = onToggle)
                .semantics { stateDescription = stateDesc }
                .padding(horizontal = IOrderDimens.cardPadding, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = stringResource(titleRes),
                style = IOrderTheme.typography.rowTitle,
                color = colors.text,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = IOrderIcons.ChevronDown,
                contentDescription = null,
                tint = colors.textMuted,
                modifier = Modifier
                    .size(20.dp)
                    .rotate(if (reducedMotion) (if (expanded) 180f else 0f) else rotation),
            )
        }

        if (expanded) {
            val explanationRes = when (kind) {
                ProblemKind.Darkness -> R.string.ds_problem_dark_text
                ProblemKind.Margin -> R.string.ds_problem_sides_text
                ProblemKind.Feed -> R.string.ds_problem_cut_text
                ProblemKind.SlowMode -> R.string.ds_problem_stops_text
                ProblemKind.Dither -> R.string.ds_problem_images_text
            }
            val scopeRes = if (kind == ProblemKind.SlowMode) {
                R.string.ds_scope_all
            } else {
                R.string.ds_scope_print
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = IOrderDimens.cardPadding, end = IOrderDimens.cardPadding, bottom = 18.dp),
            ) {
                Text(
                    text = stringResource(explanationRes),
                    style = IOrderTheme.typography.body,
                    color = colors.textMuted,
                )

                Spacer(Modifier.height(16.dp))

                when (kind) {
                    ProblemKind.Darkness -> {
                        val pct = darknessToPercent(
                            settings.darkness,
                            SettingsStore.DARKNESS_MIN,
                            SettingsStore.DARKNESS_MAX,
                        )
                        IOrderLargeStepper(
                            valueText = "$pct%",
                            label = stringResource(R.string.ds_darkness),
                            canDecrement = settings.darkness > SettingsStore.DARKNESS_MIN,
                            canIncrement = settings.darkness < SettingsStore.DARKNESS_MAX,
                            onDecrement = { actions.onSetDarkness(SettingsStore.stepDarkness(settings.darkness, -1)) },
                            onIncrement = { actions.onSetDarkness(SettingsStore.stepDarkness(settings.darkness, +1)) },
                            decrementDescription = stringResource(R.string.ds_darkness_less),
                            incrementDescription = stringResource(R.string.ds_darkness_more),
                        )
                    }
                    ProblemKind.Margin -> {
                        IOrderLargeStepper(
                            valueText = settings.marginDots.toString(),
                            label = stringResource(R.string.ds_margin),
                            canDecrement = settings.marginDots > SettingsStore.MARGIN_MIN,
                            canIncrement = settings.marginDots < SettingsStore.MARGIN_MAX,
                            onDecrement = { actions.onSetMargin(SettingsStore.stepMargin(settings.marginDots, -1)) },
                            onIncrement = { actions.onSetMargin(SettingsStore.stepMargin(settings.marginDots, +1)) },
                            decrementDescription = stringResource(R.string.ds_margin_less),
                            incrementDescription = stringResource(R.string.ds_margin_more),
                        )
                    }
                    ProblemKind.Feed -> {
                        IOrderLargeStepper(
                            valueText = settings.feedLines.toString(),
                            label = stringResource(R.string.ds_feed),
                            canDecrement = settings.feedLines > SettingsStore.FEED_MIN,
                            canIncrement = settings.feedLines < SettingsStore.FEED_MAX,
                            onDecrement = { actions.onSetFeed(SettingsStore.stepFeed(settings.feedLines, -1)) },
                            onIncrement = { actions.onSetFeed(SettingsStore.stepFeed(settings.feedLines, +1)) },
                            decrementDescription = stringResource(R.string.ds_feed_less),
                            incrementDescription = stringResource(R.string.ds_feed_more),
                        )
                    }
                    ProblemKind.SlowMode -> {
                        InlineSwitchControl(
                            title = stringResource(R.string.ds_slow),
                            checked = settings.slowMode,
                            onCheckedChange = actions.onSetSlowMode,
                        )
                    }
                    ProblemKind.Dither -> {
                        InlineSwitchControl(
                            title = stringResource(R.string.ds_dither),
                            checked = settings.dither,
                            onCheckedChange = actions.onSetDither,
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                SecondaryButton(
                    text = testButtonLabel,
                    onClick = actions.onTestPrint,
                    enabled = !testInFlight,
                    minHeight = IOrderDimens.buttonHeight,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(Modifier.height(12.dp))

                Text(
                    text = stringResource(scopeRes),
                    style = IOrderTheme.typography.secondLine,
                    color = colors.textMuted,
                )
            }
        }
    }
}

@Composable
private fun InlineSwitchControl(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = IOrderDimens.touchMin)
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = title,
            style = IOrderTheme.typography.rowTitle,
            color = IOrderTheme.colors.text,
            modifier = Modifier.weight(1f),
        )
        IOrderSwitch(checked = checked)
    }
}
