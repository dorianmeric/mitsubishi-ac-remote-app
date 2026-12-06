package io.github.dorianmeric.mitsuremote.ir

import android.content.Context
import android.hardware.ConsumerIrManager
import io.github.dorianmeric.mitsuremote.core.protocol.Mitsubishi136

/**
 * Drives the phone's own IR emitter through [ConsumerIrManager].
 *
 * Returns [TransmitOutcome] failures instead of throwing, because emitter drivers differ
 * wildly between vendors (some reject long patterns or specific carrier frequencies).
 */
class BuiltInIrTransmitter(context: Context) : RawTransmitter {

    private val irManager: ConsumerIrManager? =
        context.getSystemService(Context.CONSUMER_IR_SERVICE) as? ConsumerIrManager

    override val name: String = "Built-in IR"

    override val available: Boolean
        get() = irManager?.hasIrEmitter() == true

    /** Carriers the emitter claims to support, for diagnostics. */
    fun carrierRange(): List<String> =
        irManager?.carrierFrequencies?.map { "${it.minFrequency}-${it.maxFrequency} Hz" } ?: emptyList()

    override fun transmit(pattern: IntArray): TransmitOutcome {
        val ir = irManager ?: return fail("no ConsumerIrManager on this device")
        if (!ir.hasIrEmitter()) return fail("no IR emitter")
        return try {
            ir.transmit(Mitsubishi136.CARRIER_HZ, pattern)
            TransmitOutcome(ok = true, transport = name)
        } catch (t: Throwable) {
            fail(t.message ?: t.javaClass.simpleName)
        }
    }

    private fun fail(reason: String) = TransmitOutcome(ok = false, transport = name, error = reason)
}
