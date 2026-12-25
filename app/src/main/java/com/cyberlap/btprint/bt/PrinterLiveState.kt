package com.cyberlap.btprint.bt

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Active Bluetooth transport phase for the live printer status card. */
enum class PrinterPhase {
    Idle,
    Connecting,
    Printing,
}

/**
 * Process-wide live Bluetooth state observed by the UI.
 * [connectedMac] is non-null only while a healthy RFCOMM socket is genuinely open.
 */
data class PrinterLiveState(
    val phase: PrinterPhase = PrinterPhase.Idle,
    val connectedMac: String? = null,
)

object PrinterLiveStateHolder {
    private val _state = MutableStateFlow(PrinterLiveState())
    val state: StateFlow<PrinterLiveState> = _state.asStateFlow()

    fun setPhase(phase: PrinterPhase) {
        _state.update { it.copy(phase = phase) }
    }

    fun setConnectedMac(mac: String?) {
        _state.update { it.copy(connectedMac = mac) }
    }

    fun update(phase: PrinterPhase, connectedMac: String?) {
        _state.value = PrinterLiveState(phase = phase, connectedMac = connectedMac)
    }

    internal fun resetForTest() {
        _state.value = PrinterLiveState()
    }
}
