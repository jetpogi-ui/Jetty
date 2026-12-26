package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.ContainerProfileEntity
import com.example.ui.components.SectionTitleRow
import com.example.ui.components.StatusPill
import com.example.ui.theme.DeepCyanContainer
import com.example.ui.theme.DeepEmeraldContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LiveEmerald
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianBorder
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.WineAmber
import com.example.ui.theme.DeepAmberContainer

@Composable
fun ContainersScreen(
    containers: List<ContainerProfileEntity>,
    activeContainerId: Long?,
    onSelectContainer: (Long) -> Unit,
    onSaveContainer: (ContainerProfileEntity) -> Unit,
    onDeleteContainer: (Long, String) -> Unit,
    onFeedback: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var editingProfile by remember { mutableStateOf<ContainerProfileEntity?>(null) }
    var showDialog by remember { mutableStateOf(false) }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 760.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "header") {
                SectionTitleRow(
                    title = "Windows Runtime Containers",
                    subtitle = "Saved locally • Covers MS-DOS 6.22 through Windows 11",
                    icon = Icons.Outlined.Layers
                )
            }

            items(containers, key = { it.id }) { profile ->
                val isSelected = profile.id == activeContainerId || (activeContainerId == null && profile.isDefault)
                ContainerCard(
                    profile = profile,
                    isSelected = isSelected,
                    onSelect = { onSelectContainer(profile.id) },
                    onEdit = {
                        editingProfile = profile
                        showDialog = true
                    },
                    onCopyEnv = {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        val script = buildString {
                            appendLine("# WinBox Container: ${profile.name} (${profile.windowsVersion})")
                            appendLine("# Engine: ${profile.cpuEngine} | GFX: ${profile.graphicsBackend}")
                            appendLine(profile.envVars)
                        }
                        cm.setPrimaryClip(ClipData.newPlainText("Container Env", script))
                        onFeedback("Copied env vars for \"${profile.name}\"")
                    },
                    onDelete = { onDeleteContainer(profile.id, profile.name) }
                )
            }
        }

        FloatingActionButton(
            onClick = {
                editingProfile = ContainerProfileEntity(
                    name = "",
                    windowsVersion = "Windows 10",
                    cpuEngine = "Box64 (Dynarec)",
                    graphicsBackend = "DXVK 2.4 (Vulkan)",
                    audioBackend = "PulseAudio",
                    resolution = "1280x720",
                    dpi = 96,
                    envVars = "WINEARCH=win64\nBOX64_DYNAREC=1\nDXVK_HUD=fps"
                )
                showDialog = true
            },
            containerColor = ElectricCyan,
            contentColor = ObsidianBg,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 20.dp)
                .testTag("add_container_fab")
        ) {
            Icon(Icons.Default.Add, contentDescription = stringResource(R.string.action_add_container))
        }
    }

    if (showDialog && editingProfile != null) {
        ContainerEditorDialog(
            initial = editingProfile!!,
            onDismiss = { showDialog = false },
            onSave = { updated ->
                onSaveContainer(updated)
                showDialog = false
            }
        )
    }
}

@Composable
private fun ContainerCard(
    profile: ContainerProfileEntity,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onEdit: () -> Unit,
    onCopyEnv: () -> Unit,
    onDelete: () -> Unit
) {
    val isDos = profile.windowsVersion.contains("DOS", ignoreCase = true)
    Card(
        onClick = onSelect,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) ElectricCyan else ObsidianBorder
        ),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("container_card_${profile.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = profile.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        if (isSelected) {
                            StatusPill("ACTIVE", ElectricCyan, DeepCyanContainer, leadingDot = true)
                        }
                    }
                    StatusPill(
                        text = profile.windowsVersion,
                        accent = if (isDos) LiveEmerald else WineAmber,
                        container = if (isDos) DeepEmeraldContainer else DeepAmberContainer
                    )
                }
                Row {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.testTag("edit_container_${profile.id}")
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit container", tint = ElectricCyan)
                    }
                    if (!profile.isDefault) {
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_container_${profile.id}")
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete container")
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                SpecItem("Engine", profile.cpuEngine, Modifier.weight(1f))
                SpecItem("Graphics", profile.graphicsBackend, Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                SpecItem("Display", "${profile.resolution} @ ${profile.dpi} DPI", Modifier.weight(1f))
                SpecItem("Audio", profile.audioBackend, Modifier.weight(1f))
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ObsidianBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = profile.envVars,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.5.sp,
                    lineHeight = 15.sp,
                    color = LiveEmerald,
                    modifier = Modifier.padding(10.dp)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                OutlinedButton(
                    onClick = onCopyEnv,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier.testTag("copy_env_${profile.id}")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Env Vars", color = ElectricCyan)
                }
            }
        }
    }
}

@Composable
private fun SpecItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun ContainerEditorDialog(
    initial: ContainerProfileEntity,
    onDismiss: () -> Unit,
    onSave: (ContainerProfileEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial.name) }
    var winVer by remember { mutableStateOf(initial.windowsVersion) }
    var cpu by remember { mutableStateOf(initial.cpuEngine) }
    var gfx by remember { mutableStateOf(initial.graphicsBackend) }
    var resolution by remember { mutableStateOf(initial.resolution) }
    var envVars by remember { mutableStateOf(initial.envVars) }

    val versions = listOf("MS-DOS 6.22", "Windows 98", "Windows XP", "Windows 7", "Windows 10", "Windows 11")
    val gfxOptions = listOf("VGA Text (56x20)", "WineD3D", "DXVK 2.4 (Vulkan)", "VKD3D-Proton (DX12)")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianCard,
        title = {
            Text(if (initial.id == 0L) "New Windows Container" else "Edit Container")
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Container Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("container_name_input")
                )
                Text("Target Windows Version", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    versions.forEach { v ->
                        FilterChip(
                            selected = winVer == v,
                            onClick = { winVer = v },
                            label = { Text(v) }
                        )
                    }
                }
                OutlinedTextField(
                    value = cpu,
                    onValueChange = { cpu = it },
                    label = { Text("CPU Translation Engine") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Graphics Backend", style = MaterialTheme.typography.labelSmall)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    gfxOptions.forEach { g ->
                        FilterChip(
                            selected = gfx == g,
                            onClick = { gfx = g },
                            label = { Text(g) }
                        )
                    }
                }
                OutlinedTextField(
                    value = resolution,
                    onValueChange = { resolution = it },
                    label = { Text("Resolution") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = envVars,
                    onValueChange = { envVars = it },
                    label = { Text("Environment Variables") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val trimmed = name.trim().ifEmpty { "$winVer Container" }
                    onSave(
                        initial.copy(
                            name = trimmed,
                            windowsVersion = winVer,
                            cpuEngine = cpu.trim().ifEmpty { "Box64 (Dynarec)" },
                            graphicsBackend = gfx,
                            resolution = resolution.trim().ifEmpty { "1280x720" },
                            envVars = envVars.trim()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg),
                modifier = Modifier.testTag("save_container_button")
            ) {
                Text(stringResource(R.string.action_save))
            }
        }
    )
}
