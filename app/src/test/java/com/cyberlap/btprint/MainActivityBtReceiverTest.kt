package com.cyberlap.btprint

import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * Verifies MainActivity registers its BluetoothAdapter.ACTION_STATE_CHANGED receiver
 * with Context.RECEIVER_EXPORTED on Android 13+ (SDK 35) so broadcasts from
 * com.android.bluetooth (BLUETOOTH_UID) are not silently dropped.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityBtReceiverTest {

    @Test
    fun registersBluetoothStateReceiverExportedOnAndroid15() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create().start().resume()
        try {
            val activity = controller.get()
            val wrappers = shadowOf(activity.application).registeredReceivers
            val btWrapper = wrappers.firstOrNull { w ->
                w.intentFilter?.hasAction(BluetoothAdapter.ACTION_STATE_CHANGED) == true
            }
            assertNotNull("Expected ACTION_STATE_CHANGED receiver to be registered", btWrapper)
            assertEquals(
                "ACTION_STATE_CHANGED must use RECEIVER_EXPORTED for com.android.bluetooth on API 33+",
                Context.RECEIVER_EXPORTED,
                btWrapper!!.flags and (Context.RECEIVER_EXPORTED or Context.RECEIVER_NOT_EXPORTED),
            )
            // Delivering ACTION_STATE_CHANGED must not throw and should trigger refresh cleanly.
            btWrapper.broadcastReceiver.onReceive(activity, Intent(BluetoothAdapter.ACTION_STATE_CHANGED))
        } finally {
            controller.pause().stop().destroy()
        }
    }
}
