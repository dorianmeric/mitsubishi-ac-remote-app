package io.github.dorianmeric.mitsuremote.core.transport

/** Ways an IR pattern can be emitted. */
enum class TransportKind {
    /** The phone's own IR emitter, driven through `ConsumerIrManager`. */
    BUILT_IN_IR,

    /** A Tiqiaa/ZaZa style USB IR dongle. */
    USB_DONGLE,
}

/** User preference for which transport to use. */
enum class TransportPreference {
    AUTO,
    BUILT_IN_IR,
    USB_DONGLE,
}

/** What the device can currently offer. */
data class TransportAvailability(
    val builtInIr: Boolean,
    val usbDongle: Boolean,
) {
    val any: Boolean get() = builtInIr || usbDongle
}

/**
 * Picks the transport for a transmission.
 *
 * `AUTO` prefers the USB dongle (it is usually more powerful and the built-in emitter on
 * phones that still have one is often weak). An explicit preference wins when available,
 * but still falls back to the other transport instead of leaving the user without a way to
 * send anything. Returns `null` when no transport is available at all.
 */
object TransportPolicy {
    fun choose(
        preference: TransportPreference,
        availability: TransportAvailability,
    ): TransportKind? = when (preference) {
        TransportPreference.USB_DONGLE ->
            when {
                availability.usbDongle -> TransportKind.USB_DONGLE
                availability.builtInIr -> TransportKind.BUILT_IN_IR
                else -> null
            }

        TransportPreference.BUILT_IN_IR ->
            when {
                availability.builtInIr -> TransportKind.BUILT_IN_IR
                availability.usbDongle -> TransportKind.USB_DONGLE
                else -> null
            }

        TransportPreference.AUTO ->
            when {
                availability.usbDongle -> TransportKind.USB_DONGLE
                availability.builtInIr -> TransportKind.BUILT_IN_IR
                else -> null
            }
    }
}
