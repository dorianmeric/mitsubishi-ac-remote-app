package io.github.dorianmeric.mitsuremote.core.store

import io.github.dorianmeric.mitsuremote.core.model.AcUnit

/** All configured indoor units plus which one is currently selected. */
data class UnitStore(
    val units: List<AcUnit>,
    val activeUnitId: String?,
) {
    /** The selected unit, falling back to the first configured one. */
    val activeUnit: AcUnit?
        get() = units.firstOrNull { it.id == activeUnitId } ?: units.firstOrNull()

    fun select(id: String): UnitStore =
        if (units.any { it.id == id }) copy(activeUnitId = id) else this

    fun replace(unit: AcUnit): UnitStore =
        copy(units = units.map { if (it.id == unit.id) unit else it })

    fun remove(id: String): UnitStore {
        val remaining = units.filterNot { it.id == id }
        val nextActive = when {
            remaining.isEmpty() -> null
            activeUnitId == id -> remaining.first().id
            else -> activeUnitId
        }
        return UnitStore(remaining, nextActive)
    }

    companion object {
        fun single(unit: AcUnit): UnitStore = UnitStore(listOf(unit), unit.id)
    }
}
