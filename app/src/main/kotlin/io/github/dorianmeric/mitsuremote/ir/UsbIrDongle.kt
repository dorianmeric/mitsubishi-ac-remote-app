package io.github.dorianmeric.mitsuremote.ir

import android.content.Context
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.SystemClock
import io.github.dorianmeric.mitsuremote.core.usb.TiqiaaWireProtocol

/** What the USB side currently looks like, for the UI banner. */
sealed class UsbDongleState {
    data object NoDevice : UsbDongleState()
    data class NeedsPermission(val device: UsbDevice) : UsbDongleState()
    data class Ready(val deviceName: String) : UsbDongleState()
    data class Failed(val message: String) : UsbDongleState()
}

/**
 * USB IR dongle transport (Tiqiaa / ZaZa / Tview family).
 *
 * Discovery is a plain VID/PID match, permission is granted with a `PendingIntent` the
 * caller supplies (mutable on Android 12+), and the payload framing lives in
 * [TiqiaaWireProtocol] so it can be unit tested off-device.
 */
class UsbIrDongle(private val context: Context) : RawTransmitter {

    private val usbManager: UsbManager? =
        context.getSystemService(Context.USB_SERVICE) as? UsbManager

    private var connection: UsbDeviceConnection? = null
    private var outEndpoint: UsbEndpoint? = null
    private var inEndpoint: UsbEndpoint? = null
    private var claimedInterface: UsbInterface? = null
    private var wire: TiqiaaWireProtocol? = null

    var state: UsbDongleState = UsbDongleState.NoDevice
        private set

    override val name: String = "USB IR dongle"

    override val available: Boolean
        get() = state is UsbDongleState.Ready && connection != null

    /** Locates the first attached dongle that matches the supported ids. */
    fun findDevice(): UsbDevice? = usbManager
        ?.deviceList
        ?.values
        ?.firstOrNull { TiqiaaWireProtocol.isSupportedDevice(it.vendorId, it.productId) }

    fun hasPermission(device: UsbDevice): Boolean = usbManager?.hasPermission(device) == true

    fun requestPermission(device: UsbDevice, pendingIntent: android.app.PendingIntent) {
        usbManager?.requestPermission(device, pendingIntent)
    }

    /** Re-scans the bus. Does not open the device; call [open] for that. */
    fun refresh(): UsbDongleState {
        val device = findDevice()
        state = when {
            device == null -> UsbDongleState.NoDevice
            hasPermission(device) -> UsbDongleState.Ready(describe(device))
            else -> UsbDongleState.NeedsPermission(device)
        }
        return state
    }

    /**
     * Opens, claims and handshakes the dongle. Blocking; call from an IO dispatcher.
     *
     * Returns [UsbDongleState.NeedsPermission] (and does not throw) when Android still has
     * to ask the user. The caller is expected to have [refresh]ed first so it knows which
     * device to ask about.
     */
    fun open(): UsbDongleState {
        close()
        val manager = usbManager ?: run {
            state = UsbDongleState.Failed("No USB host support")
            return state
        }
        val device = findDevice() ?: run {
            state = UsbDongleState.NoDevice
            return state
        }
        if (!manager.hasPermission(device)) {
            state = UsbDongleState.NeedsPermission(device)
            return state
        }
        val openConnection = manager.openDevice(device) ?: run {
            state = UsbDongleState.Failed("Could not open ${describe(device)}")
            return state
        }

        val iface = findBulkInterface(device)
        if (iface == null) {
            openConnection.close()
            state = UsbDongleState.Failed("No bulk interface on ${describe(device)}")
            return state
        }
        if (!openConnection.claimInterface(iface, true)) {
            openConnection.close()
            state = UsbDongleState.Failed("Could not claim interface")
            return state
        }

        val out = findEndpoint(iface, UsbConstants.USB_DIR_OUT)
        val input = findEndpoint(iface, UsbConstants.USB_DIR_IN)
        if (out == null || input == null) {
            openConnection.releaseInterface(iface)
            openConnection.close()
            state = UsbDongleState.Failed("Dongle has no bulk IN/OUT pair")
            return state
        }

        connection = openConnection
        claimedInterface = iface
        outEndpoint = out
        inEndpoint = input

        val freshWire = TiqiaaWireProtocol()
        wire = freshWire

        drain(input, openConnection, maxMillis = 60L)
        val handshake = freshWire.handshakeFrame()
        val written = openConnection.bulkTransfer(out, handshake, handshake.size, TRANSFER_TIMEOUT_MS)
        if (written != handshake.size) {
            close()
            state = UsbDongleState.Failed("Handshake failed (rc=$written)")
            return state
        }
        drain(input, openConnection, maxMillis = 120L)

        state = UsbDongleState.Ready(describe(device))
        return state
    }

