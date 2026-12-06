package io.github.dorianmeric.mitsuremote.core.protocol

import io.github.dorianmeric.mitsuremote.core.model.AcMode
import io.github.dorianmeric.mitsuremote.core.model.AcSettings
import io.github.dorianmeric.mitsuremote.core.model.FanSpeed
import io.github.dorianmeric.mitsuremote.core.model.VanePosition

/**
 * Mitsubishi136 infrared protocol (Mitsubishi Electric ducted A/C, remotes such as
 * `001CP T7WE10714` / `PAR-FA32MA`).
 *
 * Reverse-documented in IRremoteESP8266 (`ir_Mitsubishi.h` / `ir_Mitsubishi.cpp`):
 *
 * - 136 bit state, i.e. 17 bytes, sent **LSB-first** (one frame per keypress, no repeats)
 * - 38 kHz carrier, header 3324/1474 us, bit mark 467 us, one 1137 us, zero 351 us
 * - footer mark 467 us, then a ~100 ms gap
 * - byte 5 bit 6 = power, byte 6 bits 0-2 = mode, byte 6 bits 4-7 = temp-16
 * - byte 7 bits 1-2 = fan, byte 7 bits 4-7 = vertical vane
 * - bytes 11-16 are the bitwise complement of bytes 5-10 ("checksum")
 *
 * This object is intentionally free of any platform dependency so it can be reused by
 * the planned iOS port.
 */
object Mitsubishi136 {
    /** Number of bytes in the state frame. */
    const val STATE_LENGTH = 17

    /** IR carrier frequency in Hz. */
    const val CARRIER_HZ = 38_000

    const val HDR_MARK_US = 3324
    const val HDR_SPACE_US = 1474
    const val BIT_MARK_US = 467
    const val ONE_SPACE_US = 1137
    const val ZERO_SPACE_US = 351
    const val FOOTER_MARK_US = 467
    const val GAP_US = 100_000

    /** Temperature stored in the frame is `temperatureC - TEMP_OFFSET`. */
    const val TEMP_OFFSET = 16

    /** Encodable temperature range (the protocol offset would allow 16..31). */
    const val MIN_TEMP_C = AcSettings.MIN_TEMP_C
    const val MAX_TEMP_C = AcSettings.MAX_TEMP_C

    /** Total mark/space entries produced by [toPattern]. */
    const val PATTERN_LENGTH = 2 + STATE_LENGTH * 8 * 2 + 1 + 1

    private const val POWER_BYTE = 5
    private const val MODE_TEMP_BYTE = 6
    private const val FAN_VANE_BYTE = 7

    /** Header bytes 0-4, constant in every known Mitsubishi136 capture. */
    private val FIXED_PREFIX = intArrayOf(0x23, 0xCB, 0x26, 0x21, 0x00)

    /** Byte 8 is constant in every known capture (0x04); bytes 9-10 are always zero. */
    private const val FIXED_BYTE_8 = 0x04

    /** Bit 0 of byte 7 is not part of any field but is always set in captures. */
    private const val FAN_VANE_FLAG = 0x01

    /**
     * Builds the 17 byte state frame for [settings].
     *
     * The returned array always carries a valid checksum.
     */
    fun encode(settings: AcSettings): IntArray {
        val s = settings.normalized()
        val raw = IntArray(STATE_LENGTH)
        FIXED_PREFIX.copyInto(raw, 0)
        raw[POWER_BYTE] = if (s.power) 0x40 else 0x00
        raw[MODE_TEMP_BYTE] = (s.mode.native and 0x07) or
            ((s.temperatureC - TEMP_OFFSET) shl 4)
        raw[FAN_VANE_BYTE] = FAN_VANE_FLAG or
            ((s.fan.native and 0x03) shl 1) or
            ((s.vane.native and 0x0F) shl 4)
        raw[8] = FIXED_BYTE_8
        raw[9] = 0x00
        raw[10] = 0x00
        return withChecksum(raw)
    }

    /**
     * Decodes a 17 byte state frame back into settings.
     *
     * Returns `null` when the frame is malformed, has a bad checksum or carries an
     * unknown mode/vane value.
     */
    fun decode(raw: IntArray): AcSettings? {
        if (raw.size < STATE_LENGTH) return null
        if (!hasValidChecksum(raw)) return null

        val mode = AcMode.fromNative(raw[MODE_TEMP_BYTE] and 0x07) ?: return null
        val vane = VanePosition.fromNative((raw[FAN_VANE_BYTE] shr 4) and 0x0F) ?: return null
        val fan = FanSpeed.fromNative((raw[FAN_VANE_BYTE] shr 1) and 0x03) ?: return null
        val temperature = ((raw[MODE_TEMP_BYTE] shr 4) and 0x0F) + TEMP_OFFSET

        return AcSettings(
            power = (raw[POWER_BYTE] and 0x40) != 0,
            mode = mode,
            temperatureC = temperature.coerceIn(MIN_TEMP_C, MAX_TEMP_C),
            fan = fan,
            vane = vane,
        )
    }

