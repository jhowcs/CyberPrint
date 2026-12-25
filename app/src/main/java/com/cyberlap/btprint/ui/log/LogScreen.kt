package com.cyberlap.btprint.ui.log

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.cyberlap.btprint.R
import com.cyberlap.btprint.SummaryEvent
import com.cyberlap.btprint.SummaryEventType
import com.cyberlap.btprint.ui.components.IOrderCard
import com.cyberlap.btprint.ui.components.IOrderConfirmDialog
import com.cyberlap.btprint.ui.components.IOrderDivider
import com.cyberlap.btprint.ui.components.IOrderIcons
import com.cyberlap.btprint.ui.components.IOrderSegmentedControl
import com.cyberlap.btprint.ui.components.IOrderSubHeader
import com.cyberlap.btprint.ui.components.PrimaryButton
import com.cyberlap.btprint.ui.components.SecondaryButton
import com.cyberlap.btprint.ui.components.SectionLabel
import com.cyberlap.btprint.ui.components.StatusIconTile
import com.cyberlap.btprint.ui.components.StatusTone
import com.cyberlap.btprint.ui.theme.IOrderDimens
import com.cyberlap.btprint.ui.theme.IOrderTheme
import java.util.TimeZone

/** UI state for the Registro screen. */
data class LogUiState(
    val summaryEventsNewestFirst: List<SummaryEvent> = emptyList(),
    val fullLogEntriesOldestFirst: List<FullLogEntry> = emptyList(),
    val hasShareableLogFile: Boolean = false,
) {
    val isEmpty: Boolean
        get() = summaryEventsNewestFirst.isEmpty() && fullLogEntriesOldestFirst.isEmpty()

    val canShare: Boolean
        get() = hasShareableLogFile && fullLogEntriesOldestFirst.isNotEmpty()

    val canClear: Boolean
        get() = !isEmpty
}

/** Callbacks for the Registro screen. */
data class LogActions(
    val onBack: () -> Unit,
    val onShare: () -> Unit,
    val onRefresh: () -> Unit,
    val onConfirmClear: () -> Unit,
)

/**
 * "Registro" screen matching design spec Section 6 and screens/06-*.
 * - Opens on "Resumo" (plain-language structured events, newest first, grouped by day).
 * - "Completo" shows the technical log, oldest first, monospace, errors on dangerBg.
 * - "Limpar" asks for confirmation before clearing both Resumo and the full log.
 * - "Compartilhar registro" always shares the untouched full original log file.
 */
