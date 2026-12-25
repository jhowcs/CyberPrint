package com.cyberlap.btprint

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.print.PrintManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.lifecycleScope
import com.cyberlap.btprint.bt.BtPrinter
import com.cyberlap.btprint.bt.PrinterLiveStateHolder
import com.cyberlap.btprint.bt.PrinterPhase
import com.cyberlap.btprint.print.BtPrintService
import com.cyberlap.btprint.print.JobRunnerService
import com.cyberlap.btprint.print.PrintFailure
import com.cyberlap.btprint.print.PrintPipeline
import com.cyberlap.btprint.text.TestReceipt
import com.cyberlap.btprint.text.TextRenderer
import com.cyberlap.btprint.ui.androidprint.AndroidPrintActions
import com.cyberlap.btprint.ui.androidprint.AndroidPrintScreen
import com.cyberlap.btprint.ui.home.HomeActions
import com.cyberlap.btprint.ui.home.HomeScreen
import com.cyberlap.btprint.ui.home.HomeUiState
import com.cyberlap.btprint.ui.home.PrinterCardState
import com.cyberlap.btprint.ui.home.resolvePrinterCardState
import com.cyberlap.btprint.ui.picker.PickerDeviceRow
import com.cyberlap.btprint.ui.picker.PrinterPickerActions
import com.cyberlap.btprint.ui.picker.PrinterPickerModal
import com.cyberlap.btprint.ui.picker.buildPrinterPickerUiState
import com.cyberlap.btprint.ui.problems.ProblemsActions
import com.cyberlap.btprint.ui.problems.ProblemsScreen
import com.cyberlap.btprint.ui.settings.AllSettingsActions
import com.cyberlap.btprint.ui.settings.AllSettingsScreen
import com.cyberlap.btprint.ui.theme.IOrderTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private lateinit var settingsStore: SettingsStore
    private var batteryAfterPermission = false
    private var pairedBefore: Set<String>? = null
    private var askedPermissionOnce = false

    private var hasBtPermission by mutableStateOf(true)
    private var bluetoothEnabled by mutableStateOf(true)
    private var printServiceEnabled by mutableStateOf<Boolean?>(null)
    private var showTestQuestion by mutableStateOf(false)
    private var routeStack by mutableStateOf(listOf(MainRoute.Home))
    private var showPrinterPicker by mutableStateOf(false)
    private var bondedDevices by mutableStateOf<List<PairedDevice>>(emptyList())
    private var actionInFlight by mutableStateOf(false)

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refreshSystemState()
        if (!BtPrinter.hasPermission(this)) {
            Toast.makeText(this, R.string.need_permission, Toast.LENGTH_LONG).show()
        } else {
            if (prefs.alwaysReady) {
                JobRunnerService.startReady(this)
                if (batteryAfterPermission) requestBatteryExemption()
            }
        }
        batteryAfterPermission = false
    }

    private val btEnableLauncher = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        refreshSystemState()
    }

    private val btStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val action = intent?.action
            if (action == BluetoothAdapter.ACTION_STATE_CHANGED ||
                action == BluetoothDevice.ACTION_BOND_STATE_CHANGED
            ) {
                refreshSystemState()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        pairedBefore = savedInstanceState?.getStringArray(STATE_PAIRED_BEFORE)?.toSet()
        askedPermissionOnce = savedInstanceState?.getBoolean(STATE_ASKED_PERM) == true
        showTestQuestion = savedInstanceState?.getBoolean(STATE_TEST_QUESTION) == true
        showPrinterPicker = savedInstanceState?.getBoolean(STATE_SHOW_PICKER) == true
        savedInstanceState?.getStringArray(STATE_ROUTE_STACK)?.let { saved ->
            val restored = saved.mapNotNull { name -> MainRoute.entries.firstOrNull { it.name == name } }
            if (restored.isNotEmpty()) routeStack = restored
        }

        settingsStore = SettingsStore.get(this)
        prefs = Prefs(this)
        AppLog.init(this)
        AppLog.i("Main", "opened; printer=${prefs.printerMac} paper=${prefs.paperMm} raster=${prefs.rasterMode} slow=${prefs.slowMode} feed=${prefs.feedLines} cut=${prefs.autoCut}")
        val pm = getSystemService(POWER_SERVICE) as PowerManager
        AppLog.i("Main", "batteryOptIgnored=${pm.isIgnoringBatteryOptimizations(packageName)} alwaysReady=${prefs.alwaysReady} device=${Build.MANUFACTURER} ${Build.MODEL} android=${Build.VERSION.RELEASE}")

        refreshSystemState()
        ensurePermission(fromUserTap = false)

        setContent {
            IOrderTheme {
                val settings by settingsStore.settings.collectAsState()
                val live by PrinterLiveStateHolder.state.collectAsState()
                val cardState = resolvePrinterCardState(
                    hasPermission = hasBtPermission,
                    bluetoothEnabled = bluetoothEnabled,
                    printerMac = settings.printerMac,
                    phase = live.phase,
                    connectedMac = live.connectedMac,
                    hasError = settings.lastError != null && settings.lastErrorIsPrinter,
                )
                val uiState = HomeUiState(
                    cardState = cardState,
                    printerName = settings.printerMac?.let { mac ->
                        settings.displayNameFor(mac, settings.printerName, getString(R.string.picker_unnamed))
                    },
                    printerMac = settings.printerMac,
                    paperMm = settings.paperMm,
                    alwaysReady = settings.alwaysReady,
                    printServiceEnabled = printServiceEnabled,
                    showTestQuestion = showTestQuestion,
                    primaryActionInFlight = actionInFlight,
                    versionName = BuildConfig.VERSION_NAME,
                    versionCode = BuildConfig.VERSION_CODE,
                )

                val testInFlight = actionInFlight || live.phase != PrinterPhase.Idle
                val testButtonLabel = when {
                    live.phase == PrinterPhase.Connecting -> stringResource(R.string.ds_action_connecting)
                    live.phase == PrinterPhase.Printing || actionInFlight -> stringResource(R.string.ds_action_printing)
                    else -> stringResource(R.string.ds_action_test)
                }

                BackHandler(enabled = routeStack.size > 1) {
                    popRoute()
                }

                when (routeStack.last()) {
                    MainRoute.Home -> HomeScreen(
                        state = uiState,
                        actions = HomeActions(
                            onPrimaryAction = { handlePrimaryAction(cardState) },
                            onChangePrinter = { choosePrinter() },
                            onPairNewPrinter = { openBluetoothPairing() },
                            onTestQuestionYes = { showTestQuestion = false },
                            onTestQuestionNo = {
                                showTestQuestion = false
                                pushRoute(MainRoute.Problems)
                            },
                            onSelectPaperMm = { mm -> prefs.paperMm = mm },
                            onToggleAlwaysReady = { enabled -> toggleAlwaysReady(enabled) },
                            onOpenBattery = { openBatteryHelp() },
                            onOpenAndroidPrinting = { pushRoute(MainRoute.AndroidPrint) },
                            onOpenProblems = { pushRoute(MainRoute.Problems) },
                            onOpenAllSettings = { pushRoute(MainRoute.AllSettings) },
                            onOpenLog = { startActivity(Intent(this, LogActivity::class.java)) },
                        ),
                    )
                    MainRoute.Problems -> ProblemsScreen(
                        settings = settings,
                        testInFlight = testInFlight,
                        testButtonLabel = testButtonLabel,
                        actions = ProblemsActions(
                            onBack = { popRoute() },
                            onSetDarkness = { prefs.darkness = it },
                            onSetMargin = { prefs.marginDots = it },
                            onSetFeed = { prefs.feedLines = it },
                            onSetSlowMode = { prefs.slowMode = it },
                            onSetDither = { prefs.dither = it },
                            onTestPrint = { printTestReceipt() },
                            onOpenAllSettings = { pushRoute(MainRoute.AllSettings) },
                        ),
                    )
                    MainRoute.AllSettings -> AllSettingsScreen(
                        settings = settings,
                        testInFlight = testInFlight,
                        testButtonLabel = testButtonLabel,
                        actions = AllSettingsActions(
                            onBack = { popRoute() },
                            onSetDarkness = { prefs.darkness = it },
                            onSetMargin = { prefs.marginDots = it },
                            onSetFeed = { prefs.feedLines = it },
                            onSetDither = { prefs.dither = it },
                            onSetAutoCut = { prefs.autoCut = it },
                            onSetCashDrawer = { prefs.cashDrawer = it },
                            onSetSlowMode = { prefs.slowMode = it },
                            onSetKeepConnection = { keep -> setKeepConnection(keep) },
                            onToggleAlwaysReady = { enabled -> toggleAlwaysReady(enabled) },
                            onSetRasterMode = { prefs.rasterMode = it },
                            onSetSingleRaster = { prefs.singleRaster = it },
                            onTestPrint = { printTestReceipt() },
                        ),
                    )
                    MainRoute.AndroidPrint -> AndroidPrintScreen(
                        printServiceEnabled = printServiceEnabled,
                        actions = AndroidPrintActions(
                            onBack = { popRoute() },
                            onOpenAndroidPrintSettings = { openAndroidPrintSettings() },
                            onOpenAllSettings = { pushRoute(MainRoute.AllSettings) },
                        ),
                    )
                }

                if (showPrinterPicker) {
                    val pickerState = buildPrinterPickerUiState(
                        hasPermission = hasBtPermission,
                        bluetoothOff = hasBtPermission && !bluetoothEnabled,
                        devices = bondedDevices,
                        selectedMac = settings.printerMac,
                        pairedBefore = pairedBefore,
                        customNames = settings.customNames,
                        unnamedLabel = getString(R.string.picker_unnamed),
                    )
                    PrinterPickerModal(
                        state = pickerState,
                        actions = PrinterPickerActions(
                            onDismiss = {
                                showPrinterPicker = false
                                pairedBefore = null
                            },
                            onSelectPrinter = { row -> selectPrinter(row) },
                            onRenamePrinter = { mac, newName -> prefs.setCustomName(mac, newName) },
                            onPairNewPrinter = { openBluetoothPairing() },
                            onRequestPermission = { ensurePermission(fromUserTap = true) },
                        ),
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Both Bluetooth broadcasts are sent by com.android.bluetooth (BLUETOOTH_UID,
        // not SYSTEM_UID), so Android 13+ requires RECEIVER_EXPORTED.
        // btStateReceiver ignores all intent extras and only re-reads live adapter state.
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        }
        ContextCompat.registerReceiver(
            this,
            btStateReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED,
        )
    }

    override fun onStop() {
        try { unregisterReceiver(btStateReceiver) } catch (_: Exception) {}
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        refreshSystemState()
        if (prefs.alwaysReady && BtPrinter.hasPermission(this)) {
            JobRunnerService.startReady(this)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        pairedBefore?.let { outState.putStringArray(STATE_PAIRED_BEFORE, it.toTypedArray()) }
        outState.putBoolean(STATE_ASKED_PERM, askedPermissionOnce)
        outState.putBoolean(STATE_TEST_QUESTION, showTestQuestion)
        outState.putBoolean(STATE_SHOW_PICKER, showPrinterPicker)
        outState.putStringArray(STATE_ROUTE_STACK, routeStack.map { it.name }.toTypedArray())
    }

    private fun pushRoute(route: MainRoute) {
        if (routeStack.lastOrNull() != route) {
            routeStack = routeStack + route
        }
    }

    private fun popRoute() {
        if (routeStack.size > 1) {
            routeStack = routeStack.dropLast(1)
        }
    }

    private fun setKeepConnection(keep: Boolean) {
        prefs.keepConnection = keep
        if (!keep) {
            val appCtx = applicationContext
            BtPrinter.disconnectAsync { !Prefs(appCtx).keepConnection }
        }
    }

    @SuppressLint("MissingPermission")
    private fun refreshSystemState() {
        hasBtPermission = BtPrinter.hasPermission(this)
        bluetoothEnabled = BtPrinter.adapter(this)?.isEnabled == true
        printServiceEnabled = isPrintServiceEnabledOrNull()
        bondedDevices = if (hasBtPermission) {
            BtPrinter.bondedDevices(this).map {
                PairedDevice(it.name, it.address, runCatching { it.bluetoothClass?.deviceClass }.getOrNull())
            }
        } else {
            emptyList()
        }
    }

    private fun isPrintServiceEnabledOrNull(): Boolean? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            try {
                val pm = getSystemService(PRINT_SERVICE) as? PrintManager
                pm?.isPrintServiceEnabled(ComponentName(this, BtPrintService::class.java))
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }

    private fun handlePrimaryAction(cardState: PrinterCardState) {
        when (cardState) {
            PrinterCardState.MissingPermission -> ensurePermission(fromUserTap = true)
            PrinterCardState.BluetoothOff -> requestBluetoothOn()
            PrinterCardState.NoPrinter -> choosePrinter()
            PrinterCardState.Error -> retryConnection()
            is PrinterCardState.Ready -> printTestReceipt()
            is PrinterCardState.Connecting, PrinterCardState.Printing -> Unit
        }
    }

    private fun ensurePermission(fromUserTap: Boolean) {
        val wanted = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 31 && !BtPrinter.hasPermission(this)) {
            if (fromUserTap && askedPermissionOnce &&
                !shouldShowRequestPermissionRationale(Manifest.permission.BLUETOOTH_CONNECT)
            ) {
                openAppSettings()
                return
            }
            wanted += Manifest.permission.BLUETOOTH_CONNECT
            wanted += Manifest.permission.BLUETOOTH_SCAN
        }
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            wanted += Manifest.permission.POST_NOTIFICATIONS
        }
        if (wanted.isNotEmpty()) {
            if (Build.VERSION.SDK_INT >= 31 && Manifest.permission.BLUETOOTH_CONNECT in wanted) {
                askedPermissionOnce = true
            }
            permLauncher.launch(wanted.toTypedArray())
        }
    }

    private fun openAppSettings() {
        try {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", packageName, null)),
            )
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestBluetoothOn() {
        try {
            btEnableLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        }
    }

    private fun openBluetoothPairing() {
        pairedBefore = snapshotPairedBefore()
        startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
    }

    private fun snapshotPairedBefore(): Set<String>? {
        val hasPermission = BtPrinter.hasPermission(this)
        val enabled = runCatching { BtPrinter.adapter(this)?.isEnabled == true }.getOrDefault(false)
        return PrinterPickerLogic.snapshotPairedBefore(hasPermission, enabled) {
            BtPrinter.bondedDevices(this).map { it.address }.toSet()
        }
    }

    private fun openAndroidPrintSettings() {
        try {
            startActivity(Intent(Settings.ACTION_PRINT_SETTINGS))
        } catch (_: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun openBatteryHelp() {
        Toast.makeText(this, R.string.autostart_hint, Toast.LENGTH_LONG).show()
        val opened = AutoStart.open(this)
        if (!opened) Toast.makeText(this, R.string.autostart_fallback, Toast.LENGTH_LONG).show()
        requestBatteryExemption()
    }

    private fun toggleAlwaysReady(enabled: Boolean) {
        prefs.alwaysReady = enabled
        when {
            !enabled -> JobRunnerService.stopReady(this)
            !BtPrinter.hasPermission(this) -> {
                batteryAfterPermission = true
                ensurePermission(fromUserTap = true)
            }
            else -> {
                JobRunnerService.startReady(this)
                requestBatteryExemption()
            }
        }
    }

    @SuppressLint("BatteryLife")
    private fun requestBatteryExemption() {
        try {
            val pm = getSystemService(POWER_SERVICE) as PowerManager
            if (!pm.isIgnoringBatteryOptimizations(packageName)) {
                Toast.makeText(this, R.string.battery_hint, Toast.LENGTH_LONG).show()
                startActivity(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS)
                        .setData(Uri.parse("package:$packageName")),
                )
            }
        } catch (e: Exception) {
            AppLog.e("Main", "battery exemption request failed: ${e.message}")
        }
    }

    private fun choosePrinter() {
        if (!BtPrinter.hasPermission(this)) {
            ensurePermission(fromUserTap = true)
            return
        }
        refreshSystemState()
        showPrinterPicker = true
    }

    private fun selectPrinter(row: PickerDeviceRow) {
        val previousMac = prefs.printerMac
        prefs.printerMac = row.mac
        prefs.printerName = row.originalName
        if (PrinterPickerLogic.shouldClearErrorOnSelect(previousMac, row.mac)) {
            prefs.lastError = null
            showTestQuestion = false
        }
        showPrinterPicker = false
        pairedBefore = null
        if (PrinterPickerLogic.shouldDisconnectOnSelect(previousMac, row.mac)) {
            val appCtx = applicationContext
            BtPrinter.disconnectAsync { mac -> Prefs(appCtx).printerMac != mac }
        }
        refreshSystemState()
    }

    /**
     * Reconnects and verifies the Bluetooth link without sending any bytes.
     * Never reprints an order.
     */
    private fun retryConnection() {
        if (actionInFlight) return
        val mac = prefs.printerMac ?: run { choosePrinter(); return }
        showTestQuestion = false
        actionInFlight = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching { BtPrinter(this@MainActivity).reconnect(mac, prefs.keepConnection) }
                }
                result.onSuccess {
                    prefs.lastError = null
                    AppLog.i("Main", "reconnect ok")
                }.onFailure { err ->
                    val isPrinterErr = PrintFailure.isPrinterUnreachable(err)
                    prefs.setError(PrintFailure.message(this@MainActivity, err), isPrinterFailure = isPrinterErr)
                    if (isPrinterErr) {
                        SummaryEvents.record(this@MainActivity, SummaryEventType.PRINTER_NO_ANSWER)
                    }
                    AppLog.e("Main", "reconnect failed", err)
                }
            } finally {
                actionInFlight = false
                refreshSystemState()
            }
        }
    }

    private fun printTestReceipt() {
        if (actionInFlight) return
        if (prefs.printerMac == null) {
            choosePrinter()
            return
        }
        showTestQuestion = false
        actionInFlight = true
        lifecycleScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val bmp = TextRenderer.render(testReceipt(), prefs.dots, TestReceipt.columns(prefs.paperMm))
                        try {
                            PrintPipeline(this@MainActivity).printBitmaps(listOf(bmp), prefs.dots)
                        } finally {
                            bmp.recycle()
                        }
                    }
                }
                result.onSuccess { outcome ->
                    prefs.lastError = null
                    showTestQuestion = true
                    SummaryEvents.recordSendSuccess(
                        ctx = this@MainActivity,
                        isTest = true,
                        reusedConnection = outcome.reusedConnection,
                        connectDurationMs = outcome.connectDurationMs,
                    )
                    AppLog.i("Main", "test print done")
                }.onFailure { err ->
                    val isPrinterErr = PrintFailure.isPrinterUnreachable(err)
                    val msg = PrintFailure.message(this@MainActivity, err)
                    prefs.setError(msg, isPrinterFailure = isPrinterErr)
                    if (isPrinterErr) {
                        SummaryEvents.record(this@MainActivity, SummaryEventType.PRINTER_NO_ANSWER)
                    }
                    if (routeStack.lastOrNull() != MainRoute.Home) {
                        Toast.makeText(this@MainActivity, msg, Toast.LENGTH_LONG).show()
                    }
                    AppLog.e("Main", "test print failed", err)
                }
            } finally {
                actionInFlight = false
                refreshSystemState()
            }
        }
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

    private enum class MainRoute {
        Home,
        AndroidPrint,
        Problems,
        AllSettings,
    }

    companion object {
        private const val STATE_PAIRED_BEFORE = "pairedBefore"
        private const val STATE_ASKED_PERM = "askedPerm"
        private const val STATE_TEST_QUESTION = "testQuestion"
        private const val STATE_SHOW_PICKER = "showPicker"
        private const val STATE_ROUTE_STACK = "routeStack"
    }
}
