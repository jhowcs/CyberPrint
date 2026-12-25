package com.cyberlap.btprint.ui.picker

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.cyberlap.btprint.CustomPrinterNames
import com.cyberlap.btprint.PickerNotice
import com.cyberlap.btprint.PrinterPickerLogic
import com.cyberlap.btprint.R
import com.cyberlap.btprint.ui.components.IOrderDivider
import com.cyberlap.btprint.ui.components.IOrderIcons
import com.cyberlap.btprint.ui.components.PrimaryButton
import com.cyberlap.btprint.ui.components.SecondaryButton
import com.cyberlap.btprint.ui.components.SectionLabel
import com.cyberlap.btprint.ui.components.TextActionButton
import com.cyberlap.btprint.ui.components.rememberReducedMotion
import com.cyberlap.btprint.ui.theme.IOrderDimens
import com.cyberlap.btprint.ui.theme.IOrderShapes
import com.cyberlap.btprint.ui.theme.IOrderTheme

/** Callbacks for all user interactions inside the printer picker bottom sheet. */
data class PrinterPickerActions(
    val onDismiss: () -> Unit,
    val onSelectPrinter: (PickerDeviceRow) -> Unit,
    val onRenamePrinter: (mac: String, newName: String) -> Unit,
    val onPairNewPrinter: () -> Unit,
    val onRequestPermission: () -> Unit,
)

/**
 * Full-height Compose modal bottom sheet for choosing and locally renaming paired printers.
 * Matches design_handoff_iorder_print Section 2 and screens/02-*.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PrinterPickerModal(
    state: PrinterPickerUiState,
    actions: PrinterPickerActions,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var renamingMac by rememberSaveable { mutableStateOf<String?>(null) }
    var renameDraft by rememberSaveable { mutableStateOf("") }

    fun commitRenameAndClose() {
        val activeMac = renamingMac ?: return
        val target = state.findRow(activeMac)
        val resolved = CustomPrinterNames.resolveRenameDraft(renameDraft, target?.originalName)
        actions.onRenamePrinter(activeMac, resolved)
        renamingMac = null
    }

    ModalBottomSheet(
        onDismissRequest = {
            if (renamingMac != null) commitRenameAndClose()
            actions.onDismiss()
        },
        sheetState = sheetState,
        shape = IOrderShapes.bottomSheet,
        containerColor = IOrderTheme.colors.surface,
        contentColor = IOrderTheme.colors.text,
        scrimColor = IOrderTheme.colors.scrim,
        dragHandle = null,
    ) {
        PrinterPickerContent(
            state = state,
            actions = actions,
            renamingMac = renamingMac,
            renameDraft = renameDraft,
            onToggleRename = { row ->
                if (renamingMac == row.mac) {
                    commitRenameAndClose()
                } else {
                    if (renamingMac != null) commitRenameAndClose()
                    renamingMac = row.mac
                    renameDraft = row.customName ?: row.originalName.orEmpty()
                }
            },
            onDraftChange = { renameDraft = it.take(CustomPrinterNames.MAX_NAME_LENGTH) },
            onCommitRename = { commitRenameAndClose() },
            modifier = Modifier
                .navigationBarsPadding()
                .imePadding(),
        )
    }
}

/**
 * Inner sheet content separated from [ModalBottomSheet] so it can be rendered directly in
 * previews and Robolectric screenshot tests.
 */
@Composable
fun PrinterPickerContent(
    state: PrinterPickerUiState,
    actions: PrinterPickerActions,
    modifier: Modifier = Modifier,
    initialRenamingMac: String? = null,
    initialOthersExpanded: Boolean = false,
) {
    var renamingMac by rememberSaveable(initialRenamingMac) { mutableStateOf(initialRenamingMac) }
    var renameDraft by rememberSaveable(initialRenamingMac) {
        mutableStateOf(
            initialRenamingMac?.let { mac ->
                val target = state.findRow(mac)
                target?.customName ?: target?.originalName.orEmpty()
            }.orEmpty(),
        )
    }

    fun commitRenameAndClose() {
        val activeMac = renamingMac ?: return
        val target = state.findRow(activeMac)
        val resolved = CustomPrinterNames.resolveRenameDraft(renameDraft, target?.originalName)
        actions.onRenamePrinter(activeMac, resolved)
        renamingMac = null
    }

    PrinterPickerContent(
        state = state,
        actions = actions,
        renamingMac = renamingMac,
        renameDraft = renameDraft,
        onToggleRename = { row ->
            if (renamingMac == row.mac) {
                commitRenameAndClose()
            } else {
                if (renamingMac != null) commitRenameAndClose()
                renamingMac = row.mac
                renameDraft = row.customName ?: row.originalName.orEmpty()
            }
        },
        onDraftChange = { renameDraft = it.take(CustomPrinterNames.MAX_NAME_LENGTH) },
        onCommitRename = { commitRenameAndClose() },
        modifier = modifier,
        initialOthersExpanded = initialOthersExpanded,
    )
}

