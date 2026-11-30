package com.s08companion.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.s08companion.app.cloud.CloudRepository
import com.s08companion.app.cloud.CloudState
import com.s08companion.app.cloud.CommandState
import com.s08companion.app.cloud.ModuleAlert
import com.s08companion.app.cloud.ModuleConfig
import com.s08companion.app.cloud.ModuleSettings
import com.s08companion.app.cloud.ModuleStatus
import com.s08companion.app.cloud.TrackPoint
import com.s08companion.app.domain.CommandSigner
import com.s08companion.app.domain.RemoteCommand
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class LocationViewModel @Inject constructor(
    private val cloud: CloudRepository,
    settings: ModuleSettings,
) : ViewModel() {
    val state: StateFlow<CloudState> = cloud.state
    val config: StateFlow<ModuleConfig> = settings.config
    val status: StateFlow<ModuleStatus?> = cloud.status.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val alerts: StateFlow<List<ModuleAlert>> = cloud.alerts.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val track: StateFlow<List<TrackPoint>> = cloud.track.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun retry() = cloud.start()
}

@HiltViewModel
class RemoteViewModel @Inject constructor(
    private val cloud: CloudRepository,
    settings: ModuleSettings,
) : ViewModel() {
    val state: StateFlow<CloudState> = cloud.state
    val config: StateFlow<ModuleConfig> = settings.config
    val status: StateFlow<ModuleStatus?> = cloud.status.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val lastCommand: StateFlow<CommandState?> = cloud.lastCommand

    /** Solo se llama después de la huella o el PIN y la confirmación. */
    fun send(command: RemoteCommand) = cloud.send(command)
}

@HiltViewModel
class ModuleSettingsViewModel @Inject constructor(
    private val settings: ModuleSettings,
    private val cloud: CloudRepository,
) : ViewModel() {
    val config: StateFlow<ModuleConfig> = settings.config
    val state: StateFlow<CloudState> = cloud.state

    fun save(c: ModuleConfig) {
        settings.update { c }
        cloud.start()
    }

    fun newKey(): String = CommandSigner.newKeyHex()
}