    /** Returns a copy of [raw] with bytes 11-16 recomputed as the complement of 5-10. */
    fun withChecksum(raw: IntArray): IntArray {
        val out = raw.copyOf(STATE_LENGTH)
        for (i in 0 until 6) {
            out[POWER_BYTE + 6 + i] = out[POWER_BYTE + i].inv() and 0xFF
        }
        return out
    }

    /** True when bytes 11-16 are the bitwise complement of bytes 5-10. */
    fun hasValidChecksum(raw: IntArray): Boolean {
        if (raw.size < STATE_LENGTH) return false
        for (i in 0 until 6) {
            if (raw[POWER_BYTE + 6 + i] != (raw[POWER_BYTE + i].inv() and 0xFF)) return false
        }
        return true
    }

    /**
     * Expands a state frame into the mark/space pattern handed to the transmitter.
     *
     * Entries alternate starting with a mark, and the pattern ends with the inter-message
     * gap (a space), which is what both `ConsumerIrManager` and the USB dongle expect.
     *
     * Bits are emitted LSB-first per byte: that is what `sendMitsubishi136()` does in
     * IRremoteESP8266 (`sendGeneric(..., MSBfirst = false)`), and it is the only order in
     * which real captures decode to their documented state.
     */
    fun toPattern(raw: IntArray): IntArray {
        val state = if (raw.size == STATE_LENGTH) raw else withChecksum(raw)
        val pattern = IntArray(PATTERN_LENGTH)
        var i = 0
        pattern[i++] = HDR_MARK_US
        pattern[i++] = HDR_SPACE_US
        for (byteIndex in 0 until STATE_LENGTH) {
            val byte = state[byteIndex] and 0xFF
            for (bit in 0..7) {
                pattern[i++] = BIT_MARK_US
                pattern[i++] = if ((byte shr bit) and 1 == 1) ONE_SPACE_US else ZERO_SPACE_US
            }
        }
        pattern[i++] = FOOTER_MARK_US
        pattern[i] = GAP_US
        return pattern
    }

    /**
     * Parses a mark/space pattern back into a state frame.
     *
     * Tolerant to the jitter of real captures: marks only have to be within 40 % of the
     * nominal bit mark, and spaces are classified by their midpoint between zero and one.
     * Returns `null` when the frame does not look like Mitsubishi136.
     */
    fun parsePattern(pattern: IntArray): IntArray? {
        if (pattern.size < 2 + STATE_LENGTH * 8 * 2) return null
        if (!within(pattern[0], HDR_MARK_US, 0.4)) return null
        if (!within(pattern[1], HDR_SPACE_US, 0.4)) return null

        val spaceThreshold = (ZERO_SPACE_US + ONE_SPACE_US) / 2
        val raw = IntArray(STATE_LENGTH)
        var index = 2
        for (byteIndex in 0 until STATE_LENGTH) {
            var value = 0
            for (bit in 0 until 8) {
                val mark = pattern[index]
                val space = pattern[index + 1]
                if (!within(mark, BIT_MARK_US, 0.4)) return null
                if (space > spaceThreshold) value = value or (1 shl bit)
                index += 2
            }
            raw[byteIndex] = value
        }

        if (index < pattern.size && pattern[index] != 0 && !within(pattern[index], FOOTER_MARK_US, 0.4)) {
            return null
        }
        return if (hasValidChecksum(raw)) raw else null
    }

    /** Renders a state frame as uppercase space separated hex, e.g. `23 CB 26 ...`. */
    fun toHex(raw: IntArray): String =
        raw.joinToString(" ") { byte -> ((byte and 0xFF).toString(16).uppercase().padStart(2, '0')) }

    /** Parses hex produced by [toHex] (spaces optional). Returns `null` if unparsable. */
    fun fromHex(hex: String): IntArray? {
        val cleaned = hex.filter { !it.isWhitespace() }
        if (cleaned.length % 2 != 0) return null
        val bytes = IntArray(cleaned.length / 2)
        for (i in bytes.indices) {
            val value = cleaned.substring(i * 2, i * 2 + 2).toIntOrNull(16) ?: return null
            bytes[i] = value
        }
        return bytes
    }

    private fun within(actual: Int, expected: Int, tolerance: Double): Boolean =
        kotlin.math.abs(actual - expected) <= expected * tolerance
}