@Composable
private fun PrinterPickerContent(
    state: PrinterPickerUiState,
    actions: PrinterPickerActions,
    renamingMac: String?,
    renameDraft: String,
    onToggleRename: (PickerDeviceRow) -> Unit,
    onDraftChange: (String) -> Unit,
    onCommitRename: () -> Unit,
    modifier: Modifier = Modifier,
    initialOthersExpanded: Boolean = false,
) {
    val colors = IOrderTheme.colors
    var othersExpanded by rememberSaveable(initialOthersExpanded) { mutableStateOf(initialOthersExpanded) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface, IOrderShapes.bottomSheet)
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 24.dp),
    ) {
        // Sheet header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = stringResource(R.string.ds_action_choose),
                style = IOrderTheme.typography.sheetTitle,
                color = colors.text,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            IconButton(
                onClick = {
                    if (renamingMac != null) onCommitRename()
                    actions.onDismiss()
                },
                modifier = Modifier.size(IOrderDimens.touchMin),
            ) {
                Icon(
                    imageVector = IOrderIcons.Close,
                    contentDescription = stringResource(R.string.ds_close),
                    tint = colors.text,
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        // Optional notice banner
        if (state.notice != null) {
            Spacer(Modifier.height(12.dp))
            val noticeRes = when (state.notice) {
                PickerNotice.NEED_PERMISSION -> R.string.need_permission
                PickerNotice.BLUETOOTH_OFF -> R.string.err_bluetooth_off
                PickerNotice.NO_BONDED -> R.string.no_bonded
                PickerNotice.NONE_LIKELY -> R.string.picker_none_likely
            }
            Text(
                text = stringResource(noticeRes),
                style = IOrderTheme.typography.body,
                color = colors.textMuted,
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.notice == PickerNotice.NEED_PERMISSION) {
                Spacer(Modifier.height(12.dp))
                PrimaryButton(
                    text = stringResource(R.string.ds_action_allow),
                    onClick = actions.onRequestPermission,
                )
            }
        }

        // Just-paired devices (when returning from Bluetooth settings)
        if (state.justPaired.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            SectionLabel(text = stringResource(R.string.picker_new))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.justPaired.forEach { row ->
                    PrinterDeviceCard(
                        row = row,
                        isRenaming = renamingMac == row.mac,
                        draft = if (renamingMac == row.mac) renameDraft else "",
                        onDraftChange = onDraftChange,
                        onSelect = {
                            if (renamingMac != null) onCommitRename()
                            actions.onSelectPrinter(row)
                        },
                        onToggleRename = { onToggleRename(row) },
                        onCommitRename = onCommitRename,
                    )
                }
            }
        }

        // Paired printers list
        if (state.printers.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.printers.forEach { row ->
                    PrinterDeviceCard(
                        row = row,
                        isRenaming = renamingMac == row.mac,
                        draft = if (renamingMac == row.mac) renameDraft else "",
                        onDraftChange = onDraftChange,
                        onSelect = {
                            if (renamingMac != null) onCommitRename()
                            actions.onSelectPrinter(row)
                        },
                        onToggleRename = { onToggleRename(row) },
                        onCommitRename = onCommitRename,
                    )
                }
            }
        }

        // "Pair new printer" stays right below the printers and above the other devices.
        if (state.hasPermission) {
            Spacer(Modifier.height(12.dp))
            SecondaryButton(
                text = stringResource(R.string.ds_action_pair),
                onClick = {
                    if (renamingMac != null) onCommitRename()
                    actions.onPairNewPrinter()
                },
                leadingIcon = IOrderIcons.Plus,
                minHeight = IOrderDimens.mainButtonHeight,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Other paired devices: collapsed by default behind "Não achou a impressora?" with real count,
        // or shown immediately when no likely printer was found.
        if (state.others.isNotEmpty()) {
            if (state.showOthersByDefault) {
                Spacer(Modifier.height(16.dp))
                SectionLabel(text = stringResource(R.string.picker_paired))
                Column {
                    state.others.forEachIndexed { index, row ->
                        if (index > 0) IOrderDivider()
                        OtherDeviceRow(
                            row = row,
                            onClick = {
                                if (renamingMac != null) onCommitRename()
                                actions.onSelectPrinter(row)
                            },
                        )
                    }
                }
            } else {
                Spacer(Modifier.height(16.dp))
                IOrderDivider()
                OthersExpanderHeader(
                    count = state.others.size,
                    expanded = othersExpanded,
                    onToggle = { othersExpanded = !othersExpanded },
                )
                if (othersExpanded) {
                    Column {
                        state.others.forEach { row ->
                            IOrderDivider()
                            OtherDeviceRow(
                                row = row,
                                onClick = {
                                    if (renamingMac != null) onCommitRename()
                                    actions.onSelectPrinter(row)
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PrinterDeviceCard(
    row: PickerDeviceRow,
    isRenaming: Boolean,
    draft: String,
    onDraftChange: (String) -> Unit,
    onSelect: () -> Unit,
    onToggleRename: () -> Unit,
    onCommitRename: () -> Unit,
) {
    val colors = IOrderTheme.colors
    val stackActions = LocalDensity.current.fontScale >= 1.5f
    val borderStroke = if (row.isSelected) {
        BorderStroke(1.5.dp, colors.primary)
    } else {
        BorderStroke(IOrderDimens.borderWidth, colors.borderStrong)
    }
    val background = if (row.isSelected) colors.primaryTint else colors.surface
    val statusPrefix = stringResource(
        if (row.isSelected) R.string.ds_picker_in_use else R.string.ds_picker_tap,
    )
    val subtitleText = "$statusPrefix · ${row.mac}"
    val renameLabel = stringResource(if (isRenaming) R.string.ds_picker_done else R.string.ds_picker_rename)
    val renameStateDesc = stringResource(if (isRenaming) R.string.state_expanded else R.string.state_collapsed)
    val unnamedLabel = stringResource(R.string.picker_unnamed)
    val originalPlaceholder = PrinterPickerLogic.displayName(row.originalName, unnamedLabel)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(IOrderShapes.control)
            .background(background)
            .border(borderStroke, IOrderShapes.control),
    ) {
        if (stackActions) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 4.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 52.dp)
                        .clickable(role = Role.Button, onClick = onSelect)
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = if (row.isLikelyPrinter) IOrderIcons.Printer else IOrderIcons.Bluetooth,
                        contentDescription = null,
                        tint = colors.text,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = row.displayName,
                            style = IOrderTheme.typography.rowTitle,
                            color = colors.text,
                        )
                        Text(
                            text = subtitleText,
                            style = IOrderTheme.typography.tabularCaption,
                            color = colors.textMuted,
                        )
                    }
                }
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    TextActionButton(
                        text = renameLabel,
                        onClick = onToggleRename,
                        modifier = Modifier.semantics { stateDescription = renameStateDesc },
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 52.dp)
                        .clickable(role = Role.Button, onClick = onSelect),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = if (row.isLikelyPrinter) IOrderIcons.Printer else IOrderIcons.Bluetooth,
                        contentDescription = null,
                        tint = colors.text,
                        modifier = Modifier.size(24.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = row.displayName,
                            style = IOrderTheme.typography.rowTitle,
                            color = colors.text,
                        )
                        Text(
                            text = subtitleText,
                            style = IOrderTheme.typography.tabularCaption,
                            color = colors.textMuted,
                        )
                    }
                }
                TextActionButton(
                    text = renameLabel,
                    onClick = onToggleRename,
                    modifier = Modifier.semantics { stateDescription = renameStateDesc },
                )
            }
        }

        if (isRenaming) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.ds_picker_name_label),
                    style = IOrderTheme.typography.secondLine,
                    color = colors.textMuted,
                )
                OutlinedTextField(
                    value = draft,
                    onValueChange = onDraftChange,
                    placeholder = {
                        Text(
                            text = originalPlaceholder,
                            style = IOrderTheme.typography.mainButton,
                            color = colors.textMuted,
                        )
                    },
                    singleLine = true,
                    textStyle = IOrderTheme.typography.mainButton.copy(color = colors.text),
                    shape = IOrderShapes.control,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.surface,
                        unfocusedContainerColor = colors.surface,
                        focusedBorderColor = colors.focus,
                        unfocusedBorderColor = colors.borderStrong,
                        cursorColor = colors.primary,
                    ),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { onCommitRename() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = IOrderDimens.mainButtonHeight),
                )
            }
        }
    }
}

