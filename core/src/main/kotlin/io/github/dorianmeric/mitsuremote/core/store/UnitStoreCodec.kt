package io.github.dorianmeric.mitsuremote.core.store

import io.github.dorianmeric.mitsuremote.core.model.AcUnit
import io.github.dorianmeric.mitsuremote.core.protocol.Mitsubishi136

/**
 * Serialises a [UnitStore] into a small, dependency free, line based text blob:
 *
 * ```
 * MITSUAC1
 * active=<id>
 * unit=<id>|<escaped name>|<34 hex chars of the 17 byte state>
 * ```
 *
 * Names are escaped (`%` -> `%25`, `|` -> `%7C`, newline -> `%0A`, CR -> `%0D`). Unknown or
 * corrupt lines are skipped on read, so a partially damaged store stays usable.
 */
object UnitStoreCodec {

    const val HEADER = "MITSUAC1"

    fun encode(store: UnitStore): String {
        val lines = ArrayList<String>()
        lines.add(HEADER)
        lines.add("active=" + (store.activeUnit?.id ?: ""))
        for (unit in store.units) {
            val state = Mitsubishi136.toHex(Mitsubishi136.encode(unit.settings)).replace(" ", "")
            lines.add("unit=" + unit.id + "|" + escape(unit.name) + "|" + state)
        }
        return lines.joinToString("\n")
    }

    private fun escape(value: String): String =
        value.replace("%", "%25").replace("|", "%7C").replace("\n", "%0A").replace("\r", "%0D")

    private fun unescape(value: String): String {
        val out = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            if (value[i] == '%' && i + 2 < value.length) {
                when (value.substring(i + 1, i + 3).uppercase()) {
                    "25" -> out.append('%')
                    "7C" -> out.append('|')
                    "0A" -> out.append('\n')
                    "0D" -> out.append('\r')
                    else -> out.append(value[i])
                }
                i += 3
            } else {
                out.append(value[i])
                i++
            }
        }
        return out.toString()
    }

    /** Parses [text]; returns `null` when it is not a unit store or holds no valid unit. */
    fun decode(text: String): UnitStore? {
        val lines = text.split('\n').filter { it.isNotBlank() }
        if (lines.isEmpty() || lines.first().trim() != HEADER) return null
        var activeId: String? = null
        val units = ArrayList<AcUnit>()
        for (line in lines.drop(1)) {
            if (line.startsWith("active=")) {
                activeId = line.removePrefix("active=").trim().ifEmpty { null }
                continue
            }
            if (!line.startsWith("unit=")) continue
            val parts = line.removePrefix("unit=").split('|')
            if (parts.size != 3) continue
            val id = parts[0].trim()
            val state = Mitsubishi136.fromHex(parts[2].trim()) ?: continue
            if (id.isEmpty() || state.size != Mitsubishi136.STATE_LENGTH) continue
            val settings = Mitsubishi136.decode(state) ?: continue
            if (units.any { it.id == id }) continue
            units.add(AcUnit(id = id, name = unescape(parts[1]), settings = settings))
        }
        if (units.isEmpty()) return null
        return UnitStore(units, activeId?.takeIf { id -> units.any { it.id == id } })
    }
}