@Composable
fun LogScreen(
    state: LogUiState,
    actions: LogActions,
    modifier: Modifier = Modifier,
    initialMode: LogViewMode = LogViewMode.Summary,
    initialShowClearDialog: Boolean = false,
    nowMs: Long = System.currentTimeMillis(),
    timeZone: TimeZone = TimeZone.getDefault(),
) {
    val colors = IOrderTheme.colors
    val stackActionButtons = LocalDensity.current.fontScale >= 1.5f
    var viewMode by rememberSaveable(initialMode) { mutableStateOf(initialMode) }
    var showClearDialog by rememberSaveable(initialShowClearDialog) { mutableStateOf(initialShowClearDialog) }
    val datePattern = stringResource(R.string.ds_log_date_pattern)
    val locale = LocalLocale.current.platformLocale
    val dayGroups = LogPresentation.groupSummaryByDay(
        eventsNewestFirst = state.summaryEventsNewestFirst,
        nowMs = nowMs,
        datePattern = datePattern,
        locale = locale,
        timeZone = timeZone,
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.bg)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        IOrderSubHeader(
            title = stringResource(R.string.ds_log_title),
            onBack = actions.onBack,
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = IOrderDimens.pageMargin,
                end = IOrderDimens.pageMargin,
                top = 12.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "intro") {
                Text(
                    text = stringResource(R.string.ds_log_intro),
                    style = IOrderTheme.typography.screenIntro,
                    color = colors.textMuted,
                )
            }

            item(key = "actions") {
                Column(verticalArrangement = Arrangement.spacedBy(IOrderDimens.itemGap)) {
                    PrimaryButton(
                        text = stringResource(R.string.ds_log_share),
                        onClick = actions.onShare,
                        enabled = state.canShare,
                        leadingIcon = IOrderIcons.Share,
                    )
                    if (stackActionButtons) {
                        SecondaryButton(
                            text = stringResource(R.string.ds_log_refresh),
                            onClick = actions.onRefresh,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        SecondaryButton(
                            text = stringResource(R.string.ds_log_clear),
                            onClick = { showClearDialog = true },
                            enabled = state.canClear,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(IOrderDimens.itemGap),
                        ) {
                            SecondaryButton(
                                text = stringResource(R.string.ds_log_refresh),
                                onClick = actions.onRefresh,
                                modifier = Modifier.weight(1f),
                            )
                            SecondaryButton(
                                text = stringResource(R.string.ds_log_clear),
                                onClick = { showClearDialog = true },
                                enabled = state.canClear,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            if (state.isEmpty) {
                item(key = "empty") {
                    LogEmptyState()
                }
            } else {
                item(key = "segmented") {
                    IOrderSegmentedControl(
                        options = listOf(
                            LogViewMode.Summary to stringResource(R.string.ds_log_summary),
                            LogViewMode.Full to stringResource(R.string.ds_log_full),
                        ),
                        selected = viewMode,
                        onSelect = { viewMode = it },
                        groupDescription = stringResource(R.string.ds_log_title),
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }

                when (viewMode) {
                    LogViewMode.Summary -> {
                        if (dayGroups.isEmpty()) {
                            item(key = "summary-empty") {
                                LogEmptyState()
                            }
                        } else {
                            dayGroups.forEach { group ->
                                item(key = "day-${group.dateKey}") {
                                    SummaryDaySection(group = group, timeZone = timeZone)
                                }
                            }
                        }
                    }
                    LogViewMode.Full -> {
                        if (state.fullLogEntriesOldestFirst.isEmpty()) {
                            item(key = "full-empty") {
                                LogEmptyState()
                            }
                        } else {
                            item(key = "full-card") {
                                IOrderCard {
                                    state.fullLogEntriesOldestFirst.forEachIndexed { index, entry ->
                                        if (index > 0) IOrderDivider()
                                        FullLogRow(entry = entry)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        IOrderConfirmDialog(
            title = stringResource(R.string.ds_log_clear_title),
            message = stringResource(R.string.ds_log_clear_text),
            confirmLabel = stringResource(R.string.ds_log_clear),
            cancelLabel = stringResource(R.string.ds_cancel),
            destructive = true,
            onConfirm = {
                showClearDialog = false
                actions.onConfirmClear()
            },
            onDismiss = { showClearDialog = false },
        )
    }
}

@Composable
private fun SummaryDaySection(
    group: SummaryDayGroup,
    timeZone: TimeZone,
) {
    val label = if (group.isToday) {
        stringResource(R.string.ds_log_today, group.formattedDate)
    } else {
        group.formattedDate
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionLabel(
            text = label,
            modifier = Modifier.padding(top = 4.dp),
        )
        IOrderCard {
            group.events.forEachIndexed { index, event ->
                if (index > 0) IOrderDivider()
                SummaryEventRow(event = event, timeZone = timeZone)
            }
        }
    }
}

@Composable
private fun SummaryEventRow(
    event: SummaryEvent,
    timeZone: TimeZone,
) {
    val colors = IOrderTheme.colors
    val stackTime = LocalDensity.current.fontScale >= 1.5f
    val (icon, tone, title, subtitle) = resolveSummaryCopy(event)
    val timeText = LogPresentation.formatEventTime(event.timestampMs, timeZone)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        StatusIconTile(
            icon = icon,
            tone = tone,
            tileSize = 32.dp,
            iconSize = 16.dp,
        )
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
            if (stackTime) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = timeText,
                    style = IOrderTheme.typography.tabularCaption,
                    color = colors.textMuted,
                )
            }
        }
        if (!stackTime) {
            Text(
                text = timeText,
                style = IOrderTheme.typography.tabularCaption,
                color = colors.textMuted,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

private data class SummaryEventCopy(
    val icon: ImageVector,
    val tone: StatusTone,
    val title: String,
    val subtitle: String,
)

@Composable
private fun resolveSummaryCopy(event: SummaryEvent): SummaryEventCopy {
    val connectText = if (event.connectSeconds != null) {
        stringResource(R.string.ds_event_connected_seconds, event.connectSeconds.toString())
    } else {
        stringResource(R.string.ds_event_reused_connection)
    }
    return when (event.type) {
        SummaryEventType.ALWAYS_READY_ON -> SummaryEventCopy(
            icon = IOrderIcons.Info,
            tone = StatusTone.Neutral,
            title = stringResource(R.string.ds_event_always_ready_title),
            subtitle = stringResource(R.string.ds_event_always_ready_text),
        )
        SummaryEventType.TEST_SENT -> SummaryEventCopy(
            icon = IOrderIcons.Check,
            tone = StatusTone.Success,
            title = stringResource(R.string.ds_event_test_sent_title),
            subtitle = connectText,
        )
        SummaryEventType.RECEIPT_SENT -> SummaryEventCopy(
            icon = IOrderIcons.Check,
            tone = StatusTone.Success,
            title = stringResource(R.string.ds_event_receipt_sent_title),
            subtitle = connectText,
        )
        SummaryEventType.FIRST_CONNECT_FAILED -> SummaryEventCopy(
            icon = IOrderIcons.Warning,
            tone = StatusTone.Warning,
            title = stringResource(R.string.ds_event_fallback_title),
            subtitle = stringResource(R.string.ds_event_fallback_text),
        )
        SummaryEventType.PRINTER_NO_ANSWER -> SummaryEventCopy(
            icon = IOrderIcons.Warning,
            tone = StatusTone.Danger,
            title = stringResource(R.string.ds_event_failed_title),
            subtitle = stringResource(R.string.ds_event_failed_text),
        )
    }
}

@Composable
private fun FullLogRow(entry: FullLogEntry) {
    val colors = IOrderTheme.colors
    val bg = if (entry.isError) colors.dangerBg else Color.Transparent
    val ink = if (entry.isError) colors.dangerFg else colors.text
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) {
        if (entry.header.isNotEmpty()) {
            Text(
                text = entry.header,
                style = IOrderTheme.typography.monoLogBold,
                color = ink,
            )
        }
        if (entry.message.isNotEmpty()) {
            Text(
                text = entry.message,
                style = IOrderTheme.typography.monoLog,
                color = ink,
            )
        }
    }
}

@Composable
private fun LogEmptyState() {
    val colors = IOrderTheme.colors
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 56.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = stringResource(R.string.ds_log_empty),
                style = IOrderTheme.typography.cardTitle,
                color = colors.text,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = stringResource(R.string.ds_log_empty_text),
                style = IOrderTheme.typography.body,
                color = colors.textMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}
