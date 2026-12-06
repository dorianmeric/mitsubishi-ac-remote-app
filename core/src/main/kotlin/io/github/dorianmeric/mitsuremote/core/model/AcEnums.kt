package io.github.dorianmeric.mitsuremote.core.model

/** Operating mode of the indoor unit. Values are the native Mitsubishi136 bit patterns. */
enum class AcMode(val native: Int) {
    FAN(0b000),
    COOL(0b001),
    HEAT(0b010),
    AUTO(0b011),
    DRY(0b101);

    companion object {
        fun fromNative(native: Int): AcMode? = entries.firstOrNull { it.native == native }
    }
}

/** Fan speed. Mitsubishi136 has no separate "quiet" field: quiet == lowest fan speed. */
enum class FanSpeed(val native: Int) {
    QUIET(0b00),
    LOW(0b01),
    MED(0b10),
    HIGH(0b11);

    companion object {
        fun fromNative(native: Int): FanSpeed? = entries.firstOrNull { it.native == native }
    }
}

/** Vertical vane position. */
enum class VanePosition(val native: Int) {
    LOWEST(0b0000),
    LOW(0b0001),
    HIGH(0b0010),
    HIGHEST(0b0011),
    AUTO(0b1100);

    companion object {
        fun fromNative(native: Int): VanePosition? = entries.firstOrNull { it.native == native }
    }
}
