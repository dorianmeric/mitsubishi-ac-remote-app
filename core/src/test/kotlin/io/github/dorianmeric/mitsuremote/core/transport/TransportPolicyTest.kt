package io.github.dorianmeric.mitsuremote.core.transport

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class TransportPolicyTest {

    private val both = TransportAvailability(builtInIr = true, usbDongle = true)
    private val builtInOnly = TransportAvailability(builtInIr = true, usbDongle = false)
    private val usbOnly = TransportAvailability(builtInIr = false, usbDongle = true)
    private val none = TransportAvailability(builtInIr = false, usbDongle = false)

    @Test
    fun autoPrefersUsbDongle() {
        assertEquals(TransportKind.USB_DONGLE, TransportPolicy.choose(TransportPreference.AUTO, both))
        assertEquals(TransportKind.USB_DONGLE, TransportPolicy.choose(TransportPreference.AUTO, usbOnly))
    }

    @Test
    fun autoFallsBackToBuiltInEmitter() {
        assertEquals(TransportKind.BUILT_IN_IR, TransportPolicy.choose(TransportPreference.AUTO, builtInOnly))
    }

    @Test
    fun autoReturnsNullWithoutHardware() {
        assertNull(TransportPolicy.choose(TransportPreference.AUTO, none))
    }

    @Test
    fun explicitPreferenceIsHonoured() {
        assertEquals(TransportKind.BUILT_IN_IR, TransportPolicy.choose(TransportPreference.BUILT_IN_IR, both))
        assertEquals(TransportKind.USB_DONGLE, TransportPolicy.choose(TransportPreference.USB_DONGLE, both))
    }

    @Test
    fun explicitPreferenceFallsBack() {
        assertEquals(
            TransportKind.BUILT_IN_IR,
            TransportPolicy.choose(TransportPreference.USB_DONGLE, builtInOnly),
        )
        assertEquals(
            TransportKind.USB_DONGLE,
            TransportPolicy.choose(TransportPreference.BUILT_IN_IR, usbOnly),
        )
    }

    @Test
    fun noHardwareMeansNoTransport() {
        assertNull(TransportPolicy.choose(TransportPreference.USB_DONGLE, none))
        assertNull(TransportPolicy.choose(TransportPreference.BUILT_IN_IR, none))
    }
}
