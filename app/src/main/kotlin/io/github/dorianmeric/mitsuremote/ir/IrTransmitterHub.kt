package io.github.dorianmeric.mitsuremote.ir

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.os.Build
import io.github.dorianmeric.mitsuremote.core.transport.TransportAvailability
import io.github.dorianmeric.mitsuremote.core.transport.TransportKind
import io.github.dorianmeric.mitsuremote.core.transport.TransportPolicy
import io.github.dorianmeric.mitsuremote.core.transport.TransportPreference

/**
 * Owns the available transports and does the selection for each transmission.
 *
 * The hub is deliberately dumb about *why* a transmission failed: the UI decides whether
 * to surface the error or to silently retry.
 */
class IrTransmitterHub(context: Context) {

    private val builtIn = BuiltInIrTransmitter(context)
    private val usbDongle = UsbIrDongle(context)

    var preference: TransportPreference = TransportPreference.AUTO

    val availability: TransportAvailability
        get() = TransportAvailability(
            builtInIr = builtIn.available,
            usbDongle = usbDongle.available,
        )

    val usbState: UsbDongleState get() = usbDongle.state

    fun refreshUsb() = usbDongle.refresh()

    fun openUsb() = usbDongle.open()

    fun requestUsbPermission(context: Context, device: UsbDevice) {
        val intent = Intent(UsbIrDongle.ACTION_USB_PERMISSION).apply { setPackage(context.packageName) }
        val flags = if (Build.VERSION.SDK_INT >= 31) {
            android.app.PendingIntent.FLAG_MUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            android.app.PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pending = android.app.PendingIntent.getBroadcast(context, 0, intent, flags)
        usbDongle.requestPermission(device, pending)
    }

    fun closeUsb() = usbDongle.close()

    /** Picks the transport for the current preference and availability. */
    fun chooseTransport(): TransportKind? =
        TransportPolicy.choose(preference, availability)

    /**
     * Sends [pattern] through the best available transport.
     *
     * Blocking; call from an IO dispatcher.
     */
    fun transmit(pattern: IntArray): TransmitOutcome = when (chooseTransport()) {
        TransportKind.USB_DONGLE -> usbDongle.transmit(pattern)
        TransportKind.BUILT_IN_IR -> builtIn.transmit(pattern)
        null -> TransmitOutcome(false, "none", "no IR transmitter available")
    }

    /** USB attach/detach receiver; caller must register/unregister it. */
    fun attachReceiver(): android.content.BroadcastReceiver =
        object : android.content.BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                refreshUsb()
            }
        }

    fun usbAttachFilter(): IntentFilter =
        IntentFilter().apply {
            addAction("android.hardware.usb.action.USB_DEVICE_ATTACHED")
            addAction("android.hardware.usb.action.USB_DEVICE_DETACHED")
            addAction(UsbIrDongle.ACTION_USB_PERMISSION)
        }
}
