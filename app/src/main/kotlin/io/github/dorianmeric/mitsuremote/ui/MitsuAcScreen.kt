package io.github.dorianmeric.mitsuremote.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Main control screen. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MitsuAcScreen(viewModel: MitsuAcViewModel) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val units by viewModel.units.collectAsStateWithLifecycle()
    val outcome by viewModel.outcome.collectAsStateWithLifecycle()
    val usbState by viewModel.usbState.collectAsStateWithLifecycle()

    Scaffold(
        topBar = { TopAppBar(title = { Text("MitsuAC-Remote") }) },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            UnitCard(
                unitName = units.activeUnit?.name ?: "Indoor unit",
                units = units.units.map { it.id to it.name },
                onSelect = viewModel::selectUnit,
                onAdd = viewModel::addUnit,
                onRename = viewModel::renameUnit,
                onDelete = viewModel::deleteUnit,
            )
            PowerCard(
                power = settings.power,
                onPowerOn = { viewModel.setPower(true) },
                onPowerOff = { viewModel.setPower(false) },
            )
            ModeCard(mode = settings.mode, onModeChange = viewModel::setMode)
            TemperatureCard(
                celsius = settings.temperatureC,
                onTemperatureChange = viewModel::setTemperature,
            )
            FanCard(fan = settings.fan, onFanChange = viewModel::setFan)
            VaneCard(vane = settings.vane, onVaneChange = viewModel::setVane)
            TransportCard(
                builtInText = if (viewModel.builtInAvailable) {
                    "Built-in IR emitter ready."
                } else {
                    "No built-in IR emitter on this device."
                },
                usbState = usbState,
                outcome = outcome,
                onGrantUsbPermission = viewModel::requestUsbPermission,
                onRetryUsb = viewModel::openUsbIfPermitted,
            )
        }
    }
}
