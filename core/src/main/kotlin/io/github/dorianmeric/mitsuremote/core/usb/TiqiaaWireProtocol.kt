package io.github.dorianmeric.mitsuremote.core.usb

/**
 * USB wire framing for "Tiqiaa / ZaZa / Tview" style IR dongles.
 *
 * Device matching: product id `0x8468` with vendor id `0x10C4` (Silicon Labs bridge) or
 * `0x045E`, one interface exposing a bulk OUT and a bulk IN endpoint.
 *
 * Wire format, as reverse engineered from the behaviour of those dongles
 * (`iodn/android-ir-blaster`, GPL-3.0, class `UsbProtocolFormatter`):
 *
 * ```
 * session handshake : 02 09 <e> 01 01 53 54 <f> 53 45 4E
 * payload           : 53 54 <f> 44 00 <RLE body> 45 4E
 * frame             : 02 <len> <e> <chunks> <index> <payload chunk>
 * ```
 *
 * - `<e>` cycles 1..0x0F, `<f>` cycles 1..0x7F, both advance on every use
 * - the payload is split into chunks of at most [MAX_CHUNK] bytes, `<len>` = chunk + 3
 * - the RLE body stores every mark/space duration in units of 16 us (minimum 1), split
 *   into runs of at most 0x7F units; mark (even index) units carry bit 7
 * - an even-length pattern has its final entry rewritten to `last - 3000` (or 10)
 *
 * This is a platform independent implementation of that byte format; the class holds no
 * device state besides the two protocol counters.
 */
class TiqiaaWireProtocol {

    private var e = 1
    private var f = 0

    /**
     * Frame that must be sent once after opening the device, before any pattern.
     *
     * Advancing the counters here keeps the subsequent payload frames in sequence.
     */
    fun handshakeFrame(): ByteArray {
        val eValue = nextE()
        val fValue = nextF()
        return byteArrayOf(
            0x02, 0x09, eValue.toByte(), 0x01, 0x01,
            0x53, 0x54, fValue.toByte(), 0x53, 0x45, 0x4E,
        )
    }

    /** Encodes a mark/space pattern (microseconds, starting with a mark) into USB frames. */
    fun encode(pattern: IntArray): List<ByteArray> {
        val normalized = normalizePattern(pattern)

        val payload = ArrayList<Int>(normalized.size + 8)
        payload.add(0x53)
        payload.add(0x54)
        payload.add(nextF())
        payload.add(0x44)
        payload.add(0x00)

        for (index in normalized.indices) {
            val isMark = index % 2 == 0
            var units = normalized[index] / UNIT_DIVISOR
            if (units <= 0) units = 1
            while (units > 0) {
                val run = if (units > MAX_RLE_UNITS) MAX_RLE_UNITS else units
                units -= run
                payload.add(if (isMark) run or MARK_FLAG else run)
            }
        }

        payload.add(0x45)
        payload.add(0x4E)

        val totalChunks = if (payload.isEmpty()) 1 else (payload.size + MAX_CHUNK - 1) / MAX_CHUNK
        val eValue = nextE()
        val frames = ArrayList<ByteArray>(totalChunks)
        var offset = 0
        var chunkIndex = 1
        while (offset < payload.size) {
            val take = minOf(MAX_CHUNK, payload.size - offset)
            val frame = ByteArray(5 + take)
            frame[0] = 0x02
            frame[1] = (take + 3).toByte()
            frame[2] = eValue.toByte()
            frame[3] = totalChunks.toByte()
            frame[4] = chunkIndex.toByte()
            for (i in 0 until take) {
                frame[5 + i] = payload[offset + i].toByte()
            }
            frames.add(frame)
            offset += take
            chunkIndex++
        }
        return frames
    }

    /**
     * Shortens the tail gap of even-length patterns: these dongles expect the last entry to
     * describe an inter-message pause, not a long trailing silence.
     */
    fun normalizePattern(pattern: IntArray): IntArray {
        if (pattern.isEmpty()) return pattern
        if (pattern.size % 2 != 0) return pattern
        val out = pattern.copyOf()
        val last = out[out.lastIndex]
        out[out.lastIndex] = if (last > TAIL_GAP_THRESHOLD_US) last - TAIL_GAP_SUBTRACT_US else 10
        return out
    }

    /** How long the caller should idle after writing the last frame. */
    fun postTransmitDelayMs(pattern: IntArray): Long {
        var totalUs = 0L
        for (value in pattern) {
            if (value > 0) totalUs += value
        }
        return totalUs / 1000L + 2L
    }

    private fun nextE(): Int {
        e = if (e < MAX_E) e + 1 else MIN_E
        return e
    }

    private fun nextF(): Int {
        f = if (f < MAX_F) f + 1 else 1
        return f
    }

    companion object {
        /** Dongle product id. */
        const val PRODUCT_ID = 0x8468

        /** Vendor ids used by the supported dongles. */
        val VENDOR_IDS = intArrayOf(0x10C4, 0x045E)

        /** Durations are stored in units of 16 microseconds. */
        const val UNIT_DIVISOR = 16

        /** Maximum number of duration units per RLE run. */
        const val MAX_RLE_UNITS = 0x7F

        /** Bit set on RLE runs that describe a mark. */
        const val MARK_FLAG = 0x80

        /** Maximum payload bytes per USB frame. */
        const val MAX_CHUNK = 0x38

        const val MIN_E = 0x01
        const val MAX_E = 0x0F
        const val MAX_F = 0x7F

        const val TAIL_GAP_THRESHOLD_US = 3000
        const val TAIL_GAP_SUBTRACT_US = 3000

        /** True when the USB descriptor ids belong to a supported dongle. */
        fun isSupportedDevice(vendorId: Int, productId: Int): Boolean =
            productId == PRODUCT_ID && VENDOR_IDS.any { it == vendorId }
    }
}
