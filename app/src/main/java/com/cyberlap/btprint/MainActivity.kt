package com.cyberlap.btprint

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.isVisible
import androidx.lifecycle.lifecycleScope
import com.cyberlap.btprint.bt.BtPrinter
import com.cyberlap.btprint.databinding.ActivityMainBinding
import com.cyberlap.btprint.print.JobRunnerService
import com.cyberlap.btprint.print.PrintFailure
import com.cyberlap.btprint.print.PrintPipeline
import com.cyberlap.btprint.text.TestReceipt
import com.cyberlap.btprint.text.TextRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var b: ActivityMainBinding
    private lateinit var prefs: Prefs
    private var batteryAfterPermission = false
    private var pairedBefore: Set<String>? = null

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        // Only Bluetooth is required; refusing notifications is not an error here.
        if (!BtPrinter.hasPermission(this)) Toast.makeText(this, R.string.need_permission, Toast.LENGTH_LONG).show()
        else if (batteryAfterPermission && prefs.alwaysReady) requestBatteryExemption()
        batteryAfterPermission = false
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        b = ActivityMainBinding.inflate(layoutInflater)
        setContentView(b.root)
        b.version.text = getString(R.string.version_label, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE)
        pairedBefore = savedInstanceState?.getStringArray(STATE_PAIRED_BEFORE)?.toSet()
        prefs = Prefs(this)
        AppLog.init(this)
        AppLog.i("Main", "opened; printer=${prefs.printerMac} paper=${prefs.paperMm} raster=${prefs.rasterMode} slow=${prefs.slowMode} feed=${prefs.feedLines} cut=${prefs.autoCut}")
        ensurePermission()
        bindSettings()
        val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
        AppLog.i("Main", "batteryOptIgnored=${pm.isIgnoringBatteryOptimizations(packageName)} alwaysReady=${prefs.alwaysReady} device=${Build.MANUFACTURER} ${Build.MODEL} android=${Build.VERSION.RELEASE}")

        b.btnChoose.setOnClickListener { choosePrinter() }
        supportFragmentManager.setFragmentResultListener(PrinterPickerSheet.RESULT_CHOSEN, this) { _, _ ->
            prefs.lastError = null
            refreshPrinterLabel()
            b.status.setText(R.string.status_chosen)
        }
        b.btnPair.setOnClickListener {
            pairedBefore = PrinterPickerSheet.snapshotPairedBefore(this)
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
        b.btnEnableService.setOnClickListener {
            try { startActivity(Intent(Settings.ACTION_PRINT_SETTINGS)) }
            catch (_: Exception) { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }
        b.btnLog.setOnClickListener { startActivity(Intent(this, LogActivity::class.java)) }
        b.btnAutoStart.setOnClickListener {
            Toast.makeText(this, R.string.autostart_hint, Toast.LENGTH_LONG).show()
            val opened = AutoStart.open(this)
            if (!opened) Toast.makeText(this, R.string.autostart_fallback, Toast.LENGTH_LONG).show()
            requestBatteryExemption()
        }
        b.btnTest.setOnClickListener { printTestReceipt() }
        b.btnAdvanced.setOnClickListener {
            val show = b.advanced.visibility != View.VISIBLE
            b.advanced.visibility = if (show) View.VISIBLE else View.GONE
            b.btnAdvanced.setText(if (show) R.string.advanced_hide else R.string.advanced_show)
        }
    }

    private fun ensurePermission() {
        val wanted = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 31 && !BtPrinter.hasPermission(this)) {
            wanted += Manifest.permission.BLUETOOTH_CONNECT
            wanted += Manifest.permission.BLUETOOTH_SCAN
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) wanted += Manifest.permission.POST_NOTIFICATIONS
        if (wanted.isNotEmpty()) permLauncher.launch(wanted.toTypedArray())
    }

    @SuppressLint("BatteryLife")
    private fun requestBatteryExemption() {
        try {
            val pm = getSystemService(POWER_SERVICE) as android.os.PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                Toast.makeText(this, R.string.battery_hint, Toast.LENGTH_LONG).show()
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                        .setData(android.net.Uri.parse("package:$packageName"))
                )
            }
        } catch (e: Exception) {
            AppLog.e("Main", "battery exemption request failed: ${e.message}")
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pairedBefore?.let { outState.putStringArray(STATE_PAIRED_BEFORE, it.toTypedArray()) }
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        // Also runs right after the permission dialog closes.
        if (prefs.alwaysReady && BtPrinter.hasPermission(this)) JobRunnerService.startReady(this)
    }

    private fun refreshStatus() {
        val error = prefs.lastError
        if (error != null) {
            b.status.text = getString(R.string.status_error, error)
            prefs.lastError = null
        } else {
            b.status.setText(if (prefs.printerMac == null) R.string.status_setup else R.string.status_idle)
        }
    }

    private fun bindSettings() {
        refreshPrinterLabel()
        b.paperGroup.check(if (prefs.paperMm <= 58) R.id.paper58 else R.id.paper80)
        b.paperGroup.addOnButtonCheckedListener { _, id, checked ->
            if (checked) prefs.paperMm = if (id == R.id.paper58) 58 else 80
        }
        b.rasterGroup.check(if (prefs.rasterMode == 1) R.id.rasterEsc else R.id.rasterGs)
        b.rasterGroup.addOnButtonCheckedListener { _, id, checked ->
            if (checked) prefs.rasterMode = if (id == R.id.rasterEsc) 1 else 0
        }
        b.darkness.value = prefs.darkness.toFloat()
        b.darkness.addOnChangeListener { _, v, _ -> prefs.darkness = v.toInt() }
        b.margin.value = prefs.marginDots.toFloat()
        b.margin.addOnChangeListener { _, v, _ -> prefs.marginDots = v.toInt() }
        b.feed.value = prefs.feedLines.toFloat()
        b.feed.addOnChangeListener { _, v, _ -> prefs.feedLines = v.toInt() }
        b.swDither.isChecked = prefs.dither
        b.swDither.setOnCheckedChangeListener { _, c -> prefs.dither = c }
        b.swCut.isChecked = prefs.autoCut
        b.swCut.setOnCheckedChangeListener { _, c -> prefs.autoCut = c }
        b.swDrawer.isChecked = prefs.cashDrawer
        b.swDrawer.setOnCheckedChangeListener { _, c -> prefs.cashDrawer = c }
        b.swSlow.isChecked = prefs.slowMode
        b.swSlow.setOnCheckedChangeListener { _, c -> prefs.slowMode = c }
        b.swReady.isChecked = prefs.alwaysReady
        b.swReady.setOnCheckedChangeListener { _, c ->
            prefs.alwaysReady = c
            when {
                !c -> JobRunnerService.stopReady(this)
                !BtPrinter.hasPermission(this) -> { batteryAfterPermission = true; ensurePermission() }
                else -> { JobRunnerService.startReady(this); requestBatteryExemption() }
            }
        }
        b.swKeep.isChecked = prefs.keepConnection
        b.swKeep.setOnCheckedChangeListener { _, c ->
            prefs.keepConnection = c
            if (!c) {
                val appCtx = applicationContext
                BtPrinter.disconnectAsync { !Prefs(appCtx).keepConnection }
            }
        }
        b.swSingle.isChecked = prefs.singleRaster
        b.swSingle.setOnCheckedChangeListener { _, c -> prefs.singleRaster = c }
    }

    private fun refreshPrinterLabel() {
        val mac = prefs.printerMac
        b.btnTest.isVisible = mac != null
        if (mac == null) {
            b.printerName.setText(R.string.no_printer)
            b.printerMac.text = ""
        } else {
            b.printerName.text = PrinterPickerLogic.displayName(prefs.printerName, getString(R.string.picker_unnamed))
            b.printerMac.text = mac
        }
    }

    private fun choosePrinter() {
        if (!BtPrinter.hasPermission(this)) { ensurePermission(); return }
        if (isFinishing || isDestroyed || supportFragmentManager.isStateSaved) return
        supportFragmentManager.executePendingTransactions()
        if (supportFragmentManager.findFragmentByTag(PrinterPickerSheet.TAG) != null) return
        val before = pairedBefore
        pairedBefore = null
        PrinterPickerSheet.newInstance(before).show(supportFragmentManager, PrinterPickerSheet.TAG)
    }

    private fun printTestReceipt() {
        if (prefs.printerMac == null) { choosePrinter(); return }
        setBusy(true)
        lifecycleScope.launch {
            val r = withContext(Dispatchers.IO) {
                runCatching {
                    val bmp = TextRenderer.render(testReceipt(), prefs.dots, TestReceipt.columns(prefs.paperMm))
                    PrintPipeline(this@MainActivity).printBitmaps(listOf(bmp), prefs.dots)
                    bmp.recycle()
                }
            }
            setBusy(false)
            r.onSuccess { b.status.setText(R.string.status_done); AppLog.i("Main", "test print done") }
                .onFailure {
                    b.status.text = getString(R.string.status_error, PrintFailure.message(this@MainActivity, it))
                    AppLog.e("Main", "test print failed", it)
                }
        }
    }

    private fun setBusy(busy: Boolean) {
        b.btnTest.isEnabled = !busy
        if (busy) b.status.setText(R.string.status_printing)
    }

    private fun testReceipt(): String {
        val cols = TestReceipt.columns(prefs.paperMm)
        val now = SimpleDateFormat(getString(R.string.receipt_date_pattern), Locale.US).format(Date())
        fun row(name: Int, price: Int) = TestReceipt.row(getString(name), getString(price), cols)
        return listOf(
            TestReceipt.center(getString(R.string.receipt_brand), cols),
            TestReceipt.center(getString(R.string.receipt_title), cols),
            TestReceipt.rule(cols),
            now,
            getString(R.string.receipt_paper, prefs.paperMm),
            TestReceipt.rule(cols),
            row(R.string.receipt_item_1, R.string.receipt_price_1),
            row(R.string.receipt_item_2, R.string.receipt_price_2),
            row(R.string.receipt_item_3, R.string.receipt_price_3),
            TestReceipt.rule(cols),
            row(R.string.receipt_total, R.string.receipt_total_price),
            TestReceipt.rule(cols),
            getString(R.string.receipt_accents),
            TestReceipt.center(getString(R.string.receipt_thanks), cols),
        ).joinToString("\n")
    }

    companion object {
        private const val STATE_PAIRED_BEFORE = "pairedBefore"
    }
}
