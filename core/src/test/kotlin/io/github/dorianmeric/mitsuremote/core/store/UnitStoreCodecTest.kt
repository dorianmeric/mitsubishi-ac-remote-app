package io.github.dorianmeric.mitsuremote.core.store

import io.github.dorianmeric.mitsuremote.core.model.AcMode
import io.github.dorianmeric.mitsuremote.core.model.AcSettings
import io.github.dorianmeric.mitsuremote.core.model.AcUnit
import io.github.dorianmeric.mitsuremote.core.model.FanSpeed
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class UnitStoreCodecTest {

    private val store = UnitStore(
        units = listOf(
            AcUnit(id = "1", name = "Living room", settings = AcSettings(mode = AcMode.HEAT, temperatureC = 25)),
            AcUnit(id = "2", name = "Bed room|pipe%25", settings = AcSettings(mode = AcMode.DRY, temperatureC = 18, fan = FanSpeed.LOW)),
        ),
        activeUnitId = "2",
    )

    @Test
    fun roundTrip() {
        val encoded = UnitStoreCodec.encode(store)
        val decoded = assertNotNull(UnitStoreCodec.decode(encoded))
        assertEquals(2, decoded.units.size)
        assertEquals("2", decoded.activeUnitId)
        assertEquals("Living room", decoded.units[0].name)
        assertEquals(25, decoded.units[0].settings.temperatureC)
        assertEquals(AcMode.DRY, decoded.units[1].settings.mode)
        assertEquals(FanSpeed.LOW, decoded.units[1].settings.fan)
    }

    @Test
    fun escapesName() {
        val encoded = UnitStoreCodec.encode(store)
        assertTrue(encoded.contains("Bed room%7Cpipe%2525"))
    }

    @Test
    fun rejectsUnknownHeader() {
        assertNull(UnitStoreCodec.decode("MITSUAC2\nunit=1|A|23CB26210040C2C7040000BF3D38FBFFFF"))
        assertNull(UnitStoreCodec.decode(""))
    }

    @Test
    fun skipsCorruptLines() {
        val encoded = UnitStoreCodec.encode(store)
        val corrupted = encoded.split('\n').filterNot { it.startsWith("unit=2") }.joinToString("\n")
        val decoded = assertNotNull(UnitStoreCodec.decode(corrupted))
        assertEquals(1, decoded.units.size)
        assertEquals("1", decoded.units.first().id)
    }

    @Test
    fun dropsUnknownActiveId() {
        val text = "MITSUAC1\nactive=99\nunit=1|A|23CB26210040C2C7040000BF3D38FBFFFF"
        val decoded = assertNotNull(UnitStoreCodec.decode(text))
        assertNull(decoded.activeUnitId)
        assertEquals(1, decoded.units.size)
    }
}
