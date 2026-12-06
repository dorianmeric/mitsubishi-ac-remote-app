package io.github.dorianmeric.mitsuremote.core.protocol

import io.github.dorianmeric.mitsuremote.core.model.AcMode
import io.github.dorianmeric.mitsuremote.core.model.AcSettings
import io.github.dorianmeric.mitsuremote.core.model.FanSpeed
import io.github.dorianmeric.mitsuremote.core.model.VanePosition
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * State-level (17 byte) tests. Reference vectors come from IRremoteESP8266
 * (`test/ir_Mitsubishi_test.cpp`, `TestDecodeMitsubishi136.*`).
 */
class Mitsubishi136StateTest {

    private val realCapture = intArrayOf(
        0x23, 0xCB, 0x26, 0x21, 0x00, 0x40, 0x41, 0x37, 0x04, 0x00, 0x00,
        0xBF, 0xBE, 0xC8, 0xFB, 0xFF, 0xFF,
    )

    private val resetVector = intArrayOf(
        0x23, 0xCB, 0x26, 0x21, 0x00, 0x40, 0xC2, 0xC7, 0x04, 0x00, 0x00,
        0xBF, 0x3D, 0x38, 0xFB, 0xFF, 0xFF,
    )

    @Test
    fun encodesRealCapture() {
        val settings = AcSettings(
            power = true,
            mode = AcMode.COOL,
            temperatureC = 20,
            fan = FanSpeed.HIGH,
            vane = VanePosition.HIGHEST,
        )
        assertContentEquals(realCapture, Mitsubishi136.encode(settings))
    }

    @Test
    fun encodesResetVector() {
        val settings = AcSettings(
            power = true,
            mode = AcMode.HEAT,
            temperatureC = 28,
            fan = FanSpeed.HIGH,
            vane = VanePosition.AUTO,
        )
        assertContentEquals(resetVector, Mitsubishi136.encode(settings))
    }

    @Test
    fun decodesRealCapture() {
        val settings = assertNotNull(Mitsubishi136.decode(realCapture))
        assertTrue(settings.power)
        assertEquals(AcMode.COOL, settings.mode)
        assertEquals(20, settings.temperatureC)
        assertEquals(FanSpeed.HIGH, settings.fan)
        assertEquals(VanePosition.HIGHEST, settings.vane)
    }

    @Test
    fun decodesResetVector() {
        val settings = assertNotNull(Mitsubishi136.decode(resetVector))
        assertTrue(settings.power)
        assertEquals(AcMode.HEAT, settings.mode)
        assertEquals(28, settings.temperatureC)
        assertEquals(FanSpeed.HIGH, settings.fan)
        assertEquals(VanePosition.AUTO, settings.vane)
    }

    @Test
    fun rejectsTamperedState() {
        val tampered = realCapture.copyOf()
        tampered[6] = tampered[6] xor 0x10
        assertFalse(Mitsubishi136.hasValidChecksum(tampered))
        assertNull(Mitsubishi136.decode(tampered))
    }

    @Test
    fun rejectsUnknownMode() {
        val state = realCapture.copyOf()
        state[6] = (state[6] and 0xF8) or 0b100
        assertNull(Mitsubishi136.decode(Mitsubishi136.withChecksum(state)))
    }

    @Test
    fun encodesPowerOff() {
        val raw = Mitsubishi136.encode(AcSettings(power = false))
        assertEquals(0, raw[5] and 0x40)
        assertEquals(0xFF, raw[11])
        assertFalse(assertNotNull(Mitsubishi136.decode(raw)).power)
    }

    @Test
    fun clampsTemperature() {
        assertEquals(17, Mitsubishi136.decode(Mitsubishi136.encode(AcSettings(temperatureC = 5)))?.temperatureC)
        assertEquals(30, Mitsubishi136.decode(Mitsubishi136.encode(AcSettings(temperatureC = 42)))?.temperatureC)
    }

    @Test
    fun everyModeAndSpeedRoundTrips() {
        for (mode in AcMode.entries) {
            for (fan in FanSpeed.entries) {
                for (vane in VanePosition.entries) {
                    val settings = AcSettings(
                        power = true,
                        mode = mode,
                        temperatureC = 22,
                        fan = fan,
                        vane = vane,
                    )
                    val decoded = assertNotNull(Mitsubishi136.decode(Mitsubishi136.encode(settings)))
                    assertEquals(settings, decoded, "$mode/$fan/$vane")
                }
            }
        }
    }

    @Test
    fun checksumRecomputesTail() {
        val raw = Mitsubishi136.withChecksum(realCapture)
        assertContentEquals(realCapture, raw)
        assertTrue(Mitsubishi136.hasValidChecksum(raw))
    }

    @Test
    fun hexRoundTrip() {
        val hex = Mitsubishi136.toHex(realCapture)
        assertEquals("23 CB 26 21 00 40 41 37 04 00 00 BF BE C8 FB FF FF", hex)
        assertContentEquals(realCapture, Mitsubishi136.fromHex(hex))
        assertContentEquals(realCapture, Mitsubishi136.fromHex(hex.replace(" ", "")))
    }

    @Test
    fun rejectsBadHex() {
        assertNull(Mitsubishi136.fromHex("23 CB 2"))
        assertNull(Mitsubishi136.fromHex("ZZ"))
        assertNull(Mitsubishi136.decode(IntArray(5)))
    }
}
