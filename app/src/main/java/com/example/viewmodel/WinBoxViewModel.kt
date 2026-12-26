package com.example.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.BuiltInSamples
import com.example.core.BundledBinary
import com.example.core.EmulatorSnapshot
import com.example.core.PeAnalysisReport
import com.example.core.PeParser
import com.example.core.X86MiniEmulator
import com.example.data.ContainerProfileEntity
import com.example.data.ImportedBinaryEntity
import com.example.data.WinBoxDatabase
import com.example.data.WinBoxRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class LibraryFilter(val label: String) {
    ALL("All"),
    DOS_16("16-bit DOS"),
    WIN_32("Win32 PE"),
    WIN_64("Win64 PE+")
}

enum class MainDestination(val route: String) {
    LIBRARY("library"),
    CONSOLE("console"),
    INSPECTOR("inspector"),
    CONTAINERS("containers")
}

data class WinBoxUiState(
    val activeTab: MainDestination = MainDestination.LIBRARY,
    val searchQuery: String = "",
    val activeFilter: LibraryFilter = LibraryFilter.ALL,
    val bundledBinaries: List<BundledBinary> = BuiltInSamples.all,
    val activeProgramTitle: String = "SYSINFO.COM",
    val activeProgramBytes: ByteArray = BuiltInSamples.all.first().bytes,
    val activeProgramIsMz: Boolean = false,
    val activeProgramInteractive: Boolean = false,
    val emulatorRunning: Boolean = false,
    val speedInstructionsPerTick: Int = 24,
    val emulatorSnapshot: EmulatorSnapshot,
    val inspectedReport: PeAnalysisReport = PeParser.parse(
        BuiltInSamples.all.first().fileName,
        BuiltInSamples.all.first().bytes
    ),
    val inspectedHexLines: List<String> = PeParser.formatHexDump(BuiltInSamples.all.first().bytes),
    val isImporting: Boolean = false,
    val snackbarMessage: String? = null,
    val activeContainerId: Long? = null
)

class WinBoxViewModel(application: Application) : AndroidViewModel(application) {
    private val dao = WinBoxDatabase.getInstance(application).dao()
    private val repository = WinBoxRepository(application, dao)
    private val emulator = X86MiniEmulator()
    private var runLoopJob: Job? = null