    override fun transmit(pattern: IntArray): TransmitOutcome {
        val manager = connection
        val out = outEndpoint
        val input = inEndpoint
        val protocol = wire
        if (manager == null || out == null || input == null || protocol == null) {
            return TransmitOutcome(false, name, "dongle not open")
        }
        if (pattern.isEmpty()) {
            return TransmitOutcome(false, name, "empty pattern")
        }

        val frames = try {
            protocol.encode(pattern)
        } catch (t: Throwable) {
            return TransmitOutcome(false, name, "could not encode: ${t.message}")
        }

        return try {
            for (frame in frames) {
                val rc = manager.bulkTransfer(out, frame, frame.size, TRANSFER_TIMEOUT_MS)
                if (rc != frame.size) {
                    return TransmitOutcome(false, name, "USB write failed (rc=$rc)")
                }
            }
            SystemClock.sleep(protocol.postTransmitDelayMs(pattern))
            drain(input, manager, maxMillis = 200L)
            TransmitOutcome(ok = true, transport = name)
        } catch (t: Throwable) {
            TransmitOutcome(false, name, t.message ?: t.javaClass.simpleName)
        }
    }

    override fun close() {
        val active = connection
        val iface = claimedInterface
        if (active != null && iface != null) {
            runCatching { active.releaseInterface(iface) }
        }
        runCatching { active?.close() }
        connection = null
        claimedInterface = null
        outEndpoint = null
        inEndpoint = null
        wire = null
        if (state is UsbDongleState.Ready) state = UsbDongleState.NoDevice
    }

    private fun drain(input: UsbEndpoint, connection: UsbDeviceConnection, maxMillis: Long) {
        val buffer = ByteArray(input.maxPacketSize.coerceAtLeast(64))
        val deadline = SystemClock.uptimeMillis() + maxMillis
        while (SystemClock.uptimeMillis() < deadline) {
            val read = runCatching {
                connection.bulkTransfer(input, buffer, buffer.size, DRAIN_TIMEOUT_MS)
            }.getOrDefault(-1)
            if (read <= 0) return
        }
    }

    private fun findBulkInterface(device: UsbDevice): UsbInterface? {
        for (index in 0 until device.interfaceCount) {
            val iface = device.getInterface(index)
            val hasOut = findEndpoint(iface, UsbConstants.USB_DIR_OUT) != null
            val hasIn = findEndpoint(iface, UsbConstants.USB_DIR_IN) != null
            if (hasOut && hasIn) return iface
        }
        return null
    }

    private fun findEndpoint(iface: UsbInterface, direction: Int): UsbEndpoint? {
        for (index in 0 until iface.endpointCount) {
            val endpoint = iface.getEndpoint(index)
            if (endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                endpoint.direction == direction
            ) {
                return endpoint
            }
        }
        return null
    }

    private fun describe(device: UsbDevice): String =
        String.format("%04X:%04X", device.vendorId, device.productId)

    companion object {
        const val ACTION_USB_PERMISSION = "io.github.dorianmeric.mitsuremote.USB_PERMISSION"
        const val TRANSFER_TIMEOUT_MS = 400
        private const val DRAIN_TIMEOUT_MS = 20
    }
}
