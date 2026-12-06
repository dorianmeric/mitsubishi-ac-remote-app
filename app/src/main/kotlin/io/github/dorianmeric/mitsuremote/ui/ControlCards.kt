package io.github.dorianmeric.mitsuremote.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import io.github.dorianmeric.mitsuremote.core.model.AcMode
import io.github.dorianmeric.mitsuremote.core.model.AcSettings
import io.github.dorianmeric.mitsuremote.core.model.FanSpeed
import io.github.dorianmeric.mitsuremote.core.model.VanePosition
import io.github.dorianmeric.mitsuremote.ir.TransmitOutcome
import io.github.dorianmeric.mitsuremote.ir.UsbDongleState

@Composable
internal fun PowerCard(
    power: Boolean,
    onPowerOn: () -> Unit,
    onPowerOff: () -> Unit,
) {
    SectionCard(title = "Power") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onPowerOn,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PowerOnGreen,
                    contentColor = Color.White,
                ),
            ) {
                PowerLabel("On")
            }
            Button(
                onClick = onPowerOff,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.Black,
                    contentColor = Color.White,
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                PowerLabel("Off")
            }
        }
        Text(
            text = if (power) "Current state: On" else "Current state: Off",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PowerLabel(text: String) {
    Icon(
        imageVector = Icons.Filled.PowerSettingsNew,
        contentDescription = null,
        modifier = Modifier.size(20.dp),
    )
    Text(text = "  $text", style = MaterialTheme.typography.titleMedium)
}

private val PowerOnGreen = Color(0xFF2E7D32)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ModeCard(mode: AcMode, onModeChange: (AcMode) -> Unit) {
    SectionCard(title = "Mode") {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AcMode.entries.sortedBy { MODE_ORDER.indexOf(it) }.forEach { entry ->
                FilterChip(
                    selected = entry == mode,
                    onClick = { onModeChange(entry) },
                    label = { Text(entry.label()) },
                )
            }
        }
    }
}

@Composable
internal fun TemperatureCard(celsius: Int, onTemperatureChange: (Int) -> Unit) {
    SectionCard(title = "Temperature") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = { onTemperatureChange(celsius - 1) },
                enabled = celsius > AcSettings.MIN_TEMP_C,
            ) {
                Icon(Icons.Filled.Remove, contentDescription = "Lower temperature")
            }
            Text(
                text = "$celsius °C",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            FilledTonalButton(
                onClick = { onTemperatureChange(celsius + 1) },
                enabled = celsius < AcSettings.MAX_TEMP_C,
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Raise temperature")
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FanCard(fan: FanSpeed, onFanChange: (FanSpeed) -> Unit) {
    SectionCard(title = "Fan speed") {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FanSpeed.entries.forEach { entry ->
                FilterChip(
                    selected = entry == fan,
                    onClick = { onFanChange(entry) },
                    label = { Text(entry.label()) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun VaneCard(vane: VanePosition, onVaneChange: (VanePosition) -> Unit) {
    SectionCard(title = "Vertical vane") {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            VanePosition.entries.sortedBy { VANE_ORDER.indexOf(it) }.forEach { entry ->
                FilterChip(
                    selected = entry == vane,
                    onClick = { onVaneChange(entry) },
                    label = { Text(entry.label()) },
                )
            }
        }
    }
}

@Composable
internal fun TransportCard(
    builtInText: String,
    usbState: UsbDongleState,
    outcome: TransmitOutcome?,
    onGrantUsbPermission: () -> Unit,
    onRetryUsb: () -> Unit,
) {
    SectionCard(title = "Infrared output") {
        Text(text = builtInText, style = MaterialTheme.typography.bodyMedium)
        Text(text = usbStatusText(usbState), style = MaterialTheme.typography.bodyMedium)
        when (usbState) {
            is UsbDongleState.NeedsPermission -> FilledTonalButton(onClick = onGrantUsbPermission) {
                Text("Grant USB permission")
            }

            is UsbDongleState.Failed -> FilledTonalButton(onClick = onRetryUsb) {
                Text("Retry USB")
            }

            else -> Unit
        }
        outcome?.let { result ->
            val text = if (result.ok) {
                "Last command sent via ${result.transport}"
            } else {
                "Send failed (${result.transport}): ${result.error ?: "unknown error"}"
            }
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = if (result.ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        }
    }
}

internal fun usbStatusText(state: UsbDongleState): String = when (state) {
    is UsbDongleState.NoDevice -> "No USB IR dongle attached."
    is UsbDongleState.NeedsPermission -> "USB dongle ${state.device.deviceName} attached, permission required."
    is UsbDongleState.Ready -> "USB dongle ${state.deviceName} ready."
    is UsbDongleState.Failed -> "USB dongle problem: ${state.message}"
}

internal fun AcMode.label(): String = when (this) {
    AcMode.AUTO -> "Auto"
    AcMode.COOL -> "Cool"
    AcMode.DRY -> "Dry"
    AcMode.HEAT -> "Heat"
    AcMode.FAN -> "Fan"
}

internal fun FanSpeed.label(): String = when (this) {
    FanSpeed.QUIET -> "Quiet"
    FanSpeed.LOW -> "Low"
    FanSpeed.MED -> "Med"
    FanSpeed.HIGH -> "High"
}

internal fun VanePosition.label(): String = when (this) {
    VanePosition.AUTO -> "Auto"
    VanePosition.LOWEST -> "Lowest"
    VanePosition.LOW -> "Low"
    VanePosition.HIGH -> "High"
    VanePosition.HIGHEST -> "Highest"
}

@Composable
internal fun SectionCard(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    ElevatedCard(
        modifier = modifier.fillMaxWidth(),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(text = title, style = MaterialTheme.typography.titleSmall)
            content()
        }
    }
}

@Composable
internal fun UnitCard(
    unitName: String,
    units: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
    onAdd: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }

    SectionCard(title = "Unit") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                FilledTonalButton(onClick = { expanded = true }) { Text(unitName) }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    units.forEach { (id, name) ->
                        DropdownMenuItem(
                            text = { Text(name) },
                            onClick = { expanded = false; onSelect(id) },
                        )
                    }
                }
            }
            IconButton(onClick = onAdd) { Icon(Icons.Filled.Add, contentDescription = "Add unit") }
            IconButton(onClick = { renaming = true }) { Icon(Icons.Filled.Edit, contentDescription = "Rename unit") }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "Delete unit") }
        }
    }

    if (renaming) {
        var text by remember { mutableStateOf(unitName) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            confirmButton = {
                TextButton(onClick = { renaming = false; onRename(text) }) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { renaming = false }) { Text("Cancel") }
            },
            title = { Text("Rename unit") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                )
            },
        )
    }
}

private val MODE_ORDER = listOf(AcMode.AUTO, AcMode.COOL, AcMode.DRY, AcMode.HEAT, AcMode.FAN)
private val VANE_ORDER = listOf(
    VanePosition.AUTO,
    VanePosition.LOWEST,
    VanePosition.LOW,
    VanePosition.HIGH,
    VanePosition.HIGHEST,
)