    val importedBinaries: StateFlow<List<ImportedBinaryEntity>> = repository.importedBinaries
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val containers: StateFlow<List<ContainerProfileEntity>> = repository.containers
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _uiState = MutableStateFlow(
        run {
            val first = BuiltInSamples.all.first()
            emulator.loadProgram(first.bytes, isMz = false, title = first.fileName)
            val snap = emulator.step(400)
            WinBoxUiState(emulatorSnapshot = snap)
        }
    )
    val uiState: StateFlow<WinBoxUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureDefaultContainers()
        }
    }

    fun selectTab(dest: MainDestination) {
        _uiState.update { it.copy(activeTab = dest) }
    }

    fun updateSearch(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectFilter(filter: LibraryFilter) {
        _uiState.update { it.copy(activeFilter = filter) }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    fun postMessage(msg: String) {
        _uiState.update { it.copy(snackbarMessage = msg) }
    }

    fun importExecutable(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isImporting = true) }
            repository.importFromUri(uri)
                .onSuccess { (entity, payload) ->
                    val (bytes, report) = payload
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            inspectedReport = report,
                            inspectedHexLines = PeParser.formatHexDump(bytes),
                            activeTab = MainDestination.INSPECTOR,
                            snackbarMessage = "Parsed ${entity.fileName} (${report.format.badge})"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isImporting = false,
                            snackbarMessage = err.message ?: "Failed to import file"
                        )
                    }
                }
        }
    }

    fun inspectBundled(binary: BundledBinary) {
        val report = PeParser.parse(binary.fileName, binary.bytes)
        _uiState.update {
            it.copy(
                inspectedReport = report,
                inspectedHexLines = PeParser.formatHexDump(binary.bytes),
                activeTab = MainDestination.INSPECTOR
            )
        }
    }

    fun inspectImported(entity: ImportedBinaryEntity) {
        viewModelScope.launch {
            repository.loadBinaryBytes(entity)
                .onSuccess { bytes ->
                    val report = PeParser.parse(entity.fileName, bytes)
                    _uiState.update {
                        it.copy(
                            inspectedReport = report,
                            inspectedHexLines = PeParser.formatHexDump(bytes),
                            activeTab = MainDestination.INSPECTOR
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(snackbarMessage = err.message ?: "File unavailable") }
                }
        }
    }

    fun launchBundledIn8086(binary: BundledBinary) {
        stopRunLoop()
        emulator.loadProgram(binary.bytes, isMz = false, title = binary.fileName)
        _uiState.update {
            it.copy(
                activeProgramTitle = binary.fileName,
                activeProgramBytes = binary.bytes,
                activeProgramIsMz = false,
                activeProgramInteractive = binary.interactiveKeys,
                emulatorSnapshot = emulator.snapshot(),
                activeTab = MainDestination.CONSOLE
            )
        }
        startRunLoop()
    }

    fun launchImportedIn8086(entity: ImportedBinaryEntity) {
        viewModelScope.launch {
            repository.loadBinaryBytes(entity)
                .onSuccess { bytes ->
                    val isMz = bytes.size >= 2 && bytes[0] == 0x4D.toByte() && bytes[1] == 0x5A.toByte()
                    stopRunLoop()
                    emulator.loadProgram(bytes, isMz = isMz, title = entity.fileName)
                    _uiState.update {
                        it.copy(
                            activeProgramTitle = entity.fileName,
                            activeProgramBytes = bytes,
                            activeProgramIsMz = isMz,
                            activeProgramInteractive = true,
                            emulatorSnapshot = emulator.snapshot(),
                            activeTab = MainDestination.CONSOLE
                        )
                    }
                    startRunLoop()
                }
                .onFailure { err ->
                    _uiState.update { it.copy(snackbarMessage = err.message ?: "Unable to launch file") }
                }
        }
    }

    fun toggleRunPause() {
        val state = _uiState.value
        if (state.emulatorRunning) {
            stopRunLoop()
        } else {
            if (state.emulatorSnapshot.halted) {
                emulator.loadProgram(
                    state.activeProgramBytes,
                    isMz = state.activeProgramIsMz,
                    title = state.activeProgramTitle
                )
            }
            startRunLoop()
        }
    }

    fun stepOnce() {
        stopRunLoop()
        val snap = emulator.step(1)
        _uiState.update { it.copy(emulatorSnapshot = snap) }
    }

    fun resetEmulator() {
        stopRunLoop()
        val state = _uiState.value
        emulator.loadProgram(
            state.activeProgramBytes,
            isMz = state.activeProgramIsMz,
            title = state.activeProgramTitle
        )
        _uiState.update { it.copy(emulatorSnapshot = emulator.snapshot()) }
    }

    fun setEmulationSpeed(instructionsPerTick: Int) {
        _uiState.update { it.copy(speedInstructionsPerTick = instructionsPerTick.coerceIn(1, 200)) }
    }

    fun sendVirtualKey(ch: Char) {
        emulator.pushKey(ch)
        if (!_uiState.value.emulatorRunning && !_uiState.value.emulatorSnapshot.halted) {
            val snap = emulator.step(8)
            _uiState.update { it.copy(emulatorSnapshot = snap) }
            startRunLoop()
        } else {
            _uiState.update { it.copy(emulatorSnapshot = emulator.snapshot()) }
        }
    }

    fun sendVirtualText(text: String) {
        text.forEach { emulator.pushKey(it) }
        if (!_uiState.value.emulatorRunning && !_uiState.value.emulatorSnapshot.halted) {
            startRunLoop()
        }
    }

    fun deleteImported(entity: ImportedBinaryEntity) {
        viewModelScope.launch {
            repository.deleteBinary(entity)
            _uiState.update { it.copy(snackbarMessage = "Removed ${entity.fileName}") }
        }
    }

    fun saveContainer(profile: ContainerProfileEntity) {
        viewModelScope.launch {
            repository.saveContainer(profile)
            _uiState.update { it.copy(snackbarMessage = "Saved container \"${profile.name}\"") }
        }
    }

    fun deleteContainer(id: Long, name: String) {
        viewModelScope.launch {
            repository.deleteContainer(id)
            _uiState.update { it.copy(snackbarMessage = "Deleted \"$name\"") }
        }
    }

    fun selectContainer(id: Long) {
        _uiState.update { it.copy(activeContainerId = id) }
    }

    private fun startRunLoop() {
        stopRunLoop()
        _uiState.update { it.copy(emulatorRunning = true) }
        runLoopJob = viewModelScope.launch {
            while (isActive) {
                val perTick = _uiState.value.speedInstructionsPerTick
                val snap = emulator.step(perTick)
                _uiState.update { it.copy(emulatorSnapshot = snap) }
                if (snap.halted || snap.waitingForKey) {
                    _uiState.update { it.copy(emulatorRunning = false) }
                    break
                }
                delay(32L)
            }
        }
    }

    private fun stopRunLoop() {
        runLoopJob?.cancel()
        runLoopJob = null
        _uiState.update { it.copy(emulatorRunning = false) }
    }

    override fun onCleared() {
        stopRunLoop()
        super.onCleared()
    }
}
