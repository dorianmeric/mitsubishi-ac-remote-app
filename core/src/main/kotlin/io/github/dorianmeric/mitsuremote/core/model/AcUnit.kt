package io.github.dorianmeric.mitsuremote.core.model

/**
 * One indoor unit the app can control.
 *
 * Each unit remembers its own last settings, so switching between a living room and a
 * bedroom unit restores that unit's state.
 */
data class AcUnit(
    val id: String,
    val name: String,
    val settings: AcSettings = AcSettings(),
)
