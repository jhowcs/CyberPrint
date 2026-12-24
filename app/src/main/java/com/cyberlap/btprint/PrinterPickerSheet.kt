package com.cyberlap.btprint

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.ViewCompat
import androidx.core.view.isVisible
import com.cyberlap.btprint.bt.BtPrinter
import com.cyberlap.btprint.databinding.ItemDeviceBinding
import com.cyberlap.btprint.databinding.SheetPrinterPickerBinding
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

    override fun getTheme() = R.style.ThemeOverlay_IOrderPrint_Sheet

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOthers = savedInstanceState?.getBoolean(STATE_SHOW_OTHERS) ?: false
        pairedBefore = savedInstanceState?.getStringArray(STATE_PAIRED_BEFORE)?.toSet()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_SHOW_OTHERS, showOthers)
        pairedBefore?.let { outState.putStringArray(STATE_PAIRED_BEFORE, it.toTypedArray()) }
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        val binding = SheetPrinterPickerBinding.inflate(inflater, container, false)
        b = binding
        ViewCompat.setAccessibilityHeading(binding.title, true)
        ViewCompat.setAccessibilityHeading(binding.newHeader, true)
        ViewCompat.setAccessibilityHeading(binding.printersHeader, true)
        binding.btnOthers.setOnClickListener { showOthers = !showOthers; render() }
        binding.btnPairNew.setOnClickListener {
            pairedBefore = pairedDevices().map { it.address }.toSet()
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
    }

    /** Also runs on return from the Bluetooth settings, so a new pairing shows up. */
    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        b = null
    }

    @SuppressLint("MissingPermission")
    private fun pairedDevices(): List<PairedDevice> = BtPrinter.bondedDevices(requireContext()).map {
        PairedDevice(it.name, it.address, runCatching { it.bluetoothClass?.deviceClass }.getOrNull())
    }

    private fun render() {
        val b = b ?: return
        val saved = Prefs(requireContext()).printerMac
        val devices = pairedDevices()
        val new = pairedBefore?.let { before -> devices.map { it.address }.toSet() - before }.orEmpty()
        val groups = PrinterGuess.group(devices, saved, new)
        val noneLikely = groups.justPaired.isEmpty() && groups.printers.isEmpty()

        val bluetoothOff = runCatching { BtPrinter.adapter(requireContext())?.isEnabled == false }.getOrDefault(false)
        val message = when {
            bluetoothOff -> R.string.err_bluetooth_off
            devices.isEmpty() -> R.string.no_bonded
            noneLikely -> R.string.picker_none_likely
            else -> null
        }
        b.message.isVisible = message != null
        message?.let { b.message.setText(it) }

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
            row.name.text = device.name?.takeIf { it.isNotBlank() } ?: getString(R.string.picker_unnamed)
            row.address.text = device.address
            row.check.isVisible = device.address == saved
            row.root.isSelected = device.address == saved
            row.root.setOnClickListener { choose(device) }
            list.addView(row.root)
        }
    }

    private fun choose(device: PairedDevice) {
        val prefs = Prefs(requireContext())
        prefs.printerMac = device.address
        prefs.printerName = device.name
        BtPrinter.disconnect()
        parentFragmentManager.setFragmentResult(RESULT_CHOSEN, Bundle())
        dismiss()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    companion object {
        const val TAG = "printerPicker"
        const val RESULT_CHOSEN = "printerChosen"
        private const val STATE_SHOW_OTHERS = "showOthers"
        private const val STATE_PAIRED_BEFORE = "pairedBefore"
    }
}
