package io.github.dorianmeric.mitsuremote

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import io.github.dorianmeric.mitsuremote.ir.UsbIrDongle
import io.github.dorianmeric.mitsuremote.ui.MitsuAcScreen
import io.github.dorianmeric.mitsuremote.ui.MitsuAcViewModel
import io.github.dorianmeric.mitsuremote.ui.theme.MitsuAcTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MitsuAcViewModel by viewModels()
    private var receiverRegistered = false

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                UsbIrDongle.ACTION_USB_PERMISSION,
                UsbManager.ACTION_USB_DEVICE_ATTACHED,
                -> {
                    viewModel.refreshUsb()
                    viewModel.openUsbIfPermitted()
                }

                UsbManager.ACTION_USB_DEVICE_DETACHED -> viewModel.closeUsb()
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MitsuAcTheme {
                MitsuAcScreen(viewModel)
            }
        }
        registerUsbReceiver()
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshUsb()
        viewModel.openUsbIfPermitted()
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            runCatching { unregisterReceiver(usbReceiver) }
            receiverRegistered = false
        }
        super.onDestroy()
    }

    private fun registerUsbReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(UsbIrDongle.ACTION_USB_PERMISSION)
        }
        // These are system (protected) broadcasts; exported registration is required for
        // the USB attach/attach-permission ones on Android 14+.
        ContextCompat.registerReceiver(this, usbReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        receiverRegistered = true
    }
}
