package io.github.dorianmeric.mitsuremote.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.dorianmeric.mitsuremote.core.model.AcMode
import io.github.dorianmeric.mitsuremote.core.model.AcSettings
import io.github.dorianmeric.mitsuremote.core.model.AcUnit
import io.github.dorianmeric.mitsuremote.core.model.FanSpeed
import io.github.dorianmeric.mitsuremote.core.model.VanePosition
import io.github.dorianmeric.mitsuremote.core.protocol.Mitsubishi136
import io.github.dorianmeric.mitsuremote.core.store.UnitStore
import io.github.dorianmeric.mitsuremote.data.UnitRepository
import io.github.dorianmeric.mitsuremote.ir.IrTransmitterHub
import io.github.dorianmeric.mitsuremote.ir.TransmitOutcome
import io.github.dorianmeric.mitsuremote.ir.UsbDongleState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class MitsuAcViewModel(app: Application) : AndroidViewModel(app) {

    private val hub = IrTransmitterHub(app)
    private val repository = UnitRepository(app)
    private val mutex = Mutex()

    private val _units = MutableStateFlow(UnitStore.single(AcUnit(id = "1", name = "Indoor unit")))
    val units: StateFlow<UnitStore> = _units.asStateFlow()

    val settings: StateFlow<AcSettings> = _units
        .map { it.activeUnit?.settings ?: AcSettings() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AcSettings())

    private val _outcome = MutableStateFlow<TransmitOutcome?>(null)
    val outcome: StateFlow<TransmitOutcome?> = _outcome.asStateFlow()

    private val _usbState = MutableStateFlow<UsbDongleState>(UsbDongleState.NoDevice)
    val usbState: StateFlow<UsbDongleState> = _usbState.asStateFlow()

    /** Whether the phone has a built-in IR emitter. */
    val builtInAvailable: Boolean get() = hub.availability.builtInIr

    fun setPower(on: Boolean) = update { it.copy(power = on) }

    fun setMode(mode: AcMode) = update { it.copy(mode = mode) }

    fun setTemperature(celsius: Int) = update { it.copy(temperatureC = celsius) }

    fun setFan(fan: FanSpeed) = update { it.copy(fan = fan) }

    fun setVane(vane: VanePosition) = update { it.copy(vane = vane) }

    private fun update(transform: (AcSettings) -> AcSettings) {
        val current = _units.value
        val active = current.activeUnit ?: return
        val next = transform(active.settings).normalized()
        val nextStore = current.replace(active.copy(settings = next))
        _units.value = nextStore
        persist(nextStore)
        viewModelScope.launch(Dispatchers.IO) {
            mutex.withLock {
                val pattern = Mitsubishi136.toPattern(Mitsubishi136.encode(next))
                _outcome.value = hub.transmit(pattern)
            }
        }
    }

    fun refreshUsb() {
        _usbState.value = hub.refreshUsb()
    }

    fun openUsbIfPermitted() {
        _usbState.value = hub.openUsb()
    }

    fun requestUsbPermission() {
        val state = hub.usbState
        if (state is UsbDongleState.NeedsPermission) {
            hub.requestUsbPermission(getApplication(), state.device)
        }
    }

    fun closeUsb() {
        hub.closeUsb()
        _usbState.value = hub.usbState
    }

    fun selectUnit(id: String) {
        _units.value = _units.value.select(id)
    }

    fun addUnit() {
        val current = _units.value
        val id = ((current.units.maxOfOrNull { it.id.toIntOrNull() ?: 0 } ?: 0) + 1).toString()
        val unit = AcUnit(id = id, name = "AC $id")
        val next = UnitStore(current.units + unit, unit.id)
        _units.value = next
        persist(next)
    }

    fun renameUnit(name: String) {
        val current = _units.value
        val active = current.activeUnit ?: return
        val next = current.replace(active.copy(name = name))
        _units.value = next
        persist(next)
    }

    fun deleteUnit() {
        val current = _units.value
        val active = current.activeUnit ?: return
        val remaining = current.remove(active.id)
        val next = if (remaining.units.isEmpty()) {
            UnitStore.single(AcUnit(id = "1", name = "Indoor unit"))
        } else {
            remaining
        }
        _units.value = next
        persist(next)
    }

    private fun persist(store: UnitStore) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.save(store)
        }
    }

    init {
        viewModelScope.launch {
            val stored = repository.store.first()
            if (stored != null) {
                _units.value = stored
            } else {
                repository.save(_units.value)
            }
        }
    }
}
