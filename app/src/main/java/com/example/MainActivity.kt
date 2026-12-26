package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Troubleshoot
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Troubleshoot
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.BundledBinary
import com.example.ui.screens.ConsoleScreen
import com.example.ui.screens.ContainersScreen
import com.example.ui.screens.InspectorScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.WinBoxTheme
import com.example.viewmodel.MainDestination
import com.example.viewmodel.WinBoxViewModel

private data class NavItemSpec(
    val dest: MainDestination,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

private val NAV_ITEMS = listOf(
    NavItemSpec(MainDestination.LIBRARY, R.string.nav_library, Icons.Filled.Apps, Icons.Outlined.Apps, "nav_library"),
    NavItemSpec(MainDestination.CONSOLE, R.string.nav_console, Icons.Filled.Terminal, Icons.Outlined.Terminal, "nav_console"),
    NavItemSpec(MainDestination.INSPECTOR, R.string.nav_inspector, Icons.Filled.Troubleshoot, Icons.Outlined.Troubleshoot, "nav_inspector"),
    NavItemSpec(MainDestination.CONTAINERS, R.string.nav_containers, Icons.Filled.Layers, Icons.Outlined.Layers, "nav_containers"),
)

class MainActivity : ComponentActivity() {
    private val viewModel: WinBoxViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent {
            WinBoxTheme {
                WinBoxApp(viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WinBoxApp(viewModel: WinBoxViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val importedBinaries by viewModel.importedBinaries.collectAsStateWithLifecycle()
    val containers by viewModel.containers.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Zero-permission Android Storage Access Framework picker for .exe / .com / .dll files
    val exePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importExecutable(uri)
        }
    }

    val openPicker = {
        exePickerLauncher.launch(arrayOf("*/*"))
    }

    LaunchedEffect(uiState.snackbarMessage) {
        val msg = uiState.snackbarMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    // Secondary tabs navigate back cleanly to Library on system back gesture
    BackHandler(enabled = uiState.activeTab != MainDestination.LIBRARY) {
        viewModel.selectTab(MainDestination.LIBRARY)
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        val useNavRail = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = ObsidianBg,
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = when (uiState.activeTab) {
                                MainDestination.LIBRARY -> stringResource(R.string.app_name)
                                MainDestination.CONSOLE -> stringResource(R.string.nav_console)
                                MainDestination.INSPECTOR -> stringResource(R.string.nav_inspector)
                                MainDestination.CONTAINERS -> stringResource(R.string.nav_containers)
                            },
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = ObsidianSurface
                    )
                )
            },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar(
                        containerColor = ObsidianSurface,
                        windowInsets = WindowInsets.navigationBars
                    ) {
                        NAV_ITEMS.forEach { item ->
                            val selected = uiState.activeTab == item.dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = {
                                    Text(
                                        text = stringResource(item.labelRes),
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier.testTag(item.testTag),
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = DeepCyanContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail(
                        containerColor = ObsidianSurface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        NAV_ITEMS.forEach { item ->
                            val selected = uiState.activeTab == item.dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.selectTab(item.dest) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                        contentDescription = stringResource(item.labelRes)
                                    )
                                },
                                label = { Text(stringResource(item.labelRes)) },
                                modifier = Modifier.testTag(item.testTag),
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = ElectricCyan,
                                    selectedTextColor = ElectricCyan,
                                    indicatorColor = DeepCyanContainer,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                )
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Crossfade(
                        targetState = uiState.activeTab,
                        animationSpec = tween(180),
                        label = "tab_crossfade"
                    ) { tab ->
                        when (tab) {
                            MainDestination.LIBRARY -> LibraryScreen(
                                uiState = uiState,
                                importedBinaries = importedBinaries,
                                onImportClick = openPicker,
                                onSearchChange = viewModel::updateSearch,
                                onFilterSelect = viewModel::selectFilter,
                                onRunBundled = viewModel::launchBundledIn8086,
                                onInspectBundled = viewModel::inspectBundled,
                                onRunImported = viewModel::launchImportedIn8086,
                                onInspectImported = viewModel::inspectImported,
                                onDeleteImported = viewModel::deleteImported
                            )
                            MainDestination.CONSOLE -> ConsoleScreen(
                                uiState = uiState,
                                onToggleRun = viewModel::toggleRunPause,
                                onStep = viewModel::stepOnce,
                                onReset = viewModel::resetEmulator,
                                onSpeedChange = viewModel::setEmulationSpeed,
                                onSendKey = viewModel::sendVirtualKey,
                                onSendText = viewModel::sendVirtualText
                            )
                            MainDestination.INSPECTOR -> InspectorScreen(
                                uiState = uiState,
                                onImportClick = openPicker,
                                onRunInspected8086 = {
                                    val matchBundled = uiState.bundledBinaries.firstOrNull {
                                        it.fileName == uiState.inspectedReport.fileName
                                    }
                                    if (matchBundled != null) {
                                        viewModel.launchBundledIn8086(matchBundled)
                                    } else {
                                        val matchImp = importedBinaries.firstOrNull {
                                            it.fileName == uiState.inspectedReport.fileName
                                        }
                                        if (matchImp != null) {
                                            viewModel.launchImportedIn8086(matchImp)
                                        } else {
                                            val fallback = BundledBinary(
                                                id = "inspected",
                                                fileName = uiState.inspectedReport.fileName,
                                                displayName = uiState.inspectedReport.fileName,
                                                category = "16-bit DOS",
                                                summary = "",
                                                era = "DOS",
                                                bytes = uiState.inspectedReport.rawSampleBytes
                                            )
                                            viewModel.launchBundledIn8086(fallback)
                                        }
                                    }
                                },
                                onFeedback = viewModel::postMessage
                            )
                            MainDestination.CONTAINERS -> ContainersScreen(
                                containers = containers,
                                activeContainerId = uiState.activeContainerId,
                                onSelectContainer = viewModel::selectContainer,
                                onSaveContainer = viewModel::saveContainer,
                                onDeleteContainer = viewModel::deleteContainer,
                                onFeedback = viewModel::postMessage
                            )
                        }
                    }
                }
            }
        }
    }
}
