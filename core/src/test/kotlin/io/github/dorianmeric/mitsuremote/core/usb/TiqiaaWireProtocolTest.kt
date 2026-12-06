package io.github.dorianmeric.mitsuremote.core.usb

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TiqiaaWireProtocolTest {

    private fun ByteArray.hex(): String =
        joinToString(" ") { (it.toInt() and 0xFF).toString(16).uppercase().padStart(2, '0') }

    @Test
    fun handshakeFrameAdvancesCounters() {
        val wire = TiqiaaWireProtocol()
        assertEquals("02 09 02 01 01 53 54 01 53 45 4E", wire.handshakeFrame().hex())
    }

    @Test
    fun encodesShortPatternIntoOneFrame() {
        val wire = TiqiaaWireProtocol()
        wire.handshakeFrame()
        val frames = wire.encode(intArrayOf(100, 200, 300, 400))
        assertEquals(1, frames.size)
        assertEquals(
            "02 0E 03 01 01 53 54 02 44 00 86 0C 92 01 45 4E",
            frames[0].hex(),
        )
    }

    @Test
    fun splitsLongRunsIntoRleChunks() {
        val wire = TiqiaaWireProtocol()
        val frames = wire.encode(intArrayOf(4800, 100, 200))
        val payload = frames[0].copyOfRange(5, frames[0].size)
        assertEquals("53 54 01 44 00 FF FF AE 06 8C 45 4E", payload.hex())
    }

    @Test
    fun chunksPayloadAcrossFrames() {
        val wire = TiqiaaWireProtocol()
        val frames = wire.encode(IntArray(100) { 1600 })
        assertEquals(2, frames.size)
        assertEquals(0x02, frames[0][0].toInt())
        assertEquals(56 + 3, frames[0][1].toInt())
        assertEquals(51 + 3, frames[1][1].toInt())
        assertEquals(frames[0][2], frames[1][2])
        assertEquals(2, frames[0][3].toInt())
        assertEquals(2, frames[1][3].toInt())
        assertEquals(1, frames[0][4].toInt())
        assertEquals(2, frames[1][4].toInt())
        assertEquals(0x45, frames[1][frames[1].size - 2].toInt())
        assertEquals(0x4E, frames[1][frames[1].size - 1].toInt())
    }

    @Test
    fun normalizesTrailingGapOfEvenPatterns() {
        val wire = TiqiaaWireProtocol()
        assertEquals(97000, wire.normalizePattern(intArrayOf(100, 200, 300, 100000)).last())
        assertEquals(10, wire.normalizePattern(intArrayOf(100, 200, 300, 400)).last())
        assertEquals(3, wire.normalizePattern(intArrayOf(100, 200, 300)).size)
        assertEquals(0, wire.normalizePattern(intArrayOf()).size)
    }

    @Test
    fun eCounterWraps() {
        val wire = TiqiaaWireProtocol()
        val seen = ArrayList<Int>()
        repeat(16) { seen.add(wire.handshakeFrame()[2].toInt() and 0xFF) }
        assertEquals(listOf(2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 1, 2), seen)
    }

    @Test
    fun fCounterWrapsAfter127() {
        val wire = TiqiaaWireProtocol()
        repeat(127) { wire.handshakeFrame() }
        assertEquals(0x01, wire.handshakeFrame()[7].toInt())
        assertEquals(0x02, wire.handshakeFrame()[7].toInt())
    }

    @Test
    fun postTransmitDelayFollowsPatternLength() {
        val wire = TiqiaaWireProtocol()
        assertEquals(8L, wire.postTransmitDelayMs(intArrayOf(1000, 2000, 3000)))
        assertEquals(2L, wire.postTransmitDelayMs(intArrayOf()))
    }

    @Test
    fun recognisesSupportedDeviceIds() {
        assertTrue(TiqiaaWireProtocol.isSupportedDevice(0x10C4, 0x8468))
        assertTrue(TiqiaaWireProtocol.isSupportedDevice(0x045E, 0x8468))
        assertFalse(TiqiaaWireProtocol.isSupportedDevice(0x10C4, 0x1234))
        assertFalse(TiqiaaWireProtocol.isSupportedDevice(0x1234, 0x8468))
    }
}