@Composable
private fun OthersExpanderHeader(
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val colors = IOrderTheme.colors
    val reducedMotion = rememberReducedMotion()
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reducedMotion) snap() else tween(durationMillis = 180),
        label = "othersChevronRotation",
    )
    val stateDesc = stringResource(if (expanded) R.string.state_expanded else R.string.state_collapsed)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(role = Role.Button, onClick = onToggle)
            .semantics { stateDescription = stateDesc }
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = stringResource(R.string.ds_picker_not_found),
                style = IOrderTheme.typography.rowTitle,
                color = colors.text,
            )
            Text(
                text = stringResource(R.string.ds_picker_others, count),
                style = IOrderTheme.typography.secondLine,
                color = colors.textMuted,
            )
        }
        Icon(
            imageVector = IOrderIcons.ChevronDown,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier
                .size(20.dp)
                .rotate(if (reducedMotion) (if (expanded) 180f else 0f) else rotation),
        )
    }
}

@Composable
private fun OtherDeviceRow(
    row: PickerDeviceRow,
    onClick: () -> Unit,
) {
    val colors = IOrderTheme.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            imageVector = IOrderIcons.Bluetooth,
            contentDescription = null,
            tint = colors.textMuted,
            modifier = Modifier.size(20.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = row.displayName,
                style = IOrderTheme.typography.rowTitle,
                color = colors.text,
            )
            Text(
                text = row.mac,
                style = IOrderTheme.typography.tabularCaption,
                color = colors.textMuted,
            )
        }
    }
}
