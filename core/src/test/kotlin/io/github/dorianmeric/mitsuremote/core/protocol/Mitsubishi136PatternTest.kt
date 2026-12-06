package io.github.dorianmeric.mitsuremote.core.protocol

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Mark/space pattern tests, including a real capture recorded by IRremoteESP8266
 * (`test/ir_Mitsubishi_test.cpp`, `TestDecodeMitsubishi136.DecodeRealExample`).
 */
class Mitsubishi136PatternTest {

    private val realCapture = intArrayOf(
        0x23, 0xCB, 0x26, 0x21, 0x00, 0x40, 0x41, 0x37, 0x04, 0x00, 0x00,
        0xBF, 0xBE, 0xC8, 0xFB, 0xFF, 0xFF,
    )

    @Test
    fun patternHasExpectedLayout() {
        val pattern = Mitsubishi136.toPattern(realCapture)
        assertEquals(276, pattern.size)
        assertEquals(Mitsubishi136.PATTERN_LENGTH, pattern.size)
        assertEquals(Mitsubishi136.HDR_MARK_US, pattern[0])
        assertEquals(Mitsubishi136.HDR_SPACE_US, pattern[1])
        assertEquals(Mitsubishi136.FOOTER_MARK_US, pattern[pattern.size - 2])
        assertEquals(Mitsubishi136.GAP_US, pattern[pattern.size - 1])
        assertTrue(pattern.all { it > 0 })
    }

    @Test
    fun patternCarries136Bits() {
        val pattern = Mitsubishi136.toPattern(realCapture)
        val bitSpaces = pattern.copyOfRange(2, pattern.size - 2).filterIndexed { index, _ -> index % 2 == 1 }
        assertEquals(136, bitSpaces.size)
        assertTrue(bitSpaces.all { it == Mitsubishi136.ONE_SPACE_US || it == Mitsubishi136.ZERO_SPACE_US })
    }

    @Test
    fun patternIsLsbFirst() {
        val pattern = Mitsubishi136.toPattern(realCapture)
        // First state byte is 0x23 = 0b0010_0011 and is sent LSB first.
        val expectedBits = intArrayOf(1, 1, 0, 0, 0, 1, 0, 0)
        expectedBits.forEachIndexed { index, bit ->
            val space = pattern[3 + index * 2]
            val expected = if (bit == 1) Mitsubishi136.ONE_SPACE_US else Mitsubishi136.ZERO_SPACE_US
            assertEquals(expected, space, "bit $index of first byte")
        }
    }

    @Test
    fun generatedPatternParsesBack() {
        val pattern = Mitsubishi136.toPattern(realCapture)
        assertContentEquals(realCapture, Mitsubishi136.parsePattern(pattern))
    }

    @Test
    fun parsesUpstreamRealCapture() {
        val pattern = loadUpstreamCapture()
        assertEquals(275, pattern.size)
        assertContentEquals(realCapture, Mitsubishi136.parsePattern(pattern))
    }

    @Test
    fun parseRejectsGarbage() {
        assertNull(Mitsubishi136.parsePattern(IntArray(10)))
        assertNull(Mitsubishi136.parsePattern(IntArray(276)))
        val wrongHeader = Mitsubishi136.toPattern(realCapture)
        wrongHeader[0] = 9000
        assertNull(Mitsubishi136.parsePattern(wrongHeader))
    }

    @Test
    fun parseRejectsBadChecksum() {
        val pattern = Mitsubishi136.toPattern(realCapture)
        val tampered = pattern.copyOf()
        // Corrupt bit 1 of byte 6 (temperature nibble) so the checksum no longer matches.
        tampered[2 + 6 * 16 + 3] = Mitsubishi136.ONE_SPACE_US
        assertNull(Mitsubishi136.parsePattern(tampered))
    }

    private fun loadUpstreamCapture(): IntArray {
        val stream = Mitsubishi136PatternTest::class.java
            .getResourceAsStream("/mitsubishi136_real_capture.csv")
            ?: error("missing test resource mitsubishi136_real_capture.csv")
        return stream.bufferedReader().use { it.readText() }
            .trim()
            .split(',')
            .map { it.trim().toInt() }
            .toIntArray()
    }
}
