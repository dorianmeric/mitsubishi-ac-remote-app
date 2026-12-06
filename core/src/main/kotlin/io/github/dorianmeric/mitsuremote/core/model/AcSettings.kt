package io.github.dorianmeric.mitsuremote.core.model

/**
 * A complete, human-meaningful setting of a Mitsubishi136 indoor unit.
 *
 * Only the fields the protocol actually carries are modelled: power, operating mode,
 * target temperature, fan speed and vertical vane position. Mitsubishi136 has no
 * horizontal vane, no timer and no i-See/Econo flags (those live in the 144-bit
 * MITSUBISHI_AC protocol).
 */
data class AcSettings(
    val power: Boolean = true,
    val mode: AcMode = AcMode.COOL,
    val temperatureC: Int = 24,
    val fan: FanSpeed = FanSpeed.HIGH,
    val vane: VanePosition = VanePosition.AUTO,
) {
    /** Clamps the temperature into the encodable range. */
    fun normalized(): AcSettings =
        if (temperatureC in MIN_TEMP_C..MAX_TEMP_C) this
        else copy(temperatureC = temperatureC.coerceIn(MIN_TEMP_C, MAX_TEMP_C))

    companion object {
        /** Lowest temperature the Mitsubishi136 remote can select. */
        const val MIN_TEMP_C = 17

        /** Highest temperature the Mitsubishi136 remote can select. */
        const val MAX_TEMP_C = 30
    }
}
