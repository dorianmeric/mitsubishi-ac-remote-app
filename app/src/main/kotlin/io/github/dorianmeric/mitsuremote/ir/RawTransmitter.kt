package io.github.dorianmeric.mitsuremote.ir

/** Telegram of a single transmission attempt. */
data class TransmitOutcome(
    val ok: Boolean,
    val transport: String,
    val error: String? = null,
)

/**
 * Emits a pre-encoded mark/space pattern.
 *
 * Patterns always start with a mark, alternate mark/space and are expressed in
 * microseconds, exactly as [io.github.dorianmeric.mitsuremote.core.protocol.Mitsubishi136.toPattern]
 * produces them. The carrier frequency is fixed at
 * [io.github.dorianmeric.mitsuremote.core.protocol.Mitsubishi136.CARRIER_HZ].
 */
interface RawTransmitter {
    /** Human readable name used in the UI. */
    val name: String

    /** Whether this transport can transmit right now. */
    val available: Boolean

    /** Sends [pattern]. Blocking; call from an IO dispatcher. */
    fun transmit(pattern: IntArray): TransmitOutcome

    /** Releases any hardware handle. */
    fun close() {}
}
