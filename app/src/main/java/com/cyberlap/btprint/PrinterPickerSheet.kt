package com.cyberlap.btprint

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import com.cyberlap.btprint.bt.BtPrinter
import com.cyberlap.btprint.databinding.ItemDeviceBinding
import com.cyberlap.btprint.databinding.SheetPrinterPickerBinding
import com.cyberlap.btprint.print.JobRunnerService
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.divider.MaterialDivider

/** Bottom sheet that lists the paired devices, likely printers first. No Bluetooth scanning. */
class PrinterPickerSheet : BottomSheetDialogFragment() {

    private var b: SheetPrinterPickerBinding? = null
    private var showOthers = false
    /** Addresses that were already paired when "Pair new printer" was tapped; null until then. */
    private var pairedBefore: Set<String>? = null
    private var askedPermission = false
    private var chosen = false
    private var receiverRegistered = false

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val ctx = context ?: return@registerForActivityResult
        if (BtPrinter.hasPermission(ctx) && Prefs(ctx).alwaysReady) {
            JobRunnerService.startReady(ctx)
        }
        render()
    }

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action
            if (action == BluetoothDevice.ACTION_BOND_STATE_CHANGED ||
                action == BluetoothAdapter.ACTION_STATE_CHANGED
            ) {
                // Do not trust intent extras; only re-read live Bluetooth state.
                render()
            }
        }
    }

    override fun getTheme() = R.style.ThemeOverlay_IOrderPrint_Sheet

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOthers = savedInstanceState?.getBoolean(STATE_SHOW_OTHERS) ?: false
        askedPermission = savedInstanceState?.getBoolean(STATE_ASKED_PERMISSION) ?: false
        pairedBefore = if (savedInstanceState != null) {
            savedInstanceState.getStringArray(STATE_PAIRED_BEFORE)?.toSet()
        } else {
            arguments?.getStringArray(ARG_PAIRED_BEFORE)?.toSet()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_SHOW_OTHERS, showOthers)
        outState.putBoolean(STATE_ASKED_PERMISSION, askedPermission)
        pairedBefore?.let { outState.putStringArray(STATE_PAIRED_BEFORE, it.toTypedArray()) }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val binding = SheetPrinterPickerBinding.inflate(inflater, container, false)
        b = binding
        ViewCompat.setAccessibilityHeading(binding.title, true)
        ViewCompat.setAccessibilityHeading(binding.newHeader, true)
        ViewCompat.setAccessibilityHeading(binding.printersHeader, true)
        binding.btnPermission.setOnClickListener { requestBluetoothPermission() }
        binding.btnOthers.setOnClickListener { showOthers = !showOthers; render() }
        binding.btnPairNew.setOnClickListener {
            val ctx = context ?: return@setOnClickListener
            pairedBefore = snapshotPairedBefore(ctx)
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
        return binding.root
    }

    override fun onStart() {
        super.onStart()
        // Open fully: a half-height sheet would hide "Pair new printer" on small screens.
        (dialog as? BottomSheetDialog)?.behavior?.apply {
            skipCollapsed = true
            state = BottomSheetBehavior.STATE_EXPANDED
        }
        if (!receiverRegistered) {
            val ctx = context ?: return
            val filter = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            }
            // Both actions are protected system broadcasts sent by the privileged Bluetooth app
            // (not the core system UID), so Android requires RECEIVER_EXPORTED to deliver them.
            ContextCompat.registerReceiver(ctx, btReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
            receiverRegistered = true
        }
    }

    /** Also runs on return from the Bluetooth settings, so a new pairing shows up. */
    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onStop() {
        if (receiverRegistered) {
            context?.let { ctx -> runCatching { ctx.unregisterReceiver(btReceiver) } }
            receiverRegistered = false
        }
        super.onStop()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        b = null
    }

    private fun requestBluetoothPermission() {
        val ctx = context ?: return
        if (BtPrinter.hasPermission(ctx)) { render(); return }
        if (Build.VERSION.SDK_INT >= 31 &&
            (!askedPermission || shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT))
        ) {
            askedPermission = true
            permLauncher.launch(
                arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN),
            )
        } else {
            val appSettings = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", ctx.packageName, null))
            runCatching { startActivity(appSettings) }
                .onFailure { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
    }

    @SuppressLint("MissingPermission")
    private fun pairedDevices(ctx: Context): List<PairedDevice> = BtPrinter.bondedDevices(ctx).map {
        PairedDevice(it.name, it.address, runCatching { it.bluetoothClass?.deviceClass }.getOrNull())
    }

    private fun render() {
        val b = b ?: return
        val ctx = context ?: return
        val hasPermission = BtPrinter.hasPermission(ctx)
        val saved = Prefs(ctx).printerMac
        val devices = if (hasPermission) pairedDevices(ctx) else emptyList()
        val new = if (hasPermission) {
            pairedBefore?.let { before -> devices.map { it.address }.toSet() - before }.orEmpty()
        } else {
            emptySet()
        }
        val groups = PrinterGuess.group(devices, saved, new)
        val noneLikely = groups.justPaired.isEmpty() && groups.printers.isEmpty()

        val bluetoothOff = hasPermission && runCatching { BtPrinter.adapter(ctx)?.isEnabled == false }.getOrDefault(false)
        val notice = PrinterPickerLogic.notice(hasPermission, bluetoothOff, devices, groups)
        val messageRes = when (notice) {
            PickerNotice.NEED_PERMISSION -> R.string.need_permission
            PickerNotice.BLUETOOTH_OFF -> R.string.err_bluetooth_off
            PickerNotice.NO_BONDED -> R.string.no_bonded
            PickerNotice.NONE_LIKELY -> R.string.picker_none_likely
            null -> null
        }
        b.message.isVisible = messageRes != null
        messageRes?.let { b.message.setText(it) }
        b.btnPermission.isVisible = notice == PickerNotice.NEED_PERMISSION
        b.pairDivider.isVisible = hasPermission
        b.btnPairNew.isVisible = hasPermission

        b.newHeader.isVisible = groups.justPaired.isNotEmpty()
        fill(b.newList, groups.justPaired, saved) { PrinterGuess.isLikelyPrinter(it.name, it.deviceClass) }

        b.printersHeader.isVisible = groups.printers.isNotEmpty() || (noneLikely && devices.isNotEmpty())
        b.printersHeader.setText(if (noneLikely) R.string.picker_paired else R.string.picker_printers)
        fill(b.printerList, groups.printers, saved) { true }

        // With nothing that looks like a printer there is nothing to put first: list everything.
        b.btnOthers.isVisible = !noneLikely && groups.others.isNotEmpty()
        b.btnOthers.text =
            if (showOthers) getString(R.string.picker_hide_others)
            else getString(R.string.picker_show_others, groups.others.size)
        ViewCompat.setStateDescription(
            b.btnOthers,
            getString(if (showOthers) R.string.state_expanded else R.string.state_collapsed),
        )
        b.otherList.isVisible = noneLikely || showOthers
        fill(b.otherList, groups.others, saved) { false }
    }

    private fun fill(
        list: LinearLayout,
        devices: List<PairedDevice>,
        saved: String?,
        isPrinter: (PairedDevice) -> Boolean,
    ) {
        list.removeAllViews()
        devices.forEachIndexed { i, device ->
            if (i > 0) list.addView(MaterialDivider(list.context).apply { dividerInsetStart = dp(56) })
            val row = ItemDeviceBinding.inflate(LayoutInflater.from(list.context), list, false)
            row.icon.setImageResource(if (isPrinter(device)) R.drawable.ic_printer else R.drawable.ic_bluetooth)
            row.name.text = PrinterPickerLogic.displayName(device.name, getString(R.string.picker_unnamed))
            row.address.text = device.address
            row.check.isVisible = device.address == saved
            row.root.isSelected = device.address == saved
            row.root.setOnClickListener { choose(device) }
            list.addView(row.root)
        }
    }

    private fun choose(device: PairedDevice) {
        if (chosen || !isAdded) return
        val ctx = context ?: return
        chosen = true
        val prefs = Prefs(ctx)
        val previousMac = prefs.printerMac
        prefs.printerMac = device.address
        prefs.printerName = device.name
        if (PrinterPickerLogic.shouldDisconnectOnSelect(previousMac, device.address)) {
            val appCtx = ctx.applicationContext
            BtPrinter.disconnectAsync { mac -> Prefs(appCtx).printerMac != mac }
        }
        parentFragmentManager.setFragmentResult(RESULT_CHOSEN, Bundle())
        dismissAllowingStateLoss()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val TAG = "printerPicker"
        const val RESULT_CHOSEN = "printerChosen"
        private const val ARG_PAIRED_BEFORE = "argPairedBefore"
        private const val STATE_SHOW_OTHERS = "showOthers"
        private const val STATE_PAIRED_BEFORE = "pairedBefore"
        private const val STATE_ASKED_PERMISSION = "askedPermission"

        fun newInstance(pairedBefore: Set<String>? = null) = PrinterPickerSheet().apply {
            if (pairedBefore != null) {
                arguments = Bundle().apply {
                    putStringArray(ARG_PAIRED_BEFORE, pairedBefore.toTypedArray())
                }
            }
        }

        fun snapshotPairedBefore(ctx: Context): Set<String>? {
            val hasPermission = BtPrinter.hasPermission(ctx)
            val enabled = runCatching { BtPrinter.adapter(ctx)?.isEnabled == true }.getOrDefault(false)
            return PrinterPickerLogic.snapshotPairedBefore(hasPermission, enabled) {
                BtPrinter.bondedDevices(ctx).map { it.address }.toSet()
            }
        }
    }
}
